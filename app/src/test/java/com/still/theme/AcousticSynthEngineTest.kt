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
    fun wavEncoderProducesValidRiffHeader() {
        val pcm = ShortArray(200) { (it * 50).toShort() }
        val wav = WavEncoder.encodeStereo16(pcm, 48_000)
        assertEquals("RIFF", wav.copyOfRange(0, 4).toString(Charsets.US_ASCII))
        assertEquals("WAVE", wav.copyOfRange(8, 12).toString(Charsets.US_ASCII))
        assertEquals(44 + pcm.size * 2, wav.size)
    }
}
