package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.RenderingPreset
import com.example.core.StudioSettings
import com.example.runtime.ActiveRuntimeProject
import com.example.runtime.ConsoleEntry
import com.example.runtime.ConsoleLevel
import com.example.runtime.EnvironmentDetails
import com.example.runtime.MaterialDetails
import com.example.runtime.ObjectDetails
import com.example.runtime.ProjectServer
import com.example.runtime.ProjectStorageMode
import com.example.runtime.RuntimeBridge
import com.example.runtime.SceneNode
import com.example.storage.AssetFileItem
import com.example.storage.LibraryPackageEntity
import com.example.storage.ProjectEntity
import com.example.ui.BottomDockTab
import com.example.ui.InspectorTab
import com.example.ui.ShadingMode
import com.example.ui.StudioDestination
import com.example.ui.StudioUiState
import com.example.ui.TransformTool
import com.example.ui.ViewportLayoutMode
import com.example.ui.animation.AnimationPlayerPanel
import com.example.ui.assets.AssetBrowserPanel
import com.example.ui.console.ConsolePanel
import com.example.ui.console.DebuggerTelemetryPanel
import com.example.ui.explorer.ExplorerPanel
import com.example.ui.inspector.InspectorPanel
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.viewport.ViewportSurface

private enum class MobileSheetKind { NONE, EXPLORER, INSPECTOR, DOCK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorWorkspaceScreen(
    uiState: StudioUiState,
    settings: StudioSettings,
    libraryPackages: List<LibraryPackageEntity>,
    runtimeProject: ActiveRuntimeProject,
    projectServer: ProjectServer,
    runtimeBridge: RuntimeBridge,
    onNavigate: (StudioDestination) -> Unit,
    onSelectTabProject: (ProjectEntity) -> Unit,
    onCloseTab: (String) -> Unit,
    onImportZip: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSetTransformTool: (TransformTool) -> Unit,
    onSetShading: (ShadingMode) -> Unit,
    onToggleProjection: () -> Unit,
    onSetViewportLayout: (ViewportLayoutMode) -> Unit,
    onSplitRatioChange: (Float) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleAxes: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleOrientationGizmo: () -> Unit,
    onToggleExplorer: () -> Unit,
    onToggleInspector: () -> Unit,
    onToggleBottomDock: () -> Unit,
    onSelectBottomDockTab: (BottomDockTab) -> Unit,
    onSelectInspectorTab: (InspectorTab) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectObject: (String) -> Unit,
    onToggleNodeVisibility: (SceneNode) -> Unit,
    onUpdateObject: (ObjectDetails) -> Unit,
    onUpdateMaterial: (String, MaterialDetails) -> Unit,
    onPickTextureSlot: (String) -> Unit,
    onUpdateLight: (String, String, Float, Boolean, Int) -> Unit,
    onAddLight: (String) -> Unit,
    onUpdateEnvironment: (EnvironmentDetails) -> Unit,
    onPickHdrEnv: (String) -> Unit,
    onFocusSelected: () -> Unit,
    onCameraPreset: (String) -> Unit,
    onOrbitCameraDelta: (Float, Float) -> Unit,
    onNudgeCamera: (Float, Float, Float) -> Unit,
    onResetOverrides: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onReloadRuntime: () -> Unit,
    onSwitchThreeVersion: (String) -> Unit,
    onRunDependencyReport: () -> Unit,
    onBackupNow: () -> Unit,
    onConsoleFallback: (ConsoleEntry) -> Unit,
    onConsoleFilter: (ConsoleLevel?) -> Unit,
    onConsoleSearch: (String) -> Unit,
    onClearConsole: () -> Unit,
    onNavigateAssetFolder: (String) -> Unit,
    onAssetSearch: (String) -> Unit,
    onPreviewAsset: (AssetFileItem) -> Unit,
    onReplaceAsset: (AssetFileItem) -> Unit,
    onAnimationCommand: (String, String?, Boolean?, Float?, Float?) -> Unit,
    onApplyPreset: (RenderingPreset) -> Unit,
    onDismissContextMenu: () -> Unit
) {
    val palette = LocalStudioPalette.current
    val activeProject = uiState.activeProject ?: return
    var mobileSheet by remember { mutableStateOf(MobileSheetKind.NONE) }

    BackHandler {
        if (uiState.isFullscreen) {
            onToggleFullscreen()
        } else if (mobileSheet != MobileSheetKind.NONE) {
            mobileSheet = MobileSheetKind.NONE
        } else {
            onNavigate(StudioDestination.HOME)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.viewportBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    keyEvent.isCtrlPressed && keyEvent.isShiftPressed && keyEvent.key == Key.Z -> { onRedo(); true }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.Z -> { onUndo(); true }
                    keyEvent.key == Key.Spacebar -> { onTogglePlayPause(); true }
                    keyEvent.key == Key.G -> { onSetTransformTool(TransformTool.MOVE); true }
                    keyEvent.key == Key.R -> { onSetTransformTool(TransformTool.ROTATE); true }
                    keyEvent.key == Key.S -> { onSetTransformTool(TransformTool.SCALE); true }
                    keyEvent.key == Key.Q -> { onSetTransformTool(TransformTool.SELECT); true }
                    keyEvent.key == Key.W -> {
                        onSetShading(if (uiState.shadingMode == ShadingMode.WIREFRAME) ShadingMode.MATERIAL else ShadingMode.WIREFRAME)
                        true
                    }
                    keyEvent.key == Key.F -> { onFocusSelected(); true }
                    keyEvent.key == Key.One -> { onCameraPreset(if (keyEvent.isCtrlPressed) "BACK" else "FRONT"); true }
                    keyEvent.key == Key.Three -> { onCameraPreset(if (keyEvent.isCtrlPressed) "LEFT" else "RIGHT"); true }
                    keyEvent.key == Key.Seven -> { onCameraPreset(if (keyEvent.isCtrlPressed) "BOTTOM" else "TOP"); true }
                    keyEvent.key == Key.Five -> { onToggleProjection(); true }
                    keyEvent.key == Key.Zero -> { onCameraPreset("ISO_NE"); true }
                    keyEvent.key == Key.DirectionLeft -> { onNudgeCamera(-0.4f, 0f, 0f); true }
                    keyEvent.key == Key.DirectionRight -> { onNudgeCamera(0.4f, 0f, 0f); true }
                    keyEvent.key == Key.DirectionUp -> { onNudgeCamera(0f, 0.3f, -0.3f); true }
                    keyEvent.key == Key.DirectionDown -> { onNudgeCamera(0f, -0.3f, 0.3f); true }
                    else -> false
                }
            }
    ) {
        val isTablet = maxWidth >= 820.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Top Menu & Multi-Project Tab Strip (Hidden in Fullscreen)
            if (!uiState.isFullscreen) {
                TopStudioMenuBar(
                    isTablet = isTablet,
                    openTabs = uiState.openTabs,
                    activeProject = activeProject,
                    onNavigate = onNavigate,
                    onSelectTab = onSelectTabProject,
                    onCloseTab = onCloseTab,
                    onImportZip = onImportZip,
                    onOpenFolder = onOpenFolder,
                    onOpenExportDialog = onOpenExportDialog,
                    onToggleExplorer = onToggleExplorer,
                    onToggleInspector = onToggleInspector,
                    onToggleBottomDock = onToggleBottomDock,
                    onToggleOrientationGizmo = onToggleOrientationGizmo,
                    onRunDependencyReport = onRunDependencyReport,
                    onBackupNow = onBackupNow,
                    onReloadRuntime = onReloadRuntime
                )
                HorizontalDivider(color = palette.border)

                // 2. Transform, Playback & Shading Toolbar (Tablet top bar)
                if (isTablet) {
                    StudioTransformToolbar(
                        uiState = uiState,
                        onSetTransformTool = onSetTransformTool,
                        onTogglePlayPause = onTogglePlayPause,
                        onSetShading = onSetShading,
                        onSetViewportLayout = onSetViewportLayout,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        onOpenExportDialog = onOpenExportDialog
                    )
                    HorizontalDivider(color = palette.border)
                }
            }

            // 3. Main Workspace Body
            if (isTablet) {
                // Tablet 3-Pane Studio Layout + Collapsible Bottom Dock
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (!uiState.isFullscreen && uiState.showExplorerPane) {
                        ExplorerPanel(
                            project = activeProject,
                            nodes = uiState.sceneNodes,
                            selectedUuid = uiState.selectedObject?.uuid,
                            libraryPackages = libraryPackages,
                            onSelectNode = onSelectObject,
                            onToggleNodeVisibility = onToggleNodeVisibility,
                            onSwitchThreeVersion = onSwitchThreeVersion,
                            onRunDependencyReport = onRunDependencyReport,
                            onBackupNow = onBackupNow,
                            onReloadRuntime = onReloadRuntime,
                            modifier = Modifier.width(244.dp).fillMaxHeight()
                        )
                        VerticalDivider(color = palette.border)
                    }

                    ViewportSurface(
                        runtimeProject = runtimeProject,
                        uiState = uiState,
                        projectServer = projectServer,
                        runtimeBridge = runtimeBridge,
                        onConsoleFallback = onConsoleFallback,
                        onToggleProjection = onToggleProjection,
                        onToggleGrid = onToggleGrid,
                        onToggleAxes = onToggleAxes,
                        onToggleFullscreen = onToggleFullscreen,
                        onToggleOrientationGizmo = onToggleOrientationGizmo,
                        onCameraPreset = onCameraPreset,
                        onOrbitCameraDelta = onOrbitCameraDelta,
                        onFocusSelected = onFocusSelected,
                        onCaptureScreenshot = onCaptureScreenshot,
                        onSplitRatioChange = onSplitRatioChange,
                        onReloadRuntime = onReloadRuntime,
                        onSetShading = onSetShading,
                        onResetOverrides = onResetOverrides,
                        onDismissContextMenu = onDismissContextMenu,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )

                    if (!uiState.isFullscreen && uiState.showInspectorPane) {
                        VerticalDivider(color = palette.border)
                        InspectorPanel(
                            activeTab = uiState.inspectorTab,
                            selectedObject = uiState.selectedObject,
                            environment = uiState.environment,
                            onSelectTab = onSelectInspectorTab,
                            onUpdateObject = onUpdateObject,
                            onUpdateMaterial = onUpdateMaterial,
                            onPickTextureSlot = onPickTextureSlot,
                            onUpdateLight = onUpdateLight,
                            onAddLight = onAddLight,
                            onUpdateEnvironment = onUpdateEnvironment,
                            onPickHdrEnv = onPickHdrEnv,
                            onFocusSelected = onFocusSelected,
                            onResetOverrides = onResetOverrides,
                            modifier = Modifier.width(282.dp).fillMaxHeight()
                        )
                    }
                }

                // Tablet Collapsible Bottom Dock
                if (!uiState.isFullscreen) {
                    HorizontalDivider(color = palette.border)
                    BottomDockHeaderBar(
                        activeTab = uiState.bottomDockTab,
                        expanded = uiState.showBottomDock,
                        errorCount = uiState.consoleLogs.count { it.level == ConsoleLevel.ERROR },
                        clipCount = uiState.animationState.clips.size,
                        onSelectTab = onSelectBottomDockTab,
                        onToggleExpanded = onToggleBottomDock
                    )
                    if (uiState.showBottomDock) {
                        Box(modifier = Modifier.fillMaxWidth().height(196.dp)) {
                            BottomDockContent(
                                uiState = uiState,
                                settings = settings,
                                activeProject = activeProject,
                                onConsoleFilter = onConsoleFilter,
                                onConsoleSearch = onConsoleSearch,
                                onClearConsole = onClearConsole,
                                onNavigateAssetFolder = onNavigateAssetFolder,
                                onAssetSearch = onAssetSearch,
                                onPreviewAsset = onPreviewAsset,
                                onReplaceAsset = onReplaceAsset,
                                onAnimationCommand = onAnimationCommand,
                                onApplyPreset = onApplyPreset
                            )
                        }
                    }
                    HorizontalDivider(color = palette.border)
                    StudioStatusBar(
                        project = activeProject,
                        uiState = uiState,
                        preset = settings.renderingPreset
                    )
                }
            } else {
                // Phone / Compact Full-Screen Viewport + Floating Bottom Toolbar
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    ViewportSurface(
                        runtimeProject = runtimeProject,
                        uiState = uiState,
                        projectServer = projectServer,
                        runtimeBridge = runtimeBridge,
                        onConsoleFallback = onConsoleFallback,
                        onToggleProjection = onToggleProjection,
                        onToggleGrid = onToggleGrid,
                        onToggleAxes = onToggleAxes,
                        onToggleFullscreen = onToggleFullscreen,
                        onToggleOrientationGizmo = onToggleOrientationGizmo,
                        onCameraPreset = onCameraPreset,
                        onOrbitCameraDelta = onOrbitCameraDelta,
                        onFocusSelected = onFocusSelected,
                        onCaptureScreenshot = onCaptureScreenshot,
                        onSplitRatioChange = onSplitRatioChange,
                        onReloadRuntime = onReloadRuntime,
                        onSetShading = onSetShading,
                        onResetOverrides = onResetOverrides,
                        onDismissContextMenu = onDismissContextMenu,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (!uiState.isFullscreen) {
                        // Compact Floating Mobile Studio Toolbar
                        Surface(
                            color = palette.panelBg.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.border),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                MobileToolPill("Scene", Icons.Default.AccountTree, false, "mobile_explorer_btn") {
                                    mobileSheet = MobileSheetKind.EXPLORER
                                }
                                MobileToolPill("Inspect", Icons.Default.Tune, uiState.selectedObject != null, "mobile_inspector_btn") {
                                    mobileSheet = MobileSheetKind.INSPECTOR
                                }
                                MobileToolPill("Console", Icons.Default.Terminal, false, "mobile_console_btn") {
                                    onSelectBottomDockTab(BottomDockTab.CONSOLE)
                                    mobileSheet = MobileSheetKind.DOCK
                                }
                                MobileToolPill(
                                    label = if (uiState.isPaused) "Play" else "Pause",
                                    icon = if (uiState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    active = !uiState.isPaused,
                                    tag = "mobile_play_btn",
                                    onClick = onTogglePlayPause
                                )
                                MobileToolPill(
                                    label = uiState.transformTool.label,
                                    icon = iconForTool(uiState.transformTool),
                                    active = uiState.transformTool != TransformTool.SELECT,
                                    tag = "mobile_tool_btn"
                                ) {
                                    val tools = TransformTool.entries
                                    val next = tools[(tools.indexOf(uiState.transformTool) + 1) % tools.size]
                                    onSetTransformTool(next)
                                }
                                MobileToolPill(
                                    label = uiState.shadingMode.label,
                                    icon = Icons.Default.Compare,
                                    active = uiState.shadingMode != ShadingMode.MATERIAL,
                                    tag = "mobile_shading_btn"
                                ) {
                                    val modes = ShadingMode.entries
                                    val next = modes[(modes.indexOf(uiState.shadingMode) + 1) % modes.size]
                                    onSetShading(next)
                                }
                                MobileToolPill("Export", Icons.Default.IosShare, false, "mobile_export_btn") {
                                    onOpenExportDialog()
                                }
                            }
                        }
                    }
                }
            }
        }

        // Mobile Slide-Up Sheets for Explorer, Inspector, and Bottom Dock
        if (!isTablet && mobileSheet != MobileSheetKind.NONE) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { mobileSheet = MobileSheetKind.NONE },
                sheetState = sheetState,
                containerColor = palette.panelBg
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(440.dp).navigationBarsPadding()) {
                    when (mobileSheet) {
                        MobileSheetKind.EXPLORER -> ExplorerPanel(
                            project = activeProject,
                            nodes = uiState.sceneNodes,
                            selectedUuid = uiState.selectedObject?.uuid,
                            libraryPackages = libraryPackages,
                            onSelectNode = { uuid ->
                                onSelectObject(uuid)
                                mobileSheet = MobileSheetKind.INSPECTOR
                            },
                            onToggleNodeVisibility = onToggleNodeVisibility,
                            onSwitchThreeVersion = onSwitchThreeVersion,
                            onRunDependencyReport = {
                                mobileSheet = MobileSheetKind.NONE
                                onRunDependencyReport()
                            },
                            onBackupNow = onBackupNow,
                            onReloadRuntime = onReloadRuntime
                        )
                        MobileSheetKind.INSPECTOR -> InspectorPanel(
                            activeTab = uiState.inspectorTab,
                            selectedObject = uiState.selectedObject,
                            environment = uiState.environment,
                            onSelectTab = onSelectInspectorTab,
                            onUpdateObject = onUpdateObject,
                            onUpdateMaterial = onUpdateMaterial,
                            onPickTextureSlot = onPickTextureSlot,
                            onUpdateLight = onUpdateLight,
                            onAddLight = onAddLight,
                            onUpdateEnvironment = onUpdateEnvironment,
                            onPickHdrEnv = onPickHdrEnv,
                            onFocusSelected = onFocusSelected,
                            onResetOverrides = onResetOverrides
                        )
                        MobileSheetKind.DOCK -> Column(modifier = Modifier.fillMaxSize()) {
                            BottomDockHeaderBar(
                                activeTab = uiState.bottomDockTab,
                                expanded = true,
                                errorCount = uiState.consoleLogs.count { it.level == ConsoleLevel.ERROR },
                                clipCount = uiState.animationState.clips.size,
                                onSelectTab = onSelectBottomDockTab,
                                onToggleExpanded = { mobileSheet = MobileSheetKind.NONE }
                            )
                            BottomDockContent(
                                uiState = uiState,
                                settings = settings,
                                activeProject = activeProject,
                                onConsoleFilter = onConsoleFilter,
                                onConsoleSearch = onConsoleSearch,
                                onClearConsole = onClearConsole,
                                onNavigateAssetFolder = onNavigateAssetFolder,
                                onAssetSearch = onAssetSearch,
                                onPreviewAsset = onPreviewAsset,
                                onReplaceAsset = onReplaceAsset,
                                onAnimationCommand = onAnimationCommand,
                                onApplyPreset = onApplyPreset
                            )
                        }
                        MobileSheetKind.NONE -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun TopStudioMenuBar(
    isTablet: Boolean,
    openTabs: List<ProjectEntity>,
    activeProject: ProjectEntity,
    onNavigate: (StudioDestination) -> Unit,
    onSelectTab: (ProjectEntity) -> Unit,
    onCloseTab: (String) -> Unit,
    onImportZip: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onToggleExplorer: () -> Unit,
    onToggleInspector: () -> Unit,
    onToggleBottomDock: () -> Unit,
    onToggleOrientationGizmo: () -> Unit,
    onRunDependencyReport: () -> Unit,
    onBackupNow: () -> Unit,
    onReloadRuntime: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var fileMenu by remember { mutableStateOf(false) }
    var viewMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.panelBg)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(onClick = { onNavigate(StudioDestination.HOME) }, modifier = Modifier.size(40.dp).testTag("editor_home_btn")) {
            Icon(Icons.Default.Home, contentDescription = "Project Hub", tint = palette.accent, modifier = Modifier.size(20.dp))
        }

        if (isTablet) {
            Box {
                MenuTextPill("File") { fileMenu = true }
                DropdownMenu(expanded = fileMenu, onDismissRequest = { fileMenu = false }) {
                    DropdownMenuItem(text = { Text("Import ZIP Archive") }, onClick = { fileMenu = false; onImportZip() })
                    DropdownMenuItem(text = { Text("Open Folder (SAF)") }, onClick = { fileMenu = false; onOpenFolder() })
                    DropdownMenuItem(text = { Text("Export Project / Scene...") }, onClick = { fileMenu = false; onOpenExportDialog() })
                    DropdownMenuItem(text = { Text("Backup Project Now") }, onClick = { fileMenu = false; onBackupNow() })
                    DropdownMenuItem(text = { Text("Dependency Report") }, onClick = { fileMenu = false; onRunDependencyReport() })
                    DropdownMenuItem(text = { Text("Reload Runtime") }, onClick = { fileMenu = false; onReloadRuntime() })
                }
            }
            Box {
                MenuTextPill("View") { viewMenu = true }
                DropdownMenu(expanded = viewMenu, onDismissRequest = { viewMenu = false }) {
                    DropdownMenuItem(text = { Text("Toggle Explorer / Outliner") }, onClick = { viewMenu = false; onToggleExplorer() })
                    DropdownMenuItem(text = { Text("Toggle Inspector Panel") }, onClick = { viewMenu = false; onToggleInspector() })
                    DropdownMenuItem(text = { Text("Toggle Bottom Dock") }, onClick = { viewMenu = false; onToggleBottomDock() })
                    DropdownMenuItem(text = { Text("Toggle Orientation Gizmo") }, onClick = { viewMenu = false; onToggleOrientationGizmo() })
                    DropdownMenuItem(text = { Text("Offline Library Manager") }, onClick = { viewMenu = false; onNavigate(StudioDestination.LIBRARY_MANAGER) })
                    DropdownMenuItem(text = { Text("Offline Three.js Docs") }, onClick = { viewMenu = false; onNavigate(StudioDestination.DOCS) })
                }
            }
        }

        // Multi-Project Tab Strip
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            openTabs.forEach { tabProj ->
                val active = tabProj.id == activeProject.id
                Surface(
                    color = if (active) palette.elevatedBg else palette.wellBg,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
                    modifier = Modifier.clickable { onSelectTab(tabProj) }
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = tabProj.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) palette.accent else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(108.dp)
                        )
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close Tab",
                            tint = palette.textMuted,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onCloseTab(tabProj.id) }
                        )
                    }
                }
            }
        }

        IconButton(onClick = { onNavigate(StudioDestination.SETTINGS) }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun StudioTransformToolbar(
    uiState: StudioUiState,
    onSetTransformTool: (TransformTool) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSetShading: (ShadingMode) -> Unit,
    onSetViewportLayout: (ViewportLayoutMode) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenExportDialog: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.elevatedBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TransformTool.entries.forEach { tool ->
            val selected = uiState.transformTool == tool
            Surface(
                color = if (selected) palette.accentSoft else palette.panelBg,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                modifier = Modifier.clickable { onSetTransformTool(tool) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(iconForTool(tool), contentDescription = tool.label, tint = if (selected) palette.accent else palette.textPrimary, modifier = Modifier.size(15.dp))
                    Text(tool.label, style = MaterialTheme.typography.labelSmall, color = if (selected) palette.accent else palette.textPrimary)
                }
            }
        }

        Spacer(Modifier.width(4.dp))
        Surface(
            color = if (uiState.isPaused) palette.wellBg else palette.axisY.copy(alpha = 0.2f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, if (uiState.isPaused) palette.border else palette.axisY),
            modifier = Modifier.clickable(onClick = onTogglePlayPause).testTag("toolbar_play_pause")
        ) {
            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (uiState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = "Play or Pause Runtime",
                    tint = if (uiState.isPaused) palette.textPrimary else palette.axisY,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(if (uiState.isPaused) "Play" else "Running", style = MaterialTheme.typography.labelSmall, color = if (uiState.isPaused) palette.textPrimary else palette.axisY)
            }
        }

        Spacer(Modifier.width(4.dp))
        ShadingMode.entries.forEach { mode ->
            val selected = uiState.shadingMode == mode
            Surface(
                color = if (selected) palette.accentSoft else palette.panelBg,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                modifier = Modifier.clickable { onSetShading(mode) }
            ) {
                Text(mode.label, style = MaterialTheme.typography.labelSmall, color = if (selected) palette.accent else palette.textSecondary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
            }
        }

        Spacer(Modifier.width(4.dp))
        ViewportLayoutMode.entries.forEach { layout ->
            val selected = uiState.viewportLayout == layout
            Surface(
                color = if (selected) palette.axisZ.copy(alpha = 0.2f) else palette.panelBg,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, if (selected) palette.axisZ else palette.border),
                modifier = Modifier.clickable { onSetViewportLayout(layout) }
            ) {
                Text(layout.label, style = MaterialTheme.typography.labelSmall, color = if (selected) palette.axisZ else palette.textSecondary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
            }
        }

        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onUndo, enabled = uiState.canUndo, modifier = Modifier.size(34.dp)) {
            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = if (uiState.canUndo) palette.textPrimary else palette.textMuted, modifier = Modifier.size(17.dp))
        }
        IconButton(onClick = onRedo, enabled = uiState.canRedo, modifier = Modifier.size(34.dp)) {
            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = if (uiState.canRedo) palette.textPrimary else palette.textMuted, modifier = Modifier.size(17.dp))
        }

        Surface(
            color = palette.accent,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.clickable(onClick = onOpenExportDialog).testTag("toolbar_export_btn")
        ) {
            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.IosShare, contentDescription = "Export", tint = palette.viewportBg, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Export", style = MaterialTheme.typography.labelSmall, color = palette.viewportBg)
            }
        }
    }
}

@Composable
private fun BottomDockHeaderBar(
    activeTab: BottomDockTab,
    expanded: Boolean,
    errorCount: Int,
    clipCount: Int,
    onSelectTab: (BottomDockTab) -> Unit,
    onToggleExpanded: () -> Unit
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.elevatedBg)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BottomDockTab.entries.forEach { tab ->
            val selected = tab == activeTab && expanded
            val suffix = when {
                tab == BottomDockTab.CONSOLE && errorCount > 0 -> " ($errorCount)"
                tab == BottomDockTab.ANIMATION && clipCount > 0 -> " ($clipCount)"
                else -> ""
            }
            Surface(
                color = if (selected) palette.accentSoft else palette.panelBg,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                modifier = Modifier.clickable { onSelectTab(tab) }
            ) {
                Text(
                    text = "${tab.label}$suffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) palette.accent else palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onToggleExpanded, modifier = Modifier.size(30.dp)) {
            Icon(
                if (expanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                contentDescription = "Collapse or Expand Dock",
                tint = palette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun BottomDockContent(
    uiState: StudioUiState,
    settings: StudioSettings,
    activeProject: ProjectEntity,
    onConsoleFilter: (ConsoleLevel?) -> Unit,
    onConsoleSearch: (String) -> Unit,
    onClearConsole: () -> Unit,
    onNavigateAssetFolder: (String) -> Unit,
    onAssetSearch: (String) -> Unit,
    onPreviewAsset: (AssetFileItem) -> Unit,
    onReplaceAsset: (AssetFileItem) -> Unit,
    onAnimationCommand: (String, String?, Boolean?, Float?, Float?) -> Unit,
    onApplyPreset: (RenderingPreset) -> Unit
) {
    when (uiState.bottomDockTab) {
        BottomDockTab.CONSOLE -> ConsolePanel(
            logs = uiState.consoleLogs,
            filterLevel = uiState.consoleFilterLevel,
            searchQuery = uiState.consoleSearch,
            onFilterChange = onConsoleFilter,
            onSearchChange = onConsoleSearch,
            onClear = onClearConsole
        )
        BottomDockTab.ASSETS -> AssetBrowserPanel(
            currentFolder = uiState.assetCurrentFolder,
            items = uiState.assetItems,
            searchQuery = uiState.assetSearch,
            canReplaceFiles = activeProject.storageMode == ProjectStorageMode.MANAGED.name,
            onNavigateFolder = onNavigateAssetFolder,
            onSearchChange = onAssetSearch,
            onPreviewAsset = onPreviewAsset,
            onReplaceAsset = onReplaceAsset
        )
        BottomDockTab.ANIMATION -> AnimationPlayerPanel(
            animationState = uiState.animationState,
            onCommand = onAnimationCommand
        )
        BottomDockTab.DEBUGGER -> DebuggerTelemetryPanel(
            telemetry = uiState.telemetry,
            gpuInfo = uiState.gpuInfo,
            memorySnapshot = uiState.memorySnapshot,
            activePreset = settings.renderingPreset,
            onApplyPreset = onApplyPreset
        )
    }
}

@Composable
private fun StudioStatusBar(
    project: ProjectEntity,
    uiState: StudioUiState,
    preset: RenderingPreset
) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.wellBg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${project.name} • ${project.entryPoint} • Three.js ${project.threeVersionId} (Offline)",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "${uiState.gpuInfo.webglVersion} • ${preset.label} • ${uiState.telemetry.fps} FPS • ${uiState.telemetry.drawCalls} DC",
            style = MaterialTheme.typography.labelSmall,
            color = palette.accent
        )
    }
}

@Composable
private fun MenuTextPill(label: String, onClick: () -> Unit) {
    val palette = LocalStudioPalette.current
    Surface(
        color = palette.wellBg,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

@Composable
private fun MobileToolPill(label: String, icon: ImageVector, active: Boolean, tag: String, onClick: () -> Unit) {
    val palette = LocalStudioPalette.current
    Surface(
        color = if (active) palette.accentSoft else palette.elevatedBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
        modifier = Modifier.clickable(onClick = onClick).testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = if (active) palette.accent else palette.textPrimary, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) palette.accent else palette.textPrimary)
        }
    }
}

private fun iconForTool(tool: TransformTool): ImageVector = when (tool) {
    TransformTool.SELECT -> Icons.Default.TouchApp
    TransformTool.MOVE -> Icons.Default.OpenWith
    TransformTool.ROTATE -> Icons.Default.RotateRight
    TransformTool.SCALE -> Icons.Default.ZoomOutMap
}
