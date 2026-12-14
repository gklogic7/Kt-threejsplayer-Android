package com.example.runtime

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

enum class ProjectStorageMode {
    MANAGED,
    SAF_LINKED,
    TEMPLATE
}

data class ActiveRuntimeProject(
    val projectId: String,
    val name: String,
    val storageMode: ProjectStorageMode,
    val rootPathOrUri: String,
    val entryPoint: String,
    val projectType: String, // HTML_PROJECT | JS_MODULE | REACT_JSX | MODEL_ASSET | JSON_SCENE
    val threeVersionId: String
)

class ProjectServer(
    private val context: Context,
    private val customLibrariesRoot: File,
    private val onMissingAsset: (String) -> Unit
) {
    @Volatile
    var activeProject: ActiveRuntimeProject? = null

    @Volatile
    var physicsEngineMode: String = "auto"

    private val stagedRuntimeAssets = ConcurrentHashMap<String, Pair<ByteArray, String>>()
    private val safIndexCache = ConcurrentHashMap<String, Uri>()
    @Volatile
    private var indexedSafRoot: String? = null

    fun setProject(project: ActiveRuntimeProject) {
        activeProject = project
        if (project.storageMode == ProjectStorageMode.SAF_LINKED && indexedSafRoot != project.rootPathOrUri) {
            safIndexCache.clear()
            indexedSafRoot = project.rootPathOrUri
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(project.rootPathOrUri))
            if (tree != null && tree.isDirectory) {
                indexSafDirectory(tree, "")
            }
        }
    }

    fun stageRuntimeAsset(id: String, bytes: ByteArray, mimeType: String): String {
        val safeId = id.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        stagedRuntimeAssets[safeId] = bytes to mimeType
        return "${ModuleResolver.PROJECT_ORIGIN}/__studio_textures__/$safeId"
    }

    fun clearStagedAssets() {
        stagedRuntimeAssets.clear()
    }

    private fun indexSafDirectory(dir: DocumentFile, prefix: String) {
        val children = dir.listFiles()
        for (child in children) {
            val childName = child.name ?: continue
            val rel = if (prefix.isEmpty()) childName else "$prefix/$childName"
            if (child.isDirectory) {
                indexSafDirectory(child, rel)
            } else {
                safIndexCache[rel.lowercase()] = child.uri
            }
        }
    }

    /**
     * Returns null for in-memory local schemes (blob:, data:, about:) so Android WebView handles them natively.
     * Intercepts virtual local hosts and strictly blocks external network requests offline.
     */
    fun intercept(request: WebResourceRequest): WebResourceResponse? {
        val uri = request.url
        val scheme = uri.scheme?.lowercase() ?: ""
        if (scheme == "blob" || scheme == "data" || scheme == "about") {
            return null
        }

        val host = uri.host?.lowercase() ?: ""
        val rawPath = try {
            Uri.decode(uri.encodedPath ?: "/")
        } catch (_: Exception) {
            uri.path ?: "/"
        }

        // Security sandbox: block all external hosts so imported projects are 100% offline
        if (host != ModuleResolver.PROJECT_HOST && host != ModuleResolver.LIBS_HOST) {
            onMissingAsset("Blocked external offline request: $uri")
            return emptyResponse(403, "Offline Sandbox Blocked External Request")
        }

        val normalizedPath = sanitizeRelativePath(rawPath)
            ?: return emptyResponse(403, "Invalid Path")

        // Handle same-origin library requests, including nested project-relative __studio_libs__ paths
        if (host == ModuleResolver.PROJECT_HOST) {
            val libsMarkerIdx = normalizedPath.indexOf("__studio_libs__/")
            if (libsMarkerIdx >= 0) {
                return serveLibraryAsset(normalizedPath.substring(libsMarkerIdx + "__studio_libs__/".length))
            }
        }

        // Serve project's own favicon if bundled, otherwise return a real HTTP 200 Studio favicon (never 204/404)
        if (isFaviconRequest(normalizedPath)) {
            val project = activeProject
            if (project != null) {
                val stripped = stripProjectNamespace(normalizedPath)
                val customStream = openProjectStream(project, stripped)
                if (customStream != null) {
                    return streamResponse(customStream, ModuleResolver.mimeTypeForPath(stripped))
                }
            }
            return serveDefaultFavicon(normalizedPath)
        }

        return if (host == ModuleResolver.LIBS_HOST) {
            serveLibraryAsset(normalizedPath)
        } else {
            serveProjectAsset(normalizedPath, uri.query ?: "")
        }
    }

    private fun sanitizeRelativePath(rawPath: String): String? {
        if (rawPath.contains('\u0000')) return null
        val segments = rawPath.split('/').filter { it.isNotEmpty() && it != "." }
        val stack = ArrayDeque<String>()
        for (seg in segments) {
            if (seg == "..") {
                if (stack.isEmpty()) return null // Block traversal above root
                stack.removeLast()
            } else {
                stack.addLast(seg)
            }
        }
        return stack.joinToString("/")
    }

    private fun serveLibraryAsset(relPath: String): WebResourceResponse {
        val activeVersion = activeProject?.threeVersionId ?: DEFAULT_BUNDLED_VERSION

        // Satisfy sourcemap probes cleanly without logging missing-module errors
        if (relPath.endsWith(".map", ignoreCase = true)) {
            return textResponse("""{"version":3,"sources":[],"mappings":""}""", "application/json")
        }

        // Runtime harness, JSX loader, React/R3F/Drei/Sucrase, and offline Physics (Cannon-es + Rapier 3D) bundles
        if (relPath.startsWith("runtime/") || relPath.startsWith("react/") || relPath.startsWith("physics/")) {
            val direct = serveApkAssetOrNull(relPath)
            if (direct != null) return direct
            if (!relPath.substringAfterLast('/').contains('.')) {
                val withJs = serveApkAssetOrNull("$relPath.js") ?: serveApkAssetOrNull("$relPath.mjs")
                if (withJs != null) return withJs
            }
            onMissingAsset("Missing offline library module: $relPath")
            return emptyResponse(404, "Library Module Not Found")
        }

        // Resolve "active/..." or unversioned ("addons/...", "examples/jsm/...", "jsm/...", "build/...") paths
        val resolvedPath = resolveLibraryVersionedPath(relPath, activeVersion)
        val versionId = resolvedPath.substringBefore('/')
        val rawInnerPath = resolvedPath.substringAfter('/', "")
        if (rawInnerPath.isEmpty()) return emptyResponse(404, "Not Found")

        val innerCandidates = buildLibraryInnerPathCandidates(rawInnerPath)

        // 1. Check user-imported custom Three.js library directory first
        val customVerDir = File(customLibrariesRoot, versionId)
        if (customVerDir.exists() && customVerDir.isDirectory) {
            for (cand in innerCandidates) {
                val target = resolveConfinedFile(customVerDir, cand)
                if (target != null && target.isFile) {
                    return fileResponse(target, ModuleResolver.mimeTypeForPath(cand))
                }
            }
        }

        // 2. Check bundled APK assets/three/<version>/...
        for (cand in innerCandidates) {
            val bundledResp = serveApkAssetOrNull("three/$versionId/$cand")
            if (bundledResp != null) return bundledResp
        }

        // 3. Fallback to default bundled version if custom version missed an addon
        if (versionId != DEFAULT_BUNDLED_VERSION) {
            for (cand in innerCandidates) {
                val fallbackResp = serveApkAssetOrNull("three/$DEFAULT_BUNDLED_VERSION/$cand")
                if (fallbackResp != null) return fallbackResp
            }
        }

        onMissingAsset("Missing offline library module: $resolvedPath")
        return emptyResponse(404, "Library Module Not Found")
    }

    private fun stripProjectNamespace(rawRelPath: String): String {
        return if (rawRelPath.startsWith("__p__/")) {
            val afterPrefix = rawRelPath.removePrefix("__p__/")
            afterPrefix.substringAfter('/', "")
        } else {
            rawRelPath
        }
    }

    private fun serveDefaultFavicon(normalizedPath: String): WebResourceResponse {
        val lower = normalizedPath.lowercase()
        return when {
            lower.endsWith(".svg") -> textResponse(DEFAULT_FAVICON_SVG, "image/svg+xml")
            lower.endsWith(".png") -> bytesResponse(DEFAULT_FAVICON_PNG, "image/png")
            else -> bytesResponse(DEFAULT_FAVICON_ICO, "image/x-icon")
        }
    }

    private fun serveProjectAsset(rawRelPath: String, query: String): WebResourceResponse {
        val project = activeProject ?: return emptyResponse(404, "No Active Project")

        // Strip per-project cache-isolation URL namespace: __p__/<projectId>/<innerPath>
        val relPath = stripProjectNamespace(rawRelPath)

        // Staged studio replacement textures / HDR maps
        if (relPath.startsWith("__studio_textures__/")) {
            val id = relPath.removePrefix("__studio_textures__/")
            val staged = stagedRuntimeAssets[id]
            return if (staged != null) {
                bytesResponse(staged.first, staged.second)
            } else {
                emptyResponse(404, "Staged Texture Not Found")
            }
        }

        // Built-in runner routes for standalone 3D models, JSON scenes, JS/MJS, or React JSX/TSX modules
        if (relPath == "__studio_model_runner__.html") {
            val html = readApkAssetText("runtime/model_viewer_runner.html")
                ?: return emptyResponse(500, "Runner Missing")
            val instrumented = ModuleResolver.instrumentHtml(html, project.threeVersionId, physicsEngineMode)
            return textResponse(instrumented, "text/html")
        }

        if (relPath == "__studio_script_runner__.html") {
            val html = ModuleResolver.generateScriptHostHtml(project.entryPoint, project.name)
            val instrumented = ModuleResolver.instrumentHtml(html, project.threeVersionId, physicsEngineMode)
            return textResponse(instrumented, "text/html")
        }

        if (relPath == "__studio_react_runner__.html") {
            val html = ModuleResolver.generateReactJsxHostHtml(project.entryPoint, project.name)
            val instrumented = ModuleResolver.instrumentHtml(html, project.threeVersionId, physicsEngineMode)
            return textResponse(instrumented, "text/html")
        }

        val targetPath = if (relPath.isEmpty()) project.entryPoint else relPath
        val mime = ModuleResolver.mimeTypeForPath(targetPath)
        var inputStream = openProjectStream(project, targetPath)

        // Vite / CRA built dist fallback: if entryPoint is inside e.g. `dist/index.html` and requests `/assets/foo.js`,
        // check relative to the entry point's parent directory (e.g. `dist/assets/foo.js`).
        if (inputStream == null && project.entryPoint.contains('/')) {
            val entryDir = project.entryPoint.substringBeforeLast('/')
            if (!targetPath.startsWith("$entryDir/")) {
                inputStream = openProjectStream(project, "$entryDir/$targetPath")
            }
        }

        if (inputStream == null) {
            onMissingAsset("Missing project asset (404): $targetPath")
            return emptyResponse(404, "Asset Not Found: $targetPath")
        }

        return try {
            when {
                mime == "text/html" -> {
                    val raw = inputStream.bufferedReader().use { it.readText() }
                    val instrumented = ModuleResolver.instrumentHtml(raw, project.threeVersionId, physicsEngineMode)
                    textResponse(instrumented, "text/html")
                }
                mime == "application/javascript" -> {
                    val raw = inputStream.bufferedReader().use { it.readText() }
                    val rewritten = ModuleResolver.rewriteExternalCdnReferences(raw, project.threeVersionId)
                    textResponse(rewritten, "application/javascript")
                }
                else -> {
                    streamResponse(inputStream, mime)
                }
            }
        } catch (e: Exception) {
            inputStream.close()
            onMissingAsset("Error reading asset '$targetPath': ${e.message}")
            emptyResponse(500, "Read Error")
        }
    }

    private fun openProjectStream(project: ActiveRuntimeProject, relPath: String): InputStream? {
        return when (project.storageMode) {
            ProjectStorageMode.TEMPLATE -> {
                val assetPath = "${project.rootPathOrUri.trimEnd('/')}/$relPath"
                try {
                    context.assets.open(assetPath)
                } catch (_: Exception) {
                    null
                }
            }
            ProjectStorageMode.MANAGED -> {
                val root = File(project.rootPathOrUri)
                val target = resolveConfinedFile(root, relPath) ?: return null
                if (target.isFile) FileInputStream(target) else null
            }
            ProjectStorageMode.SAF_LINKED -> {
                val uri = safIndexCache[relPath.lowercase()] ?: return null
                try {
                    context.contentResolver.openInputStream(uri)
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    private fun resolveConfinedFile(baseDir: File, relativePath: String): File? {
        val canonicalBase = baseDir.canonicalPath
        val candidate = File(baseDir, relativePath)
        val canonicalTarget = candidate.canonicalPath
        return if (canonicalTarget == canonicalBase || canonicalTarget.startsWith("$canonicalBase${File.separator}")) {
            candidate
        } else {
            null
        }
    }

    private fun serveApkAsset(assetPath: String): WebResourceResponse {
        return serveApkAssetOrNull(assetPath) ?: emptyResponse(404, "Asset Not Found")
    }

    private fun serveApkAssetOrNull(assetPath: String): WebResourceResponse? {
        return try {
            val stream = context.assets.open(assetPath)
            streamResponse(stream, ModuleResolver.mimeTypeForPath(assetPath))
        } catch (_: Exception) {
            null
        }
    }

    private fun readApkAssetText(assetPath: String): String? {
        return try {
            context.assets.open(assetPath).bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    private fun corsHeaders(): Map<String, String> = mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Access-Control-Allow-Methods" to "GET, OPTIONS",
        "Access-Control-Allow-Headers" to "*",
        "Cache-Control" to "no-store, no-cache, must-revalidate",
        "Pragma" to "no-cache",
        "Expires" to "0",
        "X-Content-Type-Options" to "nosniff"
    )

    private fun textResponse(text: String, mime: String): WebResourceResponse {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return WebResourceResponse(mime, "UTF-8", 200, "OK", corsHeaders(), ByteArrayInputStream(bytes))
    }

    private fun bytesResponse(bytes: ByteArray, mime: String): WebResourceResponse {
        return WebResourceResponse(mime, null, 200, "OK", corsHeaders(), ByteArrayInputStream(bytes))
    }

    private fun fileResponse(file: File, mime: String): WebResourceResponse {
        val headers = corsHeaders().toMutableMap()
        if (file.length() >= 0L) {
            headers["Content-Length"] = file.length().toString()
        }
        return WebResourceResponse(mime, null, 200, "OK", headers, FileInputStream(file))
    }

    private fun streamResponse(stream: InputStream, mime: String): WebResourceResponse {
        val encoding = if (mime.startsWith("text/") || mime == "application/javascript" || mime == "application/json") "UTF-8" else null
        return WebResourceResponse(mime, encoding, 200, "OK", corsHeaders(), stream)
    }

    private fun emptyResponse(statusCode: Int, reason: String): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            statusCode,
            reason,
            corsHeaders(),
            ByteArrayInputStream(reason.toByteArray(Charsets.UTF_8))
        )
    }

    companion object {
        const val DEFAULT_BUNDLED_VERSION = "v0.170.0"

        const val DEFAULT_FAVICON_SVG =
            """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><rect width="64" height="64" rx="14" fill="#1A1D22"/><polygon points="32,10 52,21 52,43 32,54 12,43 12,21" fill="none" stroke="#E89B3C" stroke-width="4" stroke-linejoin="round"/><polyline points="12,21 32,32 52,21" fill="none" stroke="#E89B3C" stroke-width="3.5" stroke-linejoin="round"/><line x1="32" y1="32" x2="32" y2="54" stroke="#E89B3C" stroke-width="3.5"/></svg>"""

        // Minimal valid 16x16 32-bit BGRA ICO icon (slate background with warm amber studio accent)
        val DEFAULT_FAVICON_ICO: ByteArray by lazy { buildStudioFaviconIco() }

        // Minimal valid 1x1 dark-slate PNG fallback for favicon.png / apple-touch-icon.png
        val DEFAULT_FAVICON_PNG: ByteArray = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x02, 0x00, 0x00, 0x00, 0x90.toByte(), 0x77, 0x53, 0xDE.toByte(),
            0x00, 0x00, 0x00, 0x0C, 0x49, 0x44, 0x41, 0x54,
            0x08, 0xD7.toByte(), 0x63, 0x30, 0x32, 0x36, 0x04, 0x00,
            0x00, 0x48, 0x00, 0x25, 0x6E, 0x8F.toByte(), 0x58, 0x99.toByte(),
            0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
            0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
        )

        private fun buildStudioFaviconIco(): ByteArray {
            val w = 16
            val h = 16
            val headerSize = 6 + 16
            val dibHeaderSize = 40
            val xorSize = w * h * 4
            val andRowBytes = ((w + 31) / 32) * 4
            val andSize = andRowBytes * h
            val imageSize = dibHeaderSize + xorSize + andSize
            val out = ByteArray(headerSize + imageSize)
            var p = 0
            fun put16(v: Int) { out[p++] = (v and 0xFF).toByte(); out[p++] = ((v ushr 8) and 0xFF).toByte() }
            fun put32(v: Int) {
                out[p++] = (v and 0xFF).toByte()
                out[p++] = ((v ushr 8) and 0xFF).toByte()
                out[p++] = ((v ushr 16) and 0xFF).toByte()
                out[p++] = ((v ushr 24) and 0xFF).toByte()
            }
            // ICONDIR
            put16(0); put16(1); put16(1)
            // ICONDIRENTRY
            out[p++] = w.toByte(); out[p++] = h.toByte(); out[p++] = 0; out[p++] = 0
            put16(1); put16(32); put32(imageSize); put32(headerSize)
            // BITMAPINFOHEADER
            put32(dibHeaderSize); put32(w); put32(h * 2); put16(1); put16(32)
            put32(0); put32(xorSize + andSize); put32(0); put32(0); put32(0); put32(0)
            // BGRA pixels (bottom-to-top): slate (#1A1D22) with amber (#E89B3C) border diamond
            for (y in h - 1 downTo 0) {
                for (x in 0 until w) {
                    val dx = kotlin.math.abs(x - 7.5f)
                    val dy = kotlin.math.abs(y - 7.5f)
                    val isAccent = (dx + dy) in 4.2f..6.4f || (x in 7..8 && y in 7..12)
                    if (isAccent) {
                        out[p++] = 0x3C.toByte() // B
                        out[p++] = 0x9B.toByte() // G
                        out[p++] = 0xE8.toByte() // R
                        out[p++] = 0xFF.toByte() // A
                    } else {
                        out[p++] = 0x22.toByte() // B
                        out[p++] = 0x1D.toByte() // G
                        out[p++] = 0x1A.toByte() // R
                        out[p++] = 0xFF.toByte() // A
                    }
                }
            }
            return out
        }

        fun isFaviconRequest(normalizedPath: String): Boolean {
            val fileName = normalizedPath.substringAfterLast('/').lowercase()
            return fileName == "favicon.ico" ||
                fileName == "favicon.svg" ||
                fileName == "favicon.png" ||
                fileName.startsWith("favicon-") && (fileName.endsWith(".png") || fileName.endsWith(".ico")) ||
                fileName.startsWith("apple-touch-icon") && fileName.endsWith(".png")
        }

        fun resolveLibraryVersionedPath(relPath: String, activeVersion: String): String {
            val clean = relPath.trimStart('/')
            return when {
                clean.startsWith("active/") -> "$activeVersion/${clean.removePrefix("active/")}"
                clean.startsWith("addons/") ||
                    clean.startsWith("examples/") ||
                    clean.startsWith("jsm/") ||
                    clean.startsWith("build/") -> "$activeVersion/$clean"
                clean == "three.module.js" ||
                    clean == "three.core.js" ||
                    clean == "three.module.min.js" ||
                    clean == "three.min.js" -> "$activeVersion/build/$clean"
                else -> clean
            }
        }

        fun buildLibraryInnerPathCandidates(rawInnerPath: String): List<String> {
            val clean = rawInnerPath.trimStart('/')
            val normalized = when {
                clean.startsWith("examples/jsm/") -> "addons/${clean.removePrefix("examples/jsm/")}"
                clean.startsWith("jsm/") -> "addons/${clean.removePrefix("jsm/")}"
                else -> clean
            }

            val candidates = linkedSetOf<String>()
            fun addWithAliases(path: String) {
                candidates.add(path)
                when (path) {
                    "build/three.module.min.js",
                    "build/three.min.js",
                    "build/three.js",
                    "build/three.core.js",
                    "build/three.core.min.js" -> candidates.add("build/three.module.js")
                }
                val fileName = path.substringAfterLast('/')
                if (!fileName.contains('.')) {
                    candidates.add("$path.js")
                    candidates.add("$path.mjs")
                }
            }

            addWithAliases(normalized)
            if (normalized != clean) {
                addWithAliases(clean)
            }
            return candidates.toList()
        }

        fun entryUrlForProject(project: ActiveRuntimeProject, reloadToken: Int = 0): String {
            val safeId = project.projectId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val nsBase = "${ModuleResolver.PROJECT_ORIGIN}/__p__/$safeId"
            return when (project.projectType) {
                "MODEL_ASSET", "JSON_SCENE" -> {
                    val encoded = Uri.encode(project.entryPoint)
                    "$nsBase/__studio_model_runner__.html?asset=$encoded&__r=$reloadToken"
                }
                "JS_MODULE" -> "$nsBase/__studio_script_runner__.html?__r=$reloadToken"
                "REACT_JSX" -> "$nsBase/__studio_react_runner__.html?__r=$reloadToken"
                else -> "$nsBase/${project.entryPoint.trimStart('/')}?__r=$reloadToken"
            }
        }
    }
}
