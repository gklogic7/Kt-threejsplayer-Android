package com.example.ui.viewport

import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.runtime.ActiveRuntimeProject
import com.example.runtime.ConsoleEntry
import com.example.runtime.ProjectServer
import com.example.runtime.RuntimeBridge
import com.example.runtime.WebViewManager
import com.example.ui.CameraProjection
import com.example.ui.ShadingMode
import com.example.ui.StudioUiState
import com.example.ui.ViewportLayoutMode
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.roundToInt

@Composable
fun ViewportSurface(
    runtimeProject: ActiveRuntimeProject,
    uiState: StudioUiState,
    projectServer: ProjectServer,
    runtimeBridge: RuntimeBridge,
    onConsoleFallback: (ConsoleEntry) -> Unit,
    onToggleProjection: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleAxes: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleOrientationGizmo: () -> Unit,
    onCameraPreset: (String) -> Unit,
    onOrbitCameraDelta: (Float, Float) -> Unit,
    onFocusSelected: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onSplitRatioChange: (Float) -> Unit,
    onReloadRuntime: () -> Unit,
    onSetShading: (ShadingMode) -> Unit,
    onResetOverrides: () -> Unit,
    onDismissContextMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val webViewManager = remember(projectServer, runtimeBridge) {
        WebViewManager(projectServer, runtimeBridge, onConsoleFallback)
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedKey by remember { mutableStateOf("") }
    var cameraMenuExpanded by remember { mutableStateOf(false) }

    // Lifecycle-aware WebGL render-loop suspension when app goes to background
    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> webViewManager.suspend(webViewRef)
                Lifecycle.Event.ON_RESUME -> webViewManager.resume(webViewRef)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewManager.release(webViewRef)
            webViewRef = null
        }
    }

    val loadKey = "${runtimeProject.projectId}:${runtimeProject.entryPoint}:${runtimeProject.threeVersionId}:${uiState.runtimeReloadToken}"
    LaunchedEffect(loadKey, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (lastLoadedKey != loadKey) {
            lastLoadedKey = loadKey
            wv.post {
                webViewManager.loadProject(wv, runtimeProject, uiState.runtimeReloadToken)
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.viewportBg)
            .testTag("viewport_container")
    ) {
        val maxWidthPx = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)

        AndroidView(
            factory = { ctx ->
                webViewManager.createSandboxedWebView(ctx).also { wv ->
                    webViewRef = wv
                }
            },
            update = { wv ->
                if (webViewRef !== wv) {
                    webViewRef = wv
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Draggable Split Comparison Handle when Dual Wireframe / Original-vs-Modified is active
        if (uiState.viewportLayout != ViewportLayoutMode.SINGLE) {
            val splitX = (maxWidthPx * uiState.splitRatio).roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(splitX - 18, 0) }
                    .width(36.dp)
                    .fillMaxHeight()
                    .pointerInput(uiState.viewportLayout, maxWidthPx) {
                        detectHorizontalDragGestures { _, dragAmount ->
                            onSplitRatioChange(uiState.splitRatio + (dragAmount / maxWidthPx))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(palette.accent)
                )
                Surface(
                    color = palette.panelBg.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.accent)
                ) {
                    Text(
                        text = if (uiState.viewportLayout == ViewportLayoutMode.DUAL_WIREFRAME) "M | W" else "O | M",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Top-Left Telemetry & Runtime HUD
        Surface(
            color = palette.panelBg.copy(alpha = 0.82f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val fpsColor = when {
                    uiState.telemetry.fps >= 50 -> palette.axisY
                    uiState.telemetry.fps >= 28 -> palette.warning
                    else -> palette.axisX
                }
                Text(
                    text = "${uiState.telemetry.fps} FPS",
                    style = MaterialTheme.typography.labelSmall,
                    color = fpsColor
                )
                Text(
                    text = "DC ${uiState.telemetry.drawCalls}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
                Text(
                    text = "TRI ${uiState.telemetry.triangles}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
                Text(
                    text = "r${uiState.threeRevision}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent
                )
            }
        }

        // Top-Right Viewport Quick Overlays
        Surface(
            color = palette.panelBg.copy(alpha = 0.82f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    IconButton(onClick = { cameraMenuExpanded = true }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Default.Videocam,
                            contentDescription = "Camera Presets",
                            tint = if (uiState.cameraProjection == CameraProjection.ORTHOGRAPHIC) palette.accent else palette.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(expanded = cameraMenuExpanded, onDismissRequest = { cameraMenuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Toggle ${if (uiState.cameraProjection == CameraProjection.PERSPECTIVE) "Orthographic" else "Perspective"}") },
                            onClick = { cameraMenuExpanded = false; onToggleProjection() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (uiState.showOrientationGizmo) "Hide Orientation Gizmo" else "Show Orientation Gizmo") },
                            onClick = { cameraMenuExpanded = false; onToggleOrientationGizmo() }
                        )
                        DropdownMenuItem(text = { Text("Focus Selected") }, onClick = { cameraMenuExpanded = false; onFocusSelected() })
                        DropdownMenuItem(text = { Text("Isometric View (NE)") }, onClick = { cameraMenuExpanded = false; onCameraPreset("ISO_NE") })
                        DropdownMenuItem(text = { Text("Front View (+Z)") }, onClick = { cameraMenuExpanded = false; onCameraPreset("FRONT") })
                        DropdownMenuItem(text = { Text("Back View (-Z)") }, onClick = { cameraMenuExpanded = false; onCameraPreset("BACK") })
                        DropdownMenuItem(text = { Text("Right View (+X)") }, onClick = { cameraMenuExpanded = false; onCameraPreset("RIGHT") })
                        DropdownMenuItem(text = { Text("Left View (-X)") }, onClick = { cameraMenuExpanded = false; onCameraPreset("LEFT") })
                        DropdownMenuItem(text = { Text("Top View (+Y)") }, onClick = { cameraMenuExpanded = false; onCameraPreset("TOP") })
                        DropdownMenuItem(text = { Text("Bottom View (-Y)") }, onClick = { cameraMenuExpanded = false; onCameraPreset("BOTTOM") })
                        DropdownMenuItem(text = { Text("Reset Camera") }, onClick = { cameraMenuExpanded = false; onCameraPreset("RESET") })
                    }
                }
                IconButton(onClick = onToggleGrid, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Default.GridOn,
                        contentDescription = "Toggle Grid",
                        tint = if (uiState.showGrid) palette.accent else palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onToggleAxes, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Default.CenterFocusStrong,
                        contentDescription = "Toggle Axes",
                        tint = if (uiState.showAxes) palette.axisZ else palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onCaptureScreenshot, modifier = Modifier.size(40.dp).testTag("screenshot_button")) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Capture Screenshot", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(40.dp).testTag("fullscreen_button")) {
                    Icon(
                        if (uiState.isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = "Toggle Fullscreen",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Interactive 3D Viewport Orientation Gizmo (Orthogonal + Isometric Snapping & Drag Orbit)
        AnimatedVisibility(
            visible = uiState.showOrientationGizmo,
            enter = fadeIn() + scaleIn(initialScale = 0.88f),
            exit = fadeOut() + scaleOut(targetScale = 0.88f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 10.dp)
        ) {
            ViewportOrientationGizmo(
                orientation = uiState.cameraOrientation,
                projection = uiState.cameraProjection,
                activeViewLabel = uiState.activeCameraViewLabel,
                onSnapPreset = onCameraPreset,
                onToggleProjection = onToggleProjection,
                onOrbitDelta = onOrbitCameraDelta
            )
        }

        // Long-Press / Right-Click Viewport Context Menu
        Box(modifier = Modifier.align(Alignment.Center)) {
            DropdownMenu(
                expanded = uiState.showViewportContextMenu,
                onDismissRequest = onDismissContextMenu
            ) {
                DropdownMenuItem(text = { Text("Focus Selected Object") }, onClick = { onDismissContextMenu(); onFocusSelected() })
                DropdownMenuItem(
                    text = { Text(if (uiState.shadingMode == ShadingMode.WIREFRAME) "Shading: Material" else "Shading: Wireframe") },
                    onClick = {
                        onDismissContextMenu()
                        onSetShading(if (uiState.shadingMode == ShadingMode.WIREFRAME) ShadingMode.MATERIAL else ShadingMode.WIREFRAME)
                    }
                )
                DropdownMenuItem(text = { Text("Capture Screenshot") }, onClick = { onDismissContextMenu(); onCaptureScreenshot() })
                DropdownMenuItem(text = { Text("Reset Scene Overrides") }, onClick = { onDismissContextMenu(); onResetOverrides() })
                DropdownMenuItem(text = { Text("Reload Runtime") }, onClick = { onDismissContextMenu(); onReloadRuntime() })
            }
        }

        // Subtle Loading Indicator while Offline Runtime Initializes
        if (!uiState.harnessReady && uiState.contextLostMessage == null) {
            Surface(
                color = palette.panelBg.copy(alpha = 0.88f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = palette.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Loading ${runtimeProject.name}...",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textPrimary
                    )
                }
            }
        }

        // Graceful WebGL Context Loss Recovery Banner
        uiState.contextLostMessage?.let { msg ->
            Surface(
                color = palette.panelBg.copy(alpha = 0.95f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, palette.axisX),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = palette.axisX, modifier = Modifier.size(28.dp))
                    Text("WebGL Context Interrupted", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Button(
                        onClick = onReloadRuntime,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Recover WebGL Runtime")
                    }
                }
            }
        }
    }
}
