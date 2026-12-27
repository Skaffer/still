package com.still.theme

import com.still.theme.core.model.HapticSpec
import com.still.theme.core.model.HapticStyle
import com.still.theme.core.model.NoteOnset
import com.still.theme.engine.haptics.HapticPatternSynthesizer
import com.still.theme.engine.sound.OggHapticMuxer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class HapticAndMuxerTest {

    @Test
    fun allPresetHapticStylesSynthesizeEvents() {
        for (style in listOf(
            HapticStyle.SOFT_PULSE,
            HapticStyle.HEARTBEAT,
            HapticStyle.CRISP_TICKS,
            HapticStyle.GENTLE_SWELL,
            HapticStyle.MINIMAL_MORSE,
        )) {
            val events = HapticPatternSynthesizer.synthesize(HapticSpec(style = style))
            assertTrue("Expected non-empty events for $style", events.isNotEmpty())
            assertTrue(events.all { it.durationMs in 15..2000 && it.amplitude in 0.1f..1f })
        }
    }

    @Test
    fun fromAudioOnsetsCreatesSyncedPattern() {
        val onsets = listOf(
            NoteOnset(timeMs = 50, velocity = 0.9f, durationMs = 200, frequencyHz = 440f),
            NoteOnset(timeMs = 350, velocity = 0.7f, durationMs = 180, frequencyHz = 554f),
        )
        val spec = HapticPatternSynthesizer.fromAudioOnsets(onsets, intensity = 0.8f, crispness = 0.6f)
        assertEquals(HapticStyle.AUTO_SYNCED, spec.style)
        assertEquals(2, spec.customEvents.size)

        val pcm = HapticPatternSynthesizer.renderHapticPcmTrack(spec.customEvents, totalFrames = 48_000, sampleRate = 48_000)
        assertTrue(pcm.any { kotlin.math.abs(it) > 0.1f })
    }

    @Test
    fun oggPatcherInjectsAndroidHapticAndValidCrc() {
        val packet = buildSyntheticOpusTagsPacket(vendor = "Still", comments = listOf("ENCODER=Still"))
        val page = buildOggPage(packet)

        val patched = OggHapticMuxer.patchOpusTagsWithAndroidHaptic(page, hapticChannelCount = 1)
        val patchedStr = patched.toString(Charsets.UTF_8)
        assertTrue("Expected ANDROID_HAPTIC=1 tag in patched OGG page", patchedStr.contains("ANDROID_HAPTIC=1"))

        // Verify stored CRC-32 matches recomputed CRC-32 with CRC bytes zeroed
        val storedCrc = ByteBuffer.wrap(patched, 22, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val copy = patched.copyOf()
        copy[22] = 0; copy[23] = 0; copy[24] = 0; copy[25] = 0
        val recomputed = OggHapticMuxer.oggCrc32(copy)
        assertEquals(recomputed, storedCrc)
    }

    @Test
    fun hasValidOpusHeadRejectsMismatchedChannelCount() {
        val fakeHeader = ByteArray(64)
        val magic = "OpusHead".toByteArray(Charsets.US_ASCII)
        System.arraycopy(magic, 0, fakeHeader, 28, magic.size)
        fakeHeader[28 + 8] = 1 // version 1
        fakeHeader[28 + 9] = 1 // channels = 1 (buggy MediaMuxer output)
        fakeHeader[28 + 18] = 0 // mapping = 0

        org.junit.Assert.assertFalse(OggHapticMuxer.hasValidOpusHead(fakeHeader, expectedChannels = 3, expectedMapping = 1))
        org.junit.Assert.assertFalse(OggHapticMuxer.hasValidOpusHead(fakeHeader, expectedChannels = 2, expectedMapping = 0))
        assertTrue(OggHapticMuxer.hasValidOpusHead(fakeHeader, expectedChannels = 1, expectedMapping = 0))
    }

    private fun buildSyntheticOpusTagsPacket(vendor: String, comments: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("OpusTags".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, vendor.length)
        out.write(vendor.toByteArray(Charsets.UTF_8))
        writeIntLE(out, comments.size)
        for (c in comments) {
            val bytes = c.toByteArray(Charsets.UTF_8)
            writeIntLE(out, bytes.size)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    private fun buildOggPage(body: ByteArray): ByteArray {
        val page = ByteArray(27 + 1 + body.size)
        page[0] = 'O'.code.toByte(); page[1] = 'g'.code.toByte(); page[2] = 'g'.code.toByte(); page[3] = 'S'.code.toByte()
        page[4] = 0 // version
        page[5] = 0 // header type
        page[26] = 1 // 1 segment
        page[27] = body.size.toByte()
        System.arraycopy(body, 0, page, 28, body.size)
        val crc = OggHapticMuxer.oggCrc32(page)
        page[22] = (crc and 0xFF).toByte()
        page[23] = ((crc ushr 8) and 0xFF).toByte()
        page[24] = ((crc ushr 16) and 0xFF).toByte()
        page[25] = ((crc ushr 24) and 0xFF).toByte()
        return page
    }

    private fun writeIntLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }
}
