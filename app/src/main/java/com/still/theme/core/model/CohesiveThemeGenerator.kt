package com.still.theme.core.model

import kotlin.math.abs
import kotlin.random.Random

object CohesiveThemeGenerator {

    private data class MoodTemplate(
        val name: String,
        val paletteIds: List<Int>,
        val style: WallpaperStyle,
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
            name = "Ember Plume",
            paletteIds = listOf(0, 6, 4),
            style = WallpaperStyle.PHOENIX_PLUME,
            timbre = SoundTimbre.CHIME,
            notifMotifId = 3,
            ringMotifId = 0,
            alarmMotifId = 0,
            hapticStyle = HapticStyle.SOFT_PULSE,
            warmth = 0.48f,
            pitch = 0.46f,
            crispness = 0.50f,
        ),
        MoodTemplate(
            name = "Cobalt Silk",
            paletteIds = listOf(2, 5, 1),
            style = WallpaperStyle.LUMINOUS_RIBBONS,
            timbre = SoundTimbre.CRYSTAL,
            notifMotifId = 2,
            ringMotifId = 2,
            alarmMotifId = 3,
            hapticStyle = HapticStyle.GENTLE_SWELL,
            warmth = 0.40f,
            pitch = 0.50f,
            crispness = 0.42f,
        ),
        MoodTemplate(
            name = "Quiet Eclipse",
            paletteIds = listOf(1, 0, 2),
            style = WallpaperStyle.SOLAR_CORONA,
            timbre = SoundTimbre.DEW,
            notifMotifId = 5,
            ringMotifId = 5,
            alarmMotifId = 1,
            hapticStyle = HapticStyle.HEARTBEAT,
            warmth = 0.45f,
            pitch = 0.44f,
            crispness = 0.45f,
        ),
        MoodTemplate(
            name = "Pine Horizon",
            paletteIds = listOf(3, 5, 7),
            style = WallpaperStyle.CREST_HORIZON,
            timbre = SoundTimbre.VELVET,
            notifMotifId = 4,
            ringMotifId = 1,
            alarmMotifId = 2,
            hapticStyle = HapticStyle.SOFT_PULSE,
            warmth = 0.54f,
            pitch = 0.42f,
            crispness = 0.40f,
        ),
        MoodTemplate(
            name = "Obsidian Pulse",
            paletteIds = listOf(1, 4, 8),
            style = WallpaperStyle.PHOENIX_PLUME,
            timbre = SoundTimbre.TICK,
            notifMotifId = 1,
            ringMotifId = 7,
            alarmMotifId = 1,
            hapticStyle = HapticStyle.CRISP_TICKS,
            warmth = 0.36f,
            pitch = 0.52f,
            crispness = 0.80f,
        ),
        MoodTemplate(
            name = "Velvet Ribbon",
            paletteIds = listOf(4, 6, 7),
            style = WallpaperStyle.LUMINOUS_RIBBONS,
            timbre = SoundTimbre.VELVET,
            notifMotifId = 7,
            ringMotifId = 3,
            alarmMotifId = 0,
            hapticStyle = HapticStyle.MINIMAL_MORSE,
            warmth = 0.52f,
            pitch = 0.46f,
            crispness = 0.55f,
        ),
    )

    private fun jitter(rng: Random, base: Float, span: Float = 0.14f): Float =
        (base + (rng.nextFloat() * 2f - 1f) * span).coerceIn(0.18f, 0.82f)

    fun generatePack(
        seed: Int = Random.nextInt(100, 99999),
        moodIndex: Int? = null,
    ): ThemePack {
        val safeSeed = abs(seed).coerceAtLeast(1)
        val rng = Random(safeSeed)
        val mood = moods[if (moodIndex != null) abs(moodIndex) % moods.size else rng.nextInt(moods.size)]
        val paletteId = mood.paletteIds[rng.nextInt(mood.paletteIds.size)]
        val accentShift = (rng.nextFloat() * 0.30f - 0.15f).coerceIn(-0.3f, 0.3f)

        val wallpaper = WallpaperSpec(
            style = mood.style,
            paletteId = paletteId,
            accentShift = accentShift,
            scale = jitter(rng, 0.52f, 0.18f),
            complexity = jitter(rng, 0.54f, 0.18f),
            softness = jitter(rng, 0.50f, 0.16f),
            motionSpeed = jitter(rng, 0.42f, 0.14f),
            seed = safeSeed,
            tiltParallax = true,
            touchRipples = true,
        )

        val notification = SoundSpec(
            mode = SoundMode.NOTIFICATION,
            timbre = mood.timbre,
            motifId = mood.notifMotifId,
            warmth = jitter(rng, mood.warmth, 0.08f),
            pitch = jitter(rng, mood.pitch, 0.10f),
            speedDecay = jitter(rng, 0.52f, 0.12f),
            space = jitter(rng, 0.20f, 0.06f),
        )

        val ringtone = SoundSpec(
            mode = SoundMode.RINGTONE,
            timbre = mood.timbre,
            motifId = mood.ringMotifId,
            warmth = jitter(rng, mood.warmth, 0.08f),
            pitch = jitter(rng, mood.pitch, 0.08f),
            speedDecay = jitter(rng, 0.52f, 0.10f),
            space = jitter(rng, 0.24f, 0.06f),
        )

        val alarm = SoundSpec(
            mode = SoundMode.ALARM,
            timbre = if (mood.timbre == SoundTimbre.TICK) SoundTimbre.CRYSTAL else mood.timbre,
            motifId = mood.alarmMotifId,
            warmth = jitter(rng, (mood.warmth + 0.08f).coerceAtMost(0.75f), 0.06f),
            pitch = jitter(rng, (mood.pitch - 0.06f).coerceAtLeast(0.28f), 0.06f),
            speedDecay = jitter(rng, 0.46f, 0.08f),
            space = jitter(rng, 0.28f, 0.06f),
        )

        val haptic = HapticSpec(
            style = mood.hapticStyle,
            cadence = jitter(rng, 0.48f, 0.16f),
            intensity = jitter(rng, 0.72f, 0.10f),
            crispness = jitter(rng, mood.crispness, 0.10f),
            pulseCount = jitter(rng, 0.38f, 0.14f),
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
        generatePack(seed = 1042, moodIndex = 0),
        generatePack(seed = 2190, moodIndex = 1),
        generatePack(seed = 3384, moodIndex = 2),
        generatePack(seed = 4812, moodIndex = 3),
    )
}
