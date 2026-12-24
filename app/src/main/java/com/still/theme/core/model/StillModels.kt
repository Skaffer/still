package com.still.theme.core.model

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Serializable
enum class WallpaperStyle(
    val displayName: String,
    val scaleLabel: String,
    val complexityLabel: String,
    val softnessLabel: String,
    val motionLabel: String,
    val shaderId: Int,
) {
    MESH_AURORA(
        displayName = "Mesh Aurora",
        scaleLabel = "Spread",
        complexityLabel = "Drift",
        softnessLabel = "Grain",
        motionLabel = "Motion",
        shaderId = 0,
    ),
    FINE_LINES(
        displayName = "Fine Lines",
        scaleLabel = "Spacing",
        complexityLabel = "Lines",
        softnessLabel = "Weight",
        motionLabel = "Motion",
        shaderId = 1,
    ),
    SILK_WAVES(
        displayName = "Silk Waves",
        scaleLabel = "Scale",
        complexityLabel = "Layers",
        softnessLabel = "Softness",
        motionLabel = "Motion",
        shaderId = 2,
    ),
    ACOUSTIC_RIPPLES(
        displayName = "Acoustic Ripples",
        scaleLabel = "Frequency",
        complexityLabel = "Sources",
        softnessLabel = "Softness",
        motionLabel = "Motion",
        shaderId = 3,
    ),
    SINGLE_ARC(
        displayName = "Single Arc",
        scaleLabel = "Scale",
        complexityLabel = "Strokes",
        softnessLabel = "Weight",
        motionLabel = "Motion",
        shaderId = 4,
    ),
    HORIZON_MIST(
        displayName = "Horizon Mist",
        scaleLabel = "Horizon",
        complexityLabel = "Ridges",
        softnessLabel = "Mist",
        motionLabel = "Motion",
        shaderId = 5,
    ),
    FROSTED_ORBS(
        displayName = "Frosted Orbs",
        scaleLabel = "Radius",
        complexityLabel = "Count",
        softnessLabel = "Frost",
        motionLabel = "Motion",
        shaderId = 6,
    ),
    DOT_MATRIX(
        displayName = "Dot Matrix",
        scaleLabel = "Grid",
        complexityLabel = "Wave",
        softnessLabel = "Softness",
        motionLabel = "Motion",
        shaderId = 7,
    ),
}

@Serializable
data class MinimalPalette(
    val id: Int,
    val name: String,
    val bgHex: Long,
    val primaryHex: Long,
    val secondaryHex: Long,
    val accentHex: Long,
    val isDark: Boolean,
) {
    fun colorsWithShift(accentShift: Float, dayPhase: Float = 0.5f): ShiftedColors {
        val bg = shiftRgb(bgHex, 0f, dayPhase, isDark, isBackground = true)
        val primary = shiftRgb(primaryHex, accentShift * 0.25f, dayPhase, isDark, isBackground = false)
        val secondary = shiftRgb(secondaryHex, accentShift * 0.6f, dayPhase, isDark, isBackground = false)
        val accent = shiftRgb(accentHex, accentShift, dayPhase, isDark, isBackground = false)
        return ShiftedColors(bg, primary, secondary, accent)
    }
}

data class ShiftedColors(
    val bg: FloatArray,
    val primary: FloatArray,
    val secondary: FloatArray,
    val accent: FloatArray,
)

private fun hexToRgb(hex: Long): FloatArray = floatArrayOf(
    ((hex shr 16) and 0xFF) / 255f,
    ((hex shr 8) and 0xFF) / 255f,
    (hex and 0xFF) / 255f,
)

/**
 * Shift hue gently for accent tweak and adjust warmth/luminance smoothly across dayPhase [0=night, 0.5=day, 1=dusk].
 */
private fun shiftRgb(
    hex: Long,
    hueShiftNormalized: Float,
    dayPhase: Float,
    isDark: Boolean,
    isBackground: Boolean,
): FloatArray {
    val rgb = hexToRgb(hex)
    val hsl = rgbToHsl(rgb[0], rgb[1], rgb[2])
    var h = (hsl[0] + hueShiftNormalized * 0.35f) % 1f
    if (h < 0f) h += 1f
    var s = hsl[1]
    var l = hsl[2]

    // Subtle time-of-day modulation centered around neutral 0.5f
    val phaseOffset = dayPhase - 0.5f
    if (abs(phaseOffset) > 0.01f) {
        if (isBackground) {
            l = if (isDark) {
                (l + phaseOffset * 0.06f).coerceIn(0.03f, 0.22f)
            } else {
                (l + phaseOffset * 0.08f).coerceIn(0.76f, 0.97f)
            }
        } else {
            l = (l + phaseOffset * 0.07f).coerceIn(0.08f, 0.92f)
            s = (s + phaseOffset * 0.05f).coerceIn(0f, 0.85f)
        }
    }
    return hslToRgb(h, s, l)
}

private fun rgbToHsl(r: Float, g: Float, b: Float): FloatArray {
    val cMax = max(r, max(g, b))
    val cMin = min(r, min(g, b))
    val delta = cMax - cMin
    val l = (cMax + cMin) / 2f
    if (delta < 1e-5f) return floatArrayOf(0f, 0f, l)
    val s = if (l < 0.5f) delta / (cMax + cMin) else delta / (2f - cMax - cMin)
    val h = when (cMax) {
        r -> ((g - b) / delta + (if (g < b) 6f else 0f)) / 6f
        g -> ((b - r) / delta + 2f) / 6f
        else -> ((r - g) / delta + 4f) / 6f
    }
    return floatArrayOf(h, s, l)
}

private fun hslToRgb(h: Float, s: Float, l: Float): FloatArray {
    if (s < 1e-5f) return floatArrayOf(l, l, l)
    val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
    val p = 2f * l - q
    fun hue2rgb(tRaw: Float): Float {
        var t = tRaw
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    return floatArrayOf(
        hue2rgb(h + 1f / 3f).coerceIn(0f, 1f),
        hue2rgb(h).coerceIn(0f, 1f),
        hue2rgb(h - 1f / 3f).coerceIn(0f, 1f),
    )
}

object MinimalPalettes {
    val ALL: List<MinimalPalette> = listOf(
        MinimalPalette(0, "Warm Stone", 0xF3EFE8, 0xD8CFC2, 0x9C9284, 0x524A40, isDark = false),
        MinimalPalette(1, "Obsidian Chalk", 0x111110, 0x262624, 0x5E5D58, 0xE6E4DD, isDark = true),
        MinimalPalette(2, "Nordic Fog", 0xE8ECEF, 0xBAC6CF, 0x6F8290, 0x2B3B47, isDark = false),
        MinimalPalette(3, "Sage Clay", 0xECEEE7, 0xB8C2B0, 0x7A8870, 0x3D4937, isDark = false),
        MinimalPalette(4, "Dusk Cobalt", 0x141822, 0x28354D, 0x5A739C, 0xC8D6EA, isDark = true),
        MinimalPalette(5, "Raw Linen", 0xF6F2EA, 0xDFD3BE, 0xB49F80, 0x6C573D, isDark = false),
        MinimalPalette(6, "Charcoal Amber", 0x171513, 0x3A2E25, 0x8B6644, 0xE0B07E, isDark = true),
        MinimalPalette(7, "Mist Pine", 0x131A18, 0x253A34, 0x56776C, 0xBCD1C7, isDark = true),
        MinimalPalette(8, "Terracotta Paper", 0xF4ECE6, 0xDFBCA9, 0xB87358, 0x6B3B2B, isDark = false),
        MinimalPalette(9, "Midnight Ink", 0x0C0F16, 0x1C2538, 0x415375, 0x9FB2D4, isDark = true),
        MinimalPalette(10, "Sand Dune", 0xEFE7DA, 0xD6C1A3, 0xA88862, 0x5B4732, isDark = false),
        MinimalPalette(11, "Alpine Slate", 0x1B1F23, 0x37414B, 0x6E7D8B, 0xCBD3DA, isDark = true),
        MinimalPalette(12, "Soft Ochre", 0xF2EDE1, 0xE0CE9B, 0xB3934B, 0x614D20, isDark = false),
        MinimalPalette(13, "Deep Moss", 0x151814, 0x2B3327, 0x5D6E52, 0xB8C7AB, isDark = true),
    )

    fun byId(id: Int): MinimalPalette = ALL.firstOrNull { it.id == id } ?: ALL.first()
}

@Serializable
data class WallpaperSpec(
    val style: WallpaperStyle = WallpaperStyle.MESH_AURORA,
    val paletteId: Int = 0,
    val accentShift: Float = 0f,       // -1f..1f
    val scale: Float = 0.5f,           // 0f..1f
    val complexity: Float = 0.5f,      // 0f..1f
    val softness: Float = 0.45f,       // 0f..1f
    val motionSpeed: Float = 0.4f,     // 0f..1f
    val seed: Int = 1042,
    val tiltParallax: Boolean = true,
)

@Serializable
enum class SoundTimbre(val displayName: String, val isDigital: Boolean = false) {
    SOFT_BEEP("Soft Beep", isDigital = true),
    DIGITAL_PING("Digital Ping", isDigital = true),
    MICRO_PULSE("Micro Pulse", isDigital = true),
    CLEAN_BLIP("Clean Blip", isDigital = true),
    SOFT_DROP("Soft Drop", isDigital = true),
    TACTILE_CLICK("Tactile Click", isDigital = true),
    FELT_PIANO("Felt Piano", isDigital = false),
    MARIMBA("Marimba", isDigital = false),
    GLASS_CHIME("Glass Chime", isDigital = false);

    companion object {
        val DIGITAL_LIST: List<SoundTimbre> = entries.filter { it.isDigital }
        val MUSICAL_LIST: List<SoundTimbre> = listOf(
            FELT_PIANO, MARIMBA, GLASS_CHIME, DIGITAL_PING, SOFT_BEEP, SOFT_DROP, MICRO_PULSE, CLEAN_BLIP, TACTILE_CLICK
        )
    }
}

@Serializable
enum class SoundMode(val displayName: String) {
    NOTIFICATION("Notification"),
    RINGTONE("Ringtone"),
    ALARM("Gentle Alarm"),
}

@Serializable
enum class MusicalScale(val displayName: String, val semitones: IntArray) {
    MAJOR_PENTATONIC("Pentatonic", intArrayOf(0, 2, 4, 7, 9, 12, 14, 16)),
    CALM_MINOR("Calm Minor", intArrayOf(0, 2, 3, 7, 10, 12, 14, 15)),
    LYDIAN_BRIGHT("Lydian", intArrayOf(0, 2, 4, 6, 7, 11, 12, 14)),
    SUSPENDED("Suspended", intArrayOf(0, 2, 5, 7, 10, 12, 14, 17)),
}

@Serializable
data class SoundSpec(
    val mode: SoundMode = SoundMode.NOTIFICATION,
    val timbre: SoundTimbre = SoundTimbre.SOFT_BEEP,
    val scale: MusicalScale = MusicalScale.MAJOR_PENTATONIC,
    val warmth: Float = 0.55f,         // 0f..1f (tone / filter brightness)
    val pitch: Float = 0.5f,           // 0f..1f (base note register)
    val speedDecay: Float = 0.5f,      // 0f..1f (tempo / decay length)
    val complexity: Float = 0.4f,      // 0f..1f (note count / density)
    val seed: Int = 2048,
)

@Serializable
enum class HapticStyle(val displayName: String) {
    SOFT_PULSE("Soft Pulse"),
    HEARTBEAT("Heartbeat"),
    CRISP_TICKS("Crisp Ticks"),
    GENTLE_SWELL("Gentle Swell"),
    MINIMAL_MORSE("Minimal Morse"),
    CUSTOM_TAP("Tap Pattern"),
    AUTO_SYNCED("Auto-Synced"),
}

@Serializable
data class HapticEvent(
    val delayMs: Int,
    val durationMs: Int,
    val amplitude: Float,              // 0.1f..1f
    val crispness: Float = 0.5f,       // 0f..1f
)

@Serializable
data class HapticSpec(
    val style: HapticStyle = HapticStyle.SOFT_PULSE,
    val cadence: Float = 0.5f,         // 0f..1f
    val intensity: Float = 0.7f,       // 0f..1f
    val crispness: Float = 0.5f,       // 0f..1f
    val pulseCount: Float = 0.4f,      // 0f..1f
    val seed: Int = 3072,
    val customEvents: List<HapticEvent> = emptyList(),
)

@Serializable
data class ThemePack(
    val id: String,
    val name: String,
    val createdAt: Long,
    val wallpaper: WallpaperSpec,
    val ringtone: SoundSpec,
    val notification: SoundSpec,
    val alarm: SoundSpec,
    val haptic: HapticSpec,
    val seed: Int,
)

@Serializable
enum class RefreshSchedule(val displayName: String) {
    OFF("Off"),
    DAILY_SEED("Daily Seed"),
    TIME_OF_DAY("Day / Night Shift"),
    BOTH("Daily + Day/Night"),
}

enum class WallpaperTarget(val displayName: String) {
    HOME("Home Screen"),
    LOCK("Lock Screen"),
    BOTH("Both Screens"),
}

data class NoteOnset(
    val timeMs: Int,
    val velocity: Float,
    val durationMs: Int,
    val frequencyHz: Float,
)

data class GeneratedAudio(
    val pcmStereo: ShortArray,
    val sampleRate: Int,
    val durationMs: Int,
    val onsets: List<NoteOnset>,
    val waveformPreview: List<Float>,
)
