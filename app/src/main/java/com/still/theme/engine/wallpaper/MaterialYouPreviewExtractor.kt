package com.still.theme.engine.wallpaper

import android.app.WallpaperColors
import android.graphics.Color
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperSpec
import kotlin.math.roundToInt

data class MaterialYouPreviewSwatches(
    val primary: Int,
    val secondary: Int,
    val tertiary: Int,
    val surface: Int,
) {
    fun asList(): List<Int> = listOf(primary, secondary, tertiary, surface)
}

object MaterialYouPreviewExtractor {

    fun extract(spec: WallpaperSpec, dayPhase: Float = 0.5f): MaterialYouPreviewSwatches {
        val shifted = MinimalPalettes.byId(spec.paletteId).colorsWithShift(spec.accentShift, dayPhase)
        return MaterialYouPreviewSwatches(
            primary = toColorInt(shifted.accent),
            secondary = toColorInt(shifted.secondary),
            tertiary = toColorInt(shifted.primary),
            surface = toColorInt(shifted.bg),
        )
    }

    fun toWallpaperColors(spec: WallpaperSpec, dayPhase: Float = 0.5f): WallpaperColors {
        val palette = MinimalPalettes.byId(spec.paletteId)
        val swatches = extract(spec, dayPhase)
        val hints = if (palette.isDark) WallpaperColors.HINT_SUPPORTS_DARK_THEME else WallpaperColors.HINT_SUPPORTS_DARK_TEXT
        return WallpaperColors(
            Color.valueOf(swatches.primary),
            Color.valueOf(swatches.secondary),
            Color.valueOf(swatches.surface),
            hints,
        )
    }

    private fun toColorInt(rgb: FloatArray): Int = Color.rgb(
        (rgb[0].coerceIn(0f, 1f) * 255f).roundToInt(),
        (rgb[1].coerceIn(0f, 1f) * 255f).roundToInt(),
        (rgb[2].coerceIn(0f, 1f) * 255f).roundToInt(),
    )
}
