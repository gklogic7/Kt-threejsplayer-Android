package com.example.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val storageMode: String, // MANAGED | SAF_LINKED | TEMPLATE
    val rootPathOrUri: String,
    val entryPoint: String,
    val projectType: String, // HTML_PROJECT | JS_MODULE | MODEL_ASSET | JSON_SCENE
    val threeVersionId: String,
    val thumbnailPath: String = "",
    val templateThumbRes: String = "",
    val fileCount: Int = 0,
    val sizeBytes: Long = 0L,
    val missingAssetsCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "library_packages")
data class LibraryPackageEntity(
    @PrimaryKey val versionId: String,
    val displayName: String,
    val sourceType: String, // BUNDLED | USER_IMPORTED
    val rootPath: String,
    val includedModulesJson: String,
    val fileCount: Int = 0,
    val sizeBytes: Long = 0L,
    val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "project_backups")
data class ProjectBackupEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val backupZipPath: String,
    val label: String,
    val sizeBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY lastOpenedAt DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Update
    suspend fun update(project: ProjectEntity)

    @Query("UPDATE projects SET lastOpenedAt = :ts WHERE id = :id")
    suspend fun touchLastOpened(id: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE projects SET name = :newName WHERE id = :id")
    suspend fun rename(id: String, newName: String)

    @Query("UPDATE projects SET entryPoint = :entryPoint, projectType = :projectType WHERE id = :id")
    suspend fun updateEntryPoint(id: String, entryPoint: String, projectType: String)

    @Query("UPDATE projects SET threeVersionId = :versionId WHERE id = :id")
    suspend fun updateThreeVersion(id: String, versionId: String)

    @Query("UPDATE projects SET thumbnailPath = :path WHERE id = :id")
    suspend fun updateThumbnail(id: String, path: String)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface LibraryPackageDao {
    @Query("SELECT * FROM library_packages ORDER BY sourceType ASC, installedAt DESC")
    fun observeAllPackages(): Flow<List<LibraryPackageEntity>>

    @Query("SELECT * FROM library_packages WHERE versionId = :versionId LIMIT 1")
    suspend fun getByVersionId(versionId: String): LibraryPackageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pkg: LibraryPackageEntity)

    @Query("DELETE FROM library_packages WHERE versionId = :versionId AND sourceType != 'BUNDLED'")
    suspend fun deleteCustom(versionId: String)
}

@Dao
interface BackupDao {
    @Query("SELECT * FROM project_backups WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeBackupsForProject(projectId: String): Flow<List<ProjectBackupEntity>>

    @Query("SELECT * FROM project_backups ORDER BY createdAt DESC")
    fun observeAllBackups(): Flow<List<ProjectBackupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(backup: ProjectBackupEntity)

    @Query("DELETE FROM project_backups WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [ProjectEntity::class, LibraryPackageEntity::class, ProjectBackupEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun libraryPackageDao(): LibraryPackageDao
    abstract fun backupDao(): BackupDao
}

class DatabaseManager(context: Context) {
    val database: AppDatabase = Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        "threejs_project_player.db"
    ).fallbackToDestructiveMigration(dropAllTables = true).build()

    val projectDao: ProjectDao get() = database.projectDao()
    val libraryDao: LibraryPackageDao get() = database.libraryPackageDao()
    val backupDao: BackupDao get() = database.backupDao()
}
