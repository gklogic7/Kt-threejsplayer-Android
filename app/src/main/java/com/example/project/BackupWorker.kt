package com.example.project

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainApplication
import com.example.runtime.ProjectStorageMode
import com.example.storage.ProjectBackupEntity
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class BackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val projectId = inputData.getString(KEY_PROJECT_ID) ?: return Result.failure()
        val label = inputData.getString(KEY_LABEL) ?: "Auto Backup"
        val app = applicationContext as? MainApplication ?: return Result.failure()
        val project = app.databaseManager.projectDao.getById(projectId) ?: return Result.failure()

        return try {
            val backupId = UUID.randomUUID().toString()
            val backupFile = File(app.fileManager.backupsDir, "backup_${projectId.take(8)}_${System.currentTimeMillis()}.zip")
            FileOutputStream(backupFile).use { fos ->
                when (ProjectStorageMode.valueOf(project.storageMode)) {
                    ProjectStorageMode.MANAGED -> app.zipManager.zipDirectoryToStream(File(project.rootPathOrUri), fos)
                    ProjectStorageMode.SAF_LINKED -> app.zipManager.zipSafTreeToStream(Uri.parse(project.rootPathOrUri), fos)
                    ProjectStorageMode.TEMPLATE -> app.zipManager.zipAssetFolderToStream(project.rootPathOrUri, fos)
                }
            }
            app.databaseManager.backupDao.insert(
                ProjectBackupEntity(
                    id = backupId,
                    projectId = project.id,
                    projectName = project.name,
                    backupZipPath = backupFile.absolutePath,
                    label = label,
                    sizeBytes = backupFile.length()
                )
            )
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val KEY_PROJECT_ID = "project_id"
        const val KEY_LABEL = "label"
    }
}
