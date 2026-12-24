package com.still.theme.engine.haptics

import com.still.theme.core.model.HapticEvent
import com.still.theme.core.model.HapticSpec
import com.still.theme.core.model.HapticStyle
import com.still.theme.core.model.NoteOnset
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

object HapticPatternSynthesizer {

    fun synthesize(spec: HapticSpec): List<HapticEvent> {
        if (spec.style == HapticStyle.CUSTOM_TAP && spec.customEvents.isNotEmpty()) {
            return spec.customEvents.map { ev ->
                ev.copy(
                    amplitude = (ev.amplitude * spec.intensity).coerceIn(0.15f, 1f),
                    crispness = spec.crispness,
                )
            }
        }
        if (spec.style == HapticStyle.AUTO_SYNCED && spec.customEvents.isNotEmpty()) {
            return spec.customEvents.map { ev ->
                ev.copy(amplitude = (ev.amplitude * spec.intensity).coerceIn(0.15f, 1f))
            }
        }

        val rng = Random(spec.seed)
        val count = (2 + (spec.pulseCount * 5f).roundToInt()).coerceIn(2, 7)
        val baseGapMs = (240 - spec.cadence * 150f).roundToInt().coerceIn(55, 280)
        val baseAmp = spec.intensity.coerceIn(0.25f, 1f)

        return when (spec.style) {
            HapticStyle.SOFT_PULSE -> List(count) { i ->
                HapticEvent(
                    delayMs = if (i == 0) 0 else baseGapMs,
                    durationMs = (95 - spec.crispness * 55f).roundToInt().coerceIn(25, 130),
                    amplitude = (baseAmp * if (i == 0) 0.9f else 0.72f).coerceIn(0.2f, 1f),
                    crispness = spec.crispness,
                )
            }
            HapticStyle.HEARTBEAT -> buildList {
                val pairs = (count / 2).coerceIn(1, 3)
                repeat(pairs) { pairIdx ->
                    add(HapticEvent(if (pairIdx == 0) 0 else baseGapMs + 180, 62, baseAmp, spec.crispness * 0.6f))
                    add(HapticEvent(95, 42, (baseAmp * 0.62f).coerceAtLeast(0.2f), spec.crispness * 0.5f))
                }
            }
            HapticStyle.CRISP_TICKS -> List(count) { i ->
                HapticEvent(
                    delayMs = if (i == 0) 0 else (baseGapMs * 0.7f).roundToInt().coerceAtLeast(45),
                    durationMs = 20,
                    amplitude = (baseAmp * (0.78f + (i % 2) * 0.18f)).coerceIn(0.2f, 1f),
                    crispness = (spec.crispness + 0.25f).coerceAtMost(1f),
                )
            }
            HapticStyle.GENTLE_SWELL -> List(count) { i ->
                val norm = if (count <= 1) 1f else i.toFloat() / (count - 1).toFloat()
                val bell = sin(norm * PI).toFloat().coerceAtLeast(0.25f)
                HapticEvent(
                    delayMs = if (i == 0) 0 else (baseGapMs * 0.65f).roundToInt(),
                    durationMs = (80 + bell * 70f).roundToInt(),
                    amplitude = (baseAmp * (0.35f + bell * 0.65f)).coerceIn(0.2f, 1f),
                    crispness = spec.crispness * 0.35f,
                )
            }
            HapticStyle.MINIMAL_MORSE -> List(count) { i ->
                val isDash = (i % 3 == 1) || (rng.nextFloat() < 0.28f)
                HapticEvent(
                    delayMs = if (i == 0) 0 else baseGapMs,
                    durationMs = if (isDash) 135 else 38,
                    amplitude = (baseAmp * if (isDash) 0.92f else 0.72f).coerceIn(0.2f, 1f),
                    crispness = if (isDash) 0.4f else 0.85f,
                )
            }
            HapticStyle.CUSTOM_TAP, HapticStyle.AUTO_SYNCED -> listOf(
                HapticEvent(0, 65, baseAmp, spec.crispness),
                HapticEvent(baseGapMs, 48, baseAmp * 0.75f, spec.crispness),
            )
        }
    }

    /**
     * Converts generated acoustic note onsets into a tightly synchronized haptic pattern.
     */
    fun fromAudioOnsets(
        onsets: List<NoteOnset>,
        intensity: Float = 0.78f,
        crispness: Float = 0.6f,
        maxEvents: Int = 12,
    ): HapticSpec {
        if (onsets.isEmpty()) {
            return HapticSpec(style = HapticStyle.SOFT_PULSE, intensity = intensity, crispness = crispness)
        }
        val selected = onsets.take(maxEvents)
        val events = mutableListOf<HapticEvent>()
        var prevEndMs = 0
        for ((idx, onset) in selected.withIndex()) {
            val startMs = onset.timeMs.coerceAtLeast(prevEndMs)
            val delay = if (idx == 0) 0 else (startMs - prevEndMs).coerceIn(30, 1200)
            val dur = (onset.durationMs * 0.42f).roundToInt().coerceIn(22, 140)
            events += HapticEvent(
                delayMs = delay,
                durationMs = dur,
                amplitude = (onset.velocity * intensity).coerceIn(0.25f, 1f),
                crispness = crispness,
            )
            prevEndMs = startMs + dur
        }
        return HapticSpec(
            style = HapticStyle.AUTO_SYNCED,
            intensity = intensity,
            crispness = crispness,
            customEvents = events,
        )
    }

    /**
     * Renders a resonant 140 Hz haptic carrier PCM channel aligned with the event list for OGG embedding.
     */
    fun renderHapticPcmTrack(
        events: List<HapticEvent>,
        totalFrames: Int,
        sampleRate: Int,
    ): FloatArray {
        val out = FloatArray(totalFrames)
        var cursorMs = 0
        val carrierHz = 140.0
        for (ev in events) {
            cursorMs += ev.delayMs
            val startFrame = (cursorMs * sampleRate / 1000L).toInt().coerceAtLeast(0)
            val durFrames = (ev.durationMs * sampleRate / 1000L).toInt().coerceAtLeast(1)
            val endFrame = (startFrame + durFrames).coerceAtMost(totalFrames)
            for (i in startFrame until endFrame) {
                val u = (i - startFrame).toFloat() / durFrames.toFloat()
                val env = sin(u * PI).toFloat()
                val t = i.toDouble() / sampleRate
                out[i] = (out[i] + sin(2.0 * PI * carrierHz * t).toFloat() * env * ev.amplitude).coerceIn(-0.98f, 0.98f)
            }
            cursorMs += ev.durationMs
        }
        return out
    }
}
