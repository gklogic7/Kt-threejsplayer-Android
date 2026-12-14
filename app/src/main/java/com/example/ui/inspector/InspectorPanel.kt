package com.example.ui.inspector

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.runtime.EnvironmentDetails
import com.example.runtime.MaterialDetails
import com.example.runtime.ObjectDetails
import com.example.ui.InspectorTab
import com.example.ui.theme.LocalStudioPalette

private val studioSwatchHexes = listOf(
    "#ffffff", "#d98338", "#e89b3c", "#5b9bd5", "#5cc983",
    "#e05a5a", "#8f6be8", "#3b424d", "#1e2229", "#141619"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InspectorPanel(
    activeTab: InspectorTab,
    selectedObject: ObjectDetails?,
    environment: EnvironmentDetails,
    onSelectTab: (InspectorTab) -> Unit,
    onUpdateObject: (ObjectDetails) -> Unit,
    onUpdateMaterial: (String, MaterialDetails) -> Unit,
    onPickTextureSlot: (String) -> Unit,
    onUpdateLight: (String, String, Float, Boolean, Int) -> Unit,
    onAddLight: (String) -> Unit,
    onUpdateEnvironment: (EnvironmentDetails) -> Unit,
    onPickHdrEnv: (String) -> Unit,
    onFocusSelected: () -> Unit,
    onResetOverrides: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.panelBg)
    ) {
        // Inspector Tab Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.elevatedBg)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            InspectorTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Surface(
                    color = if (selected) palette.accentSoft else palette.panelBg,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectTab(tab) }
                        .testTag("inspector_tab_${tab.name.lowercase()}")
                ) {
                    Box(modifier = Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) palette.accent else palette.textSecondary
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = palette.border)

        LazyColumn(
            contentPadding = PaddingValues(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            when (activeTab) {
                InspectorTab.OBJECT -> {
                    if (selectedObject == null) {
                        item {
                            EmptyInspectorNotice("Tap any object in the 3D viewport or Scene Hierarchy to inspect and edit its transform.")
                        }
                    } else {
                        item {
                            InspectorSection("OBJECT IDENTITY") {
                                var nameDraft by remember(selectedObject.uuid, selectedObject.name) { mutableStateOf(selectedObject.name) }
                                OutlinedTextField(
                                    value = nameDraft,
                                    onValueChange = {
                                        nameDraft = it
                                        onUpdateObject(selectedObject.copy(name = it))
                                    },
                                    label = { Text("Name (${selectedObject.type})") },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(onClick = onFocusSelected, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Focus", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(onClick = onResetOverrides, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Reset All", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        item {
                            InspectorSection("POSITION") {
                                AxisSliderRow("X", selectedObject.posX, -10f..10f, palette.axisX) {
                                    onUpdateObject(selectedObject.copy(posX = it))
                                }
                                AxisSliderRow("Y", selectedObject.posY, -10f..10f, palette.axisY) {
                                    onUpdateObject(selectedObject.copy(posY = it))
                                }
                                AxisSliderRow("Z", selectedObject.posZ, -10f..10f, palette.axisZ) {
                                    onUpdateObject(selectedObject.copy(posZ = it))
                                }
                            }
                        }

                        item {
                            InspectorSection("ROTATION (DEG)") {
                                AxisSliderRow("X", selectedObject.rotX, -180f..180f, palette.axisX) {
                                    onUpdateObject(selectedObject.copy(rotX = it))
                                }
                                AxisSliderRow("Y", selectedObject.rotY, -180f..180f, palette.axisY) {
                                    onUpdateObject(selectedObject.copy(rotY = it))
                                }
                                AxisSliderRow("Z", selectedObject.rotZ, -180f..180f, palette.axisZ) {
                                    onUpdateObject(selectedObject.copy(rotZ = it))
                                }
                            }
                        }

                        item {
                            InspectorSection("SCALE") {
                                AxisSliderRow("X", selectedObject.scaleX, 0.1f..5f, palette.axisX) {
                                    onUpdateObject(selectedObject.copy(scaleX = it))
                                }
                                AxisSliderRow("Y", selectedObject.scaleY, 0.1f..5f, palette.axisY) {
                                    onUpdateObject(selectedObject.copy(scaleY = it))
                                }
                                AxisSliderRow("Z", selectedObject.scaleZ, 0.1f..5f, palette.axisZ) {
                                    onUpdateObject(selectedObject.copy(scaleZ = it))
                                }
                            }
                        }

                        item {
                            InspectorSection("RENDERING FLAGS") {
                                TogglePropertyRow("Visible", selectedObject.visible) {
                                    onUpdateObject(selectedObject.copy(visible = it))
                                }
                                TogglePropertyRow("Cast Shadow", selectedObject.castShadow) {
                                    onUpdateObject(selectedObject.copy(castShadow = it))
                                }
                                TogglePropertyRow("Receive Shadow", selectedObject.receiveShadow) {
                                    onUpdateObject(selectedObject.copy(receiveShadow = it))
                                }
                                TogglePropertyRow("Frustum Culled", selectedObject.frustumCulled) {
                                    onUpdateObject(selectedObject.copy(frustumCulled = it))
                                }
                                ValueSliderRow("Render Order", selectedObject.renderOrder.toFloat(), -10f..20f) {
                                    onUpdateObject(selectedObject.copy(renderOrder = it.toInt()))
                                }
                                Text(
                                    "Layers Mask: ${selectedObject.layersMask} • Non-destructive runtime override",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted
                                )
                            }
                        }
                    }
                }

                InspectorTab.MATERIAL -> {
                    val mat = selectedObject?.material
                    if (selectedObject == null || mat == null) {
                        item {
                            EmptyInspectorNotice("Select a Mesh object with a material (Standard, Physical, Basic, Phong, Lambert, or ShaderMaterial) to inspect.")
                        }
                    } else {
                        item {
                            InspectorSection("MATERIAL (${mat.type})") {
                                Text("Base Color (${mat.color})", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                ColorSwatchRow(selectedHex = mat.color) { hex ->
                                    onUpdateMaterial(selectedObject.uuid, mat.copy(color = hex))
                                }
                                ValueSliderRow("Roughness", mat.roughness, 0f..1f) {
                                    onUpdateMaterial(selectedObject.uuid, mat.copy(roughness = it))
                                }
                                ValueSliderRow("Metalness", mat.metalness, 0f..1f) {
                                    onUpdateMaterial(selectedObject.uuid, mat.copy(metalness = it))
                                }
                                ValueSliderRow("Opacity", mat.opacity, 0f..1f) {
                                    onUpdateMaterial(selectedObject.uuid, mat.copy(opacity = it, transparent = it < 0.99f || mat.transparent))
                                }
                                TogglePropertyRow("Transparent", mat.transparent) {
                                    onUpdateMaterial(selectedObject.uuid, mat.copy(transparent = it))
                                }
                                TogglePropertyRow("Wireframe", mat.wireframe) {
                                    onUpdateMaterial(selectedObject.uuid, mat.copy(wireframe = it))
                                }
                            }
                        }

                        item {
                            InspectorSection("EMISSIVE") {
                                ColorSwatchRow(selectedHex = mat.emissive) { hex ->
                                    onUpdateMaterial(selectedObject.uuid, mat.copy(emissive = hex))
                                }
                                ValueSliderRow("Emissive Intensity", mat.emissiveIntensity, 0f..4f) {
                                    onUpdateMaterial(selectedObject.uuid, mat.copy(emissiveIntensity = it))
                                }
                            }
                        }

                        item {
                            InspectorSection("TEXTURE MAPS (REPLACE VIA PICKER)") {
                                val slots = listOf(
                                    Triple("map", "Base Color Map", mat.hasMap),
                                    Triple("normalMap", "Normal Map", mat.hasNormalMap),
                                    Triple("aoMap", "AO Map", mat.hasAoMap),
                                    Triple("bumpMap", "Bump Map", mat.hasBumpMap),
                                    Triple("displacementMap", "Displacement Map", mat.hasDisplacementMap),
                                    Triple("envMap", "Environment Map", mat.hasEnvMap)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    slots.forEach { (slotKey, label, active) ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(palette.wellBg)
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                                                Text(
                                                    if (active) "Assigned" else "Empty",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (active) palette.axisY else palette.textMuted
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { onPickTextureSlot(slotKey) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Default.Image, contentDescription = "Replace $label", modifier = Modifier.size(14.dp))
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

                InspectorTab.LIGHTING -> {
                    // Selected Light Inspector if a Light node is selected
                    val light = selectedObject?.light
                    if (selectedObject != null && light != null) {
                        item {
                            InspectorSection("SELECTED LIGHT (${light.type})") {
                                ColorSwatchRow(selectedHex = light.color) { hex ->
                                    onUpdateLight(selectedObject.uuid, hex, light.intensity, light.castShadow, light.shadowMapSize)
                                }
                                ValueSliderRow("Intensity", light.intensity, 0f..20f) {
                                    onUpdateLight(selectedObject.uuid, light.color, it, light.castShadow, light.shadowMapSize)
                                }
                                TogglePropertyRow("Cast Shadow", light.castShadow) {
                                    onUpdateLight(selectedObject.uuid, light.color, light.intensity, it, light.shadowMapSize)
                                }
                                Text("Shadow Map Resolution: ${light.shadowMapSize}px", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(512, 1024, 2048).forEach { res ->
                                        val isCurrent = light.shadowMapSize == res
                                        Surface(
                                            color = if (isCurrent) palette.accentSoft else palette.wellBg,
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, if (isCurrent) palette.accent else palette.border),
                                            modifier = Modifier.clickable {
                                                onUpdateLight(selectedObject.uuid, light.color, light.intensity, light.castShadow, res)
                                            }
                                        ) {
                                            Text("${res}px", style = MaterialTheme.typography.labelSmall, color = if (isCurrent) palette.accent else palette.textPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Add Light Studio Strip
                    item {
                        InspectorSection("ADD STUDIO LIGHT") {
                            val lightTypes = listOf(
                                "AmbientLight" to "Ambient",
                                "DirectionalLight" to "Directional",
                                "PointLight" to "Point",
                                "SpotLight" to "Spot",
                                "HemisphereLight" to "Hemisphere",
                                "RectAreaLight" to "RectArea"
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                lightTypes.forEach { (type, label) ->
                                    OutlinedButton(
                                        onClick = { onAddLight(type) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add $label Light", modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(label, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    // Scene Environment & Fog Controls
                    item {
                        InspectorSection("ENVIRONMENT & FOG") {
                            Text("Background Color (${environment.backgroundColor})", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            ColorSwatchRow(selectedHex = environment.backgroundColor) { hex ->
                                onUpdateEnvironment(environment.copy(backgroundColor = hex))
                            }
                            ValueSliderRow("Environment Intensity", environment.environmentIntensity, 0f..3f) {
                                onUpdateEnvironment(environment.copy(environmentIntensity = it))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { onPickHdrEnv("hdr") },
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Landscape, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Load HDR", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { onPickHdrEnv("exr") },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Load EXR", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Fog Mode", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("NONE", "LINEAR", "EXP2").forEach { fogMode ->
                                    val selected = environment.fogType == fogMode
                                    Surface(
                                        color = if (selected) palette.accentSoft else palette.wellBg,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                                        modifier = Modifier.clickable { onUpdateEnvironment(environment.copy(fogType = fogMode)) }
                                    ) {
                                        Text(fogMode, style = MaterialTheme.typography.labelSmall, color = if (selected) palette.accent else palette.textPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                    }
                                }
                            }
                            if (environment.fogType == "LINEAR") {
                                ValueSliderRow("Fog Far", environment.fogFar, 5f..120f) {
                                    onUpdateEnvironment(environment.copy(fogFar = it))
                                }
                            } else if (environment.fogType == "EXP2") {
                                ValueSliderRow("Fog Density", environment.fogDensity, 0.005f..0.15f) {
                                    onUpdateEnvironment(environment.copy(fogDensity = it))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorSection(title: String, content: @Composable () -> Unit) {
    val palette = LocalStudioPalette.current
    Surface(
        color = palette.elevatedBg.copy(alpha = 0.65f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = palette.accent)
            content()
        }
    }
}

@Composable
private fun AxisSliderRow(axis: String, value: Float, range: ClosedFloatingPointRange<Float>, axisColor: Color, onChange: (Float) -> Unit) {
    val palette = LocalStudioPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(axisColor.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Text(axis, style = MaterialTheme.typography.labelSmall, color = axisColor)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = axisColor, activeTrackColor = axisColor),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
        )
        Text(
            text = String.format("%.2f", value),
            style = MaterialTheme.typography.labelSmall,
            color = palette.textPrimary,
            modifier = Modifier.width(46.dp)
        )
    }
}

@Composable
private fun ValueSliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val palette = LocalStudioPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            Text(String.format("%.2f", value), style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
        )
    }
}

@Composable
private fun TogglePropertyRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalStudioPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatchRow(selectedHex: String, onSelectHex: (String) -> Unit) {
    val palette = LocalStudioPalette.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        studioSwatchHexes.forEach { hex ->
            val parsed = remember(hex) { Color(android.graphics.Color.parseColor(hex)) }
            val isSelected = selectedHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(parsed)
                    .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) palette.accent else palette.border,
                        shape = CircleShape
                    )
                    .clickable { onSelectHex(hex) }
            )
        }
    }
}

@Composable
private fun EmptyInspectorNotice(message: String) {
    val palette = LocalStudioPalette.current
    Surface(
        color = palette.wellBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            modifier = Modifier.padding(14.dp)
        )
    }
}
