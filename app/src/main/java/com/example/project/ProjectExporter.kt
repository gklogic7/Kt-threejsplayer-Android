package com.example.project

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.runtime.ProjectServer
import com.example.runtime.ProjectStorageMode
import com.example.storage.FileManager
import com.example.storage.ProjectEntity
import com.example.storage.ZipManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ProjectExporter(
    private val context: Context,
    private val fileManager: FileManager,
    private val zipManager: ZipManager
) {

    suspend fun exportOriginalZip(project: ProjectEntity, destUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(destUri)
                ?: error("Could not open export destination.")
            out.use { stream ->
                when (ProjectStorageMode.valueOf(project.storageMode)) {
                    ProjectStorageMode.MANAGED -> zipManager.zipDirectoryToStream(File(project.rootPathOrUri), stream)
                    ProjectStorageMode.SAF_LINKED -> zipManager.zipSafTreeToStream(Uri.parse(project.rootPathOrUri), stream)
                    ProjectStorageMode.TEMPLATE -> zipManager.zipAssetFolderToStream(project.rootPathOrUri, stream)
                }
            }
            "Exported original project archive for '${project.name}'."
        }
    }

    suspend fun exportStandaloneOfflineZip(project: ProjectEntity, destUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val extras = mutableListOf<Pair<String, ByteArray>>()
            val versionDir = "three/${ProjectServer.DEFAULT_BUNDLED_VERSION}"

            // Include bundled Three.js core + essential addons + decoders inside libs/three/
            fun collectBundledAssets(assetPath: String, zipPrefix: String) {
                val children = context.assets.list(assetPath) ?: return
                for (name in children) {
                    val full = "$assetPath/$name"
                    val sub = context.assets.list(full)
                    if (sub != null && sub.isNotEmpty()) {
                        collectBundledAssets(full, "$zipPrefix/$name")
                    } else {
                        val bytes = context.assets.open(full).use { it.readBytes() }
                        extras.add("$zipPrefix/$name" to bytes)
                    }
                }
            }
            collectBundledAssets(versionDir, "libs/three")
            collectBundledAssets("react", "libs/react")

            // Add an offline launcher HTML with relative importmap pointing to ./libs/three/ and ./libs/react/
            val offlineImportMap = """
                <script type="importmap">
                {
                  "imports": {
                    "three": "./libs/three/build/three.module.js",
                    "three/": "./libs/three/",
                    "three/addons/": "./libs/three/addons/",
                    "three/examples/jsm/": "./libs/three/addons/",
                    "react": "./libs/react/react.mjs",
                    "react/jsx-runtime": "./libs/react/jsx-runtime.mjs",
                    "react-dom": "./libs/react/react-dom.mjs",
                    "react-dom/client": "./libs/react/react-dom-client.mjs",
                    "@react-three/fiber": "./libs/react/r3f.mjs",
                    "@react-three/drei": "./libs/react/drei.mjs"
                  }
                }
                </script>
            """.trimIndent()

            val readme = """
                # ${project.name} — Standalone Offline Bundle
                Exported by Three.js Project Player (100% Offline).
                
                - Entry Point: ${project.entryPoint}
                - Bundled Three.js Runtime: ./libs/three/ (${project.threeVersionId})
                - Includes OrbitControls, GLTFLoader, DRACOLoader, KTX2Loader, EffectComposer, and decoders.
                
                Open offline_launcher.html or serve this folder with any local static server.
            """.trimIndent()
            extras.add("OFFLINE_README.txt" to readme.toByteArray(Charsets.UTF_8))

            val entryHtml = fileManager.readFileTextPreview(
                ProjectStorageMode.valueOf(project.storageMode),
                project.rootPathOrUri,
                project.entryPoint,
                250_000
            )
            if (entryHtml != null && project.projectType == "HTML_PROJECT") {
                val headMatch = Regex("""<head[^>]*>""", RegexOption.IGNORE_CASE).find(entryHtml)
                val standaloneHtml = if (headMatch != null) {
                    entryHtml.replaceRange(headMatch.range, "${headMatch.value}\n$offlineImportMap\n")
                } else {
                    "<!DOCTYPE html><html><head>$offlineImportMap</head><body>$entryHtml</body></html>"
                }
                extras.add("offline_launcher.html" to standaloneHtml.toByteArray(Charsets.UTF_8))
            }

            val out = context.contentResolver.openOutputStream(destUri)
                ?: error("Could not open export destination.")
            out.use { stream ->
                when (ProjectStorageMode.valueOf(project.storageMode)) {
                    ProjectStorageMode.MANAGED -> zipManager.zipDirectoryToStream(File(project.rootPathOrUri), stream, extras)
                    ProjectStorageMode.SAF_LINKED -> zipManager.zipSafTreeToStream(Uri.parse(project.rootPathOrUri), stream, extras)
                    ProjectStorageMode.TEMPLATE -> zipManager.zipAssetFolderToStream(project.rootPathOrUri, stream, extras)
                }
            }
            "Exported standalone offline bundle for '${project.name}' with local Three.js runtime."
        }
    }

    suspend fun writeSceneExportToSaf(
        destUri: Uri,
        base64Data: String?,
        textData: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(destUri)
                ?: error("Could not open SAF destination.")
            out.use { stream ->
                when {
                    !base64Data.isNullOrBlank() -> {
                        val decoded = Base64.decode(base64Data, Base64.DEFAULT)
                        stream.write(decoded)
                    }
                    !textData.isNullOrBlank() -> {
                        stream.write(textData.toByteArray(Charsets.UTF_8))
                    }
                    else -> error("Empty scene export payload.")
                }
            }
            "Scene exported successfully."
        }
    }

    suspend fun saveScreenshotDataUrl(dataUrl: String, destUri: Uri? = null, projectId: String? = null): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base64Part = dataUrl.substringAfter("base64,", "")
                if (base64Part.isBlank()) error("Invalid screenshot frame data.")
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                if (destUri != null) {
                    context.contentResolver.openOutputStream(destUri)?.use { it.write(bytes) }
                        ?: error("Could not write screenshot to destination.")
                    "Screenshot saved to selected file."
                } else {
                    val file = File(fileManager.thumbnailsDir, "thumb_${projectId ?: System.currentTimeMillis()}.png")
                    file.writeBytes(bytes)
                    file.absolutePath
                }
            }
        }
}
