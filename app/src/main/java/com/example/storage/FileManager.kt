package com.example.storage

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.runtime.ProjectStorageMode
import java.io.File

data class AssetFileItem(
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val extension: String,
    val sizeBytes: Long,
    val category: AssetCategory,
    val localFilePath: String? = null,
    val contentUri: String? = null
)

enum class AssetCategory {
    FOLDER, MODEL_3D, TEXTURE, HDR_ENV, AUDIO, SCRIPT, HTML_CSS, SHADER, JSON_DATA, OTHER
}

data class StorageUsageStats(
    val projectsBytes: Long,
    val librariesBytes: Long,
    val backupsBytes: Long,
    val cacheBytes: Long
) {
    val totalBytes: Long get() = projectsBytes + librariesBytes + backupsBytes + cacheBytes
}

class FileManager(private val context: Context) {
    val projectsDir: File = File(context.filesDir, "managed_projects").apply { mkdirs() }
    val librariesDir: File = File(context.filesDir, "custom_libraries").apply { mkdirs() }
    val backupsDir: File = File(context.filesDir, "project_backups").apply { mkdirs() }
    val thumbnailsDir: File = File(context.filesDir, "thumbnails").apply { mkdirs() }
    val tempCacheDir: File = File(context.cacheDir, "studio_cache").apply { mkdirs() }

    fun createManagedProjectDir(projectId: String): File {
        return File(projectsDir, projectId).apply { mkdirs() }
    }

    fun resolveConfined(baseDir: File, relativePath: String): File? {
        val canonicalBase = baseDir.canonicalPath
        val candidate = File(baseDir, relativePath)
        val canonicalTarget = candidate.canonicalPath
        return if (canonicalTarget == canonicalBase || canonicalTarget.startsWith("$canonicalBase${File.separator}")) {
            candidate
        } else {
            null
        }
    }

    fun deleteRecursively(file: File): Boolean {
        return if (file.exists()) file.deleteRecursively() else true
    }

    fun calculateSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun computeStorageUsage(): StorageUsageStats {
        return StorageUsageStats(
            projectsBytes = calculateSize(projectsDir),
            librariesBytes = calculateSize(librariesDir),
            backupsBytes = calculateSize(backupsDir),
            cacheBytes = calculateSize(tempCacheDir) + calculateSize(thumbnailsDir)
        )
    }

    fun clearCache(): Long {
        val freed = calculateSize(tempCacheDir)
        tempCacheDir.listFiles()?.forEach { it.deleteRecursively() }
        return freed
    }

    fun listProjectAssets(
        storageMode: ProjectStorageMode,
        rootPathOrUri: String,
        subFolder: String = ""
    ): List<AssetFileItem> {
        val cleanSub = subFolder.trim('/').replace("..", "")
        return when (storageMode) {
            ProjectStorageMode.MANAGED -> listManagedDir(File(rootPathOrUri), cleanSub)
            ProjectStorageMode.SAF_LINKED -> listSafDir(rootPathOrUri, cleanSub)
            ProjectStorageMode.TEMPLATE -> listTemplateAssets(rootPathOrUri, cleanSub)
        }.sortedWith(compareBy<AssetFileItem> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun listAllProjectFilesFlat(
        storageMode: ProjectStorageMode,
        rootPathOrUri: String
    ): List<AssetFileItem> {
        val result = mutableListOf<AssetFileItem>()
        when (storageMode) {
            ProjectStorageMode.MANAGED -> {
                val root = File(rootPathOrUri)
                if (root.exists()) {
                    root.walkTopDown().filter { it.isFile }.forEach { f ->
                        val rel = f.relativeTo(root).path.replace('\\', '/')
                        result.add(toAssetItem(rel, f.name, false, f.length(), localPath = f.absolutePath))
                    }
                }
            }
            ProjectStorageMode.SAF_LINKED -> {
                val tree = DocumentFile.fromTreeUri(context, Uri.parse(rootPathOrUri))
                if (tree != null && tree.isDirectory) {
                    walkSafFlat(tree, "", result)
                }
            }
            ProjectStorageMode.TEMPLATE -> {
                walkAssetsFlat(rootPathOrUri.trimEnd('/'), "", result)
            }
        }
        return result
    }

    private fun listManagedDir(root: File, subFolder: String): List<AssetFileItem> {
        val target = if (subFolder.isEmpty()) root else resolveConfined(root, subFolder) ?: return emptyList()
        if (!target.exists() || !target.isDirectory) return emptyList()
        return target.listFiles()?.map { file ->
            val rel = if (subFolder.isEmpty()) file.name else "$subFolder/${file.name}"
            toAssetItem(rel, file.name, file.isDirectory, if (file.isFile) file.length() else 0L, localPath = file.absolutePath)
        } ?: emptyList()
    }

    private fun listSafDir(treeUriString: String, subFolder: String): List<AssetFileItem> {
        var current = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString)) ?: return emptyList()
        if (subFolder.isNotEmpty()) {
            for (segment in subFolder.split('/').filter { it.isNotEmpty() }) {
                current = current.findFile(segment) ?: return emptyList()
            }
        }
        if (!current.isDirectory) return emptyList()
        return current.listFiles().mapNotNull { doc ->
            val name = doc.name ?: return@mapNotNull null
            val rel = if (subFolder.isEmpty()) name else "$subFolder/$name"
            toAssetItem(rel, name, doc.isDirectory, if (doc.isFile) doc.length() else 0L, contentUri = doc.uri.toString())
        }
    }

    private fun walkSafFlat(dir: DocumentFile, prefix: String, out: MutableList<AssetFileItem>) {
        for (doc in dir.listFiles()) {
            val name = doc.name ?: continue
            val rel = if (prefix.isEmpty()) name else "$prefix/$name"
            if (doc.isDirectory) {
                walkSafFlat(doc, rel, out)
            } else {
                out.add(toAssetItem(rel, name, false, doc.length(), contentUri = doc.uri.toString()))
            }
        }
    }

    private fun listTemplateAssets(assetRoot: String, subFolder: String): List<AssetFileItem> {
        val fullPath = if (subFolder.isEmpty()) assetRoot.trimEnd('/') else "${assetRoot.trimEnd('/')}/$subFolder"
        val entries = try { context.assets.list(fullPath) } catch (_: Exception) { null } ?: return emptyList()
        return entries.map { name ->
            val childFull = "$fullPath/$name"
            val subChildren = try { context.assets.list(childFull) } catch (_: Exception) { null }
            val isDir = subChildren != null && subChildren.isNotEmpty()
            val rel = if (subFolder.isEmpty()) name else "$subFolder/$name"
            val size = if (!isDir) {
                try { context.assets.open(childFull).use { it.available().toLong() } } catch (_: Exception) { 0L }
            } else 0L
            toAssetItem(rel, name, isDir, size)
        }
    }

    private fun walkAssetsFlat(assetRoot: String, prefix: String, out: MutableList<AssetFileItem>) {
        val path = if (prefix.isEmpty()) assetRoot else "$assetRoot/$prefix"
        val entries = try { context.assets.list(path) } catch (_: Exception) { null } ?: return
        for (name in entries) {
            val rel = if (prefix.isEmpty()) name else "$prefix/$name"
            val full = "$assetRoot/$rel"
            val sub = try { context.assets.list(full) } catch (_: Exception) { null }
            if (sub != null && sub.isNotEmpty()) {
                walkAssetsFlat(assetRoot, rel, out)
            } else {
                val size = try { context.assets.open(full).use { it.available().toLong() } } catch (_: Exception) { 0L }
                out.add(toAssetItem(rel, name, false, size))
            }
        }
    }

    fun readFileTextPreview(
        storageMode: ProjectStorageMode,
        rootPathOrUri: String,
        relPath: String,
        maxChars: Int = 8000
    ): String? {
        return try {
            val stream = when (storageMode) {
                ProjectStorageMode.TEMPLATE -> context.assets.open("${rootPathOrUri.trimEnd('/')}/$relPath")
                ProjectStorageMode.MANAGED -> {
                    val file = resolveConfined(File(rootPathOrUri), relPath) ?: return null
                    if (file.isFile) file.inputStream() else null
                }
                ProjectStorageMode.SAF_LINKED -> {
                    var doc = DocumentFile.fromTreeUri(context, Uri.parse(rootPathOrUri)) ?: return null
                    for (seg in relPath.split('/').filter { it.isNotEmpty() }) {
                        doc = doc.findFile(seg) ?: return null
                    }
                    context.contentResolver.openInputStream(doc.uri)
                }
            } ?: return null
            stream.bufferedReader().use { reader ->
                val buf = CharArray(maxChars)
                val read = reader.read(buf)
                if (read <= 0) "" else String(buf, 0, read)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun replaceManagedAsset(rootPath: String, relPath: String, sourceUri: Uri): Boolean {
        val target = resolveConfined(File(rootPath), relPath) ?: return false
        return try {
            target.parentFile?.mkdirs()
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } != null
        } catch (_: Exception) {
            false
        }
    }

    private fun toAssetItem(
        relPath: String,
        name: String,
        isDir: Boolean,
        size: Long,
        localPath: String? = null,
        contentUri: String? = null
    ): AssetFileItem {
        val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase()
        val cat = if (isDir) AssetCategory.FOLDER else classifyExtension(ext)
        return AssetFileItem(relPath, name, isDir, ext, size, cat, localPath, contentUri)
    }

    companion object {
        fun classifyExtension(ext: String): AssetCategory = when (ext.lowercase()) {
            "glb", "gltf", "obj", "fbx", "stl", "ply", "dae" -> AssetCategory.MODEL_3D
            "png", "jpg", "jpeg", "webp", "svg", "ktx2", "tga", "dds" -> AssetCategory.TEXTURE
            "hdr", "exr" -> AssetCategory.HDR_ENV
            "mp3", "wav", "ogg" -> AssetCategory.AUDIO
            "js", "mjs", "ts", "jsx", "tsx" -> AssetCategory.SCRIPT
            "html", "htm", "css" -> AssetCategory.HTML_CSS
            "glsl", "vert", "frag" -> AssetCategory.SHADER
            "json", "mtl" -> AssetCategory.JSON_DATA
            else -> AssetCategory.OTHER
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format("%.1f KB", kb)
            val mb = kb / 1024.0
            return String.format("%.2f MB", mb)
        }
    }
}
