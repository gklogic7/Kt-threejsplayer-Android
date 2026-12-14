package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.storage.FileManager
import com.example.storage.LibraryPackageEntity
import com.example.storage.ProjectEntity
import com.example.ui.StudioDestination
import com.example.ui.theme.LocalStudioPalette
import java.io.File

@Composable
fun ProjectHubScreen(
    projects: List<ProjectEntity>,
    libraryPackages: List<LibraryPackageEntity>,
    openTabsCount: Int,
    onOpenProject: (ProjectEntity) -> Unit,
    onResumeEditor: () -> Unit,
    onImportZip: () -> Unit,
    onOpenFolder: () -> Unit,
    onImportSingleFile: () -> Unit,
    onNavigate: (StudioDestination) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (ProjectEntity) -> Unit,
    onDeleteProject: (ProjectEntity) -> Unit,
    onBackupProject: (ProjectEntity) -> Unit,
    onRunDependencyReport: (ProjectEntity) -> Unit,
    onSelectEntryPoint: (ProjectEntity, String) -> Unit,
    onSelectThreeVersion: (ProjectEntity, String) -> Unit,
    onCloneTemplate: (String, String, String, String) -> Unit
) {
    val palette = LocalStudioPalette.current
    var searchQuery by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var infoTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ProjectEntity?>(null) }

    val filtered = remember(projects, searchQuery) {
        if (searchQuery.isBlank()) projects
        else projects.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true) ||
                it.projectType.contains(searchQuery, ignoreCase = true)
        }
    }

    val showcases = remember(filtered) { filtered.filter { it.storageMode == "TEMPLATE" } }
    val userProjects = remember(filtered) { filtered.filter { it.storageMode != "TEMPLATE" } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.viewportBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Studio Header Bar
        Surface(
            color = palette.panelBg,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_launcher_mark_1797217620606),
                    contentDescription = "Three.js Project Player Icon",
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Three.js Project Player",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(palette.axisY)
                        )
                        Text(
                            text = "100% OFFLINE • THREE.JS + REACT THREE FIBER",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (openTabsCount > 0) {
                    Button(
                        onClick = onResumeEditor,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("resume_editor_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Return to Viewport", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Editor ($openTabsCount)", style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                IconButton(
                    onClick = { onNavigate(StudioDestination.LIBRARY_MANAGER) },
                    modifier = Modifier.testTag("open_library_manager_button")
                ) {
                    Icon(Icons.Default.Extension, contentDescription = "Offline Library Manager", tint = palette.textPrimary)
                }
                IconButton(
                    onClick = { onNavigate(StudioDestination.DOCS) },
                    modifier = Modifier.testTag("open_docs_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Offline Three.js Documentation", tint = palette.textPrimary)
                }
                IconButton(
                    onClick = { onNavigate(StudioDestination.SETTINGS) },
                    modifier = Modifier.testTag("open_settings_button")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Studio Settings", tint = palette.textPrimary)
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 720.dp
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Quick Import Action Bar
                item {
                    Surface(
                        color = palette.panelBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "IMPORT OFFLINE THREE.JS PROJECT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = palette.axisY, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "Sandboxed SAF Runtime",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                            }
                            if (isWide) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    ImportActionTile(
                                        title = "Import ZIP Archive",
                                        subtitle = "Full HTML/JS/MJS project bundle",
                                        icon = Icons.Default.Archive,
                                        accent = palette.accent,
                                        testTag = "import_zip_button",
                                        onClick = onImportZip,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ImportActionTile(
                                        title = "Open Folder (SAF)",
                                        subtitle = "Copy to workspace or link in-place",
                                        icon = Icons.Default.FolderOpen,
                                        accent = palette.axisZ,
                                        testTag = "open_folder_button",
                                        onClick = onOpenFolder,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ImportActionTile(
                                        title = "Open File / 3D Model",
                                        subtitle = "HTML, JSX, TSX, JS, MJS, GLB, GLTF, OBJ, FBX",
                                        icon = Icons.Default.InsertDriveFile,
                                        accent = palette.axisY,
                                        testTag = "import_file_button",
                                        onClick = onImportSingleFile,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        ImportActionTile(
                                            title = "Import ZIP",
                                            subtitle = "HTML/JS bundle",
                                            icon = Icons.Default.Archive,
                                            accent = palette.accent,
                                            testTag = "import_zip_button",
                                            onClick = onImportZip,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ImportActionTile(
                                            title = "Open Folder",
                                            subtitle = "SAF Copy / Link",
                                            icon = Icons.Default.FolderOpen,
                                            accent = palette.axisZ,
                                            testTag = "open_folder_button",
                                            onClick = onOpenFolder,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    ImportActionTile(
                                        title = "Import File or 3D Asset",
                                        subtitle = "HTML, JSX, TSX, JS, MJS, JSON, GLB, GLTF, OBJ, FBX, STL",
                                        icon = Icons.Default.InsertDriveFile,
                                        accent = palette.axisY,
                                        testTag = "import_file_button",
                                        onClick = onImportSingleFile,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                // Search bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search projects, models, or templates...", style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Projects") },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("project_search_input")
                    )
                }

                // User Projects Section
                if (userProjects.isNotEmpty()) {
                    item {
                        Text(
                            text = "YOUR PROJECTS (${userProjects.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                    items(userProjects, key = { it.id }) { proj ->
                        ProjectRowCard(
                            project = proj,
                            onOpen = { onOpenProject(proj) },
                            onRename = { renameTarget = proj },
                            onDuplicate = { onDuplicateProject(proj) },
                            onInfo = { infoTarget = proj },
                            onDependencyReport = { onRunDependencyReport(proj) },
                            onBackup = { onBackupProject(proj) },
                            onDelete = { deleteTarget = proj }
                        )
                    }
                }

                // Built-in Offline Showcase Pack
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "OFFLINE SHOWCASE & STARTER PACK",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent
                        )
                        Text(
                            text = "Three.js ES Modules & React Three Fiber",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                    }
                }

                item {
                    if (isWide) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            showcases.chunked(2).forEach { rowItems ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    rowItems.forEach { proj ->
                                        ShowcaseProjectCard(
                                            project = proj,
                                            onOpen = { onOpenProject(proj) },
                                            onClone = {
                                                onCloneTemplate(
                                                    proj.rootPathOrUri,
                                                    "${proj.name} (Workspace)",
                                                    proj.description,
                                                    proj.templateThumbRes
                                                )
                                            },
                                            onReport = { onRunDependencyReport(proj) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(showcases, key = { it.id }) { proj ->
                                ShowcaseProjectCard(
                                    project = proj,
                                    onOpen = { onOpenProject(proj) },
                                    onClone = {
                                        onCloneTemplate(
                                            proj.rootPathOrUri,
                                            "${proj.name} (Workspace)",
                                            proj.description,
                                            proj.templateThumbRes
                                        )
                                    },
                                    onReport = { onRunDependencyReport(proj) },
                                    modifier = Modifier.width(276.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Rename Dialog
    renameTarget?.let { target ->
        var draft by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameProject(target.id, draft)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }

    // Project Info & Entry-Point / Three.js Version Dialog
    infoTarget?.let { target ->
        var entryDraft by remember(target.id) { mutableStateOf(target.entryPoint) }
        AlertDialog(
            onDismissRequest = { infoTarget = null },
            title = { Text(target.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Storage Mode: ${target.storageMode}", style = MaterialTheme.typography.bodySmall)
                    Text("Type: ${target.projectType} • Files: ${target.fileCount} • Size: ${FileManager.formatBytes(target.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    if (target.missingAssetsCount > 0) {
                        Text(
                            "Warning: ${target.missingAssetsCount} missing asset reference(s) detected.",
                            color = palette.warning,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedTextField(
                        value = entryDraft,
                        onValueChange = { entryDraft = it },
                        label = { Text("Entry Point Path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Three.js Runtime Version:", style = MaterialTheme.typography.labelMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        libraryPackages.forEach { pkg ->
                            val selected = pkg.versionId == target.threeVersionId
                            Surface(
                                color = if (selected) palette.accentSoft else palette.wellBg,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectThreeVersion(target, pkg.versionId)
                                        infoTarget = target.copy(threeVersionId = pkg.versionId)
                                    }
                            ) {
                                Text(
                                    text = "${pkg.displayName} (${pkg.sourceType})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) palette.accent else palette.textPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (entryDraft.isNotBlank() && entryDraft != target.entryPoint) {
                        onSelectEntryPoint(target, entryDraft.trim())
                    }
                    infoTarget = null
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { infoTarget = null }) { Text("Close") } }
        )
    }

    // Delete confirmation
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete '${target.name}'?") },
            text = {
                Text(
                    if (target.storageMode == "SAF_LINKED") {
                        "This removes the project link from Three.js Project Player without deleting files in your external folder."
                    } else {
                        "This permanently removes the copied workspace project files from the app."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(target)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.axisX)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ImportActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    Surface(
        color = palette.elevatedBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ShowcaseProjectCard(
    project: ProjectEntity,
    onOpen: () -> Unit,
    onClone: () -> Unit,
    onReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val isPhysicsCard = project.templateThumbRes == "physics"
    val thumbRes = when (project.templateThumbRes) {
        "r3f" -> R.drawable.img_template_r3f_1797219295533
        "pbr" -> R.drawable.img_template_pbr_1797217620198
        "shader" -> R.drawable.img_template_shader_1797217619890
        else -> R.drawable.img_template_anim_1797217621379
    }

    Surface(
        color = palette.panelBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = modifier
            .clickable(onClick = onOpen)
            .testTag("showcase_card_${project.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
            ) {
                if (isPhysicsCard) {
                    PhysicsSandboxThumbnail(modifier = Modifier.fillMaxSize())
                } else {
                    Image(
                        painter = painterResource(id = thumbRes),
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, palette.panelBg.copy(alpha = 0.92f)),
                                startY = 120f
                            )
                        )
                )
                if (isPhysicsCard) {
                    Surface(
                        color = palette.viewportBg.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "RAPIER / CANNON",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Surface(
                    color = palette.viewportBg.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = project.threeVersionId,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = project.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onOpen,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("launch_${project.id}")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Launch Project", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run 3D", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onClone,
                        border = BorderStroke(1.dp, palette.border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Clone to Workspace", modifier = Modifier.size(15.dp))
                    }
                    OutlinedButton(
                        onClick = onReport,
                        border = BorderStroke(1.dp, palette.border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Info, contentDescription = "Dependency Report", modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectRowCard(
    project: ProjectEntity,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onInfo: () -> Unit,
    onDependencyReport: () -> Unit,
    onBackup: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalStudioPalette.current
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = palette.panelBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("project_row_${project.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.elevatedBg)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (project.thumbnailPath.isNotBlank() && File(project.thumbnailPath).exists()) {
                    AsyncImage(
                        model = File(project.thumbnailPath),
                        contentDescription = project.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = palette.accent, modifier = Modifier.size(26.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(project.name, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${project.entryPoint} • ${project.fileCount} files • ${FileManager.formatBytes(project.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    BadgePill(text = project.storageMode, color = if (project.storageMode == "SAF_LINKED") palette.axisZ else palette.axisY)
                    BadgePill(text = project.threeVersionId, color = palette.accent)
                    if (project.missingAssetsCount > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = "Missing assets", tint = palette.warning, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("${project.missingAssetsCount} missing", style = MaterialTheme.typography.labelSmall, color = palette.warning)
                        }
                    }
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Project Actions", tint = palette.textSecondary)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Open in 3D Studio") }, leadingIcon = { Icon(Icons.Default.PlayArrow, null) }, onClick = { menuExpanded = false; onOpen() })
                    DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menuExpanded = false; onRename() })
                    DropdownMenuItem(text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) }, onClick = { menuExpanded = false; onDuplicate() })
                    DropdownMenuItem(text = { Text("Info, Entry Point & Version") }, leadingIcon = { Icon(Icons.Default.Info, null) }, onClick = { menuExpanded = false; onInfo() })
                    DropdownMenuItem(text = { Text("Dependency Report") }, leadingIcon = { Icon(Icons.Default.Extension, null) }, onClick = { menuExpanded = false; onDependencyReport() })
                    DropdownMenuItem(text = { Text("Backup Now") }, leadingIcon = { Icon(Icons.Default.Backup, null) }, onClick = { menuExpanded = false; onBackup() })
                    DropdownMenuItem(text = { Text("Delete", color = palette.axisX) }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = palette.axisX) }, onClick = { menuExpanded = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun PhysicsSandboxThumbnail(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Deep Blender Slate backdrop
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF28303D), Color(0xFF161A22)),
                center = Offset(w * 0.56f, h * 0.42f),
                radius = w * 0.85f
            )
        )

        // Perspective studio floor grid
        val horizonY = h * 0.58f
        for (i in 0..5) {
            val t = i / 5f
            val y = horizonY + (h - horizonY) * (t * t)
            drawLine(
                color = Color(0xFF3E4A5E).copy(alpha = 0.45f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.2f
            )
        }
        for (i in -4..4) {
            val topX = w * 0.5f + i * (w * 0.08f)
            val botX = w * 0.5f + i * (w * 0.24f)
            drawLine(
                color = Color(0xFF3E4A5E).copy(alpha = 0.35f),
                start = Offset(topX, horizonY),
                end = Offset(botX, h),
                strokeWidth = 1.2f
            )
        }

        // Dashed parabolic trajectory arc
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        drawArc(
            color = Color(0xFFF59E0B).copy(alpha = 0.72f),
            startAngle = 205f,
            sweepAngle = 115f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.48f, h * 0.62f),
            style = Stroke(width = 3f, pathEffect = dash)
        )

        // Stacked rigid-body blocks getting struck
        val blockW = w * 0.13f
        val blockH = h * 0.15f
        val baseY = h * 0.68f
        val blockColors = listOf(Color(0xFF3B82F6), Color(0xFF60A5FA), Color(0xFF22C55E), Color(0xFFE2E8F0))
        val positions = listOf(
            Triple(w * 0.54f, baseY - blockH, 0f),
            Triple(w * 0.69f, baseY - blockH, 4f),
            Triple(w * 0.61f, baseY - blockH * 2.08f, -11f),
            Triple(w * 0.75f, baseY - blockH * 2.18f, 18f)
        )
        positions.forEachIndexed { idx, (bx, by, deg) ->
            rotate(degrees = deg, pivot = Offset(bx + blockW / 2f, by + blockH / 2f)) {
                drawRoundRect(
                    color = blockColors[idx % blockColors.size],
                    topLeft = Offset(bx, by),
                    size = Size(blockW, blockH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
                    topLeft = Offset(bx, by),
                    size = Size(blockW, blockH),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = Stroke(width = 2f)
                )
            }
        }

        // Launched metallic amber collider sphere
        val sphereCenter = Offset(w * 0.34f, h * 0.43f)
        val sphereR = w * 0.105f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFDE68A), Color(0xFFF59E0B), Color(0xFFB45309)),
                center = Offset(sphereCenter.x - sphereR * 0.3f, sphereCenter.y - sphereR * 0.3f),
                radius = sphereR * 1.45f
            ),
            radius = sphereR,
            center = sphereCenter
        )

        // Impact ring accent
        val impactCenter = Offset(w * 0.56f, h * 0.44f)
        drawCircle(
            color = Color(0xFFF59E0B).copy(alpha = 0.45f),
            radius = w * 0.08f,
            center = impactCenter,
            style = Stroke(width = 2.5f)
        )
    }
}

@Composable
private fun PhysicsSandboxThumbnail(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Deep Blender Slate backdrop
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF28303D), Color(0xFF161A22)),
                center = Offset(w * 0.56f, h * 0.42f),
                radius = w * 0.85f
            )
        )

        // Perspective studio floor grid
        val horizonY = h * 0.58f
        for (i in 0..5) {
            val t = i / 5f
            val y = horizonY + (h - horizonY) * (t * t)
            drawLine(
                color = Color(0xFF3E4A5E).copy(alpha = 0.45f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.2f
            )
        }
        for (i in -4..4) {
            val topX = w * 0.5f + i * (w * 0.08f)
            val botX = w * 0.5f + i * (w * 0.24f)
            drawLine(
                color = Color(0xFF3E4A5E).copy(alpha = 0.35f),
                start = Offset(topX, horizonY),
                end = Offset(botX, h),
                strokeWidth = 1.2f
            )
        }

        // Dashed parabolic trajectory arc
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        drawArc(
            color = Color(0xFFF59E0B).copy(alpha = 0.72f),
            startAngle = 205f,
            sweepAngle = 115f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.48f, h * 0.62f),
            style = Stroke(width = 3f, pathEffect = dash)
        )

        // Stacked rigid-body blocks getting struck
        val blockW = w * 0.13f
        val blockH = h * 0.15f
        val baseY = h * 0.68f
        val blockColors = listOf(Color(0xFF3B82F6), Color(0xFF60A5FA), Color(0xFF22C55E), Color(0xFFE2E8F0))
        val positions = listOf(
            Triple(w * 0.54f, baseY - blockH, 0f),
            Triple(w * 0.69f, baseY - blockH, 4f),
            Triple(w * 0.61f, baseY - blockH * 2.08f, -11f),
            Triple(w * 0.75f, baseY - blockH * 2.18f, 18f)
        )
        positions.forEachIndexed { idx, (bx, by, deg) ->
            rotate(degrees = deg, pivot = Offset(bx + blockW / 2f, by + blockH / 2f)) {
                drawRoundRect(
                    color = blockColors[idx % blockColors.size],
                    topLeft = Offset(bx, by),
                    size = Size(blockW, blockH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
                    topLeft = Offset(bx, by),
                    size = Size(blockW, blockH),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = Stroke(width = 2f)
                )
            }
        }

        // Launched metallic amber collider sphere
        val sphereCenter = Offset(w * 0.34f, h * 0.43f)
        val sphereR = w * 0.105f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFDE68A), Color(0xFFF59E0B), Color(0xFFB45309)),
                center = Offset(sphereCenter.x - sphereR * 0.3f, sphereCenter.y - sphereR * 0.3f),
                radius = sphereR * 1.45f
            ),
            radius = sphereR,
            center = sphereCenter
        )

        // Impact ring accent
        val impactCenter = Offset(w * 0.56f, h * 0.44f)
        drawCircle(
            color = Color(0xFFF59E0B).copy(alpha = 0.45f),
            radius = w * 0.08f,
            center = impactCenter,
            style = Stroke(width = 2.5f)
        )
    }
}

@Composable
private fun BadgePill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
