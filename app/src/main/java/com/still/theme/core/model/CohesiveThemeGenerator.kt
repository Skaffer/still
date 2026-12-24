package com.still.theme.core.model

import kotlin.math.abs
import kotlin.random.Random

object CohesiveThemeGenerator {

    private data class MoodTemplate(
        val name: String,
        val paletteIds: List<Int>,
        val styles: List<WallpaperStyle>,
        val timbre: SoundTimbre,
        val notifMotifId: Int,
        val ringMotifId: Int,
        val alarmMotifId: Int,
        val hapticStyle: HapticStyle,
        val warmth: Float,
        val pitch: Float,
        val crispness: Float,
    )

    private val moods = listOf(
        MoodTemplate(
            name = "Quiet Slate",
            paletteIds = listOf(1, 11, 2),
            styles = listOf(WallpaperStyle.CIRCUIT_TRACE, WallpaperStyle.FINE_LINES, WallpaperStyle.DOT_MATRIX),
            timbre = SoundTimbre.SOFT_BELL,
            notifMotifId = 2,
            ringMotifId = 0,
            alarmMotifId = 0,
            hapticStyle = HapticStyle.CRISP_TICKS,
            warmth = 0.42f,
            pitch = 0.50f,
            crispness = 0.78f,
        ),
        MoodTemplate(
            name = "Morning Cedar",
            paletteIds = listOf(0, 5, 10),
            styles = listOf(WallpaperStyle.MESH_AURORA, WallpaperStyle.SILK_WAVES, WallpaperStyle.SINGLE_ARC),
            timbre = SoundTimbre.PURE_SINE,
            notifMotifId = 4,
            ringMotifId = 2,
            alarmMotifId = 3,
            hapticStyle = HapticStyle.SOFT_PULSE,
            warmth = 0.56f,
            pitch = 0.44f,
            crispness = 0.45f,
        ),
        MoodTemplate(
            name = "Midnight Glass",
            paletteIds = listOf(4, 9, 7),
            styles = listOf(WallpaperStyle.FROSTED_ORBS, WallpaperStyle.ACOUSTIC_RIPPLES, WallpaperStyle.MESH_AURORA),
            timbre = SoundTimbre.SOFT_BELL,
            notifMotifId = 5,
            ringMotifId = 5,
            alarmMotifId = 1,
            hapticStyle = HapticStyle.GENTLE_SWELL,
            warmth = 0.45f,
            pitch = 0.38f,
            crispness = 0.35f,
        ),
        MoodTemplate(
            name = "Warm Sand",
            paletteIds = listOf(10, 12, 8),
            styles = listOf(WallpaperStyle.PHOENIX_PLUME, WallpaperStyle.HORIZON_MIST, WallpaperStyle.SINGLE_ARC),
            timbre = SoundTimbre.UI_BLIP,
            notifMotifId = 6,
            ringMotifId = 4,
            alarmMotifId = 2,
            hapticStyle = HapticStyle.HEARTBEAT,
            warmth = 0.52f,
            pitch = 0.48f,
            crispness = 0.42f,
        ),
        MoodTemplate(
            name = "Soft Pine",
            paletteIds = listOf(3, 13, 7),
            styles = listOf(WallpaperStyle.SILK_WAVES, WallpaperStyle.FINE_LINES, WallpaperStyle.FROSTED_ORBS),
            timbre = SoundTimbre.PURE_SINE,
            notifMotifId = 3,
            ringMotifId = 1,
            alarmMotifId = 0,
            hapticStyle = HapticStyle.SOFT_PULSE,
            warmth = 0.54f,
            pitch = 0.42f,
            crispness = 0.45f,
        ),
        MoodTemplate(
            name = "Paper Mist",
            paletteIds = listOf(0, 2, 5),
            styles = listOf(WallpaperStyle.ACOUSTIC_RIPPLES, WallpaperStyle.MESH_AURORA, WallpaperStyle.SILK_WAVES),
            timbre = SoundTimbre.PULSE,
            notifMotifId = 1,
            ringMotifId = 3,
            alarmMotifId = 1,
            hapticStyle = HapticStyle.MINIMAL_MORSE,
            warmth = 0.46f,
            pitch = 0.52f,
            crispness = 0.65f,
        ),
        MoodTemplate(
            name = "Charcoal Dusk",
            paletteIds = listOf(6, 1, 9),
            styles = listOf(WallpaperStyle.PHOENIX_PLUME, WallpaperStyle.CIRCUIT_TRACE, WallpaperStyle.SINGLE_ARC),
            timbre = SoundTimbre.CLICK,
            notifMotifId = 1,
            ringMotifId = 7,
            alarmMotifId = 2,
            hapticStyle = HapticStyle.CRISP_TICKS,
            warmth = 0.42f,
            pitch = 0.46f,
            crispness = 0.85f,
        ),
        MoodTemplate(
            name = "Linen Calm",
            paletteIds = listOf(5, 8, 12),
            styles = listOf(WallpaperStyle.FROSTED_ORBS, WallpaperStyle.SILK_WAVES, WallpaperStyle.MESH_AURORA),
            timbre = SoundTimbre.UI_BLIP,
            notifMotifId = 7,
            ringMotifId = 6,
            alarmMotifId = 3,
            hapticStyle = HapticStyle.SOFT_PULSE,
            warmth = 0.50f,
            pitch = 0.45f,
            crispness = 0.42f,
        ),
    )

    private fun jitter(rng: Random, base: Float, span: Float = 0.14f): Float =
        (base + (rng.nextFloat() * 2f - 1f) * span).coerceIn(0.15f, 0.85f)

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

        val notification = SoundSpec(
            mode = SoundMode.NOTIFICATION,
            timbre = mood.timbre,
            motifId = mood.notifMotifId,
            warmth = jitter(rng, mood.warmth, 0.10f),
            pitch = jitter(rng, mood.pitch, 0.12f),
            speedDecay = jitter(rng, 0.52f, 0.14f),
            space = jitter(rng, 0.14f, 0.08f),
        )

        val ringtone = SoundSpec(
            mode = SoundMode.RINGTONE,
            timbre = mood.timbre,
            motifId = mood.ringMotifId,
            warmth = jitter(rng, mood.warmth, 0.10f),
            pitch = jitter(rng, mood.pitch, 0.10f),
            speedDecay = jitter(rng, 0.52f, 0.12f),
            space = jitter(rng, 0.18f, 0.08f),
        )

        val alarm = SoundSpec(
            mode = SoundMode.ALARM,
            timbre = if (mood.timbre == SoundTimbre.CLICK) SoundTimbre.PURE_SINE else mood.timbre,
            motifId = mood.alarmMotifId,
            warmth = jitter(rng, (mood.warmth + 0.08f).coerceAtMost(0.80f), 0.08f),
            pitch = jitter(rng, (mood.pitch - 0.06f).coerceAtLeast(0.25f), 0.08f),
            speedDecay = jitter(rng, 0.46f, 0.10f),
            space = jitter(rng, 0.24f, 0.08f),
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
