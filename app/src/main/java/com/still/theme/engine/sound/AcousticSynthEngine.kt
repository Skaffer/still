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
 * Physically modeled glossy stereo DSP engine tailored to Dawnward's 4 Signature Wallpaper Voices:
 * - PHOENIX: warm plucked ember harp with upward pitch bloom & filtered breath rush.
 * - RIBBONS: bowed glass silk sweep with triple chorus & dynamic L->R stereo pan motion.
 * - CORONA:  celestial astrolabe bell with twin clockwork micro-tick shimmer glints.
 * - HORIZON: intimate valley felt piano with soft hammer puff & subtle fifth mist bed.
 *
 * Built strictly for phone speakers: 32ms Smart Amp wake silence, clean sub-bass HPF,
 * 2-pole Butterworth warmth LPF, feedforward velvet diffuser, and 0.00% THD linear normalization.
 */
object AcousticSynthEngine {
    const val SAMPLE_RATE = 48_000
    private const val TWO_PI = 2.0 * PI
    private const val MAX_FUNDAMENTAL_HZ = 1_240.0
    private const val DETUNE_RATIO = 1.00215 // ~ +3.7 cents stereo width

    fun generate(spec: SoundSpec, timeWarmthOffset: Float = 0f): GeneratedAudio {
        val motif = CuratedMotifs.resolve(spec.mode, spec.motifId, spec.timbre)
        val effectiveWarmth = (spec.warmth + timeWarmthOffset).coerceIn(0f, 1f)
        val speedFactor = 1.28f - spec.speedDecay.coerceIn(0f, 1f) * 0.52f
        val beatSec = motif.baseBeatSec * speedFactor

        val baseMidi = when (spec.mode) {
            SoundMode.NOTIFICATION -> 60f + spec.pitch.coerceIn(0f, 1f) * 14f // C4..D5
            SoundMode.RINGTONE -> 59f + spec.pitch.coerceIn(0f, 1f) * 12f     // B3..B4
            SoundMode.ALARM -> 57f + spec.pitch.coerceIn(0f, 1f) * 10f        // A3..G4
        }

        val phraseBeats = motif.notes.maxOf { it.beatOffset + it.durationBeats }
        val durationSec = when (spec.mode) {
            SoundMode.NOTIFICATION -> (0.032f + phraseBeats * beatSec + 0.28f + spec.space * 0.26f).coerceIn(0.36f, 1.18f)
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
                    val decaySec = (note.durationBeats * beatSec * 1.32f).coerceAtLeast(0.11f)
                    val freq = safeFreq(baseMidi + note.semitone)
                    renderWallpaperVoice(spec.timbre, freq, startSec, decaySec, note.velocity, note.pan, effectiveWarmth, rng, left, right)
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
                        val decaySec = (note.durationBeats * beatSec * 1.30f).coerceAtLeast(0.095f)
                        val freq = safeFreq(baseMidi + note.semitone)
                        renderWallpaperVoice(spec.timbre, freq, startSec, decaySec, note.velocity, note.pan, effectiveWarmth, rng, left, right)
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
                        val decaySec = (note.durationBeats * beatSec * 1.40f).coerceAtLeast(0.11f)
                        val freq = safeFreq(baseMidi + note.semitone)
                        renderWallpaperVoice(spec.timbre, freq, startSec, decaySec, note.velocity * swell, note.pan, effectiveWarmth, rng, left, right)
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

        // Remove sub-bass mud so tiny phone speakers stay crisp and never crackle
        val hpHz = when {
            spec.timbre == SoundTimbre.HORIZON -> 205.0
            spec.mode == SoundMode.NOTIFICATION -> 235.0
            else -> 185.0
        }
        applyHighPass(left, hpHz)
        applyHighPass(right, hpHz)

        // Smooth 2-pole Butterworth low-pass sculpted by Warmth + Circadian time-of-day offset
        val cutoffHz = 980.0 + (1.0 - effectiveWarmth) * 1950.0
        applyBiquadLowPass(left, cutoffHz)
        applyBiquadLowPass(right, cutoffHz)

        // Clean 4-tap FEEDFORWARD velvet stereo room diffuser (zero comb-filter feedback!)
        val voiceSpaceScale = when (spec.timbre) {
            SoundTimbre.HORIZON -> 1.25f
            SoundTimbre.RIBBONS -> 1.15f
            SoundTimbre.PHOENIX -> 0.95f
            SoundTimbre.CORONA -> 0.85f
        }
        val spaceAmt = spec.space.coerceIn(0f, 1f) * voiceSpaceScale * if (spec.mode == SoundMode.NOTIFICATION) 0.34f else 0.38f
        if (spaceAmt > 0.005f) {
            val outL = left.copyOf()
            val outR = right.copyOf()
            val taps = intArrayOf(
                (SAMPLE_RATE * 0.021).toInt(),
                (SAMPLE_RATE * 0.041).toInt(),
                (SAMPLE_RATE * 0.067).toInt(),
                (SAMPLE_RATE * 0.107).toInt(),
            )
            val gains = floatArrayOf(0.46f, 0.32f, 0.21f, 0.13f)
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
            applyBiquadLowPass(outL, cutoffHz * 0.90)
            applyBiquadLowPass(outR, cutoffHz * 0.90)
            System.arraycopy(outL, 0, left, 0, frameCount)
            System.arraycopy(outR, 0, right, 0, frameCount)
        }

        // Anti-click cosine edge fades
        val fadeIn = (SAMPLE_RATE * 0.004f).roundToInt()
        val fadeOut = (SAMPLE_RATE * if (spec.mode == SoundMode.NOTIFICATION) 0.024f else 0.055f).roundToInt()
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

        // Pure linear studio normalization (0.00% THD; slightly gentler peak during Night/Focus warmth)
        val targetPeak = (0.68f - timeWarmthOffset.coerceAtLeast(0f) * 0.18f).coerceIn(0.48f, 0.70f)
        var peak = 0.0001f
        for (i in 0 until frameCount) {
            val a = maxOf(abs(left[i]), abs(right[i]))
            if (a > peak) peak = a
        }
        val normGain = (targetPeak / peak).coerceAtMost(2.5f)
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
     * Synthesizes one of Dawnward's 4 Signature Wallpaper Voices with physical modeling,
     * gentle band-limited air/felt transients, and smooth cosine-released tails.
     */
    private fun renderWallpaperVoice(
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
        val renderSec = decaySec * (if (timbre == SoundTimbre.HORIZON || timbre == SoundTimbre.RIBBONS) 2.5f else 2.25f)
        val noteFrames = (renderSec * SAMPLE_RATE).roundToInt().coerceAtLeast(192)
        val endIdx = (startIdx + noteFrames).coerceAtMost(left.size)
        if (startIdx >= endIdx) return
        val tailFadeFrames = (SAMPLE_RATE * 0.016f).roundToInt().coerceAtMost((endIdx - startIdx) / 2).coerceAtLeast(1)

        val basePan = pan.coerceIn(-0.85f, 0.85f)
        val staticAngle = (basePan + 1f) * 0.25 * PI
        val staticGainL = (cos(staticAngle) * velocity * 0.84).toFloat()
        val staticGainR = (sin(staticAngle) * velocity * 0.84).toFloat()
        val bright = 1.0 - warmth.coerceIn(0f, 1f)

        val freqL = freqHz / DETUNE_RATIO
        val freqR = freqHz * DETUNE_RATIO
        val freqC = freqHz

        var phL = 0.0
        var phR = 0.0
        var phC = 0.0
        var overL = 0.0
        var overR = 0.0
        var tickPh = 0.0
        var breathLp1 = 0.0
        var breathLp2 = 0.0
        var feltLp = 0.0

        val totalDur = (endIdx - startIdx).toDouble() / SAMPLE_RATE

        for (idx in startIdx until endIdx) {
            val t = (idx - startIdx).toDouble() / SAMPLE_RATE
            val progress = (t / totalDur).coerceIn(0.0, 1.0)

            val rawNoise = rng.nextDouble() * 2.0 - 1.0
            // Silky 2-pole warm filtered air noise (zero harsh sibilance/crackle)
            breathLp1 += (rawNoise - breathLp1) * (0.045 + bright * 0.04)
            breathLp2 += (breathLp1 - breathLp2) * (0.05 + bright * 0.035)
            val warmAir = breathLp1 - breathLp2 * 0.72
            feltLp += (rawNoise - feltLp) * 0.018

            var outL: Double
            var outR: Double
            var gL = staticGainL
            var gR = staticGainR

            when (timbre) {
                SoundTimbre.PHOENIX -> {
                    // Warm plucked ember harp + gentle upward pitch bloom + silky rising breath rush
                    val bloomRatio = 0.982 + 0.018 * (1.0 - exp(-t * 54.0))
                    val fL = (freqL * bloomRatio).coerceAtMost(MAX_FUNDAMENTAL_HZ)
                    val fR = (freqR * bloomRatio).coerceAtMost(MAX_FUNDAMENTAL_HZ)
                    phL += TWO_PI * fL / SAMPLE_RATE
                    phR += TWO_PI * fR / SAMPLE_RATE
                    overL += TWO_PI * (fL * 3.0).coerceAtMost(2400.0) / SAMPLE_RATE
                    overR += TWO_PI * (fR * 3.0).coerceAtMost(2400.0) / SAMPLE_RATE

                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.0065).coerceIn(0.0, 1.0)))
                    val bodyEnv = attack * exp(-t * (4.1 / decaySec))
                    val pluck2Env = exp(-t * (8.5 / decaySec))
                    val pluck3Env = exp(-t * (15.0 / decaySec))

                    val harpL = sin(phL) * 0.78 + sin(phL * 2.0) * (0.18 + bright * 0.08) * pluck2Env + sin(overL) * (0.06 + bright * 0.05) * pluck3Env
                    val harpR = sin(phR) * 0.78 + sin(phR * 2.0) * (0.18 + bright * 0.08) * pluck2Env + sin(overR) * (0.06 + bright * 0.05) * pluck3Env

                    // Gentle warm ember air bloom sweeping up with the note
                    val airEnv = sin(PI * (t / (decaySec * 0.95)).coerceIn(0.0, 1.0)).pow(1.4) * (0.065 + bright * 0.045)
                    val airRes = sin(phL * 2.0) * 0.03 * airEnv
                    val panDrift = (basePan - 0.14 + progress * 0.28).coerceIn(-0.9, 0.9)
                    val aPan = (panDrift + 1.0) * 0.25 * PI
                    gL = (cos(aPan) * velocity * 0.85).toFloat()
                    gR = (sin(aPan) * velocity * 0.85).toFloat()

                    outL = harpL * bodyEnv + warmAir * airEnv + airRes
                    outR = harpR * bodyEnv + warmAir * airEnv * 0.92 + airRes
                }

                SoundTimbre.RIBBONS -> {
                    // Bowed glass silk sweep with triple chorus & graceful L -> R stereo drift
                    val chorusSpread = 1.0030 // ~ +5.2 cents lush silk width
                    phL += TWO_PI * (freqC / chorusSpread) / SAMPLE_RATE
                    phC += TWO_PI * freqC / SAMPLE_RATE
                    phR += TWO_PI * (freqC * chorusSpread) / SAMPLE_RATE

                    val swellAttack = 0.5 * (1.0 - cos(PI * (t / 0.038).coerceIn(0.0, 1.0)))
                    val env = swellAttack * exp(-t * (3.2 / decaySec))
                    val silkShimmerEnv = exp(-t * (6.2 / decaySec))

                    val bowL = (sin(phL) * 0.56 + sin(phC) * 0.30 + sin(phL * 2.0) * (0.14 + bright * 0.10) * silkShimmerEnv) * env
                    val bowR = (sin(phR) * 0.56 + sin(phC) * 0.30 + sin(phR * 2.0) * (0.14 + bright * 0.10) * silkShimmerEnv) * env

                    // Whisper-quiet bowed rosined-glass air halo
                    val silkAir = warmAir * swellAttack * exp(-t * (5.2 / decaySec)) * (0.045 + bright * 0.035)
                    val panDrift = (basePan - 0.30 + progress * 0.60).coerceIn(-0.92, 0.92)
                    val aPan = (panDrift + 1.0) * 0.25 * PI
                    gL = (cos(aPan) * velocity * 0.86).toFloat()
                    gR = (sin(aPan) * velocity * 0.86).toFloat()

                    outL = bowL + silkAir
                    outR = bowR + silkAir * 0.88
                }

                SoundTimbre.CORONA -> {
                    // Celestial astrolabe bell + twin precision clockwork micro-tick glints
                    phL += TWO_PI * freqL / SAMPLE_RATE
                    phR += TWO_PI * freqR / SAMPLE_RATE
                    overL += TWO_PI * (freqL * 3.004).coerceAtMost(2350.0) / SAMPLE_RATE
                    overR += TWO_PI * (freqR * 3.004).coerceAtMost(2350.0) / SAMPLE_RATE
                    tickPh += TWO_PI * (freqHz * 2.5).coerceAtMost(2200.0) / SAMPLE_RATE

                    val attack = 0.5 * (1.0 - cos(PI * (t / 0.0042).coerceIn(0.0, 1.0)))
                    val bellEnv = attack * exp(-t * (3.7 / decaySec))
                    val p2Env = exp(-t * (7.5 / decaySec))
                    val p3Env = exp(-t * (13.5 / decaySec))

                    val bellL = (sin(phL) * 0.78 + sin(phL * 2.0) * (0.14 + bright * 0.08) * p2Env + sin(overL) * (0.07 + bright * 0.06) * p3Env) * bellEnv
                    val bellR = (sin(phR) * 0.78 + sin(phR * 2.0) * (0.14 + bright * 0.08) * p2Env + sin(overR) * (0.07 + bright * 0.06) * p3Env) * bellEnv

                    // Two delicate sapphire watch-astrolabe micro-ticks (t = 0ms & t = 46ms)
                    val tick1 = (0.5 * (1.0 - cos(PI * (t / 0.0014).coerceIn(0.0, 1.0)))) * exp(-t * 165.0)
                    val t2 = t - 0.046
                    val tick2 = if (t2 > 0.0) (0.5 * (1.0 - cos(PI * (t2 / 0.0014).coerceIn(0.0, 1.0)))) * exp(-t2 * 195.0) * 0.52 else 0.0
                    val microTick = sin(tickPh) * (tick1 + tick2) * (0.08 + bright * 0.05)

                    outL = bellL + microTick * 0.85
                    outR = bellR + microTick * 1.15
                }

                SoundTimbre.HORIZON -> {
                    // Intimate valley felt piano + soft wool hammer puff + whisper of fifth mist pad
                    phL += TWO_PI * freqL / SAMPLE_RATE
                    phR += TWO_PI * freqR / SAMPLE_RATE
                    overL += TWO_PI * (freqL * 1.4983).coerceAtMost(MAX_FUNDAMENTAL_HZ) / SAMPLE_RATE // soft 5th mist shimmer
                    overR += TWO_PI * (freqR * 1.4983).coerceAtMost(MAX_FUNDAMENTAL_HZ) / SAMPLE_RATE

                    val hammerAttack = 0.5 * (1.0 - cos(PI * (t / 0.0085).coerceIn(0.0, 1.0)))
                    val feltEnv = hammerAttack * exp(-t * (3.3 / decaySec))
                    val h2Env = exp(-t * (6.8 / decaySec))

                    // Soft wool felt hammer thump (warm low-mid, zero harshness)
                    val hammerThud = feltLp * hammerAttack * exp(-t * 68.0) * 0.24
                    // Gentle distant valley mist pad in quiet fifth
                    val mistEnv = (0.5 * (1.0 - cos(PI * (t / 0.055).coerceIn(0.0, 1.0)))) * exp(-t * (2.2 / decaySec))
                    val mistL = sin(overL) * mistEnv * 0.11
                    val mistR = sin(overR) * mistEnv * 0.11

                    outL = (sin(phL) * 0.80 + sin(phL * 2.0) * (0.16 + bright * 0.06) * h2Env) * feltEnv + hammerThud + mistL
                    outR = (sin(phR) * 0.80 + sin(phR * 2.0) * (0.16 + bright * 0.06) * h2Env) * feltEnv + hammerThud * 0.94 + mistR
                }
            }

            // Smooth cosine release at the end of every note's buffer window -> exact 0.0 (zero cutoff click)
            val remaining = endIdx - 1 - idx
            val releaseGain = if (remaining < tailFadeFrames) {
                0.5 * (1.0 - cos(PI * remaining / tailFadeFrames))
            } else {
                1.0
            }

            left[idx] += (outL * releaseGain).toFloat() * gL
            right[idx] += (outR * releaseGain).toFloat() * gR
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
