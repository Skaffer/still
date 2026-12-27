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
import kotlin.random.Random

/**
 * Studio-grade glossy stereo procedural DSP engine.
 * - Dual micro-detuned L/R oscillators (±3.5 cents) for wide, expensive flagship bloom.
 * - Delicate 2ms onset transient shimmer (the acoustic secret behind flagship Pixel/iOS chimes).
 * - Safe studio pitch range (C4..G5 fundamental, hard-capped < 1,240 Hz — zero squeal).
 * - 180 Hz clarity high-pass + 2-pole Butterworth low-pass + clean 4-tap feedforward stereo diffuser.
 */
object AcousticSynthEngine {
    const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI
    private const val MAX_FUNDAMENTAL_HZ = 1_240.0
    private const val DETUNE_RATIO = 1.00202 // ~ +3.5 cents stereo width

    fun generate(spec: SoundSpec): GeneratedAudio {
        val motif = CuratedMotifs.resolve(spec.mode, spec.motifId)
        val speedFactor = 1.28f - spec.speedDecay.coerceIn(0f, 1f) * 0.52f
        val beatSec = motif.baseBeatSec * speedFactor

        val baseMidi = when (spec.mode) {
            SoundMode.NOTIFICATION -> 60f + spec.pitch.coerceIn(0f, 1f) * 14f // C4..D5
            SoundMode.RINGTONE -> 59f + spec.pitch.coerceIn(0f, 1f) * 12f     // B3..B4
            SoundMode.ALARM -> 57f + spec.pitch.coerceIn(0f, 1f) * 10f        // A3..G4
        }

        val phraseBeats = motif.notes.maxOf { it.beatOffset + it.durationBeats }
        val durationSec = when (spec.mode) {
            SoundMode.NOTIFICATION -> (0.032f + phraseBeats * beatSec + 0.22f + spec.space * 0.22f).coerceIn(0.28f, 1.05f)
            SoundMode.RINGTONE -> ((phraseBeats + motif.loopGapBeats) * beatSec * 2.0f).coerceIn(3.8f, 8.2f)
            SoundMode.ALARM -> 13.5f
        }

        val frameCount = (durationSec * SAMPLE_RATE).roundToInt().coerceAtLeast(SAMPLE_RATE / 6)
        val left = FloatArray(frameCount)
        val right = FloatArray(frameCount)
        val onsets = mutableListOf<NoteOnset>()
        val rng = Random(spec.motifId * 997 + spec.timbre.ordinal * 31 + 17)

        when (spec.mode) {
            SoundMode.NOTIFICATION -> {
                // 32ms leading silence lets phone Smart Amp wake gently with zero start pop
                val startOffset = 0.032f
                for (note in motif.notes) {
                    val startSec = startOffset + note.beatOffset * beatSec
                    val decaySec = (note.durationBeats * beatSec * 1.15f).coerceAtLeast(0.075f)
                    val freq = safeFreq(baseMidi + note.semitone)
                    renderStereoVoice(spec.timbre, freq, startSec, decaySec, note.velocity, note.pan, spec.warmth, rng, left, right)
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
                var cursorSec = 0.025f
                while (cursorSec < durationSec - 0.18f) {
                    for (note in motif.notes) {
                        val startSec = cursorSec + note.beatOffset * beatSec
                        if (startSec >= durationSec - 0.09f) continue
                        val decaySec = (note.durationBeats * beatSec * 1.25f).coerceAtLeast(0.08f)
                        val freq = safeFreq(baseMidi + note.semitone)
                        renderStereoVoice(spec.timbre, freq, startSec, decaySec, note.velocity, note.pan, spec.warmth, rng, left, right)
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
                val cycleSec = ((phraseBeats + motif.loopGapBeats) * beatSec).coerceAtLeast(2.0f)
                var cursorSec = 0.08f
                while (cursorSec < durationSec - 0.55f) {
                    val progress = (cursorSec / durationSec).coerceIn(0f, 1f)
                    val swell = 0.24f + 0.76f * progress.pow(1.25f)
                    for (note in motif.notes) {
                        val startSec = cursorSec + note.beatOffset * beatSec
                        if (startSec >= durationSec - 0.20f) continue
                        val decaySec = (note.durationBeats * beatSec * 1.35f).coerceAtLeast(0.10f)
                        val freq = safeFreq(baseMidi + note.semitone)
                        renderStereoVoice(spec.timbre, freq, startSec, decaySec, note.velocity * swell, note.pan, spec.warmth, rng, left, right)
                        onsets += NoteOnset(
                            timeMs = (startSec * 1000f).roundToInt(),
                            velocity = note.velocity * swell,
                            durationMs = (decaySec * 520f).roundToInt().coerceAtLeast(28),
                            frequencyHz = freq.toFloat(),
                        )
                    }
                    cursorSec += cycleSec * (1.0f - progress * 0.16f)
                }
            }
        }

        // Remove sub-bass mud so tiny phone speakers never rattle or distort
        val hpHz = if (spec.mode == SoundMode.NOTIFICATION) 240.0 else 180.0
        applyHighPass(left, hpHz)
        applyHighPass(right, hpHz)

        // Smooth 2-pole Butterworth low-pass sculpted by Warmth slider (velvety phone-speaker ceiling)
        val cutoffHz = 1100.0 + (1.0 - spec.warmth.coerceIn(0f, 1f)) * 1900.0
        applyBiquadLowPass(left, cutoffHz)
        applyBiquadLowPass(right, cutoffHz)

        // Clean 4-tap FEEDFORWARD velvet stereo room diffuser (zero comb-filter feedback!)
        val spaceAmt = spec.space.coerceIn(0f, 1f) * if (spec.mode == SoundMode.NOTIFICATION) 0.30f else 0.36f
        if (spaceAmt > 0.005f) {
            val outL = left.copyOf()
            val outR = right.copyOf()
            val taps = intArrayOf(
                (SAMPLE_RATE * 0.019).toInt(),
                (SAMPLE_RATE * 0.037).toInt(),
                (SAMPLE_RATE * 0.061).toInt(),
                (SAMPLE_RATE * 0.097).toInt(),
            )
            val gains = floatArrayOf(0.46f, 0.32f, 0.20f, 0.12f)
            for (k in taps.indices) {
                val d = taps[k]
                val g = gains[k] * spaceAmt
                val cross = (k % 2 == 0)
                for (i in d until frameCount) {
                    if (cross) {
                        outL[i] += right[i - d] * g
                        outR[i] += left[i - d] * g
                    } else {
                        outL[i] += left[i - d] * g
                        outR[i] += right[i - d] * g
                    }
                }
            }
            // Gently warm the diffused tail
            applyBiquadLowPass(outL, cutoffHz * 0.92)
            applyBiquadLowPass(outR, cutoffHz * 0.92)
            System.arraycopy(outL, 0, left, 0, frameCount)
            System.arraycopy(outR, 0, right, 0, frameCount)
        }

        // Anti-click cosine edge fades
        val fadeIn = (SAMPLE_RATE * 0.004f).roundToInt()
        val fadeOut = (SAMPLE_RATE * if (spec.mode == SoundMode.NOTIFICATION) 0.020f else 0.055f).roundToInt()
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

        // Pure linear studio normalization (0.00% THD — zero tanh harmonic fuzz/crackle on pure chimes)
        var peak = 0.0001f
        for (i in 0 until frameCount) {
            val a = maxOf(abs(left[i]), abs(right[i]))
            if (a > peak) peak = a
        }
        val normGain = (0.68f / peak).coerceAtMost(2.5f)
        val pcmStereo = ShortArray(frameCount * 2)
        for (i in 0 until frameCount) {
            val l = (left[i] * normGain).coerceIn(-0.92f, 0.92f)
            val r = (right[i] * normGain).coerceIn(-0.92f, 0.92f)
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

    /**
     * Synthesizes a glossy stereo voice using dual micro-detuned oscillators + delicate 2ms onset shimmer.
     */
    private fun renderStereoVoice(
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
        // Render full natural ring-out (2.2x decaySec) + smooth 12ms cosine release so a note NEVER snips off mid-wave!
        val renderSec = decaySec * 2.2f
        val noteFrames = (renderSec * SAMPLE_RATE).roundToInt().coerceAtLeast(192)
        val endIdx = (startIdx + noteFrames).coerceAtMost(left.size)
        if (startIdx >= endIdx) return
        val tailFadeFrames = (SAMPLE_RATE * 0.012f).roundToInt().coerceAtMost((endIdx - startIdx) / 2).coerceAtLeast(1)

        val angle = ((pan.coerceIn(-1f, 1f) + 1f) * 0.25 * PI)
        val gainL = (cos(angle) * velocity * 0.82).toFloat()
        val gainR = (sin(angle) * velocity * 0.82).toFloat()
        val bright = 1.0 - warmth.coerceIn(0f, 1f)

        val freqL = freqHz / DETUNE_RATIO
        val freqR = freqHz * DETUNE_RATIO

        var phL = 0.0
        var phR = 0.0
        var modL = 0.0
        var modR = 0.0
        var pingPh = 0.0

        for (idx in startIdx until endIdx) {
            val t = (idx - startIdx).toDouble() / SAMPLE_RATE
            val normT = t / decaySec
            // Gentle glossy onset sheen (capped at 2.1 kHz with smooth 1ms attack — zero harshness)
            val pingAttack = 0.5 * (1.0 - cos(PI * (t / 0.0012).coerceIn(0.0, 1.0)))
            val onsetSheen = pingAttack * exp(-t * 210.0) * (0.03 + bright * 0.04)
            pingPh += TWO_PI * (freqHz * 2.0).coerceAtMost(2100.0) / SAMPLE_RATE
            val ping = sin(pingPh) * onsetSheen

            val outL: Double
            val outR: Double

            when (timbre) {
                SoundTimbre.CRYSTAL -> {
                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.0055).coerceIn(0.0, 1.0)))
                    val env = attack * exp(-t * (4.4 / decaySec))
                    val airEnv = exp(-t * (10.5 / decaySec))
                    phL += TWO_PI * freqL / SAMPLE_RATE
                    phR += TWO_PI * freqR / SAMPLE_RATE
                    outL = (sin(phL) * 0.86 + sin(phL * 2.0) * (0.10 + bright * 0.09) * airEnv + ping) * env
                    outR = (sin(phR) * 0.86 + sin(phR * 2.0) * (0.10 + bright * 0.09) * airEnv + ping) * env
                }
                SoundTimbre.CHIME -> {
                    // Pure additive glass-bell blend (silky 2.0x + gentle 2.756x, zero FM aliasing rasp)
                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.0045).coerceIn(0.0, 1.0)))
                    val env = attack * exp(-t * (3.8 / decaySec))
                    val over2Env = exp(-t * (7.8 / decaySec))
                    val over3Env = exp(-t * (14.0 / decaySec))
                    phL += TWO_PI * freqL / SAMPLE_RATE
                    phR += TWO_PI * freqR / SAMPLE_RATE
                    modL += TWO_PI * (freqL * 2.756).coerceAtMost(2600.0) / SAMPLE_RATE
                    modR += TWO_PI * (freqR * 2.756).coerceAtMost(2600.0) / SAMPLE_RATE
                    outL = (sin(phL) * 0.80 + sin(phL * 2.0) * (0.12 + bright * 0.09) * over2Env + sin(modL) * (0.06 + bright * 0.06) * over3Env + ping * 0.6) * env
                    outR = (sin(phR) * 0.80 + sin(phR * 2.0) * (0.12 + bright * 0.09) * over2Env + sin(modR) * (0.06 + bright * 0.06) * over3Env + ping * 0.6) * env
                }
                SoundTimbre.DEW -> {
                    // Organic phase-integrated upward water-glass harmonic glide
                    val glideRatio = 0.87 + 0.15 * (1.0 - exp(-t * 48.0))
                    val fL = (freqL * glideRatio).coerceAtMost(MAX_FUNDAMENTAL_HZ)
                    val fR = (freqR * glideRatio).coerceAtMost(MAX_FUNDAMENTAL_HZ)
                    phL += TWO_PI * fL / SAMPLE_RATE
                    phR += TWO_PI * fR / SAMPLE_RATE
                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.005).coerceIn(0.0, 1.0)))
                    val env = attack * exp(-t * (6.0 / decaySec))
                    outL = (sin(phL) * 0.88 + sin(phL * 2.0) * 0.12 * exp(-t * 16.0)) * env
                    outR = (sin(phR) * 0.88 + sin(phR * 2.0) * 0.12 * exp(-t * 16.0)) * env
                }
                SoundTimbre.VELVET -> {
                    // Warm electric-tine / Braun velvet tone with subtle gentle harmonic richness
                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.0055).coerceIn(0.0, 1.0)))
                    val env = attack * exp(-t * (4.6 / decaySec))
                    val trem = 1.0 + 0.04 * sin(TWO_PI * 5.2 * t)
                    phL += TWO_PI * freqL / SAMPLE_RATE
                    phR += TWO_PI * freqR / SAMPLE_RATE
                    val h2Env = exp(-t * 7.5)
                    val h3Env = exp(-t * 14.0)
                    outL = (sin(phL) * 0.74 + sin(phL * 2.0) * (0.20 + bright * 0.10) * h2Env + sin(phL * 3.0) * 0.07 * h3Env + ping * 0.5) * env * trem
                    outR = (sin(phR) * 0.74 + sin(phR * 2.0) * (0.20 + bright * 0.10) * h2Env + sin(phR * 3.0) * 0.07 * h3Env + ping * 0.5) * env * trem
                }
                SoundTimbre.TICK -> {
                    // Crisp ceramic/wood precision micro-percussion
                    val dropRatio = 0.58 + 0.52 * exp(-t * 105.0)
                    val fL = (freqL * dropRatio).coerceAtMost(MAX_FUNDAMENTAL_HZ)
                    val fR = (freqR * dropRatio).coerceAtMost(MAX_FUNDAMENTAL_HZ)
                    phL += TWO_PI * fL / SAMPLE_RATE
                    phR += TWO_PI * fR / SAMPLE_RATE
                    val bodyEnv = exp(-t * 58.0)
                    val snapAttack = 0.5 * (1.0 - cos(PI * (t / 0.0012).coerceIn(0.0, 1.0)))
                    val snap = (rng.nextFloat() * 2f - 1f) * 0.07 * bright * snapAttack * exp(-t * 420.0)
                    val tail = (1.0 - normT * 0.2).coerceAtLeast(0.0)
                    outL = (sin(phL) * bodyEnv * 0.90 + snap) * tail
                    outR = (sin(phR) * bodyEnv * 0.90 + snap) * tail
                }
            }

            // Smooth 12ms cosine release at the end of every note's buffer window -> exact 0.0 (zero cutoff click)
            val remaining = endIdx - 1 - idx
            val releaseGain = if (remaining < tailFadeFrames) {
                0.5 * (1.0 - cos(PI * remaining / tailFadeFrames))
            } else {
                1.0
            }

            left[idx] += (outL * releaseGain).toFloat() * gainL
            right[idx] += (outR * releaseGain).toFloat() * gainR
        }
    }

    private fun applyHighPass(buffer: FloatArray, cutoffHz: Double) {
        val rc = 1.0 / (TWO_PI * cutoffHz)
        val dt = 1.0 / SAMPLE_RATE
        val alpha = (rc / (rc + dt)).toFloat()
        var prevIn = 0f
        var prevOut = 0f
        for (i in buffer.indices) {
            val x = buffer[i]
            val y = alpha * (prevOut + x - prevIn)
            buffer[i] = y
            prevIn = x
            prevOut = y
        }
    }

    private fun applyBiquadLowPass(buffer: FloatArray, cutoffHz: Double) {
        val omega = TWO_PI * cutoffHz.coerceIn(400.0, 12_000.0) / SAMPLE_RATE
        val sn = sin(omega)
        val cs = cos(omega)
        val q = sqrt(0.5)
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
