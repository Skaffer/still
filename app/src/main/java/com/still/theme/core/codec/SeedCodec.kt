package com.still.theme.core.codec

import com.still.theme.core.model.CuratedMotifs
import com.still.theme.core.model.HapticEvent
import com.still.theme.core.model.HapticSpec
import com.still.theme.core.model.HapticStyle
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SoundTimbre
import com.still.theme.core.model.ThemePack
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WallpaperStyle
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Base64
import kotlin.math.roundToInt

/**
 * Compact, versioned, checksummed Base64url seed codec ("STILL1-...") for zero-cloud sharing of Theme Packs.
 */
object SeedCodec {
    private const val PREFIX = "STILL1-"
    private const val VERSION: Byte = 1

    fun encode(pack: ThemePack): String {
        val out = ByteArrayOutputStream(64)
        out.write(VERSION.toInt())

        // Wallpaper (10 bytes)
        writeByte(out, pack.wallpaper.style.ordinal)
        writeByte(out, pack.wallpaper.paletteId)
        writeByte(out, floatToSignedByte(pack.wallpaper.accentShift))
        writeByte(out, floatToUByte(pack.wallpaper.scale))
        writeByte(out, floatToUByte(pack.wallpaper.complexity))
        writeByte(out, floatToUByte(pack.wallpaper.softness))
        writeByte(out, floatToUByte(pack.wallpaper.motionSpeed))
        writeByte(out, if (pack.wallpaper.tiltParallax) 1 else 0)
        writeInt(out, pack.wallpaper.seed)

        // Ringtone, Notification, Alarm (9 bytes each)
        writeSound(out, pack.ringtone)
        writeSound(out, pack.notification)
        writeSound(out, pack.alarm)

        // Haptic (9 bytes + optional custom events)
        writeByte(out, pack.haptic.style.ordinal)
        writeByte(out, floatToUByte(pack.haptic.cadence))
        writeByte(out, floatToUByte(pack.haptic.intensity))
        writeByte(out, floatToUByte(pack.haptic.crispness))
        writeByte(out, floatToUByte(pack.haptic.pulseCount))
        writeInt(out, pack.haptic.seed)
        val events = pack.haptic.customEvents.take(16)
        writeByte(out, events.size)
        for (ev in events) {
            writeShort(out, ev.delayMs.coerceIn(0, 10000))
            writeShort(out, ev.durationMs.coerceIn(5, 2000))
            writeByte(out, floatToUByte(ev.amplitude))
            writeByte(out, floatToUByte(ev.crispness))
        }

        // Pack seed
        writeInt(out, pack.seed)

        val payload = out.toByteArray()
        val crc = crc8(payload)
        val full = payload + byteArrayOf(crc)
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(full)
        return "$PREFIX$b64"
    }

    fun decode(rawCode: String): Result<ThemePack> = runCatching {
        val cleaned = rawCode.trim()
        require(cleaned.startsWith(PREFIX)) { "Invalid seed prefix (expected $PREFIX)" }
        val encoded = cleaned.removePrefix(PREFIX)
        val full = Base64.getUrlDecoder().decode(encoded)
        require(full.size >= 48) { "Seed code is truncated" }

        val payload = full.copyOfRange(0, full.size - 1)
        val expectedCrc = full.last()
        val actualCrc = crc8(payload)
        require(expectedCrc == actualCrc) { "Seed checksum mismatch (corrupted code)" }

        val buf = ByteBuffer.wrap(payload)
        val version = buf.get()
        require(version == VERSION) { "Unsupported seed version: $version" }

        val wStyle = WallpaperStyle.entries[uByte(buf.get()).coerceIn(0, WallpaperStyle.entries.lastIndex)]
        val paletteId = uByte(buf.get())
        val accentShift = signedByteToFloat(buf.get())
        val scale = uByteToFloat(buf.get())
        val complexity = uByteToFloat(buf.get())
        val softness = uByteToFloat(buf.get())
        val motion = uByteToFloat(buf.get())
        val tilt = buf.get().toInt() != 0
        val wSeed = buf.int

        val wallpaper = WallpaperSpec(
            style = wStyle,
            paletteId = paletteId,
            accentShift = accentShift,
            scale = scale,
            complexity = complexity,
            softness = softness,
            motionSpeed = motion,
            seed = wSeed,
            tiltParallax = tilt,
        )

        val ringtone = readSound(buf, SoundMode.RINGTONE)
        val notification = readSound(buf, SoundMode.NOTIFICATION)
        val alarm = readSound(buf, SoundMode.ALARM)

        val hStyle = HapticStyle.entries[uByte(buf.get()).coerceIn(0, HapticStyle.entries.lastIndex)]
        val hCadence = uByteToFloat(buf.get())
        val hIntensity = uByteToFloat(buf.get())
        val hCrispness = uByteToFloat(buf.get())
        val hPulseCount = uByteToFloat(buf.get())
        val hSeed = buf.int
        val eventCount = uByte(buf.get())
        val customEvents = buildList(eventCount) {
            repeat(eventCount) {
                val delay = buf.short.toInt() and 0xFFFF
                val duration = buf.short.toInt() and 0xFFFF
                val amp = uByteToFloat(buf.get()).coerceIn(0.1f, 1f)
                val crisp = uByteToFloat(buf.get())
                add(HapticEvent(delayMs = delay, durationMs = duration, amplitude = amp, crispness = crisp))
            }
        }
        val packSeed = buf.int

        ThemePack(
            id = "imp_$packSeed",
            name = "Shared #${(kotlin.math.abs(packSeed) % 99).toString().padStart(2, '0')}",
            createdAt = System.currentTimeMillis(),
            wallpaper = wallpaper,
            ringtone = ringtone,
            notification = notification,
            alarm = alarm,
            haptic = HapticSpec(
                style = hStyle,
                cadence = hCadence,
                intensity = hIntensity,
                crispness = hCrispness,
                pulseCount = hPulseCount,
                seed = hSeed,
                customEvents = customEvents,
            ),
            seed = packSeed,
        )
    }

    private fun writeSound(out: ByteArrayOutputStream, spec: SoundSpec) {
        writeByte(out, spec.timbre.ordinal)
        writeByte(out, spec.motifId)
        writeByte(out, floatToUByte(spec.warmth))
        writeByte(out, floatToUByte(spec.pitch))
        writeByte(out, floatToUByte(spec.speedDecay))
        writeByte(out, floatToUByte(spec.space))
        writeInt(out, 0) // reserved for future params (preserves wire size)
    }

    private fun readSound(buf: ByteBuffer, mode: SoundMode): SoundSpec {
        val timbre = SoundTimbre.entries[uByte(buf.get()).coerceIn(0, SoundTimbre.entries.lastIndex)]
        val maxMotif = CuratedMotifs.forMode(mode).lastIndex
        val motifId = uByte(buf.get()).coerceIn(0, maxMotif)
        val warmth = uByteToFloat(buf.get())
        val pitch = uByteToFloat(buf.get())
        val speedDecay = uByteToFloat(buf.get())
        val space = uByteToFloat(buf.get())
        buf.int // skip reserved int
        return SoundSpec(
            mode = mode,
            timbre = timbre,
            motifId = motifId,
            warmth = warmth,
            pitch = pitch,
            speedDecay = speedDecay,
            space = space,
        )
    }

    private fun writeByte(out: ByteArrayOutputStream, v: Int) = out.write(v and 0xFF)
    private fun writeShort(out: ByteArrayOutputStream, v: Int) {
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }
    private fun writeInt(out: ByteArrayOutputStream, v: Int) {
        out.write((v ushr 24) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    private fun uByte(b: Byte): Int = b.toInt() and 0xFF
    private fun floatToUByte(f: Float): Int = (f.coerceIn(0f, 1f) * 255f).roundToInt()
    private fun uByteToFloat(b: Byte): Float = uByte(b) / 255f
    private fun floatToSignedByte(f: Float): Int = ((f.coerceIn(-1f, 1f) * 127f).roundToInt()) and 0xFF
    private fun signedByteToFloat(b: Byte): Float = (b.toInt() / 127f).coerceIn(-1f, 1f)

    internal fun crc8(data: ByteArray): Byte {
        var crc = 0
        for (byte in data) {
            crc = crc xor (byte.toInt() and 0xFF)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF
            }
        }
        return crc.toByte()
    }
}
