package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.core.LibraryManager
import com.example.core.PerformanceManager
import com.example.core.SettingsManager
import com.example.project.DependencyManager
import com.example.project.ProjectExporter
import com.example.project.ProjectImporter
import com.example.project.ProjectManager
import com.example.storage.DatabaseManager
import com.example.storage.FileManager
import com.example.storage.ZipManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MainApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var databaseManager: DatabaseManager
        private set
    lateinit var fileManager: FileManager
        private set
    lateinit var zipManager: ZipManager
        private set
    lateinit var settingsManager: SettingsManager
        private set
    lateinit var performanceManager: PerformanceManager
        private set
    lateinit var libraryManager: LibraryManager
        private set
    lateinit var dependencyManager: DependencyManager
        private set
    lateinit var projectImporter: ProjectImporter
        private set
    lateinit var projectExporter: ProjectExporter
        private set
    lateinit var projectManager: ProjectManager
        private set

    override fun onCreate() {
        super.onCreate()
        databaseManager = DatabaseManager(this)
        fileManager = FileManager(this)
        zipManager = ZipManager(this)
        settingsManager = SettingsManager(this)
        performanceManager = PerformanceManager(this)
        libraryManager = LibraryManager(this, databaseManager.libraryDao, fileManager, zipManager)
        dependencyManager = DependencyManager(fileManager)
        projectImporter = ProjectImporter(this, fileManager, zipManager, dependencyManager)
        projectExporter = ProjectExporter(this, fileManager, zipManager)
        projectManager = ProjectManager(
            context = this,
            projectDao = databaseManager.projectDao,
            backupDao = databaseManager.backupDao,
            fileManager = fileManager,
            zipManager = zipManager,
            importer = projectImporter,
            exporter = projectExporter,
            dependencyManager = dependencyManager
        )

        appScope.launch {
            libraryManager.ensureBundledLibraryRegistered()
            projectManager.ensureStarterShowcaseSeeded()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            fileManager.clearCache()
        }
    }
}
