package com.still.theme.engine.sound

import java.io.ByteArrayOutputStream

/**
 * Pure Kotlin 16-bit stereo RIFF WAV encoder used as a lossless fallback when MediaCodec Opus isn't available.
 */
object WavEncoder {
    fun encodeStereo16(pcmStereo: ShortArray, sampleRate: Int): ByteArray {
        val channels = 2
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val dataSize = pcmStereo.size * 2
        val totalSize = 36 + dataSize

        val out = ByteArrayOutputStream(44 + dataSize)
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, totalSize)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))

        // fmt chunk
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, 16) // PCM chunk size
        writeShortLE(out, 1) // PCM format
        writeShortLE(out, channels)
        writeIntLE(out, sampleRate)
        writeIntLE(out, byteRate)
        writeShortLE(out, blockAlign)
        writeShortLE(out, bitsPerSample)

        // data chunk
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, dataSize)
        for (sample in pcmStereo) {
            writeShortLE(out, sample.toInt())
        }
        return out.toByteArray()
    }

    private fun writeIntLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun writeShortLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }
}
