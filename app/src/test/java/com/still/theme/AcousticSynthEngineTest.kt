package com.still.theme

import com.still.theme.core.model.CuratedMotifs
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SoundTimbre
import com.still.theme.engine.sound.AcousticSynthEngine
import com.still.theme.engine.sound.WavEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AcousticSynthEngineTest {

    @Test
    fun allTonesAndCuratedMotifsProduceCleanNonClippingAudio() {
        for (timbre in SoundTimbre.entries) {
            for (mode in SoundMode.entries) {
                for (motif in CuratedMotifs.forMode(mode, timbre)) {
                    val spec = SoundSpec(
                        mode = mode,
                        timbre = timbre,
                        motifId = motif.id,
                        warmth = 0.45f,
                        pitch = 0.5f,
                        speedDecay = 0.55f,
                        space = 0.16f,
                    )
                    val audio = AcousticSynthEngine.generate(spec)
                    assertEquals(AcousticSynthEngine.SAMPLE_RATE, audio.sampleRate)
                    assertTrue("Expected stereo PCM frames", audio.pcmStereo.isNotEmpty() && audio.pcmStereo.size % 2 == 0)
                    assertTrue("Expected note onsets for $timbre/$mode/${motif.name}", audio.onsets.isNotEmpty())
                    assertEquals(64, audio.waveformPreview.size)

                    var peak = 0
                    for (sample in audio.pcmStereo) {
                        val a = abs(sample.toInt())
                        if (a > peak) peak = a
                    }
                    assertTrue("Audio should not be silent ($timbre/${motif.name})", peak > 500)
                    assertTrue("Audio must not clip ($timbre/${motif.name}): peak=$peak", peak <= 31500)
                }
            }
        }
    }

    @Test
    fun legacySoundTimbreNamesDeserializeCleanlyToSignatureVoices() {
        assertEquals(SoundTimbre.PHOENIX, SoundTimbre.fromSerializedName("CHIME"))
        assertEquals(SoundTimbre.RIBBONS, SoundTimbre.fromSerializedName("CRYSTAL"))
        assertEquals(SoundTimbre.CORONA, SoundTimbre.fromSerializedName("DEW"))
        assertEquals(SoundTimbre.CORONA, SoundTimbre.fromSerializedName("TICK"))
        assertEquals(SoundTimbre.HORIZON, SoundTimbre.fromSerializedName("VELVET"))
    }

    @Test
    fun nightWarmthOffsetReducesPeakAndKeepsAudioClean() {
        val spec = SoundSpec(SoundMode.NOTIFICATION, SoundTimbre.CORONA, motifId = 0)
        val dayAudio = AcousticSynthEngine.generate(spec, timeWarmthOffset = -0.10f)
        val nightAudio = AcousticSynthEngine.generate(spec, timeWarmthOffset = 0.26f)
        val dayPeak = dayAudio.pcmStereo.maxOf { abs(it.toInt()) }
        val nightPeak = nightAudio.pcmStereo.maxOf { abs(it.toInt()) }
        assertTrue("Expected night peak ($nightPeak) < day peak ($dayPeak)", nightPeak < dayPeak)
    }

    @Test
    fun toneAndPitchProduceAudiblyDistinctOutput() {
        val velvet = AcousticSynthEngine.generate(SoundSpec(SoundMode.NOTIFICATION, SoundTimbre.PHOENIX, motifId = 0, warmth = 0.95f, pitch = 0.5f))
        val bright = AcousticSynthEngine.generate(SoundSpec(SoundMode.NOTIFICATION, SoundTimbre.PHOENIX, motifId = 0, warmth = 0.05f, pitch = 0.5f))
        val lowPitch = AcousticSynthEngine.generate(SoundSpec(SoundMode.NOTIFICATION, SoundTimbre.HORIZON, motifId = 0, warmth = 0.45f, pitch = 0.0f))
        val highPitch = AcousticSynthEngine.generate(SoundSpec(SoundMode.NOTIFICATION, SoundTimbre.HORIZON, motifId = 0, warmth = 0.45f, pitch = 1.0f))

        // Bright tone should carry noticeably higher sample-to-sample derivative (high-frequency energy)
        fun hfEnergy(pcm: ShortArray): Double {
            var sum = 0.0
            for (i in 2 until pcm.size step 2) {
                val d = pcm[i] - pcm[i - 2]
                sum += abs(d).toDouble()
            }
            return sum / (pcm.size / 2)
        }
        assertTrue("Expected Bright tone HF energy > Velvet tone", hfEnergy(bright.pcmStereo) > hfEnergy(velvet.pcmStereo) * 1.15)
        assertTrue("Expected High pitch first onset Hz > Low pitch * 1.8", highPitch.onsets.first().frequencyHz > lowPitch.onsets.first().frequencyHz * 1.8f)
    }

    @Test
    fun wavEncoderProducesValidRiffHeader() {
        val pcm = ShortArray(200) { (it * 50).toShort() }
        val wav = WavEncoder.encodeStereo16(pcm, 48_000)
        assertEquals("RIFF", wav.copyOfRange(0, 4).toString(Charsets.US_ASCII))
        assertEquals("WAVE", wav.copyOfRange(8, 12).toString(Charsets.US_ASCII))
        assertEquals(44 + pcm.size * 2, wav.size)
    }
}
