package com.example.ui.console

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.DeviceMemorySnapshot
import com.example.core.RenderingPreset
import com.example.runtime.ConsoleEntry
import com.example.runtime.ConsoleLevel
import com.example.runtime.GpuCapabilities
import com.example.runtime.TelemetryStats
import com.example.ui.theme.LocalStudioPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConsolePanel(
    logs: List<ConsoleEntry>,
    filterLevel: ConsoleLevel?,
    searchQuery: String,
    onFilterChange: (ConsoleLevel?) -> Unit,
    onSearchChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    val filtered = remember(logs, filterLevel, searchQuery) {
        logs.filter { entry ->
            (filterLevel == null || entry.level == filterLevel) &&
                (searchQuery.isBlank() || entry.message.contains(searchQuery, true) || entry.source.contains(searchQuery, true))
        }.reversed()
    }

    Column(modifier = modifier.fillMaxSize().background(palette.panelBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChipSmall("All", filterLevel == null, palette.textPrimary) { onFilterChange(null) }
            FilterChipSmall("Err", filterLevel == ConsoleLevel.ERROR, palette.axisX) { onFilterChange(ConsoleLevel.ERROR) }
            FilterChipSmall("Warn", filterLevel == ConsoleLevel.WARN, palette.warning) { onFilterChange(ConsoleLevel.WARN) }
            FilterChipSmall("Info", filterLevel == ConsoleLevel.INFO, palette.axisZ) { onFilterChange(ConsoleLevel.INFO) }
            Spacer(Modifier.width(4.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search logs...", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(14.dp)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelSmall,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Console", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No runtime console messages.", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { entry ->
                    val badgeColor = when (entry.level) {
                        ConsoleLevel.ERROR -> palette.axisX
                        ConsoleLevel.WARN -> palette.warning
                        ConsoleLevel.INFO -> palette.axisZ
                        ConsoleLevel.LOG -> palette.textSecondary
                    }
                    Surface(
                        color = palette.wellBg,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, if (entry.level == ConsoleLevel.ERROR) palette.axisX.copy(alpha = 0.5f) else palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(entry.level.name, style = MaterialTheme.typography.labelSmall, color = badgeColor)
                                Text(timeFmt.format(Date(entry.timestampMs)), style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                if (entry.source.isNotBlank()) {
                                    Text(entry.source, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, maxLines = 1)
                                }
                            }
                            Text(entry.message, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                            if (entry.stack.isNotBlank()) {
                                Text(entry.stack.take(360), style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebuggerTelemetryPanel(
    telemetry: TelemetryStats,
    gpuInfo: GpuCapabilities,
    memorySnapshot: DeviceMemorySnapshot?,
    activePreset: RenderingPreset,
    onApplyPreset: (RenderingPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    LazyColumn(
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxSize().background(palette.panelBg)
    ) {
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile("FPS", "${telemetry.fps}", if (telemetry.fps >= 45) palette.axisY else palette.warning)
                MetricTile("Draw Calls", "${telemetry.drawCalls}", palette.accent)
                MetricTile("Triangles", "${telemetry.triangles}", palette.axisZ)
                MetricTile("Geometries", "${telemetry.geometries}", palette.textPrimary)
                MetricTile("Textures", "${telemetry.textures}", palette.textPrimary)
                MetricTile("JS Heap", if (telemetry.memoryMb > 0) "${telemetry.memoryMb} MB" else "N/A", palette.textSecondary)
                memorySnapshot?.let {
                    MetricTile("Device RAM", "${it.availableRamMb}/${it.totalRamMb} MB", if (it.isLowMemory) palette.axisX else palette.axisY)
                }
            }
        }
        item {
            Surface(
                color = palette.wellBg,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("GPU & WEBGL CAPABILITIES", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                    Text("Renderer: ${gpuInfo.renderer}", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                    Text("API: ${gpuInfo.webglVersion} • Max Texture: ${gpuInfo.maxTextureSize}px • Anisotropy: ${gpuInfo.maxAnisotropy}x", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
            }
        }
        item {
            Text("QUICK PERFORMANCE PRESET", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                RenderingPreset.entries.filter { it != RenderingPreset.CUSTOM }.forEach { preset ->
                    val selected = preset == activePreset
                    Surface(
                        color = if (selected) palette.accentSoft else palette.wellBg,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                        modifier = Modifier.clickable { onApplyPreset(preset) }
                    ) {
                        Text(
                            text = "${preset.label} (${preset.fpsLimit}fps)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) palette.accent else palette.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipSmall(label: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    val palette = LocalStudioPalette.current
    Surface(
        color = if (selected) color.copy(alpha = 0.2f) else palette.wellBg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (selected) color else palette.border),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) color else palette.textSecondary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
    }
}

@Composable
private fun MetricTile(label: String, value: String, valueColor: Color) {
    val palette = LocalStudioPalette.current
    Surface(
        color = palette.wellBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
            Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor)
        }
    }
}
