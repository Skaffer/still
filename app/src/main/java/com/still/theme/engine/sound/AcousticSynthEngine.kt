package com.still.theme.engine.sound

import com.still.theme.core.model.GeneratedAudio
import com.still.theme.core.model.NoteOnset
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SoundTimbre
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Pure Kotlin deterministic acoustic-inspired procedural DSP synthesizer.
 * Renders 48 kHz stereo PCM with subtle stereo room reverb, soft-knee peak limiting, and exact note onsets.
 */
object AcousticSynthEngine {
    const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI

    fun generate(spec: SoundSpec): GeneratedAudio {
        val rng = Random(spec.seed)
        val durationSec = when (spec.mode) {
            SoundMode.NOTIFICATION -> 0.22f + (1f - spec.speedDecay) * 0.46f
            SoundMode.RINGTONE -> 3.8f + (1f - spec.speedDecay) * 2.0f
            SoundMode.ALARM -> 12.0f + (1f - spec.speedDecay) * 4.0f
        }
        val frameCount = (durationSec * SAMPLE_RATE).roundToInt().coerceAtLeast(SAMPLE_RATE / 6)
        val left = FloatArray(frameCount)
        val right = FloatArray(frameCount)
        val onsets = mutableListOf<NoteOnset>()

        val baseMidi = when (spec.mode) {
            SoundMode.NOTIFICATION -> 72f + spec.pitch * 16f  // C5..E6 crisp digital range
            SoundMode.RINGTONE -> 69f + spec.pitch * 15f      // A4..C6 clear modern ring range
            SoundMode.ALARM -> 64f + spec.pitch * 14f         // E4..F#5 gentle wake-up range
        }

        when (spec.mode) {
            SoundMode.NOTIFICATION -> renderNotification(spec, rng, baseMidi, left, right, onsets)
            SoundMode.RINGTONE -> renderRingtone(spec, rng, baseMidi, durationSec, left, right, onsets)
            SoundMode.ALARM -> renderAlarm(spec, rng, baseMidi, durationSec, left, right, onsets)
        }

        // Clean one-pole low-pass filter controlled by warmth slider
        val cutoffHz = 1400f + (1f - spec.warmth) * 6400f
        val rc = 1.0 / (TWO_PI * cutoffHz)
        val dt = 1.0 / SAMPLE_RATE
        val alpha = (dt / (rc + dt)).toFloat()
        applyOnePoleLowPass(left, alpha)
        applyOnePoleLowPass(right, alpha)

        // Clean dry minimal space so digital tones stay crisp and unified
        val reverbWet = when (spec.mode) {
            SoundMode.NOTIFICATION -> 0.03f + spec.warmth * 0.045f
            SoundMode.RINGTONE -> 0.05f + spec.warmth * 0.05f
            SoundMode.ALARM -> 0.08f + spec.warmth * 0.06f
        }
        applySubtleReverb(left, right, wet = reverbWet)

        // Seamless edge fades so loops never click
        val fadeInFrames = (SAMPLE_RATE * 0.006f).roundToInt()
        val fadeOutFrames = (SAMPLE_RATE * if (spec.mode == SoundMode.NOTIFICATION) 0.025f else 0.06f).roundToInt()
        for (i in 0 until fadeInFrames.coerceAtMost(frameCount)) {
            val g = i.toFloat() / fadeInFrames
            left[i] *= g
            right[i] *= g
        }
        for (i in 0 until fadeOutFrames.coerceAtMost(frameCount)) {
            val idx = frameCount - 1 - i
            val g = i.toFloat() / fadeOutFrames
            left[idx] *= g
            right[idx] *= g
        }

        // Normalize & soft-limit so peak stays cleanly <= 0.90
        var peak = 0.0001f
        for (i in 0 until frameCount) {
            val a = maxOf(abs(left[i]), abs(right[i]))
            if (a > peak) peak = a
        }
        val targetPeak = 0.86f
        val normGain = (targetPeak / peak).coerceAtMost(3.0f)

        val pcmStereo = ShortArray(frameCount * 2)
        for (i in 0 until frameCount) {
            val l = tanh((left[i] * normGain).toDouble()).toFloat().coerceIn(-0.94f, 0.94f)
            val r = tanh((right[i] * normGain).toDouble()).toFloat().coerceIn(-0.94f, 0.94f)
            pcmStereo[i * 2] = (l * Short.MAX_VALUE).roundToInt().toShort()
            pcmStereo[i * 2 + 1] = (r * Short.MAX_VALUE).roundToInt().toShort()
        }

        val waveformPreview = buildWaveformPreview(left, right, normGain, buckets = 64)
        return GeneratedAudio(
            pcmStereo = pcmStereo,
            sampleRate = SAMPLE_RATE,
            durationMs = (frameCount * 1000L / SAMPLE_RATE).toInt(),
            onsets = onsets.sortedBy { it.timeMs },
            waveformPreview = waveformPreview,
        )
    }

    private fun renderNotification(
        spec: SoundSpec,
        rng: Random,
        baseMidi: Float,
        left: FloatArray,
        right: FloatArray,
        onsets: MutableList<NoteOnset>,
    ) {
        val scale = spec.scale.semitones
        val noteCount = when {
            spec.complexity < 0.34f -> 1
            spec.complexity < 0.72f -> 2
            else -> 3
        }
        val spacingSec = 0.068f + (1f - spec.speedDecay) * 0.072f
        val startOffsetSec = 0.012f

        // Clean ascending or descending digital interval choice
        val ascending = rng.nextBoolean()
        var idx = if (ascending) rng.nextInt(2) else 3 + rng.nextInt(2)
        for (i in 0 until noteCount) {
            if (i > 0) {
                val step = 1 + rng.nextInt(2)
                idx = if (ascending) (idx + step).coerceAtMost(scale.lastIndex) else (idx - step).coerceAtLeast(0)
            }
            val freq = midiToHz(baseMidi + scale[idx])
            val startSec = startOffsetSec + i * spacingSec
            val decaySec = if (spec.timbre == SoundTimbre.TACTILE_CLICK) {
                0.08f + (1f - spec.speedDecay) * 0.08f
            } else {
                0.10f + (1f - spec.speedDecay) * 0.24f
            }
            val vel = when {
                noteCount == 1 -> 0.92f
                i == 0 -> 0.88f
                i == noteCount - 1 -> 0.78f
                else -> 0.70f
            }
            val pan = (i - (noteCount - 1) * 0.5f) * 0.18f
            renderNote(spec.timbre, freq, startSec, decaySec, vel, pan, spec.warmth, rng, left, right)
            onsets += NoteOnset(
                timeMs = (startSec * 1000f).roundToInt(),
                velocity = vel,
                durationMs = (decaySec * 450f).roundToInt().coerceAtLeast(28),
                frequencyHz = freq,
            )
        }
    }

    /**
     * Crisp, repeating minimalist digital ring pattern:
     * a tight rhythmic pulse cell (2–5 blips) followed by a clean breathing pause — no slow song chords.
     */
    private fun renderRingtone(
        spec: SoundSpec,
        rng: Random,
        baseMidi: Float,
        durationSec: Float,
        left: FloatArray,
        right: FloatArray,
        onsets: MutableList<NoteOnset>,
    ) {
        val scale = spec.scale.semitones
        val cellNotes = (2 + (spec.complexity * 3.2f).roundToInt()).coerceIn(2, 5)
        val stepSec = 0.095f + (1f - spec.speedDecay) * 0.085f
        val pulseDecaySec = if (spec.timbre == SoundTimbre.TACTILE_CLICK) {
            0.065f + (1f - spec.speedDecay) * 0.045f
        } else {
            0.085f + (1f - spec.speedDecay) * 0.11f
        }
        val phraseGapSec = 0.28f + (1f - spec.speedDecay) * 0.34f

        // Generate one memorable, cohesive digital motif cell
        val degrees = IntArray(cellNotes) { i ->
            if (i == 0) rng.nextInt(2)
            else rng.nextInt(scale.size.coerceAtMost(6))
        }
        val accentMask = BooleanArray(cellNotes) { i -> i == 0 || (i == cellNotes - 1 && cellNotes >= 4) }
        val microSync = FloatArray(cellNotes) { i ->
            if (i > 0 && rng.nextFloat() < 0.25f) stepSec * 1.45f else stepSec
        }

        var timeSec = 0.06f
        var phrase = 0
        while (timeSec < durationSec - 0.38f) {
            var cursor = timeSec
            for (i in 0 until cellNotes) {
                if (cursor >= durationSec - 0.18f) break
                // Subtle variation on alternate phrases (keeps pattern hypnotic, not robotic)
                val degShift = if (phrase % 2 == 1 && i == cellNotes - 1) 1 else 0
                val deg = (degrees[i] + degShift).coerceIn(0, scale.lastIndex)
                val freq = midiToHz(baseMidi + scale[deg])
                val vel = if (accentMask[i]) 0.90f else 0.64f
                val pan = ((i.toFloat() / (cellNotes - 1).coerceAtLeast(1)) - 0.5f) * 0.30f

                renderNote(spec.timbre, freq, cursor, pulseDecaySec, vel, pan, spec.warmth, rng, left, right)
                onsets += NoteOnset(
                    timeMs = (cursor * 1000f).roundToInt(),
                    velocity = vel,
                    durationMs = (pulseDecaySec * 480f).roundToInt().coerceAtLeast(28),
                    frequencyHz = freq,
                )
                cursor += microSync[i]
            }
            // Alternate tight double-ring feel with calm pause
            val gap = if (phrase % 2 == 0) phraseGapSec * 0.72f else phraseGapSec * 1.25f
            timeSec = cursor + gap
            phrase++
        }
    }

    /**
     * Cohesive minimalist digital alarm: repeating clean 3-pulse telemetry cells that gently brighten & rise.
     */
    private fun renderAlarm(
        spec: SoundSpec,
        rng: Random,
        baseMidi: Float,
        durationSec: Float,
        left: FloatArray,
        right: FloatArray,
        onsets: MutableList<NoteOnset>,
    ) {
        val scale = spec.scale.semitones
        val cellNotes = (2 + (spec.complexity * 2.4f).roundToInt()).coerceIn(2, 4)
        val degrees = IntArray(cellNotes) { i -> (i * 2) % scale.size.coerceAtMost(6) }
        val baseStepSec = 0.14f + (1f - spec.speedDecay) * 0.10f
        val baseGapSec = 0.95f + (1f - spec.speedDecay) * 0.65f

        var timeSec = 0.10f
        var cycle = 0
        while (timeSec < durationSec - 0.65f) {
            val progress = (timeSec / durationSec).coerceIn(0f, 1f)
            val crescendo = 0.18f + 0.82f * progress.pow(1.25f)
            val liftSemis = if (progress > 0.62f && cycle % 2 == 1) 12f else 0f
            val stepSec = baseStepSec * (1.0f - progress * 0.18f)

            var cursor = timeSec
            for (i in 0 until cellNotes) {
                if (cursor >= durationSec - 0.25f) break
                val freq = midiToHz(baseMidi + scale[degrees[i]] + liftSemis)
                val decay = 0.11f + (1f - spec.speedDecay) * 0.16f
                val pan = ((i.toFloat() / (cellNotes - 1).coerceAtLeast(1)) - 0.5f) * 0.24f
                renderNote(spec.timbre, freq, cursor, decay, crescendo * (0.85f - i * 0.08f), pan, spec.warmth, rng, left, right)
                onsets += NoteOnset(
                    timeMs = (cursor * 1000f).roundToInt(),
                    velocity = crescendo,
                    durationMs = (decay * 450f).roundToInt().coerceAtLeast(30),
                    frequencyHz = freq,
                )
                cursor += stepSec
            }
            timeSec = cursor + baseGapSec * (1.0f - progress * 0.35f)
            cycle++
        }
    }

    private fun renderNote(
        timbre: SoundTimbre,
        freqHz: Float,
        startSec: Float,
        decaySec: Float,
        velocity: Float,
        pan: Float,
        warmth: Float,
        rng: Random,
        left: FloatArray,
        right: FloatArray,
    ) {
        val startIdx = (startSec * SAMPLE_RATE).roundToInt().coerceAtLeast(0)
        val noteFrames = (decaySec * SAMPLE_RATE).roundToInt()
        val endIdx = (startIdx + noteFrames).coerceAtMost(left.size)
        if (startIdx >= endIdx) return

        val gainL = velocity * ((1f - pan) * 0.5f).coerceIn(0.15f, 1f) * 0.85f
        val gainR = velocity * ((1f + pan) * 0.5f).coerceIn(0.15f, 1f) * 0.85f
        val harmonicBright = 0.25f + (1f - warmth) * 0.75f

        for (idx in startIdx until endIdx) {
            val t = (idx - startIdx).toDouble() / SAMPLE_RATE
            val normT = t / decaySec
            val sig = when (timbre) {
                SoundTimbre.SOFT_BEEP -> {
                    // Silky rounded sine micro-beep with calm raised-cosine envelope
                    val env = if (normT < 0.14) {
                        0.5 * (1.0 - kotlin.math.cos(PI * (normT / 0.14)))
                    } else {
                        val rem = ((1.0 - normT) / 0.86).coerceIn(0.0, 1.0)
                        0.5 * (1.0 - kotlin.math.cos(PI * rem))
                    }
                    val pure = sin(TWO_PI * freqHz * t)
                    val subtle2 = sin(TWO_PI * freqHz * 2.0 * t) * 0.09 * harmonicBright
                    (pure + subtle2) * env
                }
                SoundTimbre.DIGITAL_PING -> {
                    // Clean minimal 2-operator FM ping (calm crystalline digital bell)
                    val attack = (1.0 - exp(-t * 480.0))
                    val env = attack * exp(-t * (6.8 / decaySec))
                    val modIndex = (0.45 + harmonicBright * 1.15) * exp(-t * 24.0)
                    val mod = sin(TWO_PI * freqHz * 2.0 * t) * modIndex
                    sin(TWO_PI * freqHz * t + mod) * env
                }
                SoundTimbre.MICRO_PULSE -> {
                    // Crisp soft-filtered digital triangle pulse (Braun / Nothing vibe)
                    val attack = (1.0 - exp(-t * 620.0))
                    val env = attack * exp(-t * (11.5 / decaySec))
                    val phase = (freqHz * t) % 1.0
                    val tri = 4.0 * abs(phase - 0.5) - 1.0
                    val s = sin(TWO_PI * freqHz * t)
                    (s * 0.65 + tri * (0.28 + harmonicBright * 0.18)) * env
                }
                SoundTimbre.CLEAN_BLIP -> {
                    // Minimal UI pitch-glide blip (soft upward digital chirp)
                    val glide = freqHz * (0.86 + 0.24 * (1.0 - exp(-t * 44.0)))
                    val attack = (1.0 - exp(-t * 500.0))
                    val env = attack * exp(-t * (9.5 / decaySec))
                    sin(TWO_PI * glide * t) * env
                }
                SoundTimbre.SOFT_DROP -> {
                    // Pure clean pitch-rising resonant droplet
                    val sweep = freqHz * (0.68 + 0.42 * (1.0 - exp(-t * 28.0)))
                    val attack = (1.0 - exp(-t * 220.0))
                    val env = attack * exp(-t * (8.5 / decaySec))
                    sin(TWO_PI * sweep * t) * env * (1.0 - normT * 0.2)
                }
                SoundTimbre.TACTILE_CLICK -> {
                    // Crisp damped wooden micro-tap
                    val bodyEnv = exp(-t * 58.0)
                    val clickEnv = exp(-t * 260.0)
                    val body = sin(TWO_PI * (freqHz * 0.5 + 140.0) * t) * bodyEnv
                    val tap = (rng.nextFloat() * 2f - 1f) * 0.35 * clickEnv
                    (body * 0.85 + tap * harmonicBright)
                }
            }.toFloat()

            left[idx] += sig * gainL
            right[idx] += sig * gainR
        }
    }

    private fun applyOnePoleLowPass(buffer: FloatArray, alpha: Float) {
        var prev = 0f
        for (i in buffer.indices) {
            prev += alpha * (buffer[i] - prev)
            buffer[i] = prev
        }
    }

    private fun applySubtleReverb(left: FloatArray, right: FloatArray, wet: Float) {
        val dL1 = (SAMPLE_RATE * 0.067).toInt()
        val dR1 = (SAMPLE_RATE * 0.083).toInt()
        val dL2 = (SAMPLE_RATE * 0.131).toInt()
        val dR2 = (SAMPLE_RATE * 0.149).toInt()
        for (i in dL1 until left.size) left[i] += left[i - dL1] * wet * 0.55f
        for (i in dR1 until right.size) right[i] += right[i - dR1] * wet * 0.55f
        for (i in dL2 until left.size) left[i] += right[i - dL2] * wet * 0.25f
        for (i in dR2 until right.size) right[i] += left[i - dR2] * wet * 0.25f
    }

    private fun buildWaveformPreview(
        left: FloatArray,
        right: FloatArray,
        normGain: Float,
        buckets: Int,
    ): List<Float> {
        val step = (left.size / buckets).coerceAtLeast(1)
        return List(buckets) { b ->
            val start = b * step
            val end = (start + step).coerceAtMost(left.size)
            var maxAbs = 0f
            for (i in start until end) {
                val m = (abs(left[i]) + abs(right[i])) * 0.5f * normGain
                if (m > maxAbs) maxAbs = m
            }
            maxAbs.coerceIn(0.04f, 1f)
        }
    }

    private fun midiToHz(midi: Float): Float = (440.0 * 2.0.pow((midi - 69.0) / 12.0)).toFloat()
}
