package com.example

import android.os.Bundle
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ExportFormatOption
import com.example.core.StudioThemeMode
import com.example.ui.StudioDestination
import com.example.ui.StudioViewModel
import com.example.ui.editor.EditorWorkspaceScreen
import com.example.ui.home.ProjectHubScreen
import com.example.ui.settings.LibraryManagerScreen
import com.example.ui.settings.OfflineDocsScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.ThreeJsStudioTheme
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private val studioViewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ThreeJsProjectPlayerApp(viewModel = studioViewModel)
        }
    }

    // Game Controller Joystick Navigation for 3D Viewport
    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null &&
            (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            val x = event.getAxisValue(MotionEvent.AXIS_X)
            val y = event.getAxisValue(MotionEvent.AXIS_Y)
            val rz = event.getAxisValue(MotionEvent.AXIS_RZ)
            if (abs(x) > 0.15f || abs(y) > 0.15f || abs(rz) > 0.15f) {
                studioViewModel.nudgeCamera(x * 0.25f, -rz * 0.25f, y * 0.25f)
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }
}

@Composable
private fun ThreeJsProjectPlayerApp(viewModel: StudioViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val libraries by viewModel.libraryPackages.collectAsStateWithLifecycle()
    val backups by viewModel.backups.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val isDark = when (settings.themeMode) {
        StudioThemeMode.DARK -> true
        StudioThemeMode.LIGHT -> false
        StudioThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    // Local UI dialog states for SAF workflows
    var pendingTextureSlot by remember { mutableStateOf<String?>(null) }
    var pendingHdrFormat by remember { mutableStateOf<String?>(null) }
    var pendingAssetReplacePath by remember { mutableStateOf<String?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingZipExportStandalone by remember { mutableStateOf<Boolean?>(null) }
    var showCustomLibNameDialog by remember { mutableStateOf(false) }
    var pendingLibLabel by remember { mutableStateOf("Three.js Custom") }

    // Android SAF & Zero-Permission Photo Picker Launchers
    val zipImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importZip(it) }
    }
    val folderImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.handleFolderPicked(it) }
    }
    val singleFileImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importSingleFile(it) }
    }
    val texturePhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val slot = pendingTextureSlot
        pendingTextureSlot = null
        if (uri != null && slot != null) {
            viewModel.replaceSelectedTexture(slot, uri)
        }
    }
    val hdrEnvPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val fmt = pendingHdrFormat ?: "hdr"
        pendingHdrFormat = null
        if (uri != null) {
            viewModel.loadHdrEnvironment(uri, fmt, asBackground = false)
        }
    }
    val assetReplacePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val path = pendingAssetReplacePath
        pendingAssetReplacePath = null
        if (uri != null && path != null) {
            viewModel.replaceProjectAsset(path, uri)
        }
    }
    val customLibZipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.importCustomLibraryZip(uri, pendingLibLabel)
        }
    }
    val exportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val proj = uiState.activeProject
        val standalone = pendingZipExportStandalone
        pendingZipExportStandalone = null
        if (uri != null && proj != null && standalone != null) {
            viewModel.exportProjectArchive(proj, standalone, uri)
        }
    }
    val exportGlbLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("model/gltf-binary")) { uri ->
        if (uri != null) viewModel.savePendingSceneExportToSaf(uri) else viewModel.dismissPendingSceneExport()
    }
    val exportJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.savePendingSceneExportToSaf(uri) else viewModel.dismissPendingSceneExport()
    }
    val screenshotSaveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) viewModel.savePendingScreenshotToSaf(uri) else viewModel.dismissPendingScreenshot()
    }

    // Automatically launch SAF destination chooser when runtime finishes serializing GLB/GLTF/JSON or Screenshot
    LaunchedEffect(uiState.pendingSceneExport) {
        val pending = uiState.pendingSceneExport ?: return@LaunchedEffect
        val baseName = (uiState.activeProject?.name ?: "scene").replace(Regex("[^a-zA-Z0-9_-]"), "_")
        if (pending.format == ExportFormatOption.GLB) {
            exportGlbLauncher.launch("${baseName}.glb")
        } else {
            val ext = if (pending.format == ExportFormatOption.GLTF) "gltf" else "json"
            exportJsonLauncher.launch("${baseName}.$ext")
        }
    }

    LaunchedEffect(uiState.pendingScreenshotDataUrl) {
        if (uiState.pendingScreenshotDataUrl != null) {
            val baseName = (uiState.activeProject?.name ?: "viewport").replace(Regex("[^a-zA-Z0-9_-]"), "_")
            screenshotSaveLauncher.launch("${baseName}_screenshot.png")
        }
    }

    ThreeJsStudioTheme(darkTheme = isDark) {
        val palette = LocalStudioPalette.current
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = palette.viewportBg
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                when (uiState.destination) {
                    StudioDestination.HOME -> ProjectHubScreen(
                        projects = projects,
                        libraryPackages = libraries,
                        openTabsCount = uiState.openTabs.size,
                        onOpenProject = { viewModel.openProject(it) },
                        onResumeEditor = { viewModel.navigateTo(StudioDestination.EDITOR) },
                        onImportZip = { zipImportLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                        onOpenFolder = { folderImportLauncher.launch(null) },
                        onImportSingleFile = { singleFileImportLauncher.launch(arrayOf("*/*")) },
                        onNavigate = { viewModel.navigateTo(it) },
                        onRenameProject = { id, name -> viewModel.renameProject(id, name) },
                        onDuplicateProject = { viewModel.duplicateProject(it) },
                        onDeleteProject = { viewModel.deleteProject(it) },
                        onBackupProject = { viewModel.triggerManualBackup(it) },
                        onRunDependencyReport = { viewModel.runDependencyReport(it) },
                        onSelectEntryPoint = { proj, entry -> viewModel.selectProjectEntryPoint(proj, entry) },
                        onSelectThreeVersion = { proj, ver -> viewModel.selectProjectThreeVersion(proj, ver) },
                        onCloneTemplate = { root, name, desc, thumb -> viewModel.cloneTemplate(root, name, desc, thumb) }
                    )

                    StudioDestination.EDITOR -> {
                        val active = uiState.activeProject
                        if (active != null) {
                            val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as MainApplication
                            val runtimeProject = remember(active) { app.projectManager.toRuntimeProject(active) }
                            EditorWorkspaceScreen(
                                uiState = uiState,
                                settings = settings,
                                libraryPackages = libraries,
                                runtimeProject = runtimeProject,
                                projectServer = viewModel.projectServer,
                                runtimeBridge = viewModel.runtimeBridge,
                                onNavigate = { viewModel.navigateTo(it) },
                                onSelectTabProject = { viewModel.openProject(it) },
                                onCloseTab = { viewModel.closeTab(it) },
                                onImportZip = { zipImportLauncher.launch(arrayOf("application/zip", "*/*")) },
                                onOpenFolder = { folderImportLauncher.launch(null) },
                                onOpenExportDialog = { showExportDialog = true },
                                onTogglePlayPause = { viewModel.togglePlayPause() },
                                onSetTransformTool = { viewModel.setTransformTool(it) },
                                onSetShading = { viewModel.setShadingMode(it) },
                                onToggleProjection = { viewModel.toggleCameraProjection() },
                                onSetViewportLayout = { viewModel.setViewportLayout(it) },
                                onSplitRatioChange = { viewModel.setSplitRatio(it) },
                                onToggleGrid = { viewModel.toggleGrid() },
                                onToggleAxes = { viewModel.toggleAxes() },
                                onToggleFullscreen = { viewModel.toggleFullscreen() },
                                onToggleOrientationGizmo = { viewModel.toggleOrientationGizmo() },
                                onToggleExplorer = { viewModel.toggleExplorerPane() },
                                onToggleInspector = { viewModel.toggleInspectorPane() },
                                onToggleBottomDock = { viewModel.toggleBottomDock() },
                                onSelectBottomDockTab = { viewModel.selectBottomDockTab(it) },
                                onSelectInspectorTab = { viewModel.selectInspectorTab(it) },
                                onUndo = { viewModel.undo() },
                                onRedo = { viewModel.redo() },
                                onSelectObject = { viewModel.selectObject(it) },
                                onToggleNodeVisibility = { node ->
                                    val sel = uiState.selectedObject
                                    if (sel != null && sel.uuid == node.uuid) {
                                        viewModel.updateObjectTransform(sel, visible = !node.visible)
                                    } else {
                                        viewModel.runtimeBridge.sendCommand(
                                            "update_object",
                                            org.json.JSONObject().put("uuid", node.uuid).put("visible", !node.visible)
                                        )
                                    }
                                },
                                onUpdateObject = { updated ->
                                    val prev = uiState.selectedObject ?: updated
                                    viewModel.updateObjectTransform(
                                        details = prev,
                                        posX = updated.posX, posY = updated.posY, posZ = updated.posZ,
                                        rotX = updated.rotX, rotY = updated.rotY, rotZ = updated.rotZ,
                                        scaleX = updated.scaleX, scaleY = updated.scaleY, scaleZ = updated.scaleZ,
                                        visible = updated.visible, castShadow = updated.castShadow,
                                        receiveShadow = updated.receiveShadow, renderOrder = updated.renderOrder,
                                        frustumCulled = updated.frustumCulled, name = updated.name,
                                        layersMask = updated.layersMask
                                    )
                                },
                                onUpdateMaterial = { uuid, mat ->
                                    val prev = uiState.selectedObject?.material ?: mat
                                    viewModel.updateMaterial(
                                        uuid = uuid, current = prev,
                                        color = mat.color, roughness = mat.roughness, metalness = mat.metalness,
                                        opacity = mat.opacity, transparent = mat.transparent,
                                        emissive = mat.emissive, emissiveIntensity = mat.emissiveIntensity,
                                        wireframe = mat.wireframe
                                    )
                                },
                                onPickTextureSlot = { slot ->
                                    pendingTextureSlot = slot
                                    texturePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onUpdateLight = { uuid, col, intensity, shadow, size ->
                                    viewModel.updateLight(uuid, col, intensity, shadow, size)
                                },
                                onAddLight = { viewModel.addLight(it) },
                                onUpdateEnvironment = { viewModel.updateEnvironment(it) },
                                onPickHdrEnv = { fmt ->
                                    pendingHdrFormat = fmt
                                    hdrEnvPicker.launch(arrayOf("*/*"))
                                },
                                onFocusSelected = { viewModel.focusSelected() },
                                onCameraPreset = { viewModel.setCameraPreset(it) },
                                onOrbitCameraDelta = { dYaw, dPitch -> viewModel.orbitCameraDelta(dYaw, dPitch) },
                                onNudgeCamera = { dx, dy, dz -> viewModel.nudgeCamera(dx, dy, dz) },
                                onResetOverrides = { viewModel.resetAllOverrides() },
                                onCaptureScreenshot = { viewModel.requestScreenshot("save") },
                                onReloadRuntime = { viewModel.reloadRuntime() },
                                onSwitchThreeVersion = { ver -> viewModel.selectProjectThreeVersion(active, ver) },
                                onRunDependencyReport = { viewModel.runDependencyReport(active) },
                                onBackupNow = { viewModel.triggerManualBackup(active) },
                                onConsoleFallback = { viewModel.appendConsole(it) },
                                onConsoleFilter = { viewModel.setConsoleFilter(it) },
                                onConsoleSearch = { viewModel.setConsoleSearch(it) },
                                onClearConsole = { viewModel.clearConsole() },
                                onNavigateAssetFolder = { viewModel.loadAssetsForFolder(it) },
                                onAssetSearch = { viewModel.setAssetSearch(it) },
                                onPreviewAsset = { viewModel.previewAssetText(it) },
                                onReplaceAsset = { item ->
                                    pendingAssetReplacePath = item.relativePath
                                    assetReplacePicker.launch(arrayOf("*/*"))
                                },
                                onAnimationCommand = { cmd, clip, loop, speed, time ->
                                    viewModel.sendAnimationCommand(cmd, clip, loop, speed, time)
                                },
                                onApplyPreset = { viewModel.applyRenderingPreset(it) },
                                onDismissContextMenu = { viewModel.dismissContextMenu() }
                            )
                        } else {
                            viewModel.navigateTo(StudioDestination.HOME)
                        }
                    }

                    StudioDestination.SETTINGS -> SettingsScreen(
                        settings = settings,
                        storageUsage = uiState.storageUsage,
                        memorySnapshot = uiState.memorySnapshot,
                        libraryPackages = libraries,
                        backups = backups,
                        onBack = { viewModel.navigateTo(if (uiState.activeProject != null) StudioDestination.EDITOR else StudioDestination.HOME) },
                        onApplyPreset = { viewModel.applyRenderingPreset(it) },
                        onUpdateCustomRendering = { r, f, a, s, t -> viewModel.updateCustomRendering(r, f, a, s, t) },
                        onUpdateTheme = { viewModel.updateTheme(it) },
                        onUpdateCompactMode = { viewModel.updateCompactMode(it) },
                        onUpdateNavMode = { viewModel.updateNavMode(it) },
                        onUpdateToolbarBottom = { viewModel.updateToolbarBottom(it) },
                        onUpdateImportMode = { viewModel.updateImportMode(it) },
                        onUpdateAutoBackup = { viewModel.updateAutoBackup(it) },
                        onUpdateDefaultThreeVersion = { viewModel.updateDefaultThreeVersion(it) },
                        onUpdatePhysicsEngine = { viewModel.updatePhysicsEngine(it) },
                        onUpdateDefaultExportFormat = { viewModel.updateDefaultExportFormat(it) },
                        onClearCache = { viewModel.clearTemporaryCache() },
                        onRestoreBackup = { viewModel.restoreBackup(it) },
                        onDeleteBackup = { viewModel.deleteBackup(it) }
                    )

                    StudioDestination.LIBRARY_MANAGER -> LibraryManagerScreen(
                        packages = libraries,
                        defaultVersionId = settings.defaultThreeVersion,
                        onBack = { viewModel.navigateTo(if (uiState.activeProject != null) StudioDestination.EDITOR else StudioDestination.HOME) },
                        onImportCustomLibraryZip = { showCustomLibNameDialog = true },
                        onSetDefaultVersion = { viewModel.updateDefaultThreeVersion(it) },
                        onDeleteCustomPackage = { viewModel.deleteCustomLibrary(it) }
                    )

                    StudioDestination.DOCS -> OfflineDocsScreen(
                        onBack = { viewModel.navigateTo(if (uiState.activeProject != null) StudioDestination.EDITOR else StudioDestination.HOME) }
                    )
                }

                if (uiState.isBusy) {
                    LinearProgressIndicator(
                        color = palette.accent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                    )
                }
            }
        }

        // Folder Storage Mode Prompt Dialog (Always Prompt Mode)
        uiState.pendingFolderPromptUri?.let { treeUri ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissFolderPrompt() },
                title = { Text("Choose Folder Import Mode") },
                text = {
                    Text("You can copy this Three.js project into the app's managed offline workspace for fast portable access, or link it in-place via Android SAF without duplicating files.")
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.importFolderCopy(treeUri) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                    ) { Text("Copy to Workspace") }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.importFolderLinked(treeUri) }) {
                            Text("Link In-Place (SAF)")
                        }
                        TextButton(onClick = { viewModel.dismissFolderPrompt() }) {
                            Text("Cancel")
                        }
                    }
                }
            )
        }

        // Export Format Selector Dialog
        if (showExportDialog && uiState.activeProject != null) {
            val active = uiState.activeProject!!
            val safeName = active.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            AlertDialog(
                onDismissRequest = { showExportDialog = false },
                title = { Text("Export '${active.name}'") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Select an export format. Android SAF will prompt for the destination so original files are never overwritten.", style = MaterialTheme.typography.bodySmall)
                        ExportOptionRow("Standalone Offline Bundle (ZIP)", "Project + bundled Three.js, addons, decoders & offline launcher") {
                            showExportDialog = false
                            pendingZipExportStandalone = true
                            exportZipLauncher.launch("${safeName}_offline_standalone.zip")
                        }
                        ExportOptionRow("Original Project Archive (ZIP)", "Exact original HTML, JS, CSS, textures & assets") {
                            showExportDialog = false
                            pendingZipExportStandalone = false
                            exportZipLauncher.launch("${safeName}_original.zip")
                        }
                        ExportOptionRow("3D Scene Binary (GLB)", "Export live WebGL scene via offline GLTFExporter") {
                            showExportDialog = false
                            viewModel.requestRuntimeSceneExport(ExportFormatOption.GLB)
                        }
                        ExportOptionRow("3D Scene JSON (GLTF)", "Human-readable GLTF scene export") {
                            showExportDialog = false
                            viewModel.requestRuntimeSceneExport(ExportFormatOption.GLTF)
                        }
                        ExportOptionRow("Three.js Scene JSON", "Native Three.js ObjectLoader JSON format") {
                            showExportDialog = false
                            viewModel.requestRuntimeSceneExport(ExportFormatOption.THREE_JSON)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showExportDialog = false }) { Text("Close") } }
            )
        }

        // Custom Library Package Import Label Dialog
        if (showCustomLibNameDialog) {
            AlertDialog(
                onDismissRequest = { showCustomLibNameDialog = false },
                title = { Text("Import Custom Three.js Package") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Select a ZIP archive containing Three.js `build/three.module.js` and optional `addons/` or `examples/jsm/` folders.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = pendingLibLabel,
                            onValueChange = { pendingLibLabel = it },
                            label = { Text("Version Label (e.g. Three.js r168)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        showCustomLibNameDialog = false
                        customLibZipPicker.launch(arrayOf("application/zip", "*/*"))
                    }) { Text("Choose ZIP") }
                },
                dismissButton = { TextButton(onClick = { showCustomLibNameDialog = false }) { Text("Cancel") } }
            )
        }

        // Dependency & Compatibility Report Dialog
        uiState.activeDependencyReport?.let { report ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissDependencyReport() },
                title = { Text("Offline Dependency Report") },
                text = {
                    Column(
                        modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (report.compatibleOffline) "Status: 100% Offline Ready (${report.totalFiles} files)" else "Status: ${report.missingAssets.size} Missing Asset(s)",
                            color = if (report.compatibleOffline) palette.axisY else palette.warning,
                            style = MaterialTheme.typography.titleSmall
                        )
                        report.summaryNotes.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodySmall)
                        }
                        if (report.detectedModules.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Detected Three.js Imports:", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                            report.detectedModules.forEach { mod ->
                                Text("  - $mod", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (report.missingAssets.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Missing Assets:", style = MaterialTheme.typography.labelMedium, color = palette.axisX)
                            report.missingAssets.forEach { miss ->
                                Text("  ! $miss", style = MaterialTheme.typography.labelSmall, color = palette.axisX)
                            }
                        }
                    }
                },
                confirmButton = { Button(onClick = { viewModel.dismissDependencyReport() }) { Text("Done") } }
            )
        }

        // Code / Shader Asset Preview Dialog
        uiState.assetTextPreview?.let { (path, content) ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissAssetPreview() },
                title = { Text(path, style = MaterialTheme.typography.titleSmall) },
                text = {
                    Box(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                        Text(content, style = MaterialTheme.typography.labelSmall)
                    }
                },
                confirmButton = { Button(onClick = { viewModel.dismissAssetPreview() }) { Text("Close") } }
            )
        }
    }
}

@Composable
private fun ExportOptionRow(title: String, subtitle: String, onClick: () -> Unit) {
    val palette = LocalStudioPalette.current
    Surface(
        color = palette.wellBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
    }
}
