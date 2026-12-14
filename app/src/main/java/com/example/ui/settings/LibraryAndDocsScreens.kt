package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.storage.FileManager
import com.example.storage.LibraryPackageEntity
import com.example.ui.theme.LocalStudioPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryManagerScreen(
    packages: List<LibraryPackageEntity>,
    defaultVersionId: String,
    onBack: () -> Unit,
    onImportCustomLibraryZip: () -> Unit,
    onSetDefaultVersion: (String) -> Unit,
    onDeleteCustomPackage: (LibraryPackageEntity) -> Unit
) {
    val palette = LocalStudioPalette.current
    BackHandler(onBack = onBack)

    val bundledModules = listOf(
        "Core: three.module.js & three.core.js",
        "Controls: Orbit, Map, Trackball, Transform, Drag",
        "Loaders: GLTF, OBJ, FBX, STL, PLY, Collada, SVG, Font",
        "Textures: RGBE (HDR), EXR, KTX2, DRACO",
        "PostFX: EffectComposer, RenderPass, UnrealBloom, SSAO, Outline, ShaderPass, OutputPass",
        "Renderers: WebGL2, CSS2DRenderer, CSS3DRenderer",
        "Exporters: GLTFExporter (GLB/GLTF), OBJExporter, STLExporter",
        "Decoders: Draco WASM/JS, Basis/KTX2 WASM/JS, Meshopt, fflate ZIP",
        "React Three.js: React 18.3, ReactDOM, @react-three/fiber 8.17, @react-three/drei (Offline), Sucrase JSX/TSX Compiler",
        "Physics Engines: Cannon-es 0.20 (Pure JS) & Rapier 3D 0.14 (WASM — Auto / Settings Toggle)"
    )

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
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                }
                Text("Offline Library Repository", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, modifier = Modifier.weight(1f))
                Button(
                    onClick = onImportCustomLibraryZip,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("import_library_zip_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import Package", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Surface(
                    color = palette.panelBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("LOCAL BUNDLED MODULES & DECODERS (ZERO CDN REQUIRED)", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        bundledModules.forEach { mod ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = palette.axisY, modifier = Modifier.size(14.dp))
                                Text(mod, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                            }
                        }
                    }
                }
            }

            item {
                Text("INSTALLED THREE.JS VERSIONS (${packages.size})", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }

            items(packages, key = { it.versionId }) { pkg ->
                val isDefault = pkg.versionId == defaultVersionId
                Surface(
                    color = palette.panelBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isDefault) palette.accent else palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Extension, contentDescription = null, tint = palette.accent, modifier = Modifier.size(24.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(pkg.displayName, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                            Text(
                                "${pkg.sourceType} • ${pkg.fileCount} files • ${FileManager.formatBytes(pkg.sizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                        if (!isDefault) {
                            Button(
                                onClick = { onSetDefaultVersion(pkg.versionId) },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.elevatedBg),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Set Default", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                            }
                        } else {
                            Text("DEFAULT", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        }
                        if (pkg.sourceType != "BUNDLED") {
                            IconButton(onClick = { onDeleteCustomPackage(pkg) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove Package", tint = palette.axisX)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class DocArticle(val category: String, val title: String, val body: String)

@Composable
fun OfflineDocsScreen(onBack: () -> Unit) {
    val palette = LocalStudioPalette.current
    BackHandler(onBack = onBack)
    var search by remember { mutableStateOf("") }

    val articles = remember {
        listOf(
            DocArticle(
                "Offline ES Modules",
                "Automatic Import Map & CDN Rewriting",
                "Import Three.js normally using `import * as THREE from 'three'` and `import { OrbitControls } from 'three/addons/controls/OrbitControls.js'`. Existing projects referencing unpkg, jsdelivr, or esm.sh Three.js or React URLs are automatically rewritten at runtime to the bundled offline repository—no internet required."
            ),
            DocArticle(
                "React Three Fiber (R3F)",
                "Running React Three.js, JSX/TSX & Vite Builds Offline",
                "Import complete React Three Fiber ZIPs, folders, Vite `dist/` builds, or standalone `.jsx`/`.tsx` component files! Bundled offline packages include `react` (18.3), `react-dom/client`, `@react-three/fiber` (8.17), `@react-three/drei` (OrbitControls, Environment, Float, Sparkles, Stars, ContactShadows, Stage, Center, RoundedBox, useGLTF, useTexture, useAnimations), and an offline Sucrase JSX/TSX compiler. Every R3F `<Canvas>` automatically connects to the native Scene Hierarchy, Object/Material/Lighting Inspector, Animation Player, and GLB Exporter."
            ),
            DocArticle(
                "3D Loaders & Decoders",
                "Draco, KTX2 & Meshopt Offline Decoding",
                "The standalone model runner automatically detects binary GLB, glTF, OBJ (+MTL), FBX, STL, PLY, Collada DAE, and JSON scenes—even when selected without a file extension—and pre-configures DRACOLoader, KTX2Loader, and MeshoptDecoder. In custom projects, point DRACOLoader to `https://libs.threejsplayer.local/active/addons/libs/draco/gltf/` and KTX2Loader to `https://libs.threejsplayer.local/active/addons/libs/basis/`."
            ),
            DocArticle(
                "Offline Physics Engines",
                "Importing Cannon-es & Rapier 3D Locally",
                "Both `cannon-es` (pure JS) and `@dimforge/rapier3d-compat` (embedded WASM) are bundled globally in the offline import map and CDN rewriter. Import them directly via `import * as CANNON from 'cannon-es'` or `import RAPIER from '@dimforge/rapier3d-compat'`. Switch the default engine (`Auto`, `Rapier 3D`, or `Cannon-es`) anytime in Studio Settings."
            ),
            DocArticle(
                "Controls & Shortcuts",
                "Touch, Keyboard, Mouse & Gamepad",
                "Touch: 1-finger orbit, 2-finger pan, pinch zoom, tap select, double-tap focus, long-press context menu.\nExternal Keyboard: Space (Play/Pause), G (Move), R (Rotate), S (Scale), Q (Select), W (Wireframe), F (Focus Selected), Ctrl+Z / Ctrl+Shift+Z (Undo/Redo), Arrow Keys (Camera Nudge).\nGame Controller: Left stick orbits/pans camera."
            ),
            DocArticle(
                "Non-Destructive Inspection",
                "Original vs. Modified Scene Overrides",
                "All transform, material, texture, lighting, and environment edits made inside the Inspector stay isolated from your original project files. Use `Orig/Mod` split viewport mode to compare original vs. edited state in real time, or export a GLB/GLTF/JSON scene snapshot."
            ),
            DocArticle(
                "Offline Export",
                "Standalone Offline Bundle & Scene Export",
                "Export Original Project ZIP preserves your exact source tree. Standalone Offline Bundle ZIP includes your project plus the local Three.js runtime, addons, WASM decoders, and an offline_launcher.html so it runs offline anywhere. Scene Export uses GLTFExporter for binary GLB, GLTF, and Three.js JSON."
            ),
            DocArticle(
                "Security Sandbox",
                "Project Isolation Guarantee",
                "Imported projects run inside a virtual HTTPS origin (`https://project.threejsplayer.local/`) with `allowFileAccess=false`, `allowContentAccess=false`, strict path traversal blocking, and all external internet URLs blocked. Native communication passes exclusively through an allowlisted JSON message bridge."
            )
        )
    }

    val filtered = remember(search) {
        if (search.isBlank()) articles
        else articles.filter {
            it.title.contains(search, true) || it.body.contains(search, true) || it.category.contains(search, true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.viewportBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Surface(color = palette.panelBg, border = BorderStroke(1.dp, palette.border), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                }
                Text("Offline Three.js Documentation", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            }
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search offline guides, loaders, shortcuts...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(filtered) { doc ->
                Surface(
                    color = palette.panelBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(doc.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        Text(doc.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text(doc.body, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
            }
        }
    }
}
