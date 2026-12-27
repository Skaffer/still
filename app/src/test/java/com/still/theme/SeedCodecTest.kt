package com.still.theme

import com.still.theme.core.codec.SeedCodec
import com.still.theme.core.model.CohesiveThemeGenerator
import com.still.theme.core.model.HapticEvent
import com.still.theme.core.model.HapticSpec
import com.still.theme.core.model.HapticStyle
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SoundTimbre
import com.still.theme.core.model.ThemePack
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WallpaperStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SeedCodecTest {

    @Test
    fun roundTripAllWallpaperStylesAndTimbres() {
        val count = maxOf(WallpaperStyle.entries.size, SoundTimbre.entries.size)
        for (idx in 0 until count) {
            val style = WallpaperStyle.entries[idx % WallpaperStyle.entries.size]
            val timbre = SoundTimbre.entries[idx % SoundTimbre.entries.size]
            val hStyle = HapticStyle.entries[idx % HapticStyle.entries.size]

            val pack = ThemePack(
                id = "test_$idx",
                name = "Test $idx",
                createdAt = 1000L,
                wallpaper = WallpaperSpec(
                    style = style,
                    paletteId = idx % MinimalPalettes.ALL.size,
                    accentShift = -0.35f + idx * 0.1f,
                    scale = 0.25f + idx * 0.08f,
                    complexity = 0.75f - idx * 0.06f,
                    softness = 0.5f,
                    motionSpeed = 0.3f,
                    seed = 1000 + idx * 97,
                    tiltParallax = idx % 2 == 0,
                ),
                ringtone = SoundSpec(SoundMode.RINGTONE, timbre, idx % 8, 0.6f, 0.4f, 0.5f, 0.2f),
                notification = SoundSpec(SoundMode.NOTIFICATION, timbre, idx % 8, 0.3f, 0.6f, 0.4f, 0.1f),
                alarm = SoundSpec(SoundMode.ALARM, timbre, idx % 4, 0.7f, 0.35f, 0.3f, 0.25f),
                haptic = HapticSpec(
                    style = hStyle,
                    cadence = 0.55f,
                    intensity = 0.8f,
                    crispness = 0.65f,
                    pulseCount = 0.45f,
                    seed = 777 + idx,
                    customEvents = if (hStyle == HapticStyle.CUSTOM_TAP) listOf(
                        HapticEvent(0, 60, 0.8f, 0.5f),
                        HapticEvent(120, 40, 0.6f, 0.9f),
                    ) else emptyList(),
                ),
                seed = 9001 + idx,
            )

            val code = SeedCodec.encode(pack)
            assertTrue("Expected STILL1- prefix: $code", code.startsWith("STILL1-"))

            val decoded = SeedCodec.decode(code).getOrThrow()
            assertEquals(pack.wallpaper.style, decoded.wallpaper.style)
            assertEquals(pack.wallpaper.paletteId, decoded.wallpaper.paletteId)
            assertEquals(pack.wallpaper.seed, decoded.wallpaper.seed)
            assertEquals(pack.wallpaper.tiltParallax, decoded.wallpaper.tiltParallax)
            assertTrue(abs(pack.wallpaper.accentShift - decoded.wallpaper.accentShift) < 0.02f)
            assertTrue(abs(pack.wallpaper.scale - decoded.wallpaper.scale) < 0.01f)
            assertEquals(pack.ringtone.timbre, decoded.ringtone.timbre)
            assertEquals(pack.ringtone.motifId, decoded.ringtone.motifId)
            assertEquals(pack.notification.motifId, decoded.notification.motifId)
            assertEquals(pack.alarm.motifId, decoded.alarm.motifId)
            assertEquals(pack.haptic.style, decoded.haptic.style)
            assertEquals(pack.haptic.customEvents.size, decoded.haptic.customEvents.size)
            assertEquals(pack.seed, decoded.seed)
        }
    }

    @Test
    fun corruptedSeedFailsChecksum() {
        val pack = CohesiveThemeGenerator.generatePack(seed = 4242)
        val code = SeedCodec.encode(pack)
        val flippedChar = if (code.last() == 'A') 'B' else 'A'
        val corrupted = code.dropLast(1) + flippedChar
        assertTrue(SeedCodec.decode(corrupted).isFailure)
    }

    @Test
    fun invalidPrefixFails() {
        assertTrue(SeedCodec.decode("BADCODE-12345").isFailure)
    }
}
