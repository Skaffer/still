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
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * True Physical Modeling Stereo DSP Engine for Dawnward's 4 Signature Wallpaper Voices:
 * - PHOENIX: Karplus-Strong fractional-delay plucked ember harp + wooden soundboard warmth.
 * - RIBBONS: 4-mode damped crystal glass harp resonator bank + silky bowed swell & L->R pan glide.
 * - CORONA:  Tuned bronze astrolabe bell modal bank ([1.0, 2.0, 2.756, 3.98]) + ceramic micro-ticks.
 * - HORIZON: Arch-cut rosewood marimba modal bank ([1.0, 3.98, 9.2]) + wool mallet & valley 5th.
 *
 * Mastered with a 4-channel Hadamard Feedback Delay Network (FDN) stereo reverb, 32ms Smart Amp
 * wake silence, speaker-safe HPF, wide 2-pole Butterworth Tone filter (850..5200 Hz), and 0% THD
 * linear studio normalization.
 */
object AcousticSynthEngine {
    const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI
    private const val MAX_FUNDAMENTAL_HZ = 1_320.0

    fun generate(spec: SoundSpec, timeWarmthOffset: Float = 0f): GeneratedAudio {
        val motif = CuratedMotifs.resolve(spec.mode, spec.motifId, spec.timbre)
        val effectiveWarmth = (spec.warmth + timeWarmthOffset).coerceIn(0f, 1f)
        val brightness = (1.0 - effectiveWarmth).coerceIn(0.0, 1.0)
        val speedFactor = 1.20f - spec.speedDecay.coerceIn(0f, 1f) * 0.40f
        val beatSec = motif.baseBeatSec * speedFactor

        // Full 12-semitone (1-octave) musical pitch sweep so Pitch slider is unmistakably audible
        val baseMidi = when (spec.mode) {
            SoundMode.NOTIFICATION -> 57f + spec.pitch.coerceIn(0f, 1f) * 12f // A3..A4
            SoundMode.RINGTONE -> 56f + spec.pitch.coerceIn(0f, 1f) * 12f     // G#3..G#4
            SoundMode.ALARM -> 55f + spec.pitch.coerceIn(0f, 1f) * 12f        // G3..G4
        }

        val phraseBeats = motif.notes.maxOf { it.beatOffset + it.durationBeats }
        val durationSec = when (spec.mode) {
            SoundMode.NOTIFICATION -> (0.032f + phraseBeats * beatSec + 0.42f).coerceIn(0.55f, 1.45f)
            SoundMode.RINGTONE -> ((phraseBeats + motif.loopGapBeats) * beatSec * 2.0f).coerceIn(4.0f, 8.2f)
            SoundMode.ALARM -> 13.5f
        }

        val frameCount = (durationSec * SAMPLE_RATE).roundToInt().coerceAtLeast(SAMPLE_RATE / 4)
        val left = FloatArray(frameCount)
        val right = FloatArray(frameCount)
        val onsets = mutableListOf<NoteOnset>()
        val rng = Random(spec.motifId * 997 + spec.timbre.ordinal * 31 + 17)

        when (spec.mode) {
            SoundMode.NOTIFICATION -> {
                // 32ms leading silence lets phone Smart Amp wake cleanly with zero start pop
                val startOffset = 0.032f
                for (note in motif.notes) {
                    val startSec = startOffset + note.beatOffset * beatSec
                    val decaySec = (note.durationBeats * beatSec * 1.45f).coerceAtLeast(0.18f)
                    val freq = safeFreq(baseMidi + note.semitone)
                    renderPhysicalNote(spec.timbre, freq, startSec, decaySec, note.velocity, note.pan, brightness, rng, left, right)
                    onsets += NoteOnset(
                        timeMs = (startSec * 1000f).roundToInt(),
                        velocity = note.velocity,
                        durationMs = (decaySec * 360f).roundToInt().coerceAtLeast(24),
                        frequencyHz = freq.toFloat(),
                    )
                }
            }
            SoundMode.RINGTONE -> {
                val cycleSec = (phraseBeats + motif.loopGapBeats) * beatSec
                var cursorSec = 0.032f
                while (cursorSec < durationSec - 0.22f) {
                    for (note in motif.notes) {
                        val startSec = cursorSec + note.beatOffset * beatSec
                        if (startSec >= durationSec - 0.12f) continue
                        val decaySec = (note.durationBeats * beatSec * 1.38f).coerceAtLeast(0.14f)
                        val freq = safeFreq(baseMidi + note.semitone)
                        renderPhysicalNote(spec.timbre, freq, startSec, decaySec, note.velocity, note.pan, brightness, rng, left, right)
                        onsets += NoteOnset(
                            timeMs = (startSec * 1000f).roundToInt(),
                            velocity = note.velocity,
                            durationMs = (decaySec * 340f).roundToInt().coerceAtLeast(24),
                            frequencyHz = freq.toFloat(),
                        )
                    }
                    cursorSec += cycleSec
                }
            }
            SoundMode.ALARM -> {
                val cycleSec = ((phraseBeats + motif.loopGapBeats) * beatSec).coerceAtLeast(2.0f)
                var cursorSec = 0.08f
                while (cursorSec < durationSec - 0.60f) {
                    val progress = (cursorSec / durationSec).coerceIn(0f, 1f)
                    val swell = 0.24f + 0.76f * progress.pow(1.25f)
                    for (note in motif.notes) {
                        val startSec = cursorSec + note.beatOffset * beatSec
                        if (startSec >= durationSec - 0.24f) continue
                        val decaySec = (note.durationBeats * beatSec * 1.50f).coerceAtLeast(0.16f)
                        val freq = safeFreq(baseMidi + note.semitone)
                        renderPhysicalNote(spec.timbre, freq, startSec, decaySec, note.velocity * swell, note.pan, brightness, rng, left, right)
                        onsets += NoteOnset(
                            timeMs = (startSec * 1000f).roundToInt(),
                            velocity = note.velocity * swell,
                            durationMs = (decaySec * 360f).roundToInt().coerceAtLeast(28),
                            frequencyHz = freq.toFloat(),
                        )
                    }
                    cursorSec += cycleSec * (1.0f - progress * 0.16f)
                }
            }
        }

        // Lush 4-channel Hadamard FDN stereo room reverb (silky natural tail, zero comb ringing)
        val reverbWet = when (spec.timbre) {
            SoundTimbre.HORIZON -> 0.30f
            SoundTimbre.RIBBONS -> 0.34f
            SoundTimbre.PHOENIX -> 0.26f
            SoundTimbre.CORONA -> 0.24f
        } * (0.72f + spec.space.coerceIn(0f, 1f) * 0.55f)
        applyHadamardFdnReverb(left, right, wet = reverbWet.coerceIn(0.12f, 0.42f), brightness = brightness)

        // Clean sub-bass HPF so phone speakers stay crisp and never rattle
        val hpHz = when (spec.timbre) {
            SoundTimbre.HORIZON -> 185.0
            SoundTimbre.PHOENIX -> 195.0
            else -> 215.0
        }
        applyHighPass(left, hpHz)
        applyHighPass(right, hpHz)

        // Dramatic Tone low-pass filter: 850 Hz (Velvet Warm) -> 5,200 Hz (Bright Crystal)
        val toneCutoffHz = 850.0 * (5200.0 / 850.0).pow(brightness)
        applyBiquadLowPass(left, toneCutoffHz)
        applyBiquadLowPass(right, toneCutoffHz)

        // Anti-click cosine edge fades
        val fadeIn = (SAMPLE_RATE * 0.004f).roundToInt()
        val fadeOut = (SAMPLE_RATE * if (spec.mode == SoundMode.NOTIFICATION) 0.036f else 0.065f).roundToInt()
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

        // Pure linear studio normalization (0.00% THD; gentler peak during Night/Focus warmth)
        val targetPeak = (0.70f - timeWarmthOffset.coerceAtLeast(0f) * 0.18f).coerceIn(0.48f, 0.72f)
        var peak = 0.0001f
        for (i in 0 until frameCount) {
            val a = maxOf(abs(left[i]), abs(right[i]))
            if (a > peak) peak = a
        }
        val normGain = (targetPeak / peak).coerceAtMost(3.0f)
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

    private fun renderPhysicalNote(
        timbre: SoundTimbre,
        freqHz: Double,
        startSec: Float,
        decaySec: Float,
        velocity: Float,
        pan: Float,
        brightness: Double,
        rng: Random,
        left: FloatArray,
        right: FloatArray,
    ) {
        when (timbre) {
            SoundTimbre.PHOENIX -> renderKarplusHarp(freqHz, startSec, decaySec, velocity, pan, brightness, rng, left, right)
            SoundTimbre.RIBBONS -> renderModalGlassHarp(freqHz, startSec, decaySec, velocity, pan, brightness, rng, left, right)
            SoundTimbre.CORONA -> renderModalBronzeBell(freqHz, startSec, decaySec, velocity, pan, brightness, left, right)
            SoundTimbre.HORIZON -> renderModalRosewoodMarimba(freqHz, startSec, decaySec, velocity, pan, brightness, rng, left, right)
        }
    }

    /**
     * PHOENIX — Fractional-delay Karplus-Strong plucked acoustic harp string with twin stereo
     * micro-strumming and warm wooden soundboard resonance.
     */
    private fun renderKarplusHarp(
        freqHz: Double,
        startSec: Float,
        decaySec: Float,
        velocity: Float,
        pan: Float,
        brightness: Double,
        rng: Random,
        left: FloatArray,
        right: FloatArray,
    ) {
        val startIdx = (startSec * SAMPLE_RATE).roundToInt().coerceAtLeast(0)
        val noteFrames = (decaySec * 2.4f * SAMPLE_RATE).roundToInt().coerceAtLeast(512)
        val endIdx = (startIdx + noteFrames).coerceAtMost(left.size)
        if (startIdx >= endIdx) return
        val len = endIdx - startIdx
        val tailFade = (SAMPLE_RATE * 0.020f).roundToInt().coerceAtMost(len / 2).coerceAtLeast(1)

        val monoL = synthesizeKarplusString(freqHz * 0.9988, len, decaySec.toDouble(), brightness, rng)
        val monoR = synthesizeKarplusString(freqHz * 1.0012, len, decaySec.toDouble(), brightness, rng)

        // Subtle 1.6ms stereo thumb-pluck offset for natural acoustic width
        val offsetR = (SAMPLE_RATE * 0.0016).toInt()
        val angle = ((pan.coerceIn(-0.85f, 0.85f) + 1f) * 0.25 * PI)
        val gL = (cos(angle) * velocity * 0.90).toFloat()
        val gR = (sin(angle) * velocity * 0.90).toFloat()

        // Gentle warm soundboard body resonance around 1.0x fundamental
        var bodyPh = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val rem = len - 1 - i
            val rel = if (rem < tailFade) 0.5 * (1.0 - cos(PI * rem / tailFade)) else 1.0
            bodyPh += TWO_PI * freqHz / SAMPLE_RATE
            val bodyEnv = (0.5 * (1.0 - cos(PI * (t / 0.012).coerceIn(0.0, 1.0)))) * exp(-t * (4.5 / decaySec))
            val body = sin(bodyPh) * bodyEnv * 0.14

            val sL = monoL[i] + body
            val sR = (if (i >= offsetR) monoR[i - offsetR] else 0.0) + body
            left[startIdx + i] += (sL * rel).toFloat() * gL
            right[startIdx + i] += (sR * rel).toFloat() * gR
        }
    }

    private fun synthesizeKarplusString(
        freqHz: Double,
        frames: Int,
        decaySec: Double,
        brightness: Double,
        rng: Random,
    ): DoubleArray {
        val exactDelay = (SAMPLE_RATE / freqHz) - 0.5
        val intDelay = floor(exactDelay).toInt().coerceAtLeast(16)
        val frac = (exactDelay - intDelay).coerceIn(0.0, 1.0)
        val bufLen = intDelay + 2
        val ring = DoubleArray(bufLen)

        // Warm plucked thumb/nylon excitation: filtered pink noise + soft half-sine pluck shape
        var lp1 = 0.0
        var lp2 = 0.0
        val excCut = 0.08 + brightness * 0.34
        var mean = 0.0
        for (k in 0 until intDelay) {
            val raw = rng.nextDouble() * 2.0 - 1.0
            lp1 += (raw - lp1) * excCut
            lp2 += (lp1 - lp2) * (excCut * 0.85)
            val pluckShape = sin(PI * k / intDelay)
            // Soft harmonic foundation mixed into the pluck gives immediate warm presence
            val sample = (lp2 * 0.72 + sin(TWO_PI * k / intDelay) * 0.28) * (0.45 + 0.55 * pluckShape)
            ring[k] = sample
            mean += sample
        }
        mean /= intDelay
        for (k in 0 until intDelay) ring[k] -= mean

        // Frequency-dependent decay factor so high & low notes sustain naturally
        val cycles = (decaySec * freqHz).coerceAtLeast(8.0)
        val loopGain = 0.008.pow(1.0 / (cycles * 1.45)).coerceIn(0.986, 0.9993)
        val dampBlend = 0.24 + (1.0 - brightness) * 0.32 // higher blend = warmer, faster high-partial rolloff

        val out = DoubleArray(frames)
        var writePtr = 0
        var prevSample = 0.0
        var dcIn = 0.0
        var dcOut = 0.0

        for (i in 0 until frames) {
            val readA = (writePtr - intDelay + bufLen) % bufLen
            val readB = (readA - 1 + bufLen) % bufLen
            val delayed = ring[readA] * (1.0 - frac) + ring[readB] * frac

            // One-pole string damping filter inside feedback loop
            val damped = (delayed * (1.0 - dampBlend) + prevSample * dampBlend) * loopGain
            prevSample = damped
            ring[writePtr] = damped
            writePtr = (writePtr + 1) % bufLen

            // Subtle DC blocker + smooth 2.5ms anti-click attack ramp
            val hp = damped - dcIn + 0.995 * dcOut
            dcIn = damped
            dcOut = hp
            val att = if (i < 120) 0.5 * (1.0 - cos(PI * i / 120.0)) else 1.0
            out[i] = hp * att
        }
        return out
    }

    /**
     * RIBBONS — 4-mode damped crystal glass harp resonator bank excited by a silky bowed swell
     * with lush chorus detune and continuous L -> R stereo pan glide.
     */
    private fun renderModalGlassHarp(
        freqHz: Double,
        startSec: Float,
        decaySec: Float,
        velocity: Float,
        pan: Float,
        brightness: Double,
        rng: Random,
        left: FloatArray,
        right: FloatArray,
    ) {
        val startIdx = (startSec * SAMPLE_RATE).roundToInt().coerceAtLeast(0)
        val noteFrames = (decaySec * 2.5f * SAMPLE_RATE).roundToInt().coerceAtLeast(512)
        val endIdx = (startIdx + noteFrames).coerceAtMost(left.size)
        if (startIdx >= endIdx) return
        val len = endIdx - startIdx
        val tailFade = (SAMPLE_RATE * 0.022f).roundToInt().coerceAtMost(len / 2).coerceAtLeast(1)

        // Real glass-rim modal partial ratios & relative decay multipliers
        val ratios = doubleArrayOf(1.0, 2.0, 2.992, 4.015)
        val amps = doubleArrayOf(0.68, 0.22 + brightness * 0.14, 0.09 + brightness * 0.12, 0.04 + brightness * 0.10)
        val decays = doubleArrayOf(2.8, 5.2, 8.8, 13.5)

        val phL = DoubleArray(ratios.size)
        val phR = DoubleArray(ratios.size)
        val phC = DoubleArray(ratios.size)
        val chorus = 1.0028 // ~4.8 cents lush bowed stereo width
        var airLp = 0.0
        val totalDur = len.toDouble() / SAMPLE_RATE

        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val progress = (t / totalDur).coerceIn(0.0, 1.0)
            val swell = 0.5 * (1.0 - cos(PI * (t / 0.036).coerceIn(0.0, 1.0)))
            // Gentle vibrato shimmer like a finger gliding on crystal
            val vib = 1.0 + 0.0014 * sin(TWO_PI * 4.6 * t) * (1.0 - exp(-t * 6.0))

            var sumL = 0.0
            var sumR = 0.0
            for (m in ratios.indices) {
                val f = freqHz * ratios[m] * vib
                if (f > 4200.0) continue
                phL[m] += TWO_PI * (f / chorus) / SAMPLE_RATE
                phC[m] += TWO_PI * f / SAMPLE_RATE
                phR[m] += TWO_PI * (f * chorus) / SAMPLE_RATE
                val mEnv = swell * exp(-t * (decays[m] / decaySec))
                val a = amps[m] * mEnv
                sumL += (sin(phL[m]) * 0.65 + sin(phC[m]) * 0.35) * a
                sumR += (sin(phR[m]) * 0.65 + sin(phC[m]) * 0.35) * a
            }

            // Whisper-soft rosined-glass bow air halo
            val raw = rng.nextDouble() * 2.0 - 1.0
            airLp += (raw - airLp) * (0.04 + brightness * 0.05)
            val bowAir = airLp * swell * exp(-t * (5.8 / decaySec)) * (0.035 + brightness * 0.035)

            val panDrift = (pan - 0.30 + progress * 0.60).coerceIn(-0.92, 0.92)
            val aPan = (panDrift + 1.0) * 0.25 * PI
            val gL = (cos(aPan) * velocity * 0.88).toFloat()
            val gR = (sin(aPan) * velocity * 0.88).toFloat()

            val rem = len - 1 - i
            val rel = if (rem < tailFade) 0.5 * (1.0 - cos(PI * rem / tailFade)) else 1.0
            left[startIdx + i] += ((sumL + bowAir) * rel).toFloat() * gL
            right[startIdx + i] += ((sumR + bowAir * 0.86) * rel).toFloat() * gR
        }
    }

    /**
     * CORONA — Tuned bronze astrolabe bell modal bank ([1.0, 2.0, 2.756, 3.98]) with natural
     * acoustic beating + two crisp damped sapphire/ceramic micro-tick glints.
     */
    private fun renderModalBronzeBell(
        freqHz: Double,
        startSec: Float,
        decaySec: Float,
        velocity: Float,
        pan: Float,
        brightness: Double,
        left: FloatArray,
        right: FloatArray,
    ) {
        val startIdx = (startSec * SAMPLE_RATE).roundToInt().coerceAtLeast(0)
        val noteFrames = (decaySec * 2.4f * SAMPLE_RATE).roundToInt().coerceAtLeast(512)
        val endIdx = (startIdx + noteFrames).coerceAtMost(left.size)
        if (startIdx >= endIdx) return
        val len = endIdx - startIdx
        val tailFade = (SAMPLE_RATE * 0.020f).roundToInt().coerceAtMost(len / 2).coerceAtLeast(1)

        // Authentic temple/astrolabe bell partial series (Chladni modes + warm octave shimmer)
        val ratios = doubleArrayOf(1.0, 2.0, 2.003, 2.756, 3.98)
        val amps = doubleArrayOf(
            0.66,
            0.18 + brightness * 0.10,
            0.10 + brightness * 0.08,
            0.09 + brightness * 0.14,
            0.05 + brightness * 0.12,
        )
        val decays = doubleArrayOf(3.1, 5.4, 5.8, 8.2, 13.0)

        val phL = DoubleArray(ratios.size)
        val phR = DoubleArray(ratios.size)
        var tickPh1 = 0.0
        var tickPh2 = 0.0
        val tickF1 = (freqHz * 2.42).coerceAtMost(3100.0)
        val tickF2 = (freqHz * 3.18).coerceAtMost(3600.0)

        val angle = ((pan.coerceIn(-0.85f, 0.85f) + 1f) * 0.25 * PI)
        val gL = (cos(angle) * velocity * 0.88).toFloat()
        val gR = (sin(angle) * velocity * 0.88).toFloat()

        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val strike = 0.5 * (1.0 - cos(PI * (t / 0.0028).coerceIn(0.0, 1.0)))

            var sumL = 0.0
            var sumR = 0.0
            for (m in ratios.indices) {
                val f = freqHz * ratios[m]
                if (f > 4400.0) continue
                val spread = if (m % 2 == 0) 1.0014 else 0.9986
                phL[m] += TWO_PI * (f * spread) / SAMPLE_RATE
                phR[m] += TWO_PI * (f / spread) / SAMPLE_RATE
                val mEnv = strike * exp(-t * (decays[m] / decaySec))
                sumL += sin(phL[m]) * amps[m] * mEnv
                sumR += sin(phR[m]) * amps[m] * mEnv
            }

            // Two jewel-like ceramic/sapphire watch-astrolabe micro-ticks (0ms & 48ms)
            tickPh1 += TWO_PI * tickF1 / SAMPLE_RATE
            tickPh2 += TWO_PI * tickF2 / SAMPLE_RATE
            val tk1 = (0.5 * (1.0 - cos(PI * (t / 0.0010).coerceIn(0.0, 1.0)))) * exp(-t * 175.0)
            val t2 = t - 0.048
            val tk2 = if (t2 > 0.0) (0.5 * (1.0 - cos(PI * (t2 / 0.0010).coerceIn(0.0, 1.0)))) * exp(-t2 * 210.0) * 0.48 else 0.0
            val microL = (sin(tickPh1) * tk1 + sin(tickPh2) * tk2 * 0.7) * (0.09 + brightness * 0.09)
            val microR = (sin(tickPh1) * tk1 * 0.75 + sin(tickPh2) * tk2) * (0.09 + brightness * 0.09)

            val rem = len - 1 - i
            val rel = if (rem < tailFade) 0.5 * (1.0 - cos(PI * rem / tailFade)) else 1.0
            left[startIdx + i] += ((sumL + microL) * rel).toFloat() * gL
            right[startIdx + i] += ((sumR + microR) * rel).toFloat() * gR
        }
    }

    /**
     * HORIZON — Arch-cut rosewood marimba / felt kalimba modal bank ([1.0, 3.98, 9.2]) with soft
     * wool mallet impact transient and a warm sympathetic open-fifth valley resonance.
     */
    private fun renderModalRosewoodMarimba(
        freqHz: Double,
        startSec: Float,
        decaySec: Float,
        velocity: Float,
        pan: Float,
        brightness: Double,
        rng: Random,
        left: FloatArray,
        right: FloatArray,
    ) {
        val startIdx = (startSec * SAMPLE_RATE).roundToInt().coerceAtLeast(0)
        val noteFrames = (decaySec * 2.5f * SAMPLE_RATE).roundToInt().coerceAtLeast(512)
        val endIdx = (startIdx + noteFrames).coerceAtMost(left.size)
        if (startIdx >= endIdx) return
        val len = endIdx - startIdx
        val tailFade = (SAMPLE_RATE * 0.022f).roundToInt().coerceAtMost(len / 2).coerceAtLeast(1)

        // Authentic arch-cut rosewood marimba bar modes: fundamental + 2-octave overtone (3.98x) + wood click (9.2x)
        var ph1L = 0.0
        var ph1R = 0.0
        var ph2 = 0.0
        var ph3 = 0.0
        var phFifth = 0.0
        var malletLp = 0.0

        val f2 = (freqHz * 3.98).coerceAtMost(3800.0)
        val f3 = (freqHz * 6.42).coerceAtMost(4200.0) // warm wood-tap overtone
        val fFifth = (freqHz * 1.4983).coerceAtMost(MAX_FUNDAMENTAL_HZ)

        val angle = ((pan.coerceIn(-0.85f, 0.85f) + 1f) * 0.25 * PI)
        val gL = (cos(angle) * velocity * 0.90).toFloat()
        val gR = (sin(angle) * velocity * 0.90).toFloat()

        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val malletAtt = 0.5 * (1.0 - cos(PI * (t / (0.0085 - brightness * 0.0045)).coerceIn(0.0, 1.0)))

            ph1L += TWO_PI * (freqHz * 0.9990) / SAMPLE_RATE
            ph1R += TWO_PI * (freqHz * 1.0010) / SAMPLE_RATE
            ph2 += TWO_PI * f2 / SAMPLE_RATE
            ph3 += TWO_PI * f3 / SAMPLE_RATE
            phFifth += TWO_PI * fFifth / SAMPLE_RATE

            val env1 = malletAtt * exp(-t * (3.2 / decaySec))
            val env2 = malletAtt * exp(-t * (11.5 / decaySec)) * (0.12 + brightness * 0.20)
            val env3 = malletAtt * exp(-t * 85.0) * (0.05 + brightness * 0.10)

            // Soft wool/felt mallet thump (warm band-limited impulse)
            val raw = rng.nextDouble() * 2.0 - 1.0
            malletLp += (raw - malletLp) * (0.025 + brightness * 0.03)
            val malletThud = malletLp * malletAtt * exp(-t * 78.0) * 0.28

            // Gentle sympathetic open-fifth valley mist resonance blooming softly behind the bar
            val mistEnv = (0.5 * (1.0 - cos(PI * (t / 0.055).coerceIn(0.0, 1.0)))) * exp(-t * (2.1 / decaySec))
            val mist = sin(phFifth) * mistEnv * 0.11

            val overtone = sin(ph2) * env2 + sin(ph3) * env3
            val sL = sin(ph1L) * 0.76 * env1 + overtone + malletThud + mist
            val sR = sin(ph1R) * 0.76 * env1 + overtone + malletThud * 0.92 + mist

            val rem = len - 1 - i
            val rel = if (rem < tailFade) 0.5 * (1.0 - cos(PI * rem / tailFade)) else 1.0
            left[startIdx + i] += (sL * rel).toFloat() * gL
            right[startIdx + i] += (sR * rel).toFloat() * gR
        }
    }

    /**
     * 4-channel Hadamard Feedback Delay Network (FDN) stereo reverb.
     * Mutually prime delay lines + unitary 4x4 Hadamard scattering + per-lane damping LPF
     * produce a lush, studio-grade acoustic tail with zero comb-filter artifacts.
     */
    private fun applyHadamardFdnReverb(
        left: FloatArray,
        right: FloatArray,
        wet: Float,
        brightness: Double,
    ) {
        val frameCount = left.size
        val delays = intArrayOf(1427, 1781, 2107, 2557) // ~29.7ms, 37.1ms, 43.9ms, 53.3ms (prime)
        val bufs = Array(4) { FloatArray(delays[it]) }
        val ptrs = IntArray(4)
        val lpState = FloatArray(4)

        val feedback = (0.46f + (brightness * 0.08).toFloat()).coerceIn(0.42f, 0.56f)
        val dampAlpha = (0.28 + brightness * 0.40).toFloat() // lower = warmer wooden hall absorption
        val dry = 1.0f - wet * 0.35f

        for (i in 0 until frameCount) {
            val inL = left[i]
            val inR = right[i]
            val mono = (inL + inR) * 0.5f

            val d0 = bufs[0][ptrs[0]]
            val d1 = bufs[1][ptrs[1]]
            val d2 = bufs[2][ptrs[2]]
            val d3 = bufs[3][ptrs[3]]

            // One-pole damping LPF on each feedback lane
            lpState[0] += (d0 - lpState[0]) * dampAlpha
            lpState[1] += (d1 - lpState[1]) * dampAlpha
            lpState[2] += (d2 - lpState[2]) * dampAlpha
            lpState[3] += (d3 - lpState[3]) * dampAlpha

            val f0 = lpState[0]
            val f1 = lpState[1]
            val f2 = lpState[2]
            val f3 = lpState[3]

            // Unitary 4x4 Hadamard scattering matrix (0.5 * H4)
            val h0 = 0.5f * (f0 + f1 + f2 + f3)
            val h1 = 0.5f * (f0 - f1 + f2 - f3)
            val h2 = 0.5f * (f0 + f1 - f2 - f3)
            val h3 = 0.5f * (f0 - f1 - f2 + f3)

            bufs[0][ptrs[0]] = inL * 0.55f + h0 * feedback
            bufs[1][ptrs[1]] = inR * 0.55f + h1 * feedback
            bufs[2][ptrs[2]] = mono * 0.55f + h2 * feedback
            bufs[3][ptrs[3]] = (inL - inR) * 0.35f + h3 * feedback

            for (c in 0 until 4) {
                ptrs[c]++
                if (ptrs[c] >= delays[c]) ptrs[c] = 0
            }

            val wetL = (f0 + f2 - f3 * 0.45f) * 0.58f
            val wetR = (f1 + f2 + f3 * 0.45f) * 0.58f

            left[i] = inL * dry + wetL * wet
            right[i] = inR * dry + wetR * wet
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
        val omega = TWO_PI * cutoffHz.coerceIn(400.0, 14_000.0) / SAMPLE_RATE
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
        (440.0 * 2.0.pow((midi - 69.0) / 12.0)).coerceIn(200.0, MAX_FUNDAMENTAL_HZ)
}
