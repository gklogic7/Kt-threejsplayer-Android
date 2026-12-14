package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MainApplication
import com.example.core.DefaultImportMode
import com.example.core.DeviceMemorySnapshot
import com.example.core.ExportFormatOption
import com.example.core.PhysicsEngineMode
import com.example.core.RenderingPreset
import com.example.core.StudioSettings
import com.example.core.StudioThemeMode
import com.example.core.ViewportNavMode
import com.example.project.DependencyReport
import com.example.runtime.AnimationState
import com.example.runtime.CameraOrientation
import com.example.runtime.ConsoleEntry
import com.example.runtime.ConsoleLevel
import com.example.runtime.EnvironmentDetails
import com.example.runtime.GpuCapabilities
import com.example.runtime.ObjectDetails
import com.example.runtime.ProjectServer
import com.example.runtime.ProjectStorageMode
import com.example.runtime.RuntimeBridge
import com.example.runtime.RuntimeEvent
import com.example.runtime.SceneNode
import com.example.runtime.TelemetryStats
import com.example.storage.AssetFileItem
import com.example.storage.LibraryPackageEntity
import com.example.storage.ProjectBackupEntity
import com.example.storage.ProjectEntity
import com.example.storage.StorageUsageStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class StudioDestination { HOME, EDITOR, SETTINGS, LIBRARY_MANAGER, DOCS }
enum class ShadingMode(val label: String) { MATERIAL("Material"), SOLID("Solid"), WIREFRAME("Wireframe"), LIGHTING("Lighting") }
enum class CameraProjection(val label: String) { PERSPECTIVE("Persp"), ORTHOGRAPHIC("Ortho") }
enum class ViewportLayoutMode(val label: String) { SINGLE("Single"), DUAL_WIREFRAME("Dual Wire"), DUAL_COMPARE("Orig/Mod") }
enum class TransformTool(val label: String) { SELECT("Select"), MOVE("Move"), ROTATE("Rotate"), SCALE("Scale") }
enum class BottomDockTab(val label: String) { CONSOLE("Console"), ASSETS("Assets"), ANIMATION("Animation"), DEBUGGER("Debugger") }
enum class InspectorTab(val label: String) { OBJECT("Object"), MATERIAL("Material"), LIGHTING("Lighting") }

data class UndoAction(
    val description: String,
    val undoCommand: Pair<String, JSONObject>,
    val redoCommand: Pair<String, JSONObject>
)

data class PendingSceneExport(
    val format: ExportFormatOption,
    val base64Data: String? = null,
    val textData: String? = null
)

data class StudioUiState(
    val destination: StudioDestination = StudioDestination.HOME,
    val openTabs: List<ProjectEntity> = emptyList(),
    val activeProject: ProjectEntity? = null,
    val runtimeReloadToken: Int = 0,
    val harnessReady: Boolean = false,
    val threeRevision: String = "170",
    val isPaused: Boolean = false,
    val shadingMode: ShadingMode = ShadingMode.MATERIAL,
    val cameraProjection: CameraProjection = CameraProjection.PERSPECTIVE,
    val viewportLayout: ViewportLayoutMode = ViewportLayoutMode.SINGLE,
    val splitRatio: Float = 0.5f,
    val transformTool: TransformTool = TransformTool.SELECT,
    val showGrid: Boolean = true,
    val showAxes: Boolean = true,
    val showOrientationGizmo: Boolean = true,
    val cameraOrientation: CameraOrientation = CameraOrientation(),
    val activeCameraViewLabel: String? = null,
    val isFullscreen: Boolean = false,
    val showExplorerPane: Boolean = true,
    val showInspectorPane: Boolean = true,
    val showBottomDock: Boolean = true,
    val bottomDockTab: BottomDockTab = BottomDockTab.CONSOLE,
    val inspectorTab: InspectorTab = InspectorTab.OBJECT,
    val sceneNodes: List<SceneNode> = emptyList(),
    val selectedObject: ObjectDetails? = null,
    val environment: EnvironmentDetails = EnvironmentDetails(),
    val animationState: AnimationState = AnimationState(),
    val telemetry: TelemetryStats = TelemetryStats(),
    val gpuInfo: GpuCapabilities = GpuCapabilities(),
    val consoleLogs: List<ConsoleEntry> = emptyList(),
    val consoleFilterLevel: ConsoleLevel? = null,
    val consoleSearch: String = "",
    val assetCurrentFolder: String = "",
    val assetItems: List<AssetFileItem> = emptyList(),
    val assetSearch: String = "",
    val assetTextPreview: Pair<String, String>? = null,
    val contextLostMessage: String? = null,
    val pendingFolderPromptUri: Uri? = null,
    val activeDependencyReport: DependencyReport? = null,
    val storageUsage: StorageUsageStats = StorageUsageStats(0, 0, 0, 0),
    val memorySnapshot: DeviceMemorySnapshot? = null,
    val statusMessage: String? = null,
    val isBusy: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val pendingSceneExport: PendingSceneExport? = null,
    val pendingScreenshotDataUrl: String? = null,
    val showViewportContextMenu: Boolean = false
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MainApplication

    val projects: StateFlow<List<ProjectEntity>> = app.projectManager.projectsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val libraryPackages: StateFlow<List<LibraryPackageEntity>> = app.libraryManager.packagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backups: StateFlow<List<ProjectBackupEntity>> = app.projectManager.allBackupsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<StudioSettings> = app.settingsManager.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioSettings())

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<UndoAction>()
    private val redoStack = ArrayDeque<UndoAction>()

    val projectServer = ProjectServer(
        context = app,
        customLibrariesRoot = app.fileManager.librariesDir,
        onMissingAsset = { msg ->
            appendConsole(ConsoleEntry(level = ConsoleLevel.WARN, message = msg, source = "ProjectServer"))
        }
    )

    val runtimeBridge = RuntimeBridge { event -> handleRuntimeEvent(event) }

    init {
        refreshSystemStats()
        viewModelScope.launch {
            settings.collect { s ->
                projectServer.physicsEngineMode = s.physicsEngineMode.jsValue
            }
        }
    }

    fun navigateTo(dest: StudioDestination) {
        _uiState.update { it.copy(destination = dest) }
        if (dest == StudioDestination.SETTINGS) {
            refreshSystemStats()
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun refreshSystemStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val storage = app.fileManager.computeStorageUsage()
            val mem = app.performanceManager.snapshotMemory()
            _uiState.update { it.copy(storageUsage = storage, memorySnapshot = mem) }
        }
    }

    fun openProject(project: ProjectEntity) {
        viewModelScope.launch {
            app.projectManager.markOpened(project.id)
            undoStack.clear()
            redoStack.clear()
            projectServer.clearStagedAssets()
            _uiState.update { state ->
                val tabs = if (state.openTabs.any { it.id == project.id }) {
                    state.openTabs.map { if (it.id == project.id) project else it }
                } else {
                    (state.openTabs + project).takeLast(6)
                }
                state.copy(
                    destination = StudioDestination.EDITOR,
                    openTabs = tabs,
                    activeProject = project,
                    runtimeReloadToken = state.runtimeReloadToken + 1,
                    harnessReady = false,
                    sceneNodes = emptyList(),
                    selectedObject = null,
                    animationState = AnimationState(),
                    consoleLogs = listOf(
                        ConsoleEntry(
                            level = ConsoleLevel.INFO,
                            message = "Launching '${project.name}' (${project.entryPoint}) offline with Three.js ${project.threeVersionId}...",
                            source = "StudioRuntime"
                        )
                    ),
                    contextLostMessage = null,
                    assetCurrentFolder = "",
                    canUndo = false,
                    canRedo = false
                )
            }
            loadAssetsForFolder("")
            if (settings.value.autoBackupEnabled && project.storageMode == ProjectStorageMode.MANAGED.name) {
                app.projectManager.scheduleBackup(project.id, "Auto Backup")
            }
        }
    }

    fun closeTab(projectId: String) {
        _uiState.update { state ->
            val remaining = state.openTabs.filterNot { it.id == projectId }
            val nextActive = if (state.activeProject?.id == projectId) remaining.lastOrNull() else state.activeProject
            val switched = nextActive != state.activeProject
            state.copy(
                openTabs = remaining,
                activeProject = nextActive,
                destination = if (nextActive == null && state.destination == StudioDestination.EDITOR) StudioDestination.HOME else state.destination,
                runtimeReloadToken = if (switched) state.runtimeReloadToken + 1 else state.runtimeReloadToken,
                harnessReady = if (switched) false else state.harnessReady
            )
        }
    }

    fun reloadRuntime() {
        _uiState.update { it.copy(runtimeReloadToken = it.runtimeReloadToken + 1, contextLostMessage = null, harnessReady = false) }
    }

    // --- Import Flows ---

    fun importZip(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = app.projectImporter.importZip(uri, settings.value.defaultThreeVersion)
            res.onSuccess { entity ->
                app.projectManager.saveImportedProject(entity)
                _uiState.update { it.copy(isBusy = false, statusMessage = "Imported ZIP '${entity.name}' (${entity.fileCount} files).") }
                openProject(entity)
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "ZIP import failed: ${err.message}") }
            }
        }
    }

    fun handleFolderPicked(treeUri: Uri) {
        when (settings.value.defaultImportMode) {
            DefaultImportMode.ALWAYS_PROMPT -> {
                _uiState.update { it.copy(pendingFolderPromptUri = treeUri) }
            }
            DefaultImportMode.COPY_WORKSPACE -> importFolderCopy(treeUri)
            DefaultImportMode.LINK_SAF -> importFolderLinked(treeUri)
        }
    }

    fun dismissFolderPrompt() {
        _uiState.update { it.copy(pendingFolderPromptUri = null) }
    }

    fun importFolderCopy(treeUri: Uri) {
        _uiState.update { it.copy(pendingFolderPromptUri = null, isBusy = true) }
        viewModelScope.launch {
            val res = app.projectImporter.importFolderCopyToWorkspace(treeUri, settings.value.defaultThreeVersion)
            res.onSuccess { entity ->
                app.projectManager.saveImportedProject(entity)
                _uiState.update { it.copy(isBusy = false, statusMessage = "Copied folder '${entity.name}' to offline workspace.") }
                openProject(entity)
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "Folder copy failed: ${err.message}") }
            }
        }
    }

    fun importFolderLinked(treeUri: Uri) {
        _uiState.update { it.copy(pendingFolderPromptUri = null, isBusy = true) }
        viewModelScope.launch {
            val res = app.projectImporter.importFolderLinkedSaf(treeUri, settings.value.defaultThreeVersion)
            res.onSuccess { entity ->
                app.projectManager.saveImportedProject(entity)
                _uiState.update { it.copy(isBusy = false, statusMessage = "Linked '${entity.name}' in-place via SAF.") }
                openProject(entity)
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "Folder link failed: ${err.message}") }
            }
        }
    }

    fun importSingleFile(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = app.projectImporter.importSingleFile(uri, settings.value.defaultThreeVersion)
            res.onSuccess { entity ->
                app.projectManager.saveImportedProject(entity)
                _uiState.update { it.copy(isBusy = false, statusMessage = "Imported '${entity.name}'.") }
                openProject(entity)
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "File import failed: ${err.message}") }
            }
        }
    }

    fun cloneTemplate(templateAssetRoot: String, name: String, description: String, thumb: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = app.projectImporter.cloneTemplateToWorkspace(
                templateAssetRoot, name, description, thumb, settings.value.defaultThreeVersion
            )
            res.onSuccess { entity ->
                app.projectManager.saveImportedProject(entity)
                _uiState.update { it.copy(isBusy = false, statusMessage = "Created workspace project '${entity.name}'.") }
                openProject(entity)
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = "Template creation failed: ${err.message}") }
            }
        }
    }

    // --- Project Management ---

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            app.projectManager.renameProject(projectId, newName)
            _uiState.update { state ->
                state.copy(
                    activeProject = state.activeProject?.let { if (it.id == projectId) it.copy(name = newName) else it },
                    openTabs = state.openTabs.map { if (it.id == projectId) it.copy(name = newName) else it },
                    statusMessage = "Renamed project to '$newName'."
                )
            }
        }
    }

    fun duplicateProject(project: ProjectEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            app.projectManager.duplicateProject(project)
                .onSuccess { dup -> _uiState.update { it.copy(isBusy = false, statusMessage = "Duplicated as '${dup.name}'.") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, statusMessage = "Duplicate failed: ${err.message}") } }
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            closeTab(project.id)
            app.projectManager.deleteProject(project)
            refreshSystemStats()
            _uiState.update { it.copy(statusMessage = "Deleted '${project.name}'.") }
        }
    }

    fun selectProjectEntryPoint(project: ProjectEntity, newEntry: String) {
        viewModelScope.launch {
            app.projectManager.updateEntryPoint(project.id, newEntry)
            val ext = newEntry.substringAfterLast('.', "").lowercase()
            val newType = when (ext) {
                "html", "htm" -> "HTML_PROJECT"
                "jsx", "tsx", "ts" -> "REACT_JSX"
                "js", "mjs" -> "JS_MODULE"
                "json" -> "JSON_SCENE"
                "glb", "gltf", "obj", "fbx", "stl", "ply", "dae" -> "MODEL_ASSET"
                else -> "HTML_PROJECT"
            }
            val updated = project.copy(entryPoint = newEntry, projectType = newType)
            _uiState.update { state ->
                state.copy(
                    activeProject = if (state.activeProject?.id == project.id) updated else state.activeProject,
                    openTabs = state.openTabs.map { if (it.id == project.id) updated else it },
                    runtimeReloadToken = state.runtimeReloadToken + 1,
                    statusMessage = "Entry point switched to '$newEntry'."
                )
            }
        }
    }

    fun selectProjectThreeVersion(project: ProjectEntity, versionId: String) {
        viewModelScope.launch {
            app.projectManager.updateThreeVersion(project.id, versionId)
            val updated = project.copy(threeVersionId = versionId)
            _uiState.update { state ->
                state.copy(
                    activeProject = if (state.activeProject?.id == project.id) updated else state.activeProject,
                    openTabs = state.openTabs.map { if (it.id == project.id) updated else it },
                    runtimeReloadToken = state.runtimeReloadToken + 1,
                    statusMessage = "Switched Three.js runtime to $versionId."
                )
            }
        }
    }

    fun runDependencyReport(project: ProjectEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val report = app.dependencyManager.analyzeProject(
                ProjectStorageMode.valueOf(project.storageMode),
                project.rootPathOrUri
            )
            _uiState.update { it.copy(isBusy = false, activeDependencyReport = report) }
        }
    }

    fun dismissDependencyReport() {
        _uiState.update { it.copy(activeDependencyReport = null) }
    }

    fun triggerManualBackup(project: ProjectEntity) {
        app.projectManager.scheduleBackup(project.id, "Manual Backup")
        _uiState.update { it.copy(statusMessage = "Scheduled background backup for '${project.name}'.") }
    }

    fun restoreBackup(backup: ProjectBackupEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            app.projectManager.restoreBackupAsNewProject(backup, settings.value.defaultThreeVersion)
                .onSuccess { restored ->
                    _uiState.update { it.copy(isBusy = false, statusMessage = "Restored '${restored.name}'.") }
                    openProject(restored)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, statusMessage = "Restore failed: ${err.message}") }
                }
        }
    }

    fun deleteBackup(backup: ProjectBackupEntity) {
        viewModelScope.launch {
            app.projectManager.deleteBackup(backup)
            refreshSystemStats()
        }
    }

    // --- Runtime & Viewport Controls ---

    fun togglePlayPause() {
        val next = !_uiState.value.isPaused
        _uiState.update { it.copy(isPaused = next) }
        runtimeBridge.sendCommand("set_paused", JSONObject().put("paused", next))
    }

    fun setShadingMode(mode: ShadingMode) {
        _uiState.update { it.copy(shadingMode = mode) }
        runtimeBridge.sendCommand("set_shading", JSONObject().put("mode", mode.name))
    }

    fun toggleCameraProjection() {
        val next = if (_uiState.value.cameraProjection == CameraProjection.PERSPECTIVE) {
            CameraProjection.ORTHOGRAPHIC
        } else {
            CameraProjection.PERSPECTIVE
        }
        _uiState.update { it.copy(cameraProjection = next) }
        runtimeBridge.sendCommand("set_camera_mode", JSONObject().put("mode", next.name))
    }

    fun setViewportLayout(layout: ViewportLayoutMode) {
        _uiState.update { it.copy(viewportLayout = layout) }
        runtimeBridge.sendCommand(
            "set_viewport_layout",
            JSONObject().put("layout", layout.name).put("splitRatio", _uiState.value.splitRatio.toDouble())
        )
    }

    fun setSplitRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0.15f, 0.85f)
        _uiState.update { it.copy(splitRatio = clamped) }
        runtimeBridge.sendCommand(
            "set_viewport_layout",
            JSONObject().put("layout", _uiState.value.viewportLayout.name).put("splitRatio", clamped.toDouble())
        )
    }

    fun setTransformTool(tool: TransformTool) {
        _uiState.update { it.copy(transformTool = tool) }
        runtimeBridge.sendCommand("set_transform_tool", JSONObject().put("tool", tool.name))
    }

    fun toggleGrid() {
        val next = !_uiState.value.showGrid
        _uiState.update { it.copy(showGrid = next) }
        runtimeBridge.sendCommand("set_helpers", JSONObject().put("showGrid", next))
    }

    fun toggleAxes() {
        val next = !_uiState.value.showAxes
        _uiState.update { it.copy(showAxes = next) }
        runtimeBridge.sendCommand("set_helpers", JSONObject().put("showAxes", next))
    }

    fun toggleFullscreen() = _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
    fun toggleExplorerPane() = _uiState.update { it.copy(showExplorerPane = !it.showExplorerPane) }
    fun toggleInspectorPane() = _uiState.update { it.copy(showInspectorPane = !it.showInspectorPane) }
    fun toggleBottomDock() = _uiState.update { it.copy(showBottomDock = !it.showBottomDock) }
    fun selectBottomDockTab(tab: BottomDockTab) = _uiState.update { it.copy(bottomDockTab = tab, showBottomDock = true) }
    fun selectInspectorTab(tab: InspectorTab) = _uiState.update { it.copy(inspectorTab = tab) }
    fun dismissContextMenu() = _uiState.update { it.copy(showViewportContextMenu = false) }

    fun selectObject(uuid: String?) {
        runtimeBridge.sendCommand("select_object", JSONObject().put("uuid", uuid ?: ""))
    }

    fun focusSelected() {
        runtimeBridge.sendCommand("focus_selected")
    }

    fun toggleOrientationGizmo() = _uiState.update { it.copy(showOrientationGizmo = !it.showOrientationGizmo) }

    fun setCameraPreset(preset: String) {
        val label = when (preset.uppercase()) {
            "FRONT" -> "Front (+Z)"
            "BACK" -> "Back (-Z)"
            "RIGHT", "SIDE" -> "Right (+X)"
            "LEFT" -> "Left (-X)"
            "TOP" -> "Top (+Y)"
            "BOTTOM" -> "Bottom (-Y)"
            "ISO", "ISO_NE" -> "Iso NE"
            "ISO_NW" -> "Iso NW"
            "ISO_SW" -> "Iso SW"
            "ISO_SE" -> "Iso SE"
            "RESET" -> null
            else -> null
        }
        _uiState.update { it.copy(activeCameraViewLabel = label) }
        runtimeBridge.sendCommand("camera_preset", JSONObject().put("preset", preset.uppercase()))
    }

    fun orbitCameraDelta(deltaYaw: Float, deltaPitch: Float) {
        if (_uiState.value.activeCameraViewLabel != null) {
            _uiState.update { it.copy(activeCameraViewLabel = null) }
        }
        runtimeBridge.sendCommand(
            "orbit_camera_delta",
            JSONObject()
                .put("deltaYaw", deltaYaw.toDouble())
                .put("deltaPitch", deltaPitch.toDouble())
        )
    }

    fun nudgeCamera(dx: Float, dy: Float, dz: Float) {
        _uiState.update { it.copy(activeCameraViewLabel = null) }
        runtimeBridge.sendCommand("camera_nudge", JSONObject().put("dx", dx).put("dy", dy).put("dz", dz))
    }

    fun updateObjectTransform(
        details: ObjectDetails,
        posX: Float = details.posX,
        posY: Float = details.posY,
        posZ: Float = details.posZ,
        rotX: Float = details.rotX,
        rotY: Float = details.rotY,
        rotZ: Float = details.rotZ,
        scaleX: Float = details.scaleX,
        scaleY: Float = details.scaleY,
        scaleZ: Float = details.scaleZ,
        visible: Boolean = details.visible,
        castShadow: Boolean = details.castShadow,
        receiveShadow: Boolean = details.receiveShadow,
        renderOrder: Int = details.renderOrder,
        frustumCulled: Boolean = details.frustumCulled,
        name: String = details.name,
        layersMask: Int = details.layersMask
    ) {
        val undoPayload = buildObjectPayload(details)
        val updated = details.copy(
            posX = posX, posY = posY, posZ = posZ,
            rotX = rotX, rotY = rotY, rotZ = rotZ,
            scaleX = scaleX, scaleY = scaleY, scaleZ = scaleZ,
            visible = visible, castShadow = castShadow, receiveShadow = receiveShadow,
            renderOrder = renderOrder, frustumCulled = frustumCulled,
            name = name, layersMask = layersMask, modified = true
        )
        val redoPayload = buildObjectPayload(updated)
        recordAndDispatch("Edit ${details.name}", "update_object" to undoPayload, "update_object" to redoPayload)
        _uiState.update { it.copy(selectedObject = updated) }
    }

    fun updateMaterial(
        uuid: String,
        current: com.example.runtime.MaterialDetails,
        color: String = current.color,
        roughness: Float = current.roughness,
        metalness: Float = current.metalness,
        opacity: Float = current.opacity,
        transparent: Boolean = current.transparent,
        emissive: String = current.emissive,
        emissiveIntensity: Float = current.emissiveIntensity,
        wireframe: Boolean = current.wireframe
    ) {
        val undoPayload = buildMaterialPayload(uuid, current)
        val updated = current.copy(
            color = color, roughness = roughness, metalness = metalness,
            opacity = opacity, transparent = transparent, emissive = emissive,
            emissiveIntensity = emissiveIntensity, wireframe = wireframe
        )
        val redoPayload = buildMaterialPayload(uuid, updated)
        recordAndDispatch("Edit Material", "update_material" to undoPayload, "update_material" to redoPayload)
        _uiState.update { s -> s.copy(selectedObject = s.selectedObject?.copy(material = updated, modified = true)) }
    }

    fun replaceSelectedTexture(slot: String, imageUri: Uri) {
        val uuid = _uiState.value.selectedObject?.uuid ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = app.contentResolver.openInputStream(imageUri)?.use { it.readBytes() } ?: return@launch
            val mime = app.contentResolver.getType(imageUri) ?: "image/png"
            val url = projectServer.stageRuntimeAsset("tex_${slot}_${System.currentTimeMillis()}", bytes, mime)
            withContext(Dispatchers.Main) {
                runtimeBridge.sendCommand(
                    "replace_texture",
                    JSONObject().put("uuid", uuid).put("slot", slot).put("url", url)
                )
            }
        }
    }

    fun loadHdrEnvironment(hdrUri: Uri, format: String, asBackground: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = app.contentResolver.openInputStream(hdrUri)?.use { it.readBytes() } ?: return@launch
            val url = projectServer.stageRuntimeAsset("env_${System.currentTimeMillis()}.$format", bytes, "application/octet-stream")
            withContext(Dispatchers.Main) {
                runtimeBridge.sendCommand(
                    "load_hdr_env",
                    JSONObject().put("url", url).put("format", format).put("asBackground", asBackground)
                )
            }
        }
    }

    fun updateLight(uuid: String, color: String, intensity: Float, castShadow: Boolean, shadowMapSize: Int) {
        val payload = JSONObject().apply {
            put("uuid", uuid)
            put("color", color)
            put("intensity", intensity.toDouble())
            put("castShadow", castShadow)
            put("shadowMapSize", shadowMapSize)
        }
        runtimeBridge.sendCommand("update_light", payload)
    }

    fun addLight(lightType: String) {
        runtimeBridge.sendCommand("add_light", JSONObject().put("lightType", lightType))
    }

    fun updateEnvironment(env: EnvironmentDetails) {
        _uiState.update { it.copy(environment = env) }
        val payload = JSONObject().apply {
            put("backgroundColor", env.backgroundColor)
            put("environmentIntensity", env.environmentIntensity.toDouble())
            put("fogType", env.fogType)
            put("fogColor", env.fogColor)
            put("fogNear", env.fogNear.toDouble())
            put("fogFar", env.fogFar.toDouble())
            put("fogDensity", env.fogDensity.toDouble())
        }
        runtimeBridge.sendCommand("update_environment", payload)
    }

    fun resetAllOverrides() {
        undoStack.clear()
        redoStack.clear()
        _uiState.update { it.copy(canUndo = false, canRedo = false, statusMessage = "Reset runtime overrides to original scene.") }
        runtimeBridge.sendCommand("reset_overrides")
    }

    fun undo() {
        val action = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(action)
        runtimeBridge.sendCommand(action.undoCommand.first, action.undoCommand.second)
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
    }

    fun redo() {
        val action = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(action)
        runtimeBridge.sendCommand(action.redoCommand.first, action.redoCommand.second)
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
    }

    private fun recordAndDispatch(desc: String, undo: Pair<String, JSONObject>, redo: Pair<String, JSONObject>) {
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(UndoAction(desc, undo, redo))
        redoStack.clear()
        runtimeBridge.sendCommand(redo.first, redo.second)
        _uiState.update { it.copy(canUndo = true, canRedo = false) }
    }

    // --- Animation Controls ---

    fun sendAnimationCommand(command: String, clipName: String? = null, loop: Boolean? = null, speed: Float? = null, time: Float? = null) {
        val payload = JSONObject().apply {
            put("command", command)
            clipName?.let { put("clipName", it) }
            loop?.let { put("loop", it) }
            speed?.let { put("speed", it.toDouble()) }
            time?.let { put("time", it.toDouble()) }
        }
        runtimeBridge.sendCommand("animation_control", payload)
    }

    // --- Console ---

    fun setConsoleFilter(level: ConsoleLevel?) = _uiState.update { it.copy(consoleFilterLevel = level) }
    fun setConsoleSearch(query: String) = _uiState.update { it.copy(consoleSearch = query) }
    fun clearConsole() = _uiState.update { it.copy(consoleLogs = emptyList()) }

    fun appendConsole(entry: ConsoleEntry) {
        _uiState.update { state ->
            state.copy(consoleLogs = (state.consoleLogs + entry).takeLast(300))
        }
    }

    // --- Asset Browser ---

    fun loadAssetsForFolder(subFolder: String) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val items = app.fileManager.listProjectAssets(
                ProjectStorageMode.valueOf(proj.storageMode),
                proj.rootPathOrUri,
                subFolder
            )
            _uiState.update { it.copy(assetCurrentFolder = subFolder, assetItems = items) }
        }
    }

    fun setAssetSearch(query: String) = _uiState.update { it.copy(assetSearch = query) }

    fun previewAssetText(item: AssetFileItem) {
        val proj = _uiState.value.activeProject ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val content = app.fileManager.readFileTextPreview(
                ProjectStorageMode.valueOf(proj.storageMode),
                proj.rootPathOrUri,
                item.relativePath
            ) ?: "Binary or unreadable asset."
            _uiState.update { it.copy(assetTextPreview = item.relativePath to content) }
        }
    }

    fun dismissAssetPreview() = _uiState.update { it.copy(assetTextPreview = null) }

    fun replaceProjectAsset(relPath: String, newFileUri: Uri) {
        val proj = _uiState.value.activeProject ?: return
        if (proj.storageMode != ProjectStorageMode.MANAGED.name) {
            _uiState.update { it.copy(statusMessage = "Duplicate template or copy project to workspace to modify files.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = app.fileManager.replaceManagedAsset(proj.rootPathOrUri, relPath, newFileUri)
            if (ok) {
                loadAssetsForFolder(_uiState.value.assetCurrentFolder)
                _uiState.update { it.copy(statusMessage = "Replaced '$relPath'. Reloading runtime...", runtimeReloadToken = it.runtimeReloadToken + 1) }
            } else {
                _uiState.update { it.copy(statusMessage = "Failed to replace '$relPath'.") }
            }
        }
    }

    // --- Export & Screenshot ---

    fun requestScreenshot(purpose: String = "save") {
        runtimeBridge.sendCommand("capture_screenshot", JSONObject().put("purpose", purpose))
    }

    fun savePendingScreenshotToSaf(destUri: Uri) {
        val dataUrl = _uiState.value.pendingScreenshotDataUrl ?: return
        viewModelScope.launch {
            app.projectExporter.saveScreenshotDataUrl(dataUrl, destUri = destUri)
                .onSuccess { msg -> _uiState.update { it.copy(pendingScreenshotDataUrl = null, statusMessage = msg) } }
                .onFailure { err -> _uiState.update { it.copy(pendingScreenshotDataUrl = null, statusMessage = "Screenshot failed: ${err.message}") } }
        }
    }

    fun dismissPendingScreenshot() = _uiState.update { it.copy(pendingScreenshotDataUrl = null) }

    fun exportProjectArchive(project: ProjectEntity, standalone: Boolean, destUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = if (standalone) {
                app.projectExporter.exportStandaloneOfflineZip(project, destUri)
            } else {
                app.projectExporter.exportOriginalZip(project, destUri)
            }
            res.onSuccess { msg -> _uiState.update { it.copy(isBusy = false, statusMessage = msg) } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, statusMessage = "Export failed: ${err.message}") } }
        }
    }

    fun requestRuntimeSceneExport(format: ExportFormatOption) {
        _uiState.update { it.copy(isBusy = true) }
        runtimeBridge.sendCommand("export_scene", JSONObject().put("format", format.name))
    }

    fun savePendingSceneExportToSaf(destUri: Uri) {
        val pending = _uiState.value.pendingSceneExport ?: return
        viewModelScope.launch {
            app.projectExporter.writeSceneExportToSaf(destUri, pending.base64Data, pending.textData)
                .onSuccess { msg -> _uiState.update { it.copy(pendingSceneExport = null, statusMessage = msg) } }
                .onFailure { err -> _uiState.update { it.copy(pendingSceneExport = null, statusMessage = "Scene export failed: ${err.message}") } }
        }
    }

    fun dismissPendingSceneExport() = _uiState.update { it.copy(pendingSceneExport = null) }

    // --- Library Manager & Settings ---

    fun importCustomLibraryZip(uri: Uri, versionLabel: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            app.libraryManager.importCustomThreePackage(uri, versionLabel)
                .onSuccess { pkg ->
                    refreshSystemStats()
                    _uiState.update { it.copy(isBusy = false, statusMessage = "Installed offline package '${pkg.displayName}'.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, statusMessage = "Package import failed: ${err.message}") }
                }
        }
    }

    fun deleteCustomLibrary(pkg: LibraryPackageEntity) {
        viewModelScope.launch {
            app.libraryManager.deleteCustomPackage(pkg)
            refreshSystemStats()
            _uiState.update { it.copy(statusMessage = "Removed library '${pkg.displayName}'.") }
        }
    }

    fun applyRenderingPreset(preset: RenderingPreset) {
        viewModelScope.launch {
            app.settingsManager.applyPreset(preset)
            applyCurrentSettingsToRuntime()
        }
    }

    fun updateCustomRendering(resScale: Float? = null, fpsLimit: Int? = null, aa: Boolean? = null, shadows: Boolean? = null, texQ: String? = null) {
        viewModelScope.launch {
            app.settingsManager.updateCustomRendering(resScale, fpsLimit, aa, shadows, texQ)
            applyCurrentSettingsToRuntime()
        }
    }

    fun updateTheme(mode: StudioThemeMode) = viewModelScope.launch { app.settingsManager.updateTheme(mode) }
    fun updateCompactMode(enabled: Boolean) = viewModelScope.launch { app.settingsManager.updateCompactMode(enabled) }
    fun updateNavMode(mode: ViewportNavMode) {
        viewModelScope.launch {
            app.settingsManager.updateNavMode(mode)
            runtimeBridge.sendCommand("set_navigation_mode", JSONObject().put("mode", mode.name))
        }
    }
    fun updateToolbarBottom(bottom: Boolean) = viewModelScope.launch { app.settingsManager.updateToolbarBottom(bottom) }
    fun updateImportMode(mode: DefaultImportMode) = viewModelScope.launch { app.settingsManager.updateImportMode(mode) }
    fun updateAutoBackup(enabled: Boolean) = viewModelScope.launch { app.settingsManager.updateAutoBackup(enabled) }
    fun updateDefaultThreeVersion(ver: String) = viewModelScope.launch { app.settingsManager.updateDefaultThreeVersion(ver) }
    fun updateDefaultExportFormat(fmt: ExportFormatOption) = viewModelScope.launch { app.settingsManager.updateDefaultExportFormat(fmt) }
    fun updatePhysicsEngine(mode: PhysicsEngineMode) {
        viewModelScope.launch {
            projectServer.physicsEngineMode = mode.jsValue
            app.settingsManager.updatePhysicsEngine(mode)
            _uiState.update { state ->
                val isPhysicsActive = state.activeProject?.id == "starter_physics_sandbox" ||
                    (state.activeProject?.name?.contains("physics", ignoreCase = true) == true)
                state.copy(
                    runtimeReloadToken = if (isPhysicsActive) state.runtimeReloadToken + 1 else state.runtimeReloadToken,
                    harnessReady = if (isPhysicsActive) false else state.harnessReady,
                    statusMessage = "Physics engine set to ${mode.label}."
                )
            }
        }
    }
    fun updatePhysicsEngine(mode: PhysicsEngineMode) {
        viewModelScope.launch {
            projectServer.physicsEngineMode = mode.jsValue
            app.settingsManager.updatePhysicsEngine(mode)
            _uiState.update { state ->
                val isPhysicsActive = state.activeProject?.id == "starter_physics_sandbox" ||
                    (state.activeProject?.name?.contains("physics", ignoreCase = true) == true)
                state.copy(
                    runtimeReloadToken = if (isPhysicsActive) state.runtimeReloadToken + 1 else state.runtimeReloadToken,
                    harnessReady = if (isPhysicsActive) false else state.harnessReady,
                    statusMessage = "Physics engine set to ${mode.label}."
                )
            }
        }
    }

    fun clearTemporaryCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = app.fileManager.clearCache()
            val stats = app.fileManager.computeStorageUsage()
            _uiState.update {
                it.copy(
                    storageUsage = stats,
                    statusMessage = "Cleared temporary cache (${com.example.storage.FileManager.formatBytes(freed)} freed)."
                )
            }
        }
    }

    private fun applyCurrentSettingsToRuntime() {
        val s = settings.value
        runtimeBridge.sendCommand("apply_performance", app.performanceManager.toRuntimePayload(s))
        runtimeBridge.sendCommand("set_navigation_mode", JSONObject().put("mode", s.navigationMode.name))
    }

    // --- Runtime Event Processing ---

    private fun handleRuntimeEvent(event: RuntimeEvent) {
        when (event) {
            is RuntimeEvent.HarnessReady -> {
                _uiState.update { it.copy(harnessReady = true, threeRevision = event.threeRevision) }
                applyCurrentSettingsToRuntime()
                runtimeBridge.sendCommand("set_helpers", JSONObject().put("showGrid", _uiState.value.showGrid).put("showAxes", _uiState.value.showAxes))
                runtimeBridge.sendCommand("request_sync")
            }
            is RuntimeEvent.HierarchyUpdated -> {
                _uiState.update { state ->
                    state.copy(
                        sceneNodes = event.nodes,
                        environment = event.environment ?: state.environment
                    )
                }
            }
            is RuntimeEvent.ObjectSelected -> {
                _uiState.update { it.copy(selectedObject = event.details) }
            }
            is RuntimeEvent.TelemetryUpdated -> {
                _uiState.update { it.copy(telemetry = event.stats) }
            }
            is RuntimeEvent.GpuInfoDetected -> {
                _uiState.update { it.copy(gpuInfo = event.gpu) }
            }
            is RuntimeEvent.ConsoleLogged -> {
                appendConsole(event.entry)
            }
            is RuntimeEvent.AnimationsUpdated -> {
                _uiState.update { it.copy(animationState = event.state) }
            }
            is RuntimeEvent.AnimationTick -> {
                _uiState.update { state ->
                    val updatedClips = state.animationState.clips.map { clip ->
                        if (clip.name == event.activeClip) clip.copy(time = event.time, duration = event.duration) else clip
                    }
                    state.copy(animationState = state.animationState.copy(clips = updatedClips))
                }
            }
            is RuntimeEvent.ContextLost -> {
                _uiState.update { it.copy(contextLostMessage = event.message) }
                appendConsole(ConsoleEntry(level = ConsoleLevel.ERROR, message = event.message, source = "WebGL"))
            }
            is RuntimeEvent.ContextRestored -> {
                _uiState.update { it.copy(contextLostMessage = null, statusMessage = "WebGL context restored.") }
            }
            is RuntimeEvent.ContextMenuRequested -> {
                _uiState.update { it.copy(showViewportContextMenu = true) }
            }
            is RuntimeEvent.ScreenshotCaptured -> {
                if (event.purpose == "thumbnail") {
                    val projId = _uiState.value.activeProject?.id ?: return
                    viewModelScope.launch {
                        app.projectExporter.saveScreenshotDataUrl(event.dataUrl, projectId = projId)
                            .onSuccess { path -> app.projectManager.updateThumbnail(projId, path) }
                    }
                } else {
                    _uiState.update { it.copy(pendingScreenshotDataUrl = event.dataUrl) }
                }
            }
            is RuntimeEvent.SceneExported -> {
                if (!event.error.isNullOrBlank()) {
                    _uiState.update { it.copy(isBusy = false, statusMessage = "Scene export failed: ${event.error}") }
                } else {
                    val fmt = runCatching { ExportFormatOption.valueOf(event.format) }.getOrDefault(ExportFormatOption.GLB)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            pendingSceneExport = PendingSceneExport(fmt, event.base64Data, event.textData)
                        )
                    }
                }
            }
            is RuntimeEvent.CameraOrientationChanged -> {
                _uiState.update { it.copy(cameraOrientation = event.orientation) }
            }
        }
    }

    private fun buildObjectPayload(d: ObjectDetails): JSONObject = JSONObject().apply {
        put("uuid", d.uuid)
        put("name", d.name)
        put("visible", d.visible)
        put("castShadow", d.castShadow)
        put("receiveShadow", d.receiveShadow)
        put("renderOrder", d.renderOrder)
        put("frustumCulled", d.frustumCulled)
        put("layersMask", d.layersMask)
        put("position", JSONArray(listOf(d.posX.toDouble(), d.posY.toDouble(), d.posZ.toDouble())))
        put("rotation", JSONArray(listOf(d.rotX.toDouble(), d.rotY.toDouble(), d.rotZ.toDouble())))
        put("scale", JSONArray(listOf(d.scaleX.toDouble(), d.scaleY.toDouble(), d.scaleZ.toDouble())))
    }

    private fun buildMaterialPayload(uuid: String, m: com.example.runtime.MaterialDetails): JSONObject = JSONObject().apply {
        put("uuid", uuid)
        put("color", m.color)
        put("roughness", m.roughness.toDouble())
        put("metalness", m.metalness.toDouble())
        put("opacity", m.opacity.toDouble())
        put("transparent", m.transparent)
        put("emissive", m.emissive)
        put("emissiveIntensity", m.emissiveIntensity.toDouble())
        put("wireframe", m.wireframe)
    }
}
