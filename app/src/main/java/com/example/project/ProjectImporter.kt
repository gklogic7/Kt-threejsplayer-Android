package com.example.project

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.runtime.ProjectStorageMode
import com.example.storage.FileManager
import com.example.storage.ProjectEntity
import com.example.storage.ZipManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ProjectImporter(
    private val context: Context,
    private val fileManager: FileManager,
    private val zipManager: ZipManager,
    private val dependencyManager: DependencyManager
) {

    suspend fun importZip(zipUri: Uri, defaultThreeVersion: String): Result<ProjectEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryFileName(zipUri).substringBeforeLast('.').ifBlank { "Imported ZIP Project" }
            val projectId = UUID.randomUUID().toString()
            val destDir = fileManager.createManagedProjectDir(projectId)

            val input = context.contentResolver.openInputStream(zipUri)
                ?: error("Unable to open ZIP archive stream.")
            val extract = zipManager.extractZipStream(input, destDir)

            val files = fileManager.listAllProjectFilesFlat(ProjectStorageMode.MANAGED, destDir.absolutePath)
            val (entry, type) = dependencyManager.detectBestEntryPoint(files.map { it.relativePath })
            val report = dependencyManager.analyzeProject(ProjectStorageMode.MANAGED, destDir.absolutePath)

            ProjectEntity(
                id = projectId,
                name = displayName,
                description = "Imported from ZIP archive ($type)",
                storageMode = ProjectStorageMode.MANAGED.name,
                rootPathOrUri = destDir.absolutePath,
                entryPoint = entry,
                projectType = type,
                threeVersionId = defaultThreeVersion,
                fileCount = extract.extractedFiles,
                sizeBytes = extract.totalBytes,
                missingAssetsCount = report.missingAssets.size
            )
        }
    }

    suspend fun importFolderLinkedSaf(treeUri: Uri, defaultThreeVersion: String): Result<ProjectEntity> = withContext(Dispatchers.IO) {
        runCatching {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                try {
                    context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {
                }
            }

            val docTree = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Unable to access selected folder via SAF.")
            val displayName = docTree.name?.ifBlank { "Linked SAF Project" } ?: "Linked SAF Project"
            val files = fileManager.listAllProjectFilesFlat(ProjectStorageMode.SAF_LINKED, treeUri.toString())
            val (entry, type) = dependencyManager.detectBestEntryPoint(files.map { it.relativePath })
            val report = dependencyManager.analyzeProject(ProjectStorageMode.SAF_LINKED, treeUri.toString())

            ProjectEntity(
                id = UUID.randomUUID().toString(),
                name = displayName,
                description = "Linked in-place via Android SAF ($type)",
                storageMode = ProjectStorageMode.SAF_LINKED.name,
                rootPathOrUri = treeUri.toString(),
                entryPoint = entry,
                projectType = type,
                threeVersionId = defaultThreeVersion,
                fileCount = files.size,
                sizeBytes = files.sumOf { it.sizeBytes },
                missingAssetsCount = report.missingAssets.size
            )
        }
    }

    suspend fun importFolderCopyToWorkspace(treeUri: Uri, defaultThreeVersion: String): Result<ProjectEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val docTree = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Unable to read selected folder.")
            val displayName = docTree.name?.ifBlank { "Imported Folder Project" } ?: "Imported Folder Project"
            val projectId = UUID.randomUUID().toString()
            val destDir = fileManager.createManagedProjectDir(projectId)

            var copiedCount = 0
            var totalBytes = 0L
            val buffer = ByteArray(16 * 1024)

            fun copyRecursive(dir: DocumentFile, outDir: File) {
                outDir.mkdirs()
                for (child in dir.listFiles()) {
                    val name = child.name ?: continue
                    val outTarget = fileManager.resolveConfined(outDir, name) ?: continue
                    if (child.isDirectory) {
                        copyRecursive(child, outTarget)
                    } else {
                        context.contentResolver.openInputStream(child.uri)?.use { input ->
                            FileOutputStream(outTarget).use { output ->
                                var len: Int
                                while (input.read(buffer).also { len = it } > 0) {
                                    output.write(buffer, 0, len)
                                    totalBytes += len
                                }
                            }
                            copiedCount++
                        }
                    }
                }
            }

            copyRecursive(docTree, destDir)

            val files = fileManager.listAllProjectFilesFlat(ProjectStorageMode.MANAGED, destDir.absolutePath)
            val (entry, type) = dependencyManager.detectBestEntryPoint(files.map { it.relativePath })
            val report = dependencyManager.analyzeProject(ProjectStorageMode.MANAGED, destDir.absolutePath)

            ProjectEntity(
                id = projectId,
                name = displayName,
                description = "Copied into offline workspace ($type)",
                storageMode = ProjectStorageMode.MANAGED.name,
                rootPathOrUri = destDir.absolutePath,
                entryPoint = entry,
                projectType = type,
                threeVersionId = defaultThreeVersion,
                fileCount = copiedCount,
                sizeBytes = totalBytes,
                missingAssetsCount = report.missingAssets.size
            )
        }
    }

    suspend fun importSingleFile(fileUri: Uri, defaultThreeVersion: String): Result<ProjectEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryFileName(fileUri).substringAfterLast('/').substringAfterLast(':').ifBlank { "imported_model" }
            val mimeType = runCatching { context.contentResolver.getType(fileUri) }.getOrNull()

            val projectId = UUID.randomUUID().toString()
            val destDir = fileManager.createManagedProjectDir(projectId)
            val tempFile = File(destDir, "__incoming_upload__")

            var bytes = 0L
            context.contentResolver.openInputStream(fileUri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    bytes = input.copyTo(output)
                }
            } ?: error("Could not read selected file.")

            if (bytes <= 0L) {
                tempFile.delete()
                error("Selected file is empty (0 bytes).")
            }

            val headerBytes = ByteArray(minOf(bytes, 512L).toInt())
            tempFile.inputStream().use { it.read(headerBytes) }

            val detectedExt = detectSingleFileExtension(rawName, mimeType, headerBytes, bytes)
            if (detectedExt == "zip") {
                destDir.deleteRecursively()
                return@runCatching importZip(fileUri, defaultThreeVersion).getOrThrow()
            }

            val sanitizedBase = rawName
                .substringBeforeLast('.', rawName)
                .replace(Regex("""[\\/:*?"<>|#%]+"""), "_")
                .trim()
                .ifBlank { "imported_model" }
            val canonicalFileName = "$sanitizedBase.$detectedExt"

            val destFile = fileManager.resolveConfined(destDir, canonicalFileName)
                ?: error("Invalid filename.")
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }

            val projectType = when (detectedExt) {
                "html", "htm" -> "HTML_PROJECT"
                "jsx", "tsx", "ts" -> "REACT_JSX"
                "js", "mjs" -> "JS_MODULE"
                "json" -> "JSON_SCENE"
                "glb", "gltf", "obj", "fbx", "stl", "ply", "dae" -> "MODEL_ASSET"
                else -> "MODEL_ASSET"
            }

            ProjectEntity(
                id = projectId,
                name = sanitizedBase,
                description = "Single file import (.$detectedExt)",
                storageMode = ProjectStorageMode.MANAGED.name,
                rootPathOrUri = destDir.absolutePath,
                entryPoint = canonicalFileName,
                projectType = projectType,
                threeVersionId = defaultThreeVersion,
                fileCount = 1,
                sizeBytes = bytes,
                missingAssetsCount = 0
            )
        }
    }

    suspend fun cloneTemplateToWorkspace(
        templateAssetRoot: String,
        name: String,
        description: String,
        thumbRes: String,
        defaultThreeVersion: String
    ): Result<ProjectEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val projectId = UUID.randomUUID().toString()
            val destDir = fileManager.createManagedProjectDir(projectId)
            var count = 0
            var totalBytes = 0L

            fun copyAssetDir(assetPath: String, outDir: File) {
                outDir.mkdirs()
                val entries = context.assets.list(assetPath) ?: return
                for (entry in entries) {
                    val childAsset = "$assetPath/$entry"
                    val sub = context.assets.list(childAsset)
                    if (sub != null && sub.isNotEmpty()) {
                        copyAssetDir(childAsset, File(outDir, entry))
                    } else {
                        val outFile = File(outDir, entry)
                        context.assets.open(childAsset).use { input ->
                            FileOutputStream(outFile).use { output ->
                                totalBytes += input.copyTo(output)
                            }
                        }
                        count++
                    }
                }
            }

            copyAssetDir(templateAssetRoot.trimEnd('/'), destDir)

            ProjectEntity(
                id = projectId,
                name = name,
                description = description,
                storageMode = ProjectStorageMode.MANAGED.name,
                rootPathOrUri = destDir.absolutePath,
                entryPoint = "index.html",
                projectType = "HTML_PROJECT",
                threeVersionId = defaultThreeVersion,
                templateThumbRes = thumbRes,
                fileCount = count,
                sizeBytes = totalBytes,
                missingAssetsCount = 0
            )
        }
    }

    private fun queryFileName(uri: Uri): String {
        val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return it.getString(idx) ?: ""
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "project"
    }

    companion object {
        private val KNOWN_EXTENSIONS = setOf(
            "zip", "glb", "gltf", "obj", "fbx", "stl", "ply", "dae",
            "json", "html", "htm", "jsx", "tsx", "ts", "js", "mjs"
        )

        private val OBJ_LINE_REGEX = Regex("""(?m)^\s*(v|vn|vt)\s+-?\d+(\.\d+)?\s+-?\d+|^\s*(mtllib|usemtl)\s+\S+|^\s*f\s+\d+""")

        fun detectSingleFileExtension(
            rawFileName: String,
            mimeType: String?,
            headerBytes: ByteArray,
            fileSizeBytes: Long
        ): String {
            val cleanName = rawFileName.substringAfterLast('/').substringAfterLast(':').trim()
            val explicitExt = if (cleanName.contains('.')) {
                cleanName.substringAfterLast('.').lowercase().trim()
            } else {
                ""
            }
            if (explicitExt in KNOWN_EXTENSIONS) {
                return explicitExt
            }

            // 1. Binary magic-byte inspection
            if (headerBytes.size >= 4) {
                val b0 = headerBytes[0].toInt() and 0xFF
                val b1 = headerBytes[1].toInt() and 0xFF
                val b2 = headerBytes[2].toInt() and 0xFF
                val b3 = headerBytes[3].toInt() and 0xFF

                // ZIP: PK\x03\x04 / PK\x05\x06 / PK\x07\x08
                if (b0 == 0x50 && b1 == 0x4B && (b2 == 0x03 || b2 == 0x05 || b2 == 0x07)) {
                    return "zip"
                }
                // GLB (Binary glTF): "glTF" (0x67 0x6C 0x54 0x46)
                if (b0 == 0x67 && b1 == 0x6C && b2 == 0x54 && b3 == 0x46) {
                    return "glb"
                }
            }

            val headerText = String(headerBytes, Charsets.ISO_8859_1)
            val trimmed = headerText.trimStart()

            // FBX (binary or ASCII)
            if (headerText.startsWith("Kaydara FBX") || trimmed.startsWith("; FBX")) {
                return "fbx"
            }
            // PLY
            if (trimmed.startsWith("ply\n") || trimmed.startsWith("ply\r\n") || trimmed.startsWith("ply ")) {
                return "ply"
            }
            // Collada DAE
            if (trimmed.contains("<COLLADA", ignoreCase = true)) {
                return "dae"
            }
            // HTML
            if (trimmed.startsWith("<!DOCTYPE html", ignoreCase = true) || trimmed.startsWith("<html", ignoreCase = true)) {
                return "html"
            }
            // JSON / glTF JSON
            if (trimmed.startsWith("{")) {
                val isGltfJson = trimmed.contains("\"asset\"") &&
                    (trimmed.contains("\"scenes\"") || trimmed.contains("\"nodes\"") || trimmed.contains("\"meshes\"") || trimmed.contains("\"version\""))
                return if (isGltfJson) "gltf" else "json"
            }
            // ASCII STL
            if (trimmed.startsWith("solid ", ignoreCase = true) &&
                (trimmed.contains("facet", ignoreCase = true) || trimmed.contains("vertex", ignoreCase = true))
            ) {
                return "stl"
            }
            // Binary STL: 80-byte header + uint32LE triangle count + 50 bytes per triangle
            if (headerBytes.size >= 84 && fileSizeBytes >= 84L) {
                val triCount = (headerBytes[80].toLong() and 0xFFL) or
                    ((headerBytes[81].toLong() and 0xFFL) shl 8) or
                    ((headerBytes[82].toLong() and 0xFFL) shl 16) or
                    ((headerBytes[83].toLong() and 0xFFL) shl 24)
                if (triCount > 0L && 84L + triCount * 50L == fileSizeBytes) {
                    return "stl"
                }
            }
            // Wavefront OBJ
            if (OBJ_LINE_REGEX.containsMatchIn(headerText)) {
                return "obj"
            }
            // ES Module / React JSX
            if (trimmed.contains("import ") && trimmed.contains(" from ")) {
                return if (trimmed.contains("<Canvas") || trimmed.contains("from 'react'") || trimmed.contains("from \"react\"")) {
                    "jsx"
                } else {
                    "js"
                }
            }

            // 2. MIME-type fallback
            when (mimeType?.lowercase()?.substringBefore(';')?.trim()) {
                "model/gltf-binary" -> return "glb"
                "model/gltf+json" -> return "gltf"
                "application/zip", "application/x-zip-compressed" -> return "zip"
                "model/obj" -> return "obj"
                "model/stl", "application/sla" -> return "stl"
                "text/html" -> return "html"
                "application/javascript", "text/javascript" -> return "js"
                "application/json" -> return "json"
            }

            // Default binary/unknown fallback to GLB so standalone 3D viewer handles it safely
            return "glb"
        }
    }
}
