package com.example.ui.animation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.runtime.AnimationState
import com.example.ui.theme.LocalStudioPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimationPlayerPanel(
    animationState: AnimationState,
    onCommand: (command: String, clipName: String?, loop: Boolean?, speed: Float?, time: Float?) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalStudioPalette.current
    val activeClip = animationState.clips.firstOrNull { it.name == animationState.activeClip }
        ?: animationState.clips.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.panelBg)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (animationState.clips.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No AnimationMixer or GLTF animation clips detected in this scene. Try opening the Keyframe Animation & Rig Showcase or an animated GLB.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )
            }
            return
        }

        // Clip Selection Chips
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            animationState.clips.forEach { clip ->
                val selected = clip.name == activeClip?.name
                Surface(
                    color = if (selected) palette.accentSoft else palette.wellBg,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                    modifier = Modifier.clickable {
                        onCommand("PLAY", clip.name, null, null, null)
                    }
                ) {
                    Text(
                        text = "${clip.name} (${String.format("%.1fs", clip.duration)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) palette.accent else palette.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Transport Controls + Speed
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(color = palette.elevatedBg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, palette.border)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onCommand(if (animationState.paused) "PLAY" else "PAUSE", null, null, null, null) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (animationState.paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (animationState.paused) "Play Animation" else "Pause Animation",
                            tint = palette.accent
                        )
                    }
                    IconButton(
                        onClick = { onCommand("STOP", null, null, null, null) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop Animation", tint = palette.textPrimary)
                    }
                    IconButton(
                        onClick = { onCommand("LOOP", null, !animationState.loop, null, null) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            Icons.Default.Loop,
                            contentDescription = "Toggle Loop",
                            tint = if (animationState.loop) palette.axisY else palette.textMuted
                        )
                    }
                }
            }

            Spacer(Modifier.width(4.dp))
            listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f).forEach { spd ->
                val active = kotlin.math.abs(animationState.speed - spd) < 0.05f
                Surface(
                    color = if (active) palette.accentSoft else palette.wellBg,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
                    modifier = Modifier.clickable { onCommand("SPEED", null, null, spd, null) }
                ) {
                    Text(
                        text = "${spd}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) palette.accent else palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Timeline Scrubber
        if (activeClip != null) {
            val dur = activeClip.duration.coerceAtLeast(0.01f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(String.format("%.2fs", activeClip.time), style = MaterialTheme.typography.labelSmall, color = palette.accent)
                Slider(
                    value = activeClip.time.coerceIn(0f, dur),
                    onValueChange = { t -> onCommand("SCRUB", null, null, null, t) },
                    valueRange = 0f..dur,
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
                    modifier = Modifier.weight(1f)
                )
                Text(String.format("%.2fs", dur), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
        }
    }
}
