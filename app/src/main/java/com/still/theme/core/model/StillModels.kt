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
    PHOENIX_PLUME(
        displayName = "Phoenix Plume",
        scaleLabel = "Sweep",
        complexityLabel = "Strands",
        softnessLabel = "Glow",
        motionLabel = "Sway & Flow",
        shaderId = 8,
    ),
    CIRCUIT_TRACE(
        displayName = "Circuit Trace",
        scaleLabel = "Grid",
        complexityLabel = "Density",
        softnessLabel = "Weight",
        motionLabel = "Pulse",
        shaderId = 9,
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
    val touchRipples: Boolean = true,
)

@Serializable
enum class SoundTimbre(val displayName: String) {
    PURE_SINE("Pure Sine"),
    SOFT_BELL("Soft Bell"),
    UI_BLIP("UI Blip"),
    PULSE("Pulse"),
    CLICK("Click"),
}

@Serializable
enum class SoundMode(val displayName: String) {
    NOTIFICATION("Notification"),
    RINGTONE("Ringtone"),
    ALARM("Gentle Alarm"),
}

data class MotifNote(
    val beatOffset: Float,       // offset in beats from phrase start
    val semitone: Float,         // relative to base note (e.g. 0, 7, 12)
    val durationBeats: Float,    // note decay duration in beats
    val velocity: Float = 0.85f, // 0.2..1.0
    val pan: Float = 0f,         // -0.4..0.4
)

data class SoundMotif(
    val id: Int,
    val name: String,
    val mode: SoundMode,
    val baseBeatSec: Float,      // default beat length at speed=0.5
    val loopGapBeats: Float,     // silence after phrase before repeat
    val notes: List<MotifNote>,
)

object CuratedMotifs {
    val NOTIFICATION: List<SoundMotif> = listOf(
        SoundMotif(
            id = 0, name = "Single Dot", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.20f, loopGapBeats = 0.4f,
            notes = listOf(MotifNote(0f, 0f, 0.9f, 0.92f)),
        ),
        SoundMotif(
            id = 1, name = "Double Tap", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.10f, loopGapBeats = 0.6f,
            notes = listOf(
                MotifNote(0f, 0f, 0.85f, 0.84f, -0.08f),
                MotifNote(1.0f, 0f, 1.0f, 0.94f, 0.08f),
            ),
        ),
        SoundMotif(
            id = 2, name = "Rising Fifth", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.11f, loopGapBeats = 0.6f,
            notes = listOf(
                MotifNote(0f, 0f, 0.95f, 0.82f, -0.10f),
                MotifNote(1.0f, 7f, 1.35f, 0.92f, 0.10f),
            ),
        ),
        SoundMotif(
            id = 3, name = "Falling Third", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.115f, loopGapBeats = 0.6f,
            notes = listOf(
                MotifNote(0f, 4f, 0.95f, 0.88f, -0.10f),
                MotifNote(1.0f, 0f, 1.45f, 0.84f, 0.10f),
            ),
        ),
        SoundMotif(
            id = 4, name = "Soft Triad", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.085f, loopGapBeats = 0.7f,
            notes = listOf(
                MotifNote(0f, 0f, 1.1f, 0.76f, -0.14f),
                MotifNote(1.0f, 4f, 1.1f, 0.84f, 0f),
                MotifNote(2.0f, 7f, 1.6f, 0.92f, 0.14f),
            ),
        ),
        SoundMotif(
            id = 5, name = "Call & Echo", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.12f, loopGapBeats = 0.5f,
            notes = listOf(
                MotifNote(0f, 7f, 0.95f, 0.92f, -0.12f),
                MotifNote(1.25f, 7f, 1.15f, 0.46f, 0.18f),
            ),
        ),
        SoundMotif(
            id = 6, name = "Spark", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.075f, loopGapBeats = 0.6f,
            notes = listOf(
                MotifNote(0f, 0f, 0.7f, 0.78f, -0.06f),
                MotifNote(0.95f, 12f, 1.25f, 0.90f, 0.08f),
            ),
        ),
        SoundMotif(
            id = 7, name = "Confirm", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.095f, loopGapBeats = 0.6f,
            notes = listOf(
                MotifNote(0f, 2f, 0.8f, 0.80f, -0.08f),
                MotifNote(1.0f, 7f, 0.9f, 0.86f, 0.02f),
                MotifNote(2.0f, 9f, 1.5f, 0.92f, 0.12f),
            ),
        ),
    )

    val RINGTONE: List<SoundMotif> = listOf(
        SoundMotif(
            id = 0, name = "Beacon", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.135f, loopGapBeats = 6.5f,
            notes = listOf(
                MotifNote(0f, 0f, 1.2f, 0.86f, -0.10f),
                MotifNote(1.2f, 7f, 1.5f, 0.94f, 0.10f),
                MotifNote(3.4f, 0f, 1.2f, 0.72f, -0.10f),
                MotifNote(4.6f, 7f, 1.7f, 0.88f, 0.10f),
            ),
        ),
        SoundMotif(
            id = 1, name = "Two-Step", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.12f, loopGapBeats = 6.0f,
            notes = listOf(
                MotifNote(0f, 4f, 1.0f, 0.90f, -0.14f),
                MotifNote(1.0f, 0f, 1.2f, 0.82f, 0.14f),
                MotifNote(3.0f, 7f, 1.0f, 0.92f, -0.14f),
                MotifNote(4.0f, 4f, 1.5f, 0.84f, 0.14f),
            ),
        ),
        SoundMotif(
            id = 2, name = "Cadence", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.13f, loopGapBeats = 5.5f,
            notes = listOf(
                MotifNote(0f, 0f, 1.0f, 0.88f, -0.16f),
                MotifNote(1.0f, 4f, 1.0f, 0.80f, 0f),
                MotifNote(2.0f, 7f, 1.3f, 0.92f, 0.16f),
                MotifNote(4.0f, 4f, 1.0f, 0.74f, 0f),
                MotifNote(5.0f, 2f, 1.8f, 0.86f, -0.10f),
            ),
        ),
        SoundMotif(
            id = 3, name = "Minimal Pulse", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.15f, loopGapBeats = 5.0f,
            notes = listOf(
                MotifNote(0f, 0f, 0.9f, 0.92f, -0.06f),
                MotifNote(1.0f, 0f, 0.9f, 0.70f, 0.06f),
                MotifNote(2.0f, 7f, 1.4f, 0.94f, 0f),
            ),
        ),
        SoundMotif(
            id = 4, name = "Horizon Call", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.14f, loopGapBeats = 6.0f,
            notes = listOf(
                MotifNote(0f, 0f, 1.1f, 0.86f, -0.12f),
                MotifNote(1.0f, 7f, 1.1f, 0.88f, 0.04f),
                MotifNote(2.0f, 9f, 1.6f, 0.94f, 0.14f),
                MotifNote(4.5f, 7f, 1.6f, 0.78f, -0.08f),
            ),
        ),
        SoundMotif(
            id = 5, name = "Sonar", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.22f, loopGapBeats = 5.0f,
            notes = listOf(
                MotifNote(0f, 5f, 1.4f, 0.94f, 0f),
                MotifNote(1.8f, 5f, 1.2f, 0.50f, 0.16f),
                MotifNote(3.4f, 5f, 1.0f, 0.28f, -0.16f),
            ),
        ),
        SoundMotif(
            id = 6, name = "Open Fifths", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.145f, loopGapBeats = 5.5f,
            notes = listOf(
                MotifNote(0f, 0f, 1.3f, 0.88f, -0.14f),
                MotifNote(1.2f, 7f, 1.3f, 0.86f, 0.14f),
                MotifNote(2.4f, 12f, 1.8f, 0.94f, 0f),
            ),
        ),
        SoundMotif(
            id = 7, name = "Steady Tick", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.115f, loopGapBeats = 4.5f,
            notes = listOf(
                MotifNote(0f, 0f, 0.8f, 0.90f, -0.10f),
                MotifNote(1.0f, 5f, 0.8f, 0.72f, 0.10f),
                MotifNote(2.0f, 0f, 0.8f, 0.86f, -0.10f),
                MotifNote(3.0f, 7f, 1.1f, 0.94f, 0.10f),
            ),
        ),
    )

    val ALARM: List<SoundMotif> = listOf(
        SoundMotif(
            id = 0, name = "First Light", mode = SoundMode.ALARM,
            baseBeatSec = 0.22f, loopGapBeats = 7.5f,
            notes = listOf(
                MotifNote(0f, 0f, 1.5f, 0.84f, -0.12f),
                MotifNote(1.4f, 4f, 1.5f, 0.88f, 0f),
                MotifNote(2.8f, 7f, 2.0f, 0.94f, 0.12f),
            ),
        ),
        SoundMotif(
            id = 1, name = "Slow Pulse", mode = SoundMode.ALARM,
            baseBeatSec = 0.26f, loopGapBeats = 6.5f,
            notes = listOf(
                MotifNote(0f, 0f, 1.4f, 0.86f, -0.06f),
                MotifNote(1.3f, 7f, 1.8f, 0.92f, 0.06f),
            ),
        ),
        SoundMotif(
            id = 2, name = "Dawn Fifth", mode = SoundMode.ALARM,
            baseBeatSec = 0.24f, loopGapBeats = 7.0f,
            notes = listOf(
                MotifNote(0f, 2f, 1.5f, 0.82f, -0.14f),
                MotifNote(1.4f, 7f, 1.5f, 0.88f, 0.02f),
                MotifNote(2.8f, 9f, 2.0f, 0.94f, 0.14f),
            ),
        ),
        SoundMotif(
            id = 3, name = "Calm Rise", mode = SoundMode.ALARM,
            baseBeatSec = 0.20f, loopGapBeats = 7.0f,
            notes = listOf(
                MotifNote(0f, 0f, 1.3f, 0.80f, -0.16f),
                MotifNote(1.2f, 4f, 1.3f, 0.84f, -0.04f),
                MotifNote(2.4f, 7f, 1.4f, 0.88f, 0.06f),
                MotifNote(3.6f, 12f, 2.2f, 0.94f, 0.16f),
            ),
        ),
    )

    fun forMode(mode: SoundMode): List<SoundMotif> = when (mode) {
        SoundMode.NOTIFICATION -> NOTIFICATION
        SoundMode.RINGTONE -> RINGTONE
        SoundMode.ALARM -> ALARM
    }

    fun resolve(mode: SoundMode, id: Int): SoundMotif {
        val list = forMode(mode)
        return list.firstOrNull { it.id == id } ?: list.first()
    }
}

@Serializable
data class SoundSpec(
    val mode: SoundMode = SoundMode.NOTIFICATION,
    val timbre: SoundTimbre = SoundTimbre.PURE_SINE,
    val motifId: Int = 2,              // index into CuratedMotifs.forMode(mode)
    val warmth: Float = 0.50f,         // 0f..1f (0=glassy crisp, 1=warm soft)
    val pitch: Float = 0.45f,          // 0f..1f (safe studio range C4..G5)
    val speedDecay: Float = 0.50f,     // 0f..1f (0=relaxed, 1=crisp snappy)
    val space: Float = 0.16f,          // 0f..1f (mostly dry subtle stereo micro-space)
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

@Serializable
enum class WatchClockStyle(val displayName: String) {
    ANALOG("Analog"),
    DIGITAL("Digital"),
}

@Serializable
data class WatchFaceSpec(
    val clockStyle: WatchClockStyle = WatchClockStyle.ANALOG,
    val showBackgroundArt: Boolean = true,
    val backgroundDim: Float = 0.25f,
    val showSeconds: Boolean = true,
)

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
