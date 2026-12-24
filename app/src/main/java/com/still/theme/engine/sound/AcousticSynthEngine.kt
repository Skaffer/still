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
            SoundMode.NOTIFICATION -> 0.22f + (1f - spec.speedDecay) * 0.50f
            SoundMode.RINGTONE -> 8.0f + (1f - spec.speedDecay) * 6.0f
            SoundMode.ALARM -> 18.0f + (1f - spec.speedDecay) * 6.0f
        }
        val frameCount = (durationSec * SAMPLE_RATE).roundToInt().coerceAtLeast(SAMPLE_RATE / 6)
        val left = FloatArray(frameCount)
        val right = FloatArray(frameCount)
        val onsets = mutableListOf<NoteOnset>()

        val baseMidi = when (spec.mode) {
            SoundMode.NOTIFICATION -> 72f + spec.pitch * 16f  // C5..E6 crisp soft digital range
            SoundMode.RINGTONE -> 57f + spec.pitch * 14f      // A3..B4
            SoundMode.ALARM -> 55f + spec.pitch * 12f         // G3..G4
        }

        when (spec.mode) {
            SoundMode.NOTIFICATION -> renderNotification(spec, rng, baseMidi, left, right, onsets)
            SoundMode.RINGTONE -> renderRingtone(spec, rng, baseMidi, durationSec, left, right, onsets)
            SoundMode.ALARM -> renderAlarm(spec, rng, baseMidi, durationSec, left, right, onsets)
        }

        // Warm one-pole low-pass filter controlled by warmth slider (warm = softer cutoff)
        val cutoffHz = if (spec.mode == SoundMode.NOTIFICATION) {
            1400f + (1f - spec.warmth) * 6200f
        } else {
            950f + (1f - spec.warmth) * 6800f
        }
        val rc = 1.0 / (TWO_PI * cutoffHz)
        val dt = 1.0 / SAMPLE_RATE
        val alpha = (dt / (rc + dt)).toFloat()
        applyOnePoleLowPass(left, alpha)
        applyOnePoleLowPass(right, alpha)

        // Very dry intimate room tail for notifications; gentle stereo space for ringtones/alarms
        val reverbWet = if (spec.mode == SoundMode.NOTIFICATION) {
            0.03f + spec.warmth * 0.045f
        } else {
            0.14f + spec.warmth * 0.14f
        }
        applySubtleReverb(left, right, wet = reverbWet)

        // Seamless edge fades so tones never click
        val fadeInFrames = (SAMPLE_RATE * if (spec.mode == SoundMode.NOTIFICATION) 0.005f else 0.012f).roundToInt()
        val fadeOutFrames = (SAMPLE_RATE * if (spec.mode == SoundMode.NOTIFICATION) 0.025f else 0.18f).roundToInt()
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
        val stepSec = 0.26f + (1f - spec.speedDecay) * 0.22f
        val barSteps = 4
        val chordRoots = intArrayOf(0, 3, 2, 4) // calm minimalist progression
        val density = 0.35f + spec.complexity * 0.52f

        var timeSec = 0.06f
        var step = 0
        while (timeSec < durationSec - 0.55f) {
            val barIdx = (step / barSteps) % chordRoots.size
            val beatInBar = step % barSteps
            val rootDegree = chordRoots[barIdx]

            // Soft bass/pad root on beat 0 of each bar
            if (beatInBar == 0) {
                val rootFreq = midiToHz(baseMidi - 12f + scale[rootDegree % scale.size])
                val pan = -0.18f
                renderNote(
                    timbre = if (spec.timbre == SoundTimbre.TACTILE_CLICK) SoundTimbre.FELT_PIANO else spec.timbre,
                    freqHz = rootFreq,
                    startSec = timeSec,
                    decaySec = stepSec * 3.8f,
                    velocity = 0.52f,
                    pan = pan,
                    warmth = spec.warmth,
                    rng = rng,
                    left = left,
                    right = right,
                )
            }

            // Minimalist melodic motif notes
            val playChance = when (beatInBar) {
                0 -> 0.85f
                2 -> density
                else -> density * 0.55f
            }
            if (rng.nextFloat() < playChance) {
                val deg = (rootDegree + rng.nextInt(4)) % scale.size
                val freq = midiToHz(baseMidi + scale[deg])
                val vel = if (beatInBar == 0) 0.86f else 0.56f + rng.nextFloat() * 0.22f
                val decay = stepSec * (1.8f + (1f - spec.speedDecay) * 1.4f)
                val pan = (rng.nextFloat() * 0.6f - 0.3f)
                renderNote(spec.timbre, freq, timeSec, decay, vel, pan, spec.warmth, rng, left, right)
                onsets += NoteOnset(
                    timeMs = (timeSec * 1000f).roundToInt(),
                    velocity = vel,
                    durationMs = (stepSec * 650f).roundToInt(),
                    frequencyHz = freq,
                )
            }

            timeSec += stepSec
            step++
        }
    }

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
        val baseStepSec = 0.62f + (1f - spec.speedDecay) * 0.38f
        var timeSec = 0.12f
        var step = 0

        while (timeSec < durationSec - 1.0f) {
            val progress = (timeSec / durationSec).coerceIn(0f, 1f)
            // Progressive gentle crescendo from whisper to calm wake-up level
            val crescendo = 0.18f + 0.82f * progress.pow(1.35f)
            val rootIdx = (step / 3) % 4
            val deg = (rootIdx + (step % 3) * 2) % scale.size
            val octaveLift = if (progress > 0.65f && step % 4 == 2) 12f else 0f
            val freq = midiToHz(baseMidi + scale[deg] + octaveLift)
            val decay = baseStepSec * 2.6f
            val pan = sin(step * 0.7).toFloat() * 0.32f

            renderNote(spec.timbre, freq, timeSec, decay, crescendo * 0.82f, pan, spec.warmth, rng, left, right)
            if (progress > 0.35f && step % 2 == 0) {
                val harmonyFreq = midiToHz(baseMidi + scale[(deg + 2) % scale.size])
                renderNote(spec.timbre, harmonyFreq, timeSec + 0.08f, decay * 0.9f, crescendo * 0.42f, -pan, spec.warmth, rng, left, right)
            }
            onsets += NoteOnset(
                timeMs = (timeSec * 1000f).roundToInt(),
                velocity = crescendo,
                durationMs = (baseStepSec * 500f).roundToInt(),
                frequencyHz = freq,
            )

            // Gently quicken cadence slightly in the final third
            timeSec += baseStepSec * (1.0f - progress * 0.22f * spec.complexity)
            step++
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
                SoundTimbre.FELT_PIANO -> {
                    val attack = (1.0 - exp(-t * 140.0))
                    val env = attack * exp(-t * (4.2 / decaySec))
                    val fundamental = sin(TWO_PI * freqHz * t)
                    val h2 = sin(TWO_PI * freqHz * 2.0 * t) * 0.28 * harmonicBright * exp(-t * 6.5)
                    val h3 = sin(TWO_PI * freqHz * 3.0 * t) * 0.08 * harmonicBright * exp(-t * 11.0)
                    val feltThump = (rng.nextFloat() * 2f - 1f) * 0.03 * exp(-t * 180.0)
                    (fundamental + h2 + h3 + feltThump) * env
                }
                SoundTimbre.MARIMBA -> {
                    val attack = (1.0 - exp(-t * 280.0))
                    val env = attack * exp(-t * (6.2 / decaySec))
                    val f1 = sin(TWO_PI * freqHz * t)
                    val f4 = sin(TWO_PI * freqHz * 3.99 * t) * 0.24 * harmonicBright * exp(-t * 18.0)
                    val f10 = sin(TWO_PI * freqHz * 2.0 * t) * 0.11 * exp(-t * 10.0)
                    (f1 + f4 + f10) * env
                }
                SoundTimbre.GLASS_CHIME -> {
                    val attack = (1.0 - exp(-t * 360.0))
                    val env = attack * exp(-t * (3.0 / decaySec))
                    val c1 = sin(TWO_PI * freqHz * t) * 0.78
                    val c2 = sin(TWO_PI * freqHz * 2.756 * t) * 0.18 * harmonicBright * exp(-t * 3.8)
                    val c3 = sin(TWO_PI * freqHz * 5.404 * t) * 0.08 * harmonicBright * exp(-t * 7.5)
                    (c1 + c2 + c3) * env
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
