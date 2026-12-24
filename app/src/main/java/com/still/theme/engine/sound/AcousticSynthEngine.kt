package com.still.theme.engine.sound

import com.still.theme.core.model.CuratedMotifs
import com.still.theme.core.model.GeneratedAudio
import com.still.theme.core.model.NoteOnset
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SoundTimbre
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Crisp Modern UI (iOS / Nothing OS) procedural DSP engine.
 * - Safe studio register (C4..G5 fundamental, hard-capped < 1,250 Hz so tones never squeal).
 * - True phase-integrated oscillators (zero chirp/aliasing artifacts on pitch glides).
 * - 2-pole Butterworth biquad low-pass filter (smooth silky tone shaping).
 * - Clean feedforward stereo micro-reflection diffuser (zero feedback comb-filter ringing).
 */
object AcousticSynthEngine {
    const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI
    private const val MAX_FUNDAMENTAL_HZ = 1_240.0

    fun generate(spec: SoundSpec): GeneratedAudio {
        val motif = CuratedMotifs.resolve(spec.mode, spec.motifId)
        val speedFactor = 1.32f - spec.speedDecay.coerceIn(0f, 1f) * 0.56f // 1.32x slower .. 0.76x faster
        val beatSec = motif.baseBeatSec * speedFactor

        // Safe studio register: C4 (60) .. G5 (79) — pleasant & crystalline on tiny phone speakers
        val baseMidi = when (spec.mode) {
            SoundMode.NOTIFICATION -> 60f + spec.pitch.coerceIn(0f, 1f) * 14f // C4..D5 (+motif stays <= ~1.1kHz)
            SoundMode.RINGTONE -> 60f + spec.pitch.coerceIn(0f, 1f) * 12f     // C4..C5
            SoundMode.ALARM -> 57f + spec.pitch.coerceIn(0f, 1f) * 10f        // A3..G4
        }

        val phraseBeats = motif.notes.maxOf { it.beatOffset + it.durationBeats }
        val durationSec = when (spec.mode) {
            SoundMode.NOTIFICATION -> (phraseBeats * beatSec + 0.14f + spec.space * 0.18f).coerceIn(0.18f, 0.85f)
            SoundMode.RINGTONE -> ((phraseBeats + motif.loopGapBeats) * beatSec * 2.0f).coerceIn(2.6f, 6.2f)
            SoundMode.ALARM -> 12.5f
        }

        val frameCount = (durationSec * SAMPLE_RATE).roundToInt().coerceAtLeast(SAMPLE_RATE / 6)
        val left = FloatArray(frameCount)
        val right = FloatArray(frameCount)
        val onsets = mutableListOf<NoteOnset>()
        val rng = Random(spec.motifId * 997 + spec.timbre.ordinal * 31 + 17)

        when (spec.mode) {
            SoundMode.NOTIFICATION -> {
                val startOffset = 0.010f
                for (note in motif.notes) {
                    val startSec = startOffset + note.beatOffset * beatSec
                    val decaySec = (note.durationBeats * beatSec).coerceAtLeast(0.055f)
                    val freq = safeFreq(baseMidi + note.semitone)
                    renderTone(spec.timbre, freq, startSec, decaySec, note.velocity, note.pan, spec.warmth, rng, left, right)
                    onsets += NoteOnset(
                        timeMs = (startSec * 1000f).roundToInt(),
                        velocity = note.velocity,
                        durationMs = (decaySec * 520f).roundToInt().coerceAtLeast(24),
                        frequencyHz = freq.toFloat(),
                    )
                }
            }
            SoundMode.RINGTONE -> {
                val cycleSec = (phraseBeats + motif.loopGapBeats) * beatSec
                var cursorSec = 0.02f
                while (cursorSec < durationSec - 0.15f) {
                    for (note in motif.notes) {
                        val startSec = cursorSec + note.beatOffset * beatSec
                        if (startSec >= durationSec - 0.08f) continue
                        val decaySec = (note.durationBeats * beatSec).coerceAtLeast(0.055f)
                        val freq = safeFreq(baseMidi + note.semitone)
                        renderTone(spec.timbre, freq, startSec, decaySec, note.velocity, note.pan, spec.warmth, rng, left, right)
                        onsets += NoteOnset(
                            timeMs = (startSec * 1000f).roundToInt(),
                            velocity = note.velocity,
                            durationMs = (decaySec * 500f).roundToInt().coerceAtLeast(24),
                            frequencyHz = freq.toFloat(),
                        )
                    }
                    cursorSec += cycleSec
                }
            }
            SoundMode.ALARM -> {
                val cycleSec = ((phraseBeats + motif.loopGapBeats) * beatSec).coerceAtLeast(1.8f)
                var cursorSec = 0.08f
                while (cursorSec < durationSec - 0.5f) {
                    val progress = (cursorSec / durationSec).coerceIn(0f, 1f)
                    val swell = 0.22f + 0.78f * progress.pow(1.3f)
                    for (note in motif.notes) {
                        val startSec = cursorSec + note.beatOffset * beatSec
                        if (startSec >= durationSec - 0.18f) continue
                        val decaySec = (note.durationBeats * beatSec * 1.15f).coerceAtLeast(0.08f)
                        val freq = safeFreq(baseMidi + note.semitone)
                        renderTone(spec.timbre, freq, startSec, decaySec, note.velocity * swell, note.pan, spec.warmth, rng, left, right)
                        onsets += NoteOnset(
                            timeMs = (startSec * 1000f).roundToInt(),
                            velocity = note.velocity * swell,
                            durationMs = (decaySec * 520f).roundToInt().coerceAtLeast(28),
                            frequencyHz = freq.toFloat(),
                        )
                    }
                    cursorSec += cycleSec * (1.0f - progress * 0.18f)
                }
            }
        }

        // Clean 2-pole Butterworth biquad low-pass filter (smoothly sculpts warmth, zero resonance spike)
        val cutoffHz = 1150.0 + (1.0 - spec.warmth.coerceIn(0f, 1f)) * 3100.0
        applyBiquadLowPass(left, cutoffHz)
        applyBiquadLowPass(right, cutoffHz)

        // Clean FEEDFORWARD stereo micro-reflection diffuser (separate output — zero feedback ringing!)
        val spaceAmt = spec.space.coerceIn(0f, 1f) * if (spec.mode == SoundMode.NOTIFICATION) 0.22f else 0.28f
        if (spaceAmt > 0.005f) {
            val outL = left.copyOf()
            val outR = right.copyOf()
            val taps = intArrayOf(
                (SAMPLE_RATE * 0.017).toInt(),
                (SAMPLE_RATE * 0.031).toInt(),
                (SAMPLE_RATE * 0.053).toInt(),
            )
            val gains = floatArrayOf(0.45f, 0.28f, 0.16f)
            for (k in taps.indices) {
                val d = taps[k]
                val g = gains[k] * spaceAmt
                for (i in d until frameCount) {
                    outL[i] += right[i - d] * g
                    outR[i] += left[i - d] * g
                }
            }
            System.arraycopy(outL, 0, left, 0, frameCount)
            System.arraycopy(outR, 0, right, 0, frameCount)
        }

        // Crisp anti-click edge fades
        val fadeIn = (SAMPLE_RATE * 0.004f).roundToInt()
        val fadeOut = (SAMPLE_RATE * if (spec.mode == SoundMode.NOTIFICATION) 0.018f else 0.045f).roundToInt()
        for (i in 0 until fadeIn.coerceAtMost(frameCount)) {
            val g = 0.5f * (1f - cos(PI * i / fadeIn)).toFloat()
            left[i] *= g
            right[i] *= g
        }
        for (i in 0 until fadeOut.coerceAtMost(frameCount)) {
            val idx = frameCount - 1 - i
            val g = 0.5f * (1f - cos(PI * i / fadeOut)).toFloat()
            left[idx] *= g
            right[idx] *= g
        }

        // Clean headroom normalization + gentle tanh limiter (guaranteed no clipping)
        var peak = 0.0001f
        for (i in 0 until frameCount) {
            val a = maxOf(abs(left[i]), abs(right[i]))
            if (a > peak) peak = a
        }
        val normGain = (0.82f / peak).coerceAtMost(2.5f)
        val pcmStereo = ShortArray(frameCount * 2)
        for (i in 0 until frameCount) {
            val l = tanh((left[i] * normGain).toDouble()).toFloat().coerceIn(-0.92f, 0.92f)
            val r = tanh((right[i] * normGain).toDouble()).toFloat().coerceIn(-0.92f, 0.92f)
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

    private fun renderTone(
        timbre: SoundTimbre,
        freqHz: Double,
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
        val noteFrames = (decaySec * SAMPLE_RATE).roundToInt().coerceAtLeast(64)
        val endIdx = (startIdx + noteFrames).coerceAtMost(left.size)
        if (startIdx >= endIdx) return

        // Equal-power stereo pan
        val angle = ((pan.coerceIn(-1f, 1f) + 1f) * 0.25 * PI)
        val gainL = (cos(angle) * velocity * 0.85).toFloat()
        val gainR = (sin(angle) * velocity * 0.85).toFloat()
        val bright = (1.0 - warmth.coerceIn(0f, 1f)) // 0=warm, 1=glassy crisp

        // True phase accumulators (prevents pitch-glide chirp/squeal aliasing!)
        var phase = 0.0
        var modPhase = 0.0

        for (idx in startIdx until endIdx) {
            val t = (idx - startIdx).toDouble() / SAMPLE_RATE
            val normT = t / decaySec

            val sig = when (timbre) {
                SoundTimbre.PURE_SINE -> {
                    // Glassy rounded modern sine tone with subtle gentle 2nd harmonic warmth
                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.0045).coerceIn(0.0, 1.0)))
                    val env = attack * exp(-t * (5.2 / decaySec))
                    val inc = TWO_PI * freqHz / SAMPLE_RATE
                    phase += inc
                    (sin(phase) + sin(phase * 2.0) * (0.06 + bright * 0.08) * exp(-t * 14.0)) * env
                }
                SoundTimbre.SOFT_BELL -> {
                    // Crystalline phase-accurate 2-op FM bell (fast glassy decay, zero harshness)
                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.003).coerceIn(0.0, 1.0)))
                    val env = attack * exp(-t * (4.6 / decaySec))
                    val modIndex = (0.32 + bright * 0.58) * exp(-t * 22.0)
                    phase += TWO_PI * freqHz / SAMPLE_RATE
                    modPhase += TWO_PI * (freqHz * 2.0) / SAMPLE_RATE
                    sin(phase + sin(modPhase) * modIndex) * env
                }
                SoundTimbre.UI_BLIP -> {
                    // Silky phase-integrated upward micro-glide (fixes old squeal bug!)
                    val instFreq = (freqHz * (0.88 + 0.16 * (1.0 - exp(-t * 52.0)))).coerceAtMost(MAX_FUNDAMENTAL_HZ)
                    phase += TWO_PI * instFreq / SAMPLE_RATE
                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.004).coerceIn(0.0, 1.0)))
                    val env = attack * exp(-t * (7.2 / decaySec))
                    sin(phase) * env
                }
                SoundTimbre.PULSE -> {
                    // Tight clean soft-triangle hardware pulse (Nothing OS minimal feel)
                    phase = (phase + freqHz / SAMPLE_RATE) % 1.0
                    val tri = 4.0 * abs(phase - 0.5) - 1.0
                    val pure = sin(TWO_PI * phase)
                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.003).coerceIn(0.0, 1.0)))
                    val env = attack * exp(-t * (8.5 / decaySec))
                    (pure * 0.72 + tri * (0.18 + bright * 0.18)) * env
                }
                SoundTimbre.CLICK -> {
                    // Crisp damped modern tactile dial tick (no harsh white-noise hiss)
                    val pitchDrop = (freqHz * (0.55 + 0.55 * exp(-t * 95.0))).coerceAtMost(MAX_FUNDAMENTAL_HZ)
                    phase += TWO_PI * pitchDrop / SAMPLE_RATE
                    val bodyEnv = exp(-t * 68.0)
                    val microSnap = (rng.nextFloat() * 2f - 1f) * 0.16 * bright * exp(-t * 420.0)
                    (sin(phase) * bodyEnv * 0.92 + microSnap) * (1.0 - normT * 0.25)
                }
            }.toFloat()

            left[idx] += sig * gainL
            right[idx] += sig * gainR
        }
    }

    /**
     * True 2-pole Butterworth biquad low-pass filter (Q = 0.7071 — maximally flat, zero ringing).
     */
    private fun applyBiquadLowPass(buffer: FloatArray, cutoffHz: Double) {
        val omega = TWO_PI * cutoffHz.coerceIn(400.0, 12_000.0) / SAMPLE_RATE
        val sn = sin(omega)
        val cs = cos(omega)
        val q = sqrt(0.5) // Butterworth Q = 1/sqrt(2)
        val alpha = sn / (2.0 * q)

        val b0 = (1.0 - cs) * 0.5
        val b1 = 1.0 - cs
        val b2 = (1.0 - cs) * 0.5
        val a0 = 1.0 + alpha
        val a1 = -2.0 * cs
        val a2 = 1.0 - alpha

        val nb0 = (b0 / a0).toFloat()
        val nb1 = (b1 / a0).toFloat()
        val nb2 = (b2 / a0).toFloat()
        val na1 = (a1 / a0).toFloat()
        val na2 = (a2 / a0).toFloat()

        var x1 = 0f; var x2 = 0f
        var y1 = 0f; var y2 = 0f
        for (i in buffer.indices) {
            val x0 = buffer[i]
            val y0 = nb0 * x0 + nb1 * x1 + nb2 * x2 - na1 * y1 - na2 * y2
            buffer[i] = y0
            x2 = x1; x1 = x0
            y2 = y1; y1 = y0
        }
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

    private fun safeFreq(midi: Float): Double =
        (440.0 * 2.0.pow((midi - 69.0) / 12.0)).coerceIn(220.0, MAX_FUNDAMENTAL_HZ)
}
