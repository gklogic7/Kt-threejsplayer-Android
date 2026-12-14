package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class StudioPalette(
    val viewportBg: Color,
    val panelBg: Color,
    val elevatedBg: Color,
    val wellBg: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val axisX: Color,
    val axisY: Color,
    val axisZ: Color,
    val warning: Color
)

val LocalStudioPalette = staticCompositionLocalOf {
    StudioPalette(
        viewportBg = SlateViewport,
        panelBg = SlatePanel,
        elevatedBg = SlateElevated,
        wellBg = SlateWell,
        border = SlateBorder,
        textPrimary = SlateTextPrimary,
        textSecondary = SlateTextSecondary,
        textMuted = SlateTextMuted,
        accent = AmberPrimary,
        accentSoft = AmberContainer,
        axisX = AxisXRed,
        axisY = AxisYGreen,
        axisZ = AxisZBlue,
        warning = WarnGold
    )
}

private val StudioDarkColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = AmberOnPrimary,
    primaryContainer = AmberContainer,
    onPrimaryContainer = AmberBright,
    secondary = AxisZBlue,
    onSecondary = Color.White,
    tertiary = AxisYGreen,
    background = SlateViewport,
    onBackground = SlateTextPrimary,
    surface = SlatePanel,
    onSurface = SlateTextPrimary,
    surfaceVariant = SlateElevated,
    onSurfaceVariant = SlateTextSecondary,
    outline = SlateBorder,
    error = AxisXRed,
    onError = Color.White
)

private val StudioLightColorScheme = lightColorScheme(
    primary = LightAmberPrimary,
    onPrimary = Color.White,
    primaryContainer = LightAmberContainer,
    onPrimaryContainer = Color(0xFF4A2800),
    secondary = Color(0xFF2B6CB0),
    onSecondary = Color.White,
    tertiary = Color(0xFF2E8B57),
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightPanel,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    error = Color(0xFFC53030),
    onError = Color.White
)

@Composable
fun ThreeJsStudioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme
    val studioPalette = if (darkTheme) {
        StudioPalette(
            viewportBg = SlateViewport,
            panelBg = SlatePanel,
            elevatedBg = SlateElevated,
            wellBg = SlateWell,
            border = SlateBorder,
            textPrimary = SlateTextPrimary,
            textSecondary = SlateTextSecondary,
            textMuted = SlateTextMuted,
            accent = AmberPrimary,
            accentSoft = AmberContainer,
            axisX = AxisXRed,
            axisY = AxisYGreen,
            axisZ = AxisZBlue,
            warning = WarnGold
        )
    } else {
        StudioPalette(
            viewportBg = Color(0xFF1A1D22),
            panelBg = LightPanel,
            elevatedBg = LightElevated,
            wellBg = LightWell,
            border = LightBorder,
            textPrimary = LightTextPrimary,
            textSecondary = LightTextSecondary,
            textMuted = Color(0xFF717A8A),
            accent = LightAmberPrimary,
            accentSoft = LightAmberContainer,
            axisX = Color(0xFFC53030),
            axisY = Color(0xFF2E8B57),
            axisZ = Color(0xFF2B6CB0),
            warning = Color(0xFFB7791F)
        )
    }

    CompositionLocalProvider(LocalStudioPalette provides studioPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudioTypography,
            content = content
        )
    }
}
