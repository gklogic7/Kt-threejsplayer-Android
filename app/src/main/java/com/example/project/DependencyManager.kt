package com.example.project

import com.example.runtime.ProjectStorageMode
import com.example.storage.FileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DependencyReport(
    val detectedModules: List<String>,
    val rewrittenCdnImports: List<String>,
    val missingAssets: List<String>,
    val entryPointCandidates: List<String>,
    val totalFiles: Int,
    val compatibleOffline: Boolean,
    val summaryNotes: List<String>
)

class DependencyManager(private val fileManager: FileManager) {

    private val importSpecifierRegex = Regex("""(?:import|export)\s+[^'"]*?from\s+['"]([^'"]+)['"]""")
    private val sideEffectImportRegex = Regex("""import\s+['"]([^'"]+)['"]""")
    private val htmlAssetRefRegex = Regex("""(?:src|href)\s*=\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
    private val loaderAssetRefRegex = Regex("""\.load(?:Async)?\(\s*['"]([^'"]+)['"]""")

    suspend fun analyzeProject(
        storageMode: ProjectStorageMode,
        rootPathOrUri: String
    ): DependencyReport = withContext(Dispatchers.IO) {
        val allFiles = fileManager.listAllProjectFilesFlat(storageMode, rootPathOrUri)
        val fileSetLower = allFiles.map { it.relativePath.lowercase() }.toSet()

        val htmlCandidates = allFiles.filter { it.extension in setOf("html", "htm") }.map { it.relativePath }
        val jsxCandidates = allFiles.filter { it.extension in setOf("jsx", "tsx") }.map { it.relativePath }
        val scriptCandidates = allFiles.filter { it.extension in setOf("js", "mjs", "ts") }.map { it.relativePath }
        val modelCandidates = allFiles.filter {
            it.extension in setOf("glb", "gltf", "obj", "fbx", "stl", "ply", "dae", "json")
        }.map { it.relativePath }

        val entryCandidates = (htmlCandidates + jsxCandidates + scriptCandidates + modelCandidates).distinct()

        val detectedModules = linkedSetOf<String>()
        val cdnImports = linkedSetOf<String>()
        val missingAssets = linkedSetOf<String>()
        val notes = mutableListOf<String>()
        val bundledOfflineModules = setOf(
            "react", "react/jsx-runtime", "react-dom", "react-dom/client",
            "@react-three/fiber", "@react-three/drei",
            "cannon-es", "cannon", "@dimforge/rapier3d-compat", "@dimforge/rapier3d"
        )

        val inspectable = allFiles.filter { it.extension in setOf("html", "htm", "js", "mjs", "jsx", "ts", "tsx", "css") }.take(60)
        for (file in inspectable) {
            val text = fileManager.readFileTextPreview(storageMode, rootPathOrUri, file.relativePath, 24000) ?: continue
            val parentDir = file.relativePath.substringBeforeLast('/', "")

            // Scan ES module imports
            val specs = buildList {
                importSpecifierRegex.findAll(text).forEach { add(it.groupValues[1]) }
                sideEffectImportRegex.findAll(text).forEach { add(it.groupValues[1]) }
            }
            for (spec in specs) {
                when {
                    spec.startsWith("http://") || spec.startsWith("https://") -> {
                        if (spec.contains("three", ignoreCase = true) ||
                            spec.contains("react", ignoreCase = true) ||
                            spec.contains("cannon-es", ignoreCase = true) ||
                            spec.contains("rapier3d", ignoreCase = true)
                        ) {
                            cdnImports.add(spec)
                            detectedModules.add("$spec (rewritten offline)")
                        } else {
                            notes.add("External URL blocked in offline mode: $spec")
                        }
                    }
                    spec == "three" || spec.startsWith("three/") || spec in bundledOfflineModules -> {
                        detectedModules.add(spec)
                    }
                    spec.startsWith("./") || spec.startsWith("../") -> {
                        val resolved = resolveRelative(parentDir, spec)
                        if (resolved != null) {
                            val candidates = listOf(
                                resolved,
                                "$resolved.jsx", "$resolved.tsx", "$resolved.js", "$resolved.ts", "$resolved.mjs",
                                "$resolved/index.jsx", "$resolved/index.tsx", "$resolved/index.js"
                            )
                            if (candidates.none { it.lowercase() in fileSetLower }) {
                                missingAssets.add("$resolved (referenced by ${file.relativePath})")
                            }
                        }
                    }
                }
            }

            // Scan HTML src/href and loader .load('...') relative asset references
            val refs = buildList {
                if (file.extension in setOf("html", "htm")) {
                    htmlAssetRefRegex.findAll(text).forEach { add(it.groupValues[1]) }
                }
                if (file.extension in setOf("js", "mjs", "jsx", "ts", "tsx")) {
                    loaderAssetRefRegex.findAll(text).forEach { add(it.groupValues[1]) }
                }
            }
            for (ref in refs) {
                if (ref.startsWith("http://") || ref.startsWith("https://") || ref.startsWith("data:") || ref.startsWith("#") || ref.startsWith("mailto:")) {
                    continue
                }
                val cleanRef = ref.substringBefore('?').substringBefore('#')
                if (cleanRef.isBlank()) continue
                val resolved = resolveRelative(parentDir, cleanRef)
                if (resolved != null && resolved.lowercase() !in fileSetLower) {
                    missingAssets.add("$resolved (referenced by ${file.relativePath})")
                }
            }
        }

        if (detectedModules.any { it.contains("react") }) {
            notes.add("React Three Fiber (R3F) detected — bundled offline React 18, R3F, Drei, and Sucrase JSX/TSX compiler enabled.")
        }
        if (detectedModules.any { it.contains("cannon") || it.contains("rapier") }) {
            notes.add("Offline 3D Physics detected — bundled Cannon-es & Rapier 3D WASM engines enabled.")
        }
        if (detectedModules.any { it.contains("cannon") || it.contains("rapier") }) {
            notes.add("Offline 3D Physics detected — bundled Cannon-es & Rapier 3D WASM engines enabled.")
        }
        if (cdnImports.isNotEmpty()) {
            notes.add("${cdnImports.size} CDN reference(s) will auto-resolve to the local offline repository.")
        }
        if (missingAssets.isEmpty()) {
            notes.add("All local relative modules and assets verified present.")
        }

        DependencyReport(
            detectedModules = detectedModules.toList().sorted(),
            rewrittenCdnImports = cdnImports.toList(),
            missingAssets = missingAssets.toList(),
            entryPointCandidates = entryCandidates,
            totalFiles = allFiles.size,
            compatibleOffline = missingAssets.isEmpty(),
            summaryNotes = notes
        )
    }

    fun detectBestEntryPoint(files: List<String>): Pair<String, String> {
        // Prefer pre-built Vite/CRA production dist/build HTML if present alongside source
        val distIndex = files.firstOrNull {
            it.equals("dist/index.html", ignoreCase = true) || it.equals("build/index.html", ignoreCase = true)
        }
        if (distIndex != null) return distIndex to "HTML_PROJECT"

        val exactIndex = files.firstOrNull { it.equals("index.html", ignoreCase = true) }
        if (exactIndex != null) return exactIndex to "HTML_PROJECT"

        val nestedIndex = files.filter { it.endsWith("/index.html", ignoreCase = true) }
            .minByOrNull { it.count { c -> c == '/' } }
        if (nestedIndex != null) return nestedIndex to "HTML_PROJECT"

        val anyHtml = files.filter { it.endsWith(".html", ignoreCase = true) || it.endsWith(".htm", ignoreCase = true) }
            .minByOrNull { it.count { c -> c == '/' } }
        if (anyHtml != null) return anyHtml to "HTML_PROJECT"

        val mainReact = files.firstOrNull {
            val n = it.substringAfterLast('/').lowercase()
            n in setOf("main.jsx", "main.tsx", "index.jsx", "index.tsx", "app.jsx", "app.tsx")
        } ?: files.firstOrNull { it.endsWith(".jsx", true) || it.endsWith(".tsx", true) }
        if (mainReact != null) return mainReact to "REACT_JSX"

        val mainJs = files.firstOrNull {
            val n = it.substringAfterLast('/').lowercase()
            n in setOf("main.js", "main.mjs", "app.js", "index.js", "scene.js")
        } ?: files.firstOrNull { it.endsWith(".mjs", true) || it.endsWith(".js", true) }
        if (mainJs != null) return mainJs to "JS_MODULE"

        val model = files.firstOrNull {
            val ext = it.substringAfterLast('.', "").lowercase()
            ext in setOf("glb", "gltf", "obj", "fbx", "stl", "ply", "dae")
        }
        if (model != null) return model to "MODEL_ASSET"

        val jsonScene = files.firstOrNull { it.endsWith(".json", true) }
        if (jsonScene != null) return jsonScene to "JSON_SCENE"

        return (files.firstOrNull() ?: "index.html") to "HTML_PROJECT"
    }

    private fun resolveRelative(baseDir: String, rel: String): String? {
        val combined = if (rel.startsWith("/")) rel.trimStart('/') else if (baseDir.isEmpty()) rel else "$baseDir/$rel"
        val stack = ArrayDeque<String>()
        for (part in combined.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast() else return null
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }
}
