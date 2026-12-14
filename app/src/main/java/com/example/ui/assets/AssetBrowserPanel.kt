package com.example.ui.assets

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.storage.AssetCategory
import com.example.storage.AssetFileItem
import com.example.storage.FileManager
import com.example.ui.theme.LocalStudioPalette
import java.io.File

@Composable
fun AssetBrowserPanel(
    currentFolder: String,
    items: List<AssetFileItem>,
    searchQuery: String,
    canReplaceFiles: Boolean,
    onNavigateFolder: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onPreviewAsset: (AssetFileItem) -> Unit,
    onReplaceAsset: (AssetFileItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val filtered = remember(items, searchQuery) {
        if (searchQuery.isBlank()) items
        else items.filter { it.name.contains(searchQuery, true) || it.extension.contains(searchQuery, true) }
    }

    Column(modifier = modifier.fillMaxSize().background(palette.panelBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (currentFolder.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val parent = currentFolder.substringBeforeLast('/', "")
                        onNavigateFolder(parent)
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Parent Folder", tint = palette.accent, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = "/${currentFolder.ifEmpty { "root" }}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.45f)
            )
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Filter assets...", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(14.dp)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelSmall,
                modifier = Modifier.weight(0.55f)
            )
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No assets in this folder.", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.relativePath }) { asset ->
                    Surface(
                        color = palette.wellBg,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (asset.isDirectory) onNavigateFolder(asset.relativePath)
                                else onPreviewAsset(asset)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.elevatedBg),
                                contentAlignment = Alignment.Center
                            ) {
                                if (asset.category == AssetCategory.TEXTURE && (asset.localFilePath != null || asset.contentUri != null)) {
                                    AsyncImage(
                                        model = asset.localFilePath?.let { File(it) } ?: asset.contentUri,
                                        contentDescription = asset.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = iconForCategory(asset.category),
                                        contentDescription = asset.category.name,
                                        tint = when (asset.category) {
                                            AssetCategory.FOLDER -> palette.accent
                                            AssetCategory.MODEL_3D -> palette.axisZ
                                            AssetCategory.SHADER -> palette.warning
                                            AssetCategory.SCRIPT -> palette.axisY
                                            else -> palette.textSecondary
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(asset.name, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (asset.isDirectory) "Folder" else "${asset.extension.uppercase()} • ${FileManager.formatBytes(asset.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted
                                )
                            }
                            if (!asset.isDirectory && canReplaceFiles) {
                                OutlinedButton(
                                    onClick = { onReplaceAsset(asset) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = "Replace Asset", modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Replace", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun iconForCategory(category: AssetCategory): ImageVector = when (category) {
    AssetCategory.FOLDER -> Icons.Default.Folder
    AssetCategory.MODEL_3D -> Icons.Default.ViewInAr
    AssetCategory.TEXTURE -> Icons.Default.Image
    AssetCategory.HDR_ENV -> Icons.Default.Landscape
    AssetCategory.AUDIO -> Icons.Default.AudioFile
    AssetCategory.SCRIPT -> Icons.Default.Code
    AssetCategory.HTML_CSS -> Icons.Default.Code
    AssetCategory.SHADER -> Icons.Default.AutoAwesome
    AssetCategory.JSON_DATA -> Icons.Default.DataObject
    AssetCategory.OTHER -> Icons.Default.InsertDriveFile
}
