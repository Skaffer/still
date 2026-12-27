package com.still.theme.engine.sound

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Encodes 48 kHz PCM into OGG/Opus with optional 3rd audio-coupled haptic channel tagged `ANDROID_HAPTIC=1`.
 * Falls back cleanly to standard stereo OGG or RIFF WAV if the device lacks Opus/3ch encoding support.
 */
object OggHapticMuxer {

    data class EncodedAudioResult(
        val bytes: ByteArray,
        val extension: String,
        val mimeType: String,
        val hasEmbeddedHaptics: Boolean,
    )

    fun encode(
        pcmStereo: ShortArray,
        sampleRate: Int,
        outputDir: File,
        hapticMonoTrack: FloatArray? = null,
    ): EncodedAudioResult {
        val frames = pcmStereo.size / 2
        // Try 3-channel audio-coupled haptic OGG only if encoder & muxer genuinely emit 3ch mapping=1
        // (Some Android MediaMuxer builds silently write OpusHead channels=1 mapping=0, garbling audio!)
        if (hapticMonoTrack != null && hapticMonoTrack.size >= frames) {
            val threeCh = interleaveStereoPlusHaptic(pcmStereo, hapticMonoTrack, frames)
            val tmp3 = File(outputDir, "still_tmp_3ch_${System.nanoTime()}.ogg")
            try {
                if (encodeOpusOgg(threeCh, channels = 3, sampleRate = sampleRate, outputFile = tmp3)) {
                    val raw = tmp3.readBytes()
                    if (hasValidOpusHead(raw, expectedChannels = 3, expectedMapping = 1)) {
                        val patched = patchOpusTagsWithAndroidHaptic(raw, hapticChannelCount = 1)
                        return EncodedAudioResult(patched, "ogg", "audio/ogg", hasEmbeddedHaptics = true)
                    }
                }
            } catch (_: Throwable) {
                // Fall back to stereo OGG
            } finally {
                tmp3.delete()
            }
        }

        // Standard stereo OGG/Opus (verified OpusHead channels=2)
        val tmp2 = File(outputDir, "still_tmp_2ch_${System.nanoTime()}.ogg")
        try {
            if (encodeOpusOgg(pcmStereo, channels = 2, sampleRate = sampleRate, outputFile = tmp2)) {
                val raw = tmp2.readBytes()
                if (hasValidOpusHead(raw, expectedChannels = 2, expectedMapping = 0)) {
                    return EncodedAudioResult(raw, "ogg", "audio/ogg", hasEmbeddedHaptics = false)
                }
            }
        } catch (_: Throwable) {
            // Fall back to lossless WAV
        } finally {
            tmp2.delete()
        }

        // Guaranteed fallback
        return EncodedAudioResult(
            bytes = WavEncoder.encodeStereo16(pcmStereo, sampleRate),
            extension = "wav",
            mimeType = "audio/wav",
            hasEmbeddedHaptics = false,
        )
    }

    private fun interleaveStereoPlusHaptic(
        pcmStereo: ShortArray,
        hapticMono: FloatArray,
        frames: Int,
    ): ShortArray {
        val out = ShortArray(frames * 3)
        for (i in 0 until frames) {
            out[i * 3] = pcmStereo[i * 2]
            out[i * 3 + 1] = pcmStereo[i * 2 + 1]
            out[i * 3 + 2] = (hapticMono[i].coerceIn(-0.98f, 0.98f) * Short.MAX_VALUE).roundToInt().toShort()
        }
        return out
    }

    private fun encodeOpusOgg(
        interleavedPcm: ShortArray,
        channels: Int,
        sampleRate: Int,
        outputFile: File,
    ): Boolean {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, if (channels == 3) 160_000 else 128_000)
            setInteger(MediaFormat.KEY_PCM_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
        }

        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
            var trackIndex = -1
            var muxerStarted = false

            val byteData = ByteArray(interleavedPcm.size * 2)
            ByteBuffer.wrap(byteData).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(interleavedPcm)

            var offset = 0
            var inputDone = false
            var outputDone = false
            val bufferInfo = MediaCodec.BufferInfo()
            val bytesPerFrame = channels * 2
            var presentationTimeUs = 0L

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        val remaining = byteData.size - offset
                        if (remaining <= 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val rawChunk = minOf(remaining, inBuf.capacity())
                            val chunk = (rawChunk / bytesPerFrame) * bytesPerFrame
                            if (chunk <= 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                inBuf.put(byteData, offset, chunk)
                                codec.queueInputBuffer(inIdx, 0, chunk, presentationTimeUs, 0)
                                offset += chunk
                                val framesSent = chunk / bytesPerFrame
                                presentationTimeUs += (framesSent * 1_000_000L) / sampleRate
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            val outFmt = codec.outputFormat
                            val actualChannels = if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            } else {
                                channels
                            }
                            if (actualChannels != channels) {
                                return false
                            }
                            trackIndex = muxer.addTrack(outFmt)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)!!
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            bufferInfo.size = 0
                        }
                        if (bufferInfo.size > 0 && muxerStarted) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            return muxerStarted && outputFile.exists() && outputFile.length() > 64L
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    /**
     * Verifies the OGG `OpusHead` header packet actually declares the expected channel count
     * and channel mapping family so we never save a channel-mismatched file.
     */
    internal fun hasValidOpusHead(
        oggBytes: ByteArray,
        expectedChannels: Int,
        expectedMapping: Int,
    ): Boolean {
        val magic = "OpusHead".toByteArray(Charsets.US_ASCII)
        val searchLimit = minOf(oggBytes.size - 19, 128)
        for (i in 0..searchLimit) {
            var match = true
            for (j in magic.indices) {
                if (oggBytes[i + j] != magic[j]) {
                    match = false
                    break
                }
            }
            if (match) {
                val version = oggBytes[i + 8].toInt() and 0xFF
                val channels = oggBytes[i + 9].toInt() and 0xFF
                val mapping = oggBytes[i + 18].toInt() and 0xFF
                return version == 1 && channels == expectedChannels && mapping == expectedMapping
            }
        }
        return false
    }

    /**
     * Pure Kotlin OGG page patcher: finds the `OpusTags` VorbisComment header packet,
     * appends `ANDROID_HAPTIC=<count>`, rebuilds the segment table, and recomputes OGG CRC-32.
     */
    internal fun patchOpusTagsWithAndroidHaptic(oggBytes: ByteArray, hapticChannelCount: Int = 1): ByteArray {
        val out = ByteArrayOutputStream(oggBytes.size + 64)
        var pos = 0
        var patched = false

        while (pos + 27 <= oggBytes.size) {
            if (
                oggBytes[pos] != 'O'.code.toByte() ||
                oggBytes[pos + 1] != 'g'.code.toByte() ||
                oggBytes[pos + 2] != 'g'.code.toByte() ||
                oggBytes[pos + 3] != 'S'.code.toByte()
            ) {
                // Unknown tail; emit rest verbatim
                out.write(oggBytes, pos, oggBytes.size - pos)
                return out.toByteArray()
            }

            val numSegments = oggBytes[pos + 26].toInt() and 0xFF
            val headerSize = 27 + numSegments
            if (pos + headerSize > oggBytes.size) break

            var bodySize = 0
            for (s in 0 until numSegments) {
                bodySize += oggBytes[pos + 27 + s].toInt() and 0xFF
            }
            if (pos + headerSize + bodySize > oggBytes.size) break

            val bodyStart = pos + headerSize
            val body = oggBytes.copyOfRange(bodyStart, bodyStart + bodySize)

            val isOpusTags = !patched && body.size >= 16 &&
                body.copyOfRange(0, 8).toString(Charsets.US_ASCII) == "OpusTags"

            if (isOpusTags) {
                val newBody = appendAndroidHapticTag(body, "ANDROID_HAPTIC=$hapticChannelCount")
                val newSegments = buildLacingTable(newBody.size)
                val newPage = ByteArray(27 + newSegments.size + newBody.size)
                // Copy fixed 26-byte header
                System.arraycopy(oggBytes, pos, newPage, 0, 26)
                newPage[26] = newSegments.size.toByte()
                System.arraycopy(newSegments, 0, newPage, 27, newSegments.size)
                System.arraycopy(newBody, 0, newPage, 27 + newSegments.size, newBody.size)
                // Zero CRC field [22..25] and recompute
                newPage[22] = 0; newPage[23] = 0; newPage[24] = 0; newPage[25] = 0
                val crc = oggCrc32(newPage)
                newPage[22] = (crc and 0xFF).toByte()
                newPage[23] = ((crc ushr 8) and 0xFF).toByte()
                newPage[24] = ((crc ushr 16) and 0xFF).toByte()
                newPage[25] = ((crc ushr 24) and 0xFF).toByte()
                out.write(newPage)
                patched = true
            } else {
                out.write(oggBytes, pos, headerSize + bodySize)
            }
            pos += headerSize + bodySize
        }

        if (pos < oggBytes.size) {
            out.write(oggBytes, pos, oggBytes.size - pos)
        }
        return out.toByteArray()
    }

    private fun appendAndroidHapticTag(opusTagsPacket: ByteArray, entry: String): ByteArray {
        val buf = ByteBuffer.wrap(opusTagsPacket).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(8) // skip "OpusTags"
        val vendorLen = buf.int
        if (vendorLen < 0 || 12 + vendorLen + 4 > opusTagsPacket.size) return opusTagsPacket
        val vendorBytes = ByteArray(vendorLen)
        buf.get(vendorBytes)
        val countPos = buf.position()
        val commentCount = buf.int

        val entryBytes = entry.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream(opusTagsPacket.size + 4 + entryBytes.size)
        out.write(opusTagsPacket, 0, countPos)
        val newCount = commentCount + 1
        out.write(newCount and 0xFF)
        out.write((newCount ushr 8) and 0xFF)
        out.write((newCount ushr 16) and 0xFF)
        out.write((newCount ushr 24) and 0xFF)
        // Existing comments verbatim
        val restStart = countPos + 4
        out.write(opusTagsPacket, restStart, opusTagsPacket.size - restStart)
        // Appended ANDROID_HAPTIC entry
        val eLen = entryBytes.size
        out.write(eLen and 0xFF)
        out.write((eLen ushr 8) and 0xFF)
        out.write((eLen ushr 16) and 0xFF)
        out.write((eLen ushr 24) and 0xFF)
        out.write(entryBytes)
        return out.toByteArray()
    }

    private fun buildLacingTable(packetSize: Int): ByteArray {
        val fullCount = packetSize / 255
        val rem = packetSize % 255
        val table = ByteArray(fullCount + 1)
        for (i in 0 until fullCount) table[i] = 255.toByte()
        table[fullCount] = rem.toByte()
        return table
    }

    /**
     * Standard OGG CRC-32: polynomial 0x04C11DB7, non-reflected, initial value 0, no final XOR.
     */
    internal fun oggCrc32(data: ByteArray): Int {
        var crc = 0
        for (b in data) {
            crc = crc xor ((b.toInt() and 0xFF) shl 24)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x80000000.toInt()) != 0) {
                    (crc shl 1) xor 0x04C11DB7
                } else {
                    crc shl 1
                }
            }
        }
        return crc
    }
}
