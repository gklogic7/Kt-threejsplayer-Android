package com.example.ui.explorer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.runtime.SceneNode
import com.example.storage.FileManager
import com.example.storage.LibraryPackageEntity
import com.example.storage.ProjectEntity
import com.example.ui.theme.LocalStudioPalette

@Composable
fun ExplorerPanel(
    project: ProjectEntity,
    nodes: List<SceneNode>,
    selectedUuid: String?,
    libraryPackages: List<LibraryPackageEntity>,
    onSelectNode: (String) -> Unit,
    onToggleNodeVisibility: (SceneNode) -> Unit,
    onSwitchThreeVersion: (String) -> Unit,
    onRunDependencyReport: () -> Unit,
    onBackupNow: () -> Unit,
    onReloadRuntime: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Hierarchy, 1 = Project
    var search by remember { mutableStateOf("") }

    val filteredNodes = remember(nodes, search) {
        if (search.isBlank()) nodes
        else nodes.filter { it.name.contains(search, true) || it.type.contains(search, true) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.panelBg)
    ) {
        // Tab switcher header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.elevatedBg)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PanelTabChip(
                label = "Hierarchy (${nodes.size})",
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                modifier = Modifier.weight(1f)
            )
            PanelTabChip(
                label = "Project",
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider(color = palette.border)

        if (activeTab == 0) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter scene objects...", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Filter Hierarchy", modifier = Modifier.size(16.dp)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            )
            if (filteredNodes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (nodes.isEmpty()) "Waiting for Three.js scene graph..." else "No matching objects.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredNodes, key = { it.uuid }) { node ->
                        val isSelected = node.uuid == selectedUuid
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) palette.accentSoft else palette.panelBg)
                                .clickable { onSelectNode(node.uuid) }
                                .padding(start = (6 + (node.depth.coerceAtMost(6) * 12)).dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = iconForNodeType(node.type),
                                contentDescription = node.type,
                                tint = when {
                                    isSelected -> palette.accent
                                    node.type.contains("Light") -> palette.warning
                                    node.type.contains("Camera") -> palette.axisZ
                                    else -> palette.textSecondary
                                },
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = node.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) palette.accent else palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (node.modified) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(palette.accent)
                                        )
                                    }
                                }
                                Text(
                                    text = node.type,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = { onToggleNodeVisibility(node) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (node.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle Visibility",
                                    tint = if (node.visible) palette.textSecondary else palette.textMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Surface(
                        color = palette.wellBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(project.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                            Text("Entry: ${project.entryPoint}", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                            Text("Mode: ${project.storageMode} • Type: ${project.projectType}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            Text("Files: ${project.fileCount} • Size: ${FileManager.formatBytes(project.sizeBytes)}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        }
                    }
                }
                item {
                    Text("THREE.JS RUNTIME VERSION", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        libraryPackages.forEach { pkg ->
                            val active = pkg.versionId == project.threeVersionId
                            Surface(
                                color = if (active) palette.accentSoft else palette.wellBg,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { if (!active) onSwitchThreeVersion(pkg.versionId) }
                            ) {
                                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Extension, contentDescription = null, tint = if (active) palette.accent else palette.textSecondary, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(pkg.displayName, style = MaterialTheme.typography.bodySmall, color = if (active) palette.accent else palette.textPrimary)
                                }
                            }
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRunDependencyReport,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Extension, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dependency Report", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(onClick = onBackupNow, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create Local Backup", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(onClick = onReloadRuntime, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reload Runtime", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelTabChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalStudioPalette.current
    Surface(
        color = if (selected) palette.accentSoft else palette.panelBg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) palette.accent else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun iconForNodeType(type: String): ImageVector = when {
    type.contains("Light", true) -> Icons.Default.LightMode
    type.contains("Camera", true) -> Icons.Default.CameraAlt
    type.contains("Group", true) || type == "Scene" -> Icons.Default.Folder
    type.contains("Points", true) -> Icons.Default.BlurOn
    type.contains("Line", true) -> Icons.Default.ShowChart
    type.contains("Audio", true) -> Icons.Default.MusicNote
    type.contains("Skinned", true) || type.contains("Instanced", true) -> Icons.Default.AccountTree
    type.contains("Mesh", true) -> Icons.Default.Category
    else -> Icons.Default.Widgets
}
