package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.DefaultImportMode
import com.example.core.DeviceMemorySnapshot
import com.example.core.ExportFormatOption
import com.example.core.PhysicsEngineMode
import com.example.core.RenderingPreset
import com.example.core.StudioSettings
import com.example.core.StudioThemeMode
import com.example.core.ViewportNavMode
import com.example.storage.FileManager
import com.example.storage.LibraryPackageEntity
import com.example.storage.ProjectBackupEntity
import com.example.storage.StorageUsageStats
import com.example.ui.theme.LocalStudioPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: StudioSettings,
    storageUsage: StorageUsageStats,
    memorySnapshot: DeviceMemorySnapshot?,
    libraryPackages: List<LibraryPackageEntity>,
    backups: List<ProjectBackupEntity>,
    onBack: () -> Unit,
    onApplyPreset: (RenderingPreset) -> Unit,
    onUpdateCustomRendering: (Float?, Int?, Boolean?, Boolean?, String?) -> Unit,
    onUpdateTheme: (StudioThemeMode) -> Unit,
    onUpdateCompactMode: (Boolean) -> Unit,
    onUpdateNavMode: (ViewportNavMode) -> Unit,
    onUpdateToolbarBottom: (Boolean) -> Unit,
    onUpdateImportMode: (DefaultImportMode) -> Unit,
    onUpdateAutoBackup: (Boolean) -> Unit,
    onUpdateDefaultThreeVersion: (String) -> Unit,
    onUpdatePhysicsEngine: (PhysicsEngineMode) -> Unit,
    onUpdateDefaultExportFormat: (ExportFormatOption) -> Unit,
    onClearCache: () -> Unit,
    onRestoreBackup: (ProjectBackupEntity) -> Unit,
    onDeleteBackup: (ProjectBackupEntity) -> Unit
) {
    val palette = LocalStudioPalette.current
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.viewportBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Surface(color = palette.panelBg, border = BorderStroke(1.dp, palette.border), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                }
                Text("Studio Settings", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Rendering & Performance
            item {
                SettingsCard("RENDERING & MOBILE GPU PERFORMANCE") {
                    memorySnapshot?.let { mem ->
                        Text(
                            "Hardware Acceleration: Enabled • RAM: ${mem.availableRamMb} MB free / ${mem.totalRamMb} MB • Recommended: ${mem.recommendedPreset.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.axisY
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RenderingPreset.entries.forEach { preset ->
                            SelectablePill(preset.label, settings.renderingPreset == preset) { onApplyPreset(preset) }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Resolution Scale (DPR Multiplier)", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                        Text("${(settings.resolutionScale * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                    }
                    Slider(
                        value = settings.resolutionScale,
                        onValueChange = { onUpdateCustomRendering(it, null, null, null, null) },
                        valueRange = 0.5f..1.5f,
                        colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                    )
                    Text("FPS Cap", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(30, 45, 60, 120).forEach { fps ->
                            SelectablePill("$fps FPS", settings.fpsLimit == fps) { onUpdateCustomRendering(null, fps, null, null, null) }
                        }
                    }
                    SettingsToggleRow("Antialiasing", settings.antialiasing) { onUpdateCustomRendering(null, null, it, null, null) }
                    SettingsToggleRow("Real-time Shadows", settings.shadowsEnabled) { onUpdateCustomRendering(null, null, null, it, null) }
                    Text("Texture Quality", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Low (512px)", "Medium (1024px)", "High (2048px)").forEach { q ->
                            SelectablePill(q, settings.textureQuality == q) { onUpdateCustomRendering(null, null, null, null, q) }
                        }
                    }
                }
            }

            // 1b. Offline Physics Engine
            item {
                SettingsCard("OFFLINE PHYSICS SIMULATION ENGINE") {
                    Text(
                        "Select which bundled physics solver powers the Physics Sandbox and runtime physics preference. Auto uses Rapier 3D (WASM) with automatic Cannon-es (JS) fallback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PhysicsEngineMode.entries.forEach { mode ->
                            SelectablePill(
                                label = mode.label,
                                selected = settings.physicsEngineMode == mode,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("physics_engine_pill_${mode.jsValue}")
                            ) {
                                onUpdatePhysicsEngine(mode)
                            }
                        }
                    }
                }
            }

            // 1b. Offline Physics Engine
            item {
                SettingsCard("OFFLINE PHYSICS SIMULATION ENGINE") {
                    Text(
                        "Select which bundled physics solver powers the Physics Sandbox and runtime physics preference. Auto uses Rapier 3D (WASM) with automatic Cannon-es (JS) fallback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PhysicsEngineMode.entries.forEach { mode ->
                            SelectablePill(
                                label = mode.label,
                                selected = settings.physicsEngineMode == mode,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("physics_engine_pill_${mode.jsValue}")
                            ) {
                                onUpdatePhysicsEngine(mode)
                            }
                        }
                    }
                }
            }

            // 2. Interface & Controls
            item {
                SettingsCard("INTERFACE & VIEWPORT CONTROLS") {
                    Text("Studio Theme", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioThemeMode.entries.forEach { mode ->
                            SelectablePill(mode.label, settings.themeMode == mode) { onUpdateTheme(mode) }
                        }
                    }
                    Text("Viewport Touch Navigation Mode", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ViewportNavMode.entries.forEach { nav ->
                            SelectablePill(nav.label, settings.navigationMode == nav, Modifier.fillMaxWidth()) { onUpdateNavMode(nav) }
                        }
                    }
                    SettingsToggleRow("Compact Panel Density", settings.compactMode, onUpdateCompactMode)
                    SettingsToggleRow("Mobile Floating Toolbar at Bottom", settings.toolbarAtBottom, onUpdateToolbarBottom)
                }
            }

            // 3. Project Import, Export & Backups
            item {
                SettingsCard("PROJECT WORKFLOW & IMPORT STORAGE") {
                    Text("Default Folder Import Behavior", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DefaultImportMode.entries.forEach { mode ->
                            SelectablePill(mode.label, settings.defaultImportMode == mode, Modifier.fillMaxWidth()) { onUpdateImportMode(mode) }
                        }
                    }
                    SettingsToggleRow("Automatic Background Project Backups", settings.autoBackupEnabled, onUpdateAutoBackup)
                    Text("Default Offline Three.js Version", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        libraryPackages.forEach { pkg ->
                            SelectablePill(pkg.displayName, settings.defaultThreeVersion == pkg.versionId) {
                                onUpdateDefaultThreeVersion(pkg.versionId)
                            }
                        }
                    }
                    Text("Default Export Format", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExportFormatOption.entries.forEach { fmt ->
                            SelectablePill(fmt.label, settings.defaultExportFormat == fmt) { onUpdateDefaultExportFormat(fmt) }
                        }
                    }
                }
            }

            // 4. Storage Usage & Cache Management
            item {
                SettingsCard("OFFLINE STORAGE & CACHE") {
                    StorageStatRow("Managed Projects", FileManager.formatBytes(storageUsage.projectsBytes))
                    StorageStatRow("Custom Libraries", FileManager.formatBytes(storageUsage.librariesBytes))
                    StorageStatRow("Project Backups", FileManager.formatBytes(storageUsage.backupsBytes))
                    StorageStatRow("Thumbnails & Temp Cache", FileManager.formatBytes(storageUsage.cacheBytes))
                    HorizontalDivider(color = palette.border)
                    StorageStatRow("Total App Storage", FileManager.formatBytes(storageUsage.totalBytes))
                    Button(
                        onClick = onClearCache,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        modifier = Modifier.fillMaxWidth().testTag("clear_cache_btn")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Temporary Cache")
                    }
                }
            }

            // 5. Local Backups List
            if (backups.isNotEmpty()) {
                item {
                    Text("LOCAL BACKUP ARCHIVES (${backups.size})", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                }
                items(backups, key = { it.id }) { backup ->
                    Surface(
                        color = palette.panelBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(backup.projectName, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                Text("${backup.label} • ${FileManager.formatBytes(backup.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                            OutlinedButton(onClick = { onRestoreBackup(backup) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                                Icon(Icons.Default.Restore, contentDescription = "Restore Backup", modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Restore", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = { onDeleteBackup(backup) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Backup", tint = palette.axisX, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    val palette = LocalStudioPalette.current
    Surface(
        color = palette.panelBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = palette.accent)
            content()
        }
    }
}

@Composable
private fun SelectablePill(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalStudioPalette.current
    Surface(
        color = if (selected) palette.accentSoft else palette.wellBg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) palette.accent else palette.textPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalStudioPalette.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StorageStatRow(label: String, value: String) {
    val palette = LocalStudioPalette.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        Text(value, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
    }
}
