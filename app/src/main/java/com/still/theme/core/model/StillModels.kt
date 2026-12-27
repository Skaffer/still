package com.still.theme.core.model

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 4 curated flagship OLED-first generative wallpaper styles sharing razor-thin luminous line craft.
 */
@Serializable
enum class WallpaperStyle(
    val displayName: String,
    val subtitle: String,
    val scaleLabel: String,
    val complexityLabel: String,
    val softnessLabel: String,
    val motionLabel: String,
    val shaderId: Int,
) {
    PHOENIX_PLUME(
        displayName = "Phoenix Plume",
        subtitle = "Sweeping ember feather strands",
        scaleLabel = "Sweep",
        complexityLabel = "Strands",
        softnessLabel = "Glow",
        motionLabel = "Sway & Flow",
        shaderId = 0,
    ),
    LUMINOUS_RIBBONS(
        displayName = "Luminous Ribbons",
        subtitle = "Sculptural silk filament curves",
        scaleLabel = "Curve",
        complexityLabel = "Filaments",
        softnessLabel = "Glow",
        motionLabel = "Drift",
        shaderId = 1,
    ),
    SOLAR_CORONA(
        displayName = "Solar Corona",
        subtitle = "Luminous eclipse halo & micro-rays",
        scaleLabel = "Radius",
        complexityLabel = "Rays",
        softnessLabel = "Glow",
        motionLabel = "Orbit",
        shaderId = 2,
    ),
    CREST_HORIZON(
        displayName = "Crest Horizon",
        subtitle = "Rim-lit atmospheric ridges & mist",
        scaleLabel = "Horizon",
        complexityLabel = "Ridges",
        softnessLabel = "Mist & Rim",
        motionLabel = "Drift",
        shaderId = 3,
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

    val phaseOffset = dayPhase - 0.5f
    if (abs(phaseOffset) > 0.01f) {
        if (isBackground) {
            l = if (isDark) {
                (l + phaseOffset * 0.05f).coerceIn(0.02f, 0.16f)
            } else {
                (l + phaseOffset * 0.06f).coerceIn(0.80f, 0.97f)
            }
        } else {
            l = (l + phaseOffset * 0.06f).coerceIn(0.08f, 0.92f)
            s = (s + phaseOffset * 0.04f).coerceIn(0f, 0.85f)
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

/**
 * 9 curated OLED-first palettes tuned specifically for luminous razor-thin line art.
 */
object MinimalPalettes {
    val ALL: List<MinimalPalette> = listOf(
        MinimalPalette(0, "Obsidian Amber", 0x0C0A09, 0x33271E, 0x8F6A47, 0xE8B986, isDark = true),
        MinimalPalette(1, "Obsidian Chalk", 0x0A0A09, 0x222220, 0x6B6A64, 0xF0EEE7, isDark = true),
        MinimalPalette(2, "Midnight Cobalt", 0x090D16, 0x1E2B42, 0x526E9C, 0xBDD1F0, isDark = true),
        MinimalPalette(3, "Deep Forest", 0x0A100D, 0x1E3129, 0x517365, 0xBDD6C9, isDark = true),
        MinimalPalette(4, "Carbon Rose", 0x100B0D, 0x34232A, 0x8B5C6A, 0xE3B7C0, isDark = true),
        MinimalPalette(5, "Nocturne Teal", 0x081012, 0x193138, 0x457480, 0xA8D4DE, isDark = true),
        MinimalPalette(6, "Smoked Clay", 0x110D0B, 0x3A2720, 0x99604B, 0xE6B09A, isDark = true),
        MinimalPalette(7, "Warm Stone", 0xF3EFE8, 0xDBD2C4, 0x8E8375, 0x3F3830, isDark = false),
        MinimalPalette(8, "Nordic Paper", 0xECF0F3, 0xC4CFD8, 0x677B8B, 0x24333F, isDark = false),
    )

    fun byId(id: Int): MinimalPalette = ALL.firstOrNull { it.id == id } ?: ALL.first()
}

@Serializable
data class WallpaperSpec(
    val style: WallpaperStyle = WallpaperStyle.PHOENIX_PLUME,
    val paletteId: Int = 0,
    val accentShift: Float = 0f,       // -1f..1f
    val scale: Float = 0.52f,          // 0f..1f
    val complexity: Float = 0.56f,     // 0f..1f
    val softness: Float = 0.50f,       // 0f..1f
    val motionSpeed: Float = 0.42f,    // 0f..1f
    val seed: Int = 1042,
    val tiltParallax: Boolean = true,
    val touchRipples: Boolean = true,
)

/**
 * 5 unmistakably distinct, studio-sculpted UI/minimalist voices (glossy stereo detune + onset sheen).
 */
@Serializable
enum class SoundTimbre(val displayName: String) {
    CRYSTAL("Crystal"),
    CHIME("Chime"),
    DEW("Dew"),
    VELVET("Velvet"),
    TICK("Tick"),
}

@Serializable
enum class SoundMode(val displayName: String) {
    NOTIFICATION("Notification"),
    RINGTONE("Ringtone"),
    ALARM("Gentle Alarm"),
}

data class MotifNote(
    val beatOffset: Float,       // offset in beats from phrase start
    val semitone: Float,         // relative to base note
    val durationBeats: Float,    // decay duration in beats
    val velocity: Float = 0.85f, // 0.2..1.0
    val pan: Float = 0f,         // -0.45..0.45
)

data class SoundMotif(
    val id: Int,
    val name: String,
    val mode: SoundMode,
    val baseBeatSec: Float,
    val loopGapBeats: Float,
    val notes: List<MotifNote>,
)

object CuratedMotifs {
    val NOTIFICATION: List<SoundMotif> = listOf(
        SoundMotif(
            id = 0, name = "Single Dot", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.22f, loopGapBeats = 0.4f,
            notes = listOf(MotifNote(0f, 0f, 1.0f, 0.92f)),
        ),
        SoundMotif(
            id = 1, name = "Double Tap", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.095f, loopGapBeats = 0.5f,
            notes = listOf(
                MotifNote(0f, 0f, 0.85f, 0.80f, -0.12f),
                MotifNote(1.0f, 0f, 1.15f, 0.94f, 0.12f),
            ),
        ),
        SoundMotif(
            id = 2, name = "Rising Fifth", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.105f, loopGapBeats = 0.5f,
            notes = listOf(
                MotifNote(0f, 0f, 1.0f, 0.82f, -0.14f),
                MotifNote(1.0f, 7f, 1.45f, 0.94f, 0.14f),
            ),
        ),
        SoundMotif(
            id = 3, name = "Warm Ninth", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.09f, loopGapBeats = 0.6f,
            notes = listOf(
                MotifNote(0f, 0f, 1.25f, 0.78f, -0.16f),
                MotifNote(0.85f, 7f, 1.3f, 0.86f, 0f),
                MotifNote(1.75f, 14f, 1.75f, 0.90f, 0.16f),
            ),
        ),
        SoundMotif(
            id = 4, name = "Falling Third", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.11f, loopGapBeats = 0.5f,
            notes = listOf(
                MotifNote(0f, 4f, 1.0f, 0.88f, -0.12f),
                MotifNote(1.0f, 0f, 1.5f, 0.84f, 0.12f),
            ),
        ),
        SoundMotif(
            id = 5, name = "Call & Echo", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.115f, loopGapBeats = 0.5f,
            notes = listOf(
                MotifNote(0f, 7f, 1.0f, 0.94f, -0.14f),
                MotifNote(1.3f, 7f, 1.2f, 0.44f, 0.22f),
            ),
        ),
        SoundMotif(
            id = 6, name = "Spark", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.075f, loopGapBeats = 0.5f,
            notes = listOf(
                MotifNote(0f, 0f, 0.8f, 0.76f, -0.08f),
                MotifNote(0.95f, 12f, 1.35f, 0.92f, 0.10f),
            ),
        ),
        SoundMotif(
            id = 7, name = "Confirm", mode = SoundMode.NOTIFICATION,
            baseBeatSec = 0.09f, loopGapBeats = 0.5f,
            notes = listOf(
                MotifNote(0f, 2f, 0.85f, 0.78f, -0.12f),
                MotifNote(1.0f, 7f, 1.0f, 0.86f, 0.02f),
                MotifNote(2.0f, 9f, 1.6f, 0.94f, 0.14f),
            ),
        ),
    )

    /**
     * Polished 2-part A/B call-and-response ringtone motifs (clean, musical, minimal).
     */
    val RINGTONE: List<SoundMotif> = listOf(
        SoundMotif(
            id = 0, name = "Horizon Call", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.14f, loopGapBeats = 5.5f,
            notes = listOf(
                // A: Open rising call
                MotifNote(0f, 0f, 1.3f, 0.84f, -0.16f),
                MotifNote(1.0f, 7f, 1.3f, 0.88f, 0f),
                MotifNote(2.0f, 9f, 1.8f, 0.94f, 0.16f),
                // B: Warm resolving answer
                MotifNote(5.0f, 7f, 1.2f, 0.82f, 0.14f),
                MotifNote(6.0f, 4f, 1.2f, 0.78f, -0.04f),
                MotifNote(7.0f, 2f, 2.0f, 0.86f, -0.16f),
            ),
        ),
        SoundMotif(
            id = 1, name = "Beacon", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.13f, loopGapBeats = 5.0f,
            notes = listOf(
                // A: Crisp beacon fifth
                MotifNote(0f, 0f, 1.1f, 0.86f, -0.14f),
                MotifNote(1.0f, 7f, 1.6f, 0.94f, 0.14f),
                MotifNote(2.5f, 4f, 1.4f, 0.74f, 0f),
                // B: Lifted answer with octave sparkle
                MotifNote(5.5f, 0f, 1.1f, 0.82f, -0.14f),
                MotifNote(6.5f, 7f, 1.3f, 0.88f, 0.08f),
                MotifNote(7.5f, 12f, 2.0f, 0.92f, 0.18f),
            ),
        ),
        SoundMotif(
            id = 2, name = "Stillness", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.155f, loopGapBeats = 5.0f,
            notes = listOf(
                // A: Major-9 shimmer
                MotifNote(0f, 0f, 1.8f, 0.80f, -0.18f),
                MotifNote(0.9f, 4f, 1.6f, 0.76f, -0.04f),
                MotifNote(1.8f, 7f, 1.6f, 0.86f, 0.10f),
                MotifNote(2.7f, 14f, 2.2f, 0.92f, 0.20f),
                // B: Soft descending breath
                MotifNote(6.0f, 11f, 1.5f, 0.80f, 0.14f),
                MotifNote(7.0f, 7f, 2.1f, 0.86f, -0.14f),
            ),
        ),
        SoundMotif(
            id = 3, name = "Two-Step", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.125f, loopGapBeats = 4.5f,
            notes = listOf(
                // A: Playful clean pair
                MotifNote(0f, 4f, 1.0f, 0.88f, -0.16f),
                MotifNote(1.0f, 0f, 1.2f, 0.78f, 0.16f),
                MotifNote(2.5f, 7f, 1.0f, 0.90f, -0.16f),
                MotifNote(3.5f, 4f, 1.4f, 0.82f, 0.16f),
                // B: Gentle turn-around
                MotifNote(6.0f, 9f, 1.0f, 0.92f, -0.12f),
                MotifNote(7.0f, 7f, 1.0f, 0.80f, 0.08f),
                MotifNote(8.0f, 4f, 1.8f, 0.84f, 0.16f),
            ),
        ),
        SoundMotif(
            id = 4, name = "Pulse Groove", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.12f, loopGapBeats = 4.5f,
            notes = listOf(
                // A: Crisp rhythmic telemetry
                MotifNote(0f, 0f, 0.9f, 0.90f, -0.10f),
                MotifNote(1.0f, 0f, 0.8f, 0.66f, 0.10f),
                MotifNote(2.0f, 7f, 1.3f, 0.94f, 0f),
                MotifNote(3.5f, 5f, 1.1f, 0.76f, -0.14f),
                // B: Answering pulse
                MotifNote(5.5f, 0f, 0.9f, 0.88f, -0.10f),
                MotifNote(6.5f, 7f, 0.9f, 0.80f, 0.10f),
                MotifNote(7.5f, 9f, 1.6f, 0.94f, 0.16f),
            ),
        ),
        SoundMotif(
            id = 5, name = "Sonar", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.18f, loopGapBeats = 4.5f,
            notes = listOf(
                // A: Deep ping + stereo echoes
                MotifNote(0f, 5f, 1.5f, 0.94f, 0f),
                MotifNote(1.5f, 5f, 1.2f, 0.50f, 0.22f),
                MotifNote(3.0f, 12f, 1.5f, 0.82f, -0.18f),
                // B: Soft harmonic echo
                MotifNote(5.5f, 7f, 1.5f, 0.88f, -0.10f),
                MotifNote(7.0f, 7f, 1.2f, 0.44f, 0.20f),
            ),
        ),
        SoundMotif(
            id = 6, name = "Open Fifths", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.145f, loopGapBeats = 5.0f,
            notes = listOf(
                // A: Ascending open fifths
                MotifNote(0f, 0f, 1.4f, 0.86f, -0.16f),
                MotifNote(1.1f, 7f, 1.4f, 0.88f, 0.06f),
                MotifNote(2.2f, 12f, 1.8f, 0.94f, 0.18f),
                // B: Balanced mirror
                MotifNote(5.2f, 9f, 1.3f, 0.82f, 0.14f),
                MotifNote(6.3f, 7f, 1.8f, 0.88f, -0.14f),
            ),
        ),
        SoundMotif(
            id = 7, name = "Steady Tick", mode = SoundMode.RINGTONE,
            baseBeatSec = 0.115f, loopGapBeats = 4.0f,
            notes = listOf(
                // A
                MotifNote(0f, 0f, 0.85f, 0.90f, -0.12f),
                MotifNote(1.0f, 5f, 0.85f, 0.72f, 0.12f),
                MotifNote(2.0f, 0f, 0.85f, 0.84f, -0.12f),
                MotifNote(3.0f, 7f, 1.2f, 0.94f, 0.12f),
                // B
                MotifNote(5.5f, 2f, 0.85f, 0.86f, -0.12f),
                MotifNote(6.5f, 7f, 0.85f, 0.78f, 0.12f),
                MotifNote(7.5f, 9f, 1.4f, 0.92f, 0f),
            ),
        ),
    )

    val ALARM: List<SoundMotif> = listOf(
        SoundMotif(
            id = 0, name = "First Light", mode = SoundMode.ALARM,
            baseBeatSec = 0.22f, loopGapBeats = 6.5f,
            notes = listOf(
                MotifNote(0f, 0f, 1.6f, 0.82f, -0.16f),
                MotifNote(1.3f, 4f, 1.6f, 0.86f, 0f),
                MotifNote(2.6f, 7f, 2.2f, 0.94f, 0.16f),
                MotifNote(4.2f, 12f, 2.4f, 0.88f, 0.08f),
            ),
        ),
        SoundMotif(
            id = 1, name = "Slow Pulse", mode = SoundMode.ALARM,
            baseBeatSec = 0.25f, loopGapBeats = 6.0f,
            notes = listOf(
                MotifNote(0f, 0f, 1.5f, 0.84f, -0.10f),
                MotifNote(1.3f, 7f, 2.0f, 0.92f, 0.10f),
                MotifNote(3.0f, 4f, 1.8f, 0.80f, 0f),
            ),
        ),
        SoundMotif(
            id = 2, name = "Dawn Fifth", mode = SoundMode.ALARM,
            baseBeatSec = 0.23f, loopGapBeats = 6.5f,
            notes = listOf(
                MotifNote(0f, 2f, 1.6f, 0.80f, -0.16f),
                MotifNote(1.4f, 7f, 1.6f, 0.86f, 0.02f),
                MotifNote(2.8f, 9f, 2.2f, 0.94f, 0.16f),
            ),
        ),
        SoundMotif(
            id = 3, name = "Calm Rise", mode = SoundMode.ALARM,
            baseBeatSec = 0.20f, loopGapBeats = 6.5f,
            notes = listOf(
                MotifNote(0f, 0f, 1.4f, 0.78f, -0.18f),
                MotifNote(1.2f, 4f, 1.4f, 0.84f, -0.04f),
                MotifNote(2.4f, 7f, 1.6f, 0.88f, 0.08f),
                MotifNote(3.6f, 12f, 2.4f, 0.94f, 0.18f),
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
    val timbre: SoundTimbre = SoundTimbre.CRYSTAL,
    val motifId: Int = 2,
    val warmth: Float = 0.45f,
    val pitch: Float = 0.46f,
    val speedDecay: Float = 0.52f,
    val space: Float = 0.22f,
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
    val amplitude: Float,
    val crispness: Float = 0.5f,
)

@Serializable
data class HapticSpec(
    val style: HapticStyle = HapticStyle.SOFT_PULSE,
    val cadence: Float = 0.5f,
    val intensity: Float = 0.7f,
    val crispness: Float = 0.5f,
    val pulseCount: Float = 0.4f,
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
