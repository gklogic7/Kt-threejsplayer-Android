package com.example.core

import android.content.Context
import android.net.Uri
import com.example.runtime.ProjectServer
import com.example.storage.FileManager
import com.example.storage.LibraryPackageDao
import com.example.storage.LibraryPackageEntity
import com.example.storage.ZipManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

class LibraryManager(
    private val context: Context,
    private val libraryDao: LibraryPackageDao,
    private val fileManager: FileManager,
    private val zipManager: ZipManager
) {
    val packagesFlow: Flow<List<LibraryPackageEntity>> = libraryDao.observeAllPackages()

    suspend fun ensureBundledLibraryRegistered() = withContext(Dispatchers.IO) {
        val bundledId = ProjectServer.DEFAULT_BUNDLED_VERSION
        val existing = libraryDao.getByVersionId(bundledId)
        if (existing != null) return@withContext

        val manifestText = try {
            context.assets.open("three/$bundledId/manifest.json").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        }
        val json = manifestText?.let { runCatching { JSONObject(it) }.getOrNull() }
        val entity = LibraryPackageEntity(
            versionId = bundledId,
            displayName = json?.optString("displayName", "Three.js r170 ($bundledId)") ?: "Three.js r170",
            sourceType = "BUNDLED",
            rootPath = "three/$bundledId",
            includedModulesJson = json?.optJSONObject("modules")?.toString() ?: "{}",
            fileCount = json?.optInt("fileCount", 257) ?: 257,
            sizeBytes = json?.optLong("sizeBytes", 8_980_000L) ?: 8_980_000L
        )
        libraryDao.upsert(entity)
    }

    suspend fun importCustomThreePackage(zipUri: Uri, customVersionLabel: String): Result<LibraryPackageEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeVersionId = "custom_" + customVersionLabel
                    .lowercase()
                    .replace(Regex("[^a-z0-9._-]"), "_")
                    .take(28)
                    .ifBlank { System.currentTimeMillis().toString() }

                val targetDir = File(fileManager.librariesDir, safeVersionId)
                if (targetDir.exists()) targetDir.deleteRecursively()

                val input = context.contentResolver.openInputStream(zipUri)
                    ?: error("Could not open selected package archive.")
                val extracted = zipManager.extractZipStream(input, targetDir)

                // Normalize examples/jsm -> addons if user imported an official npm tarball or GitHub ZIP
                val jsmDir = File(targetDir, "examples/jsm")
                val addonsDir = File(targetDir, "addons")
                if (jsmDir.exists() && !addonsDir.exists()) {
                    jsmDir.copyRecursively(addonsDir, overwrite = true)
                }

                val hasCore = File(targetDir, "build/three.module.js").exists()
                val modulesSummary = JSONObject().apply {
                    put("core", if (hasCore) "three.module.js detected" else "Fallback to bundled core")
                    put("addons", if (addonsDir.exists()) "Custom addons directory detected" else "Fallback to bundled addons")
                }

                val pkg = LibraryPackageEntity(
                    versionId = safeVersionId,
                    displayName = customVersionLabel.ifBlank { safeVersionId },
                    sourceType = "USER_IMPORTED",
                    rootPath = targetDir.absolutePath,
                    includedModulesJson = modulesSummary.toString(),
                    fileCount = extracted.extractedFiles,
                    sizeBytes = extracted.totalBytes
                )
                libraryDao.upsert(pkg)
                pkg
            }
        }

    suspend fun deleteCustomPackage(pkg: LibraryPackageEntity) = withContext(Dispatchers.IO) {
        if (pkg.sourceType == "BUNDLED") return@withContext
        fileManager.deleteRecursively(File(pkg.rootPath))
        libraryDao.deleteCustom(pkg.versionId)
    }
}
