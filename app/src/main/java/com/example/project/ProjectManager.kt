package com.example.project

import android.content.Context
import android.net.Uri
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.runtime.ActiveRuntimeProject
import com.example.runtime.ProjectServer
import com.example.runtime.ProjectStorageMode
import com.example.storage.BackupDao
import com.example.storage.FileManager
import com.example.storage.ProjectBackupEntity
import com.example.storage.ProjectDao
import com.example.storage.ProjectEntity
import com.example.storage.ZipManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ProjectManager(
    private val context: Context,
    private val projectDao: ProjectDao,
    private val backupDao: BackupDao,
    private val fileManager: FileManager,
    private val zipManager: ZipManager,
    val importer: ProjectImporter,
    val exporter: ProjectExporter,
    val dependencyManager: DependencyManager
) {
    val projectsFlow: Flow<List<ProjectEntity>> = projectDao.observeAllProjects()
    val allBackupsFlow: Flow<List<ProjectBackupEntity>> = backupDao.observeAllBackups()

    suspend fun ensureStarterShowcaseSeeded() = withContext(Dispatchers.IO) {
        val starters = listOf(
            ProjectEntity(
                id = "starter_physics_sandbox",
                name = "Physics Collision Sandbox",
                description = "Interactive 3D rigid-body sandbox powered by offline Rapier 3D (WASM) & Cannon-es (JS) with tap-to-drop shapes, sphere flinging, and presets.",
                storageMode = ProjectStorageMode.TEMPLATE.name,
                rootPathOrUri = "templates/physics_sandbox",
                entryPoint = "index.html",
                projectType = "HTML_PROJECT",
                threeVersionId = ProjectServer.DEFAULT_BUNDLED_VERSION,
                templateThumbRes = "physics",
                fileCount = 3,
                sizeBytes = 14800L,
                createdAt = System.currentTimeMillis() - 250,
                lastOpenedAt = System.currentTimeMillis() - 250
            ),
            ProjectEntity(
                id = "starter_r3f_showcase",
                name = "React Three Fiber — Atomic Studio",
                description = "Multi-file JSX React Three Fiber (R3F) + Drei showcase using Canvas, useFrame, OrbitControls, Float, Sparkles, and Environment offline.",
                storageMode = ProjectStorageMode.TEMPLATE.name,
                rootPathOrUri = "templates/r3f_showcase",
                entryPoint = "index.html",
                projectType = "HTML_PROJECT",
                threeVersionId = ProjectServer.DEFAULT_BUNDLED_VERSION,
                templateThumbRes = "r3f",
                fileCount = 3,
                sizeBytes = 4200L,
                createdAt = System.currentTimeMillis() - 500,
                lastOpenedAt = System.currentTimeMillis() - 500
            ),
            ProjectEntity(
                id = "starter_pbr_studio",
                name = "PBR Material & Lighting Studio",
                description = "Physically-based metallic copper & obsidian sculpture with RoomEnvironment reflections, shadows, and multi-light rig.",
                storageMode = ProjectStorageMode.TEMPLATE.name,
                rootPathOrUri = "templates/pbr_studio",
                entryPoint = "index.html",
                projectType = "HTML_PROJECT",
                threeVersionId = ProjectServer.DEFAULT_BUNDLED_VERSION,
                templateThumbRes = "pbr",
                fileCount = 3,
                sizeBytes = 6420L,
                createdAt = System.currentTimeMillis() - 3000,
                lastOpenedAt = System.currentTimeMillis() - 1000
            ),
            ProjectEntity(
                id = "starter_shader_lab",
                name = "Custom GLSL Shader & Bloom Lab",
                description = "Holographic vertex-displaced GLSL ShaderMaterial wave terrain, Fresnel energy core, and UnrealBloomPass post-processing.",
                storageMode = ProjectStorageMode.TEMPLATE.name,
                rootPathOrUri = "templates/shader_lab",
                entryPoint = "index.html",
                projectType = "HTML_PROJECT",
                threeVersionId = ProjectServer.DEFAULT_BUNDLED_VERSION,
                templateThumbRes = "shader",
                fileCount = 2,
                sizeBytes = 5180L,
                createdAt = System.currentTimeMillis() - 2000,
                lastOpenedAt = System.currentTimeMillis() - 2000
            ),
            ProjectEntity(
                id = "starter_animation_rig",
                name = "Keyframe Animation & Rig Showcase",
                description = "Articulated kinetic orbital gyro rig with AnimationMixer and 3 interactive AnimationClips for timeline scrubbing.",
                storageMode = ProjectStorageMode.TEMPLATE.name,
                rootPathOrUri = "templates/animation_rig",
                entryPoint = "index.html",
                projectType = "HTML_PROJECT",
                threeVersionId = ProjectServer.DEFAULT_BUNDLED_VERSION,
                templateThumbRes = "anim",
                fileCount = 2,
                sizeBytes = 4890L,
                createdAt = System.currentTimeMillis() - 1000,
                lastOpenedAt = System.currentTimeMillis() - 3000
            )
        )
        for (starter in starters) {
            if (projectDao.getById(starter.id) == null) {
                projectDao.upsert(starter)
            }
        }
    }

    suspend fun saveImportedProject(project: ProjectEntity): ProjectEntity {
        projectDao.upsert(project)
        return project
    }

    suspend fun markOpened(projectId: String) {
        projectDao.touchLastOpened(projectId)
    }

    suspend fun renameProject(projectId: String, newName: String) {
        if (newName.isNotBlank()) projectDao.rename(projectId, newName.trim())
    }

    suspend fun updateEntryPoint(projectId: String, entryPoint: String) {
        val ext = entryPoint.substringAfterLast('.', "").lowercase()
        val type = when (ext) {
            "html", "htm" -> "HTML_PROJECT"
            "jsx", "tsx", "ts" -> "REACT_JSX"
            "js", "mjs" -> "JS_MODULE"
            "json" -> "JSON_SCENE"
            "glb", "gltf", "obj", "fbx", "stl", "ply", "dae" -> "MODEL_ASSET"
            else -> "HTML_PROJECT"
        }
        projectDao.updateEntryPoint(projectId, entryPoint, type)
    }

    suspend fun updateThreeVersion(projectId: String, versionId: String) {
        projectDao.updateThreeVersion(projectId, versionId)
    }

    suspend fun updateThumbnail(projectId: String, thumbnailPath: String) {
        projectDao.updateThumbnail(projectId, thumbnailPath)
    }

    suspend fun duplicateProject(project: ProjectEntity): Result<ProjectEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val newName = "${project.name} (Copy)"
            val dup = when (ProjectStorageMode.valueOf(project.storageMode)) {
                ProjectStorageMode.TEMPLATE -> {
                    importer.cloneTemplateToWorkspace(
                        project.rootPathOrUri,
                        newName,
                        project.description,
                        project.templateThumbRes,
                        project.threeVersionId
                    ).getOrThrow()
                }
                ProjectStorageMode.MANAGED -> {
                    val newId = UUID.randomUUID().toString()
                    val destDir = fileManager.createManagedProjectDir(newId)
                    File(project.rootPathOrUri).copyRecursively(destDir, overwrite = true)
                    project.copy(
                        id = newId,
                        name = newName,
                        rootPathOrUri = destDir.absolutePath,
                        createdAt = System.currentTimeMillis(),
                        lastOpenedAt = System.currentTimeMillis()
                    )
                }
                ProjectStorageMode.SAF_LINKED -> {
                    importer.importFolderCopyToWorkspace(Uri.parse(project.rootPathOrUri), project.threeVersionId)
                        .getOrThrow()
                        .copy(name = newName)
                }
            }
            projectDao.upsert(dup)
            dup
        }
    }

    suspend fun deleteProject(project: ProjectEntity) = withContext(Dispatchers.IO) {
        if (project.storageMode == ProjectStorageMode.MANAGED.name) {
            fileManager.deleteRecursively(File(project.rootPathOrUri))
        }
        if (project.thumbnailPath.isNotBlank()) {
            File(project.thumbnailPath).delete()
        }
        projectDao.deleteById(project.id)
    }

    fun scheduleBackup(projectId: String, label: String = "Manual Backup") {
        val data = Data.Builder()
            .putString(BackupWorker.KEY_PROJECT_ID, projectId)
            .putString(BackupWorker.KEY_LABEL, label)
            .build()
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setInputData(data)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    suspend fun restoreBackupAsNewProject(backup: ProjectBackupEntity, defaultVersion: String): Result<ProjectEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(backup.backupZipPath)
                if (!file.exists()) error("Backup archive missing.")
                val projectId = UUID.randomUUID().toString()
                val destDir = fileManager.createManagedProjectDir(projectId)
                file.inputStream().use { zipManager.extractZipStream(it, destDir) }
                val files = fileManager.listAllProjectFilesFlat(ProjectStorageMode.MANAGED, destDir.absolutePath)
                val (entry, type) = dependencyManager.detectBestEntryPoint(files.map { it.relativePath })
                val restored = ProjectEntity(
                    id = projectId,
                    name = "${backup.projectName} (Restored)",
                    description = "Restored from backup: ${backup.label}",
                    storageMode = ProjectStorageMode.MANAGED.name,
                    rootPathOrUri = destDir.absolutePath,
                    entryPoint = entry,
                    projectType = type,
                    threeVersionId = defaultVersion,
                    fileCount = files.size,
                    sizeBytes = files.sumOf { it.sizeBytes }
                )
                projectDao.upsert(restored)
                restored
            }
        }

    suspend fun deleteBackup(backup: ProjectBackupEntity) = withContext(Dispatchers.IO) {
        File(backup.backupZipPath).delete()
        backupDao.deleteById(backup.id)
    }

    fun toRuntimeProject(entity: ProjectEntity): ActiveRuntimeProject {
        return ActiveRuntimeProject(
            projectId = entity.id,
            name = entity.name,
            storageMode = ProjectStorageMode.valueOf(entity.storageMode),
            rootPathOrUri = entity.rootPathOrUri,
            entryPoint = entity.entryPoint,
            projectType = entity.projectType,
            threeVersionId = entity.threeVersionId
        )
    }
}
