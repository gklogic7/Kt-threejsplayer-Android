package com.example.ui.viewport

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.runtime.CameraOrientation
import com.example.ui.CameraProjection
import com.example.ui.theme.LocalStudioPalette
import kotlin.math.hypot
import kotlin.math.sqrt

enum class GizmoAxisId { POS_X, NEG_X, POS_Y, NEG_Y, POS_Z, NEG_Z }

data class ProjectedGizmoAxis(
    val id: GizmoAxisId,
    val label: String,
    val preset: String,
    val oppositePreset: String,
    val isPositive: Boolean,
    val screenX: Float,
    val screenY: Float,
    val depthZ: Float,
    val radiusScale: Float
)

object OrientationGizmoMath {
    private data class AxisDef(
        val id: GizmoAxisId,
        val label: String,
        val preset: String,
        val oppositePreset: String,
        val isPositive: Boolean,
        val vx: Float,
        val vy: Float,
        val vz: Float
    )

    private val worldAxes = listOf(
        AxisDef(GizmoAxisId.POS_X, "X", "RIGHT", "LEFT", true, 1f, 0f, 0f),
        AxisDef(GizmoAxisId.NEG_X, "-X", "LEFT", "RIGHT", false, -1f, 0f, 0f),
        AxisDef(GizmoAxisId.POS_Y, "Y", "TOP", "BOTTOM", true, 0f, 1f, 0f),
        AxisDef(GizmoAxisId.NEG_Y, "-Y", "BOTTOM", "TOP", false, 0f, -1f, 0f),
        AxisDef(GizmoAxisId.POS_Z, "Z", "FRONT", "BACK", true, 0f, 0f, 1f),
        AxisDef(GizmoAxisId.NEG_Z, "-Z", "BACK", "FRONT", false, 0f, 0f, -1f)
    )

    /**
     * Rotates each world axis by the inverse (conjugate) camera quaternion into camera view space,
     * maps to 2D canvas coordinates, and sorts back-to-front by depthZ for painter's algorithm drawing.
     */
    fun projectAxes(
        orientation: CameraOrientation,
        centerX: Float,
        centerY: Float,
        armLength: Float
    ): List<ProjectedGizmoAxis> {
        val len = sqrt(
            orientation.qx * orientation.qx +
                orientation.qy * orientation.qy +
                orientation.qz * orientation.qz +
                orientation.qw * orientation.qw
        ).takeIf { it > 1e-6f } ?: 1f

        // Conjugate quaternion (inverse rotation: world -> camera space)
        val ix = -orientation.qx / len
        val iy = -orientation.qy / len
        val iz = -orientation.qz / len
        val iw = orientation.qw / len

        return worldAxes.map { axis ->
            val tx = 2f * (iy * axis.vz - iz * axis.vy)
            val ty = 2f * (iz * axis.vx - ix * axis.vz)
            val tz = 2f * (ix * axis.vy - iy * axis.vx)

            val rx = axis.vx + iw * tx + (iy * tz - iz * ty)
            val ry = axis.vy + iw * ty + (iz * tx - ix * tz)
            val rz = axis.vz + iw * tz + (ix * ty - iy * tx)

            // Canvas Y grows downward, Three.js camera Y grows upward
            val sx = centerX + rx * armLength
            val sy = centerY - ry * armLength
            val depthScale = (0.78f + 0.24f * ((rz + 1f) * 0.5f)).coerceIn(0.75f, 1.04f)

            ProjectedGizmoAxis(
                id = axis.id,
                label = axis.label,
                preset = axis.preset,
                oppositePreset = axis.oppositePreset,
                isPositive = axis.isPositive,
                screenX = sx,
                screenY = sy,
                depthZ = rz,
                radiusScale = depthScale
            )
        }.sortedBy { it.depthZ }
    }

    /**
     * Finds the front-most axis handle under [tapX]/[tapY].
     * If the tapped axis is already facing directly at the camera (depthZ > 0.94),
     * returns its opposite preset for quick Blender-style view flipping.
     */
    fun resolveTappedPreset(
        projectedBackToFront: List<ProjectedGizmoAxis>,
        tapX: Float,
        tapY: Float,
        hitRadiusPx: Float
    ): String? {
        for (i in projectedBackToFront.indices.reversed()) {
            val axis = projectedBackToFront[i]
            val dist = hypot(tapX - axis.screenX, tapY - axis.screenY)
            if (dist <= hitRadiusPx) {
                return if (axis.depthZ > 0.94f) axis.oppositePreset else axis.preset
            }
        }
        return null
    }
}

private val ISO_QUADRANTS = listOf("ISO_NE", "ISO_NW", "ISO_SW", "ISO_SE")

@Composable
fun ViewportOrientationGizmo(
    orientation: CameraOrientation,
    projection: CameraProjection,
    activeViewLabel: String?,
    onSnapPreset: (String) -> Unit,
    onToggleProjection: () -> Unit,
    onOrbitDelta: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val density = LocalDensity.current

    var isDragging by remember { mutableStateOf(false) }
    var isoIndex by remember { mutableIntStateOf(0) }

    val currentOrientation by rememberUpdatedState(orientation)
    val currentOnSnapPreset by rememberUpdatedState(onSnapPreset)
    val currentOnOrbitDelta by rememberUpdatedState(onOrbitDelta)

    val gizmoSizeDp = 104.dp
    val gizmoSizePx = with(density) { gizmoSizeDp.toPx() }
    val dragThresholdPx = with(density) { 8.dp.toPx() }
    val hitRadiusPx = with(density) { 21.dp.toPx() }

    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    val isIsoActive = activeViewLabel?.startsWith("Iso", ignoreCase = true) == true

    Column(
        modifier = modifier.testTag("viewport_orientation_gizmo"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // 3D Projected Interactive Axis Triad Orb
        Surface(
            color = Color.Transparent,
            shape = CircleShape,
            border = BorderStroke(
                width = if (isDragging) 1.5.dp else 1.dp,
                color = if (isDragging) palette.accent else palette.border.copy(alpha = 0.85f)
            ),
            modifier = Modifier
                .size(gizmoSizeDp)
                .semantics {
                    contentDescription = "Viewport Orientation Gizmo. Tap an axis to snap camera or drag to orbit."
                }
                .testTag("gizmo_orb")
        ) {
            Box(
                modifier = Modifier
                    .size(gizmoSizeDp)
                    .pointerInput(gizmoSizePx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val startPos = down.position
                            var movedBeyondTap = false
                            var lastPos = down.position

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val delta = change.positionChange()
                                val totalDist = hypot(
                                    change.position.x - startPos.x,
                                    change.position.y - startPos.y
                                )
                                if (totalDist >= dragThresholdPx) {
                                    movedBeyondTap = true
                                    isDragging = true
                                }
                                if (movedBeyondTap && (delta.x != 0f || delta.y != 0f)) {
                                    val sensitivity = 0.012f
                                    currentOnOrbitDelta(delta.x * sensitivity, delta.y * sensitivity)
                                    change.consume()
                                }
                                lastPos = change.position
                            }

                            isDragging = false
                            if (!movedBeyondTap) {
                                val center = gizmoSizePx * 0.5f
                                val armLen = gizmoSizePx * 0.34f
                                val projected = OrientationGizmoMath.projectAxes(
                                    orientation = currentOrientation,
                                    centerX = center,
                                    centerY = center,
                                    armLength = armLen
                                )
                                val preset = OrientationGizmoMath.resolveTappedPreset(
                                    projectedBackToFront = projected,
                                    tapX = lastPos.x,
                                    tapY = lastPos.y,
                                    hitRadiusPx = hitRadiusPx
                                )
                                if (preset != null) {
                                    currentOnSnapPreset(preset)
                                } else {
                                    val distFromCenter = hypot(lastPos.x - center, lastPos.y - center)
                                    if (distFromCenter <= armLen * 0.55f) {
                                        val isoPreset = ISO_QUADRANTS[isoIndex % ISO_QUADRANTS.size]
                                        isoIndex = (isoIndex + 1) % ISO_QUADRANTS.size
                                        currentOnSnapPreset(isoPreset)
                                    }
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.size(gizmoSizeDp)) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val outerRadius = size.minDimension * 0.49f
                    val armLength = size.minDimension * 0.34f
                    val baseHandleRadius = size.minDimension * 0.125f

                    // Atmospheric Blender-slate circular glass backdrop
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.elevatedBg.copy(alpha = if (isDragging) 0.90f else 0.78f),
                                palette.panelBg.copy(alpha = if (isDragging) 0.84f else 0.68f)
                            ),
                            center = Offset(cx, cy),
                            radius = outerRadius
                        ),
                        radius = outerRadius,
                        center = Offset(cx, cy)
                    )

                    // Subtle equatorial crosshair ring
                    drawCircle(
                        color = palette.border.copy(alpha = 0.45f),
                        radius = armLength,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.dp.toPx())
                    )

                    val projected = OrientationGizmoMath.projectAxes(
                        orientation = orientation,
                        centerX = cx,
                        centerY = cy,
                        armLength = armLength
                    )

                    // Draw back-to-front so foreground axes naturally occlude background axes
                    projected.forEach { axis ->
                        val axisColor = when (axis.id) {
                            GizmoAxisId.POS_X, GizmoAxisId.NEG_X -> palette.axisX
                            GizmoAxisId.POS_Y, GizmoAxisId.NEG_Y -> palette.axisY
                            GizmoAxisId.POS_Z, GizmoAxisId.NEG_Z -> palette.axisZ
                        }
                        val depthAlpha = (0.48f + 0.52f * ((axis.depthZ + 1f) * 0.5f)).coerceIn(0.45f, 1f)
                        val handleRadius = baseHandleRadius * axis.radiusScale * if (axis.isPositive) 1.0f else 0.84f

                        // Axis connecting stem from origin to handle
                        if (axis.isPositive || axis.depthZ > 0.15f) {
                            drawLine(
                                color = axisColor.copy(alpha = if (axis.isPositive) depthAlpha * 0.92f else depthAlpha * 0.45f),
                                start = Offset(cx, cy),
                                end = Offset(axis.screenX, axis.screenY),
                                strokeWidth = if (axis.isPositive) 2.4.dp.toPx() else 1.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Axis endpoint sphere/disc
                        if (axis.isPositive) {
                            drawCircle(
                                color = axisColor.copy(alpha = depthAlpha),
                                radius = handleRadius,
                                center = Offset(axis.screenX, axis.screenY)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.28f * depthAlpha),
                                radius = handleRadius,
                                center = Offset(axis.screenX, axis.screenY),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        } else {
                            drawCircle(
                                color = palette.wellBg.copy(alpha = 0.9f * depthAlpha),
                                radius = handleRadius,
                                center = Offset(axis.screenX, axis.screenY)
                            )
                            drawCircle(
                                color = axisColor.copy(alpha = 0.92f * depthAlpha),
                                radius = handleRadius,
                                center = Offset(axis.screenX, axis.screenY),
                                style = Stroke(width = 1.6.dp.toPx())
                            )
                        }

                        // Crisp axis label (always on positive axes; on negative axes when facing forward)
                        if (axis.isPositive || axis.depthZ > -0.15f) {
                            textPaint.textSize = (if (axis.isPositive) 11.sp else 9.sp).toPx() * axis.radiusScale
                            textPaint.color = (if (axis.isPositive) palette.viewportBg else axisColor)
                                .copy(alpha = depthAlpha)
                                .toArgb()
                            val baselineOffset = -(textPaint.descent() + textPaint.ascent()) * 0.5f
                            drawContext.canvas.nativeCanvas.drawText(
                                axis.label,
                                axis.screenX,
                                axis.screenY + baselineOffset,
                                textPaint
                            )
                        }
                    }

                    // Center pivot dot
                    drawCircle(
                        color = palette.textSecondary.copy(alpha = 0.7f),
                        radius = 2.2.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }
        }

        // Quick Isometric & Projection Toggle Pills directly beneath the Gizmo
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable {
                        val nextPreset = ISO_QUADRANTS[isoIndex % ISO_QUADRANTS.size]
                        isoIndex = (isoIndex + 1) % ISO_QUADRANTS.size
                        onSnapPreset(nextPreset)
                    }
                    .semantics { contentDescription = "Snap to Isometric View" }
                    .testTag("gizmo_iso_button")
            ) {
                Surface(
                    color = if (isIsoActive) palette.accentSoft else palette.panelBg.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (isIsoActive) palette.accent else palette.border)
                ) {
                    Text(
                        text = "ISO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isIsoActive) palette.accent else palette.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            val isOrtho = projection == CameraProjection.ORTHOGRAPHIC
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable(onClick = onToggleProjection)
                    .semantics {
                        contentDescription = "Toggle ${if (isOrtho) "Perspective" else "Orthographic"} Projection"
                    }
                    .testTag("gizmo_projection_button")
            ) {
                Surface(
                    color = if (isOrtho) palette.accentSoft else palette.panelBg.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (isOrtho) palette.accent else palette.border)
                ) {
                    Text(
                        text = if (isOrtho) "ORTHO" else "PERSP",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOrtho) palette.accent else palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Subtle Active Snapped View Badge (e.g. "Front (+Z)", "Top (+Y)", "Iso NE")
        if (!activeViewLabel.isNullOrBlank()) {
            Surface(
                color = palette.panelBg.copy(alpha = 0.84f),
                shape = RoundedCornerShape(5.dp),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
                modifier = Modifier.testTag("gizmo_active_view_badge")
            ) {
                Text(
                    text = activeViewLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}
