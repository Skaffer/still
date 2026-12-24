package com.still.theme.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class StillColors(
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val hairline: Color,
    val ink: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val accent: Color,
    val onAccent: Color,
    val positive: Color,
    val warning: Color,
)

private val LightStillColors = StillColors(
    canvas = Color(0xFFF7F6F3),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEFEDE7),
    hairline = Color(0xFFDDDAD2),
    ink = Color(0xFF161614),
    inkMuted = Color(0xFF5D5B55),
    inkSubtle = Color(0xFF8C8982),
    accent = Color(0xFF161614),
    onAccent = Color(0xFFF7F6F3),
    positive = Color(0xFF2D5A43),
    warning = Color(0xFF8A5A2B),
)

private val DarkStillColors = StillColors(
    canvas = Color(0xFF111110),
    surface = Color(0xFF191917),
    surfaceElevated = Color(0xFF232320),
    hairline = Color(0xFF2E2E2A),
    ink = Color(0xFFF0EEE8),
    inkMuted = Color(0xFFA6A39B),
    inkSubtle = Color(0xFF706E68),
    accent = Color(0xFFF0EEE8),
    onAccent = Color(0xFF111110),
    positive = Color(0xFF7BB395),
    warning = Color(0xFFD8A46C),
)

val LocalStillColors = staticCompositionLocalOf { LightStillColors }

private val StillTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.5.sp,
    ),
)

object StillThemeDefaults {
    val colors: StillColors
        @Composable get() = LocalStillColors.current
}

@Composable
fun StillTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkStillColors else LightStillColors
    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.inkMuted,
            outline = palette.hairline,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.inkMuted,
            outline = palette.hairline,
        )
    }

    CompositionLocalProvider(LocalStillColors provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = StillTypography,
            content = content,
        )
    }
}
