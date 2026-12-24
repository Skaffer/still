package com.still.theme.core.model

import kotlin.math.abs
import kotlin.random.Random

object CohesiveThemeGenerator {

    private data class MoodTemplate(
        val name: String,
        val paletteIds: List<Int>,
        val styles: List<WallpaperStyle>,
        val timbre: SoundTimbre,
        val scale: MusicalScale,
        val hapticStyle: HapticStyle,
        val warmth: Float,
        val pitch: Float,
        val crispness: Float,
    )

    private val moods = listOf(
        MoodTemplate(
            name = "Quiet Slate",
            paletteIds = listOf(1, 11, 2),
            styles = listOf(WallpaperStyle.FINE_LINES, WallpaperStyle.DOT_MATRIX, WallpaperStyle.HORIZON_MIST),
            timbre = SoundTimbre.GLASS_CHIME,
            scale = MusicalScale.SUSPENDED,
            hapticStyle = HapticStyle.CRISP_TICKS,
            warmth = 0.45f,
            pitch = 0.56f,
            crispness = 0.78f,
        ),
        MoodTemplate(
            name = "Morning Cedar",
            paletteIds = listOf(0, 5, 10),
            styles = listOf(WallpaperStyle.MESH_AURORA, WallpaperStyle.SILK_WAVES, WallpaperStyle.SINGLE_ARC),
            timbre = SoundTimbre.MARIMBA,
            scale = MusicalScale.MAJOR_PENTATONIC,
            hapticStyle = HapticStyle.SOFT_PULSE,
            warmth = 0.72f,
            pitch = 0.48f,
            crispness = 0.45f,
        ),
        MoodTemplate(
            name = "Midnight Glass",
            paletteIds = listOf(4, 9, 7),
            styles = listOf(WallpaperStyle.FROSTED_ORBS, WallpaperStyle.ACOUSTIC_RIPPLES, WallpaperStyle.MESH_AURORA),
            timbre = SoundTimbre.FELT_PIANO,
            scale = MusicalScale.CALM_MINOR,
            hapticStyle = HapticStyle.GENTLE_SWELL,
            warmth = 0.38f,
            pitch = 0.44f,
            crispness = 0.3f,
        ),
        MoodTemplate(
            name = "Warm Sand",
            paletteIds = listOf(10, 12, 8),
            styles = listOf(WallpaperStyle.HORIZON_MIST, WallpaperStyle.SINGLE_ARC, WallpaperStyle.FINE_LINES),
            timbre = SoundTimbre.SOFT_DROP,
            scale = MusicalScale.LYDIAN_BRIGHT,
            hapticStyle = HapticStyle.HEARTBEAT,
            warmth = 0.65f,
            pitch = 0.55f,
            crispness = 0.35f,
        ),
        MoodTemplate(
            name = "Soft Pine",
            paletteIds = listOf(3, 13, 7),
            styles = listOf(WallpaperStyle.SILK_WAVES, WallpaperStyle.FINE_LINES, WallpaperStyle.FROSTED_ORBS),
            timbre = SoundTimbre.FELT_PIANO,
            scale = MusicalScale.MAJOR_PENTATONIC,
            hapticStyle = HapticStyle.SOFT_PULSE,
            warmth = 0.62f,
            pitch = 0.46f,
            crispness = 0.4f,
        ),
        MoodTemplate(
            name = "Paper Mist",
            paletteIds = listOf(0, 2, 5),
            styles = listOf(WallpaperStyle.ACOUSTIC_RIPPLES, WallpaperStyle.MESH_AURORA, WallpaperStyle.SILK_WAVES),
            timbre = SoundTimbre.GLASS_CHIME,
            scale = MusicalScale.LYDIAN_BRIGHT,
            hapticStyle = HapticStyle.MINIMAL_MORSE,
            warmth = 0.5f,
            pitch = 0.62f,
            crispness = 0.65f,
        ),
        MoodTemplate(
            name = "Charcoal Dusk",
            paletteIds = listOf(6, 1, 9),
            styles = listOf(WallpaperStyle.SINGLE_ARC, WallpaperStyle.DOT_MATRIX, WallpaperStyle.HORIZON_MIST),
            timbre = SoundTimbre.TACTILE_CLICK,
            scale = MusicalScale.CALM_MINOR,
            hapticStyle = HapticStyle.CRISP_TICKS,
            warmth = 0.55f,
            pitch = 0.5f,
            crispness = 0.85f,
        ),
        MoodTemplate(
            name = "Linen Calm",
            paletteIds = listOf(5, 8, 12),
            styles = listOf(WallpaperStyle.FROSTED_ORBS, WallpaperStyle.SILK_WAVES, WallpaperStyle.MESH_AURORA),
            timbre = SoundTimbre.MARIMBA,
            scale = MusicalScale.SUSPENDED,
            hapticStyle = HapticStyle.SOFT_PULSE,
            warmth = 0.68f,
            pitch = 0.52f,
            crispness = 0.42f,
        ),
    )

    private fun jitter(rng: Random, base: Float, span: Float = 0.16f): Float =
        (base + (rng.nextFloat() * 2f - 1f) * span).coerceIn(0.15f, 0.9f)

    fun generatePack(
        seed: Int = Random.nextInt(100, 99999),
        moodIndex: Int? = null,
    ): ThemePack {
        val safeSeed = abs(seed).coerceAtLeast(1)
        val rng = Random(safeSeed)
        val mood = moods[if (moodIndex != null) abs(moodIndex) % moods.size else rng.nextInt(moods.size)]
        val paletteId = mood.paletteIds[rng.nextInt(mood.paletteIds.size)]
        val style = mood.styles[rng.nextInt(mood.styles.size)]
        val accentShift = (rng.nextFloat() * 0.4f - 0.2f).coerceIn(-0.4f, 0.4f)

        val wallpaper = WallpaperSpec(
            style = style,
            paletteId = paletteId,
            accentShift = accentShift,
            scale = jitter(rng, 0.48f, 0.22f),
            complexity = jitter(rng, 0.48f, 0.22f),
            softness = jitter(rng, 0.45f, 0.2f),
            motionSpeed = jitter(rng, 0.36f, 0.14f),
            seed = safeSeed,
            tiltParallax = true,
        )

        val digitalPool = SoundTimbre.DIGITAL_LIST
        val notificationTimbre = digitalPool[rng.nextInt(digitalPool.size)]
        val notification = SoundSpec(
            mode = SoundMode.NOTIFICATION,
            timbre = notificationTimbre,
            scale = mood.scale,
            warmth = jitter(rng, mood.warmth, 0.12f),
            pitch = jitter(rng, 0.48f, 0.22f),
            speedDecay = jitter(rng, 0.58f, 0.18f),
            complexity = jitter(rng, 0.35f, 0.22f),
            seed = safeSeed + 17,
        )

        val ringtone = SoundSpec(
            mode = SoundMode.RINGTONE,
            timbre = mood.timbre,
            scale = mood.scale,
            warmth = jitter(rng, mood.warmth, 0.1f),
            pitch = jitter(rng, mood.pitch, 0.1f),
            speedDecay = jitter(rng, 0.48f, 0.15f),
            complexity = jitter(rng, 0.46f, 0.18f),
            seed = safeSeed + 31,
        )

        val alarm = SoundSpec(
            mode = SoundMode.ALARM,
            timbre = if (mood.timbre == SoundTimbre.TACTILE_CLICK) SoundTimbre.FELT_PIANO else mood.timbre,
            scale = mood.scale,
            warmth = jitter(rng, (mood.warmth + 0.1f).coerceAtMost(0.9f), 0.08f),
            pitch = jitter(rng, (mood.pitch - 0.06f).coerceAtLeast(0.25f), 0.08f),
            speedDecay = jitter(rng, 0.38f, 0.12f),
            complexity = jitter(rng, 0.38f, 0.14f),
            seed = safeSeed + 53,
        )

        val haptic = HapticSpec(
            style = mood.hapticStyle,
            cadence = jitter(rng, 0.48f, 0.18f),
            intensity = jitter(rng, 0.72f, 0.12f),
            crispness = jitter(rng, mood.crispness, 0.12f),
            pulseCount = jitter(rng, 0.38f, 0.16f),
            seed = safeSeed + 71,
        )

        return ThemePack(
            id = "pack_$safeSeed",
            name = "${mood.name} #${(safeSeed % 99).toString().padStart(2, '0')}",
            createdAt = System.currentTimeMillis(),
            wallpaper = wallpaper,
            ringtone = ringtone,
            notification = notification,
            alarm = alarm,
            haptic = haptic,
            seed = safeSeed,
        )
    }

    fun initialPresets(): List<ThemePack> = listOf(
        generatePack(seed = 1042, moodIndex = 1),
        generatePack(seed = 2190, moodIndex = 0),
        generatePack(seed = 3384, moodIndex = 2),
        generatePack(seed = 4812, moodIndex = 4),
    )
}
