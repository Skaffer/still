package com.still.theme

import com.still.theme.launcher.BriefingRssClient
import com.still.theme.launcher.CircadianConfig
import com.still.theme.launcher.CircadianManager
import com.still.theme.launcher.CircadianSlot
import com.still.theme.launcher.WeatherGlanceClient
import com.still.theme.launcher.WeatherResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingRssClientTest {
    @Test
    fun normalizeFeedUrlAddsHttpsWhenMissing() {
        assertEquals("https://example.com/rss.xml", BriefingRssClient.normalizeFeedUrl("example.com/rss.xml"))
        assertEquals("http://example.com/feed", BriefingRssClient.normalizeFeedUrl("  http://example.com/feed  "))
        assertEquals("", BriefingRssClient.normalizeFeedUrl("   "))
    }

    @Test
    fun cleanHtmlStripsTagsAndEntities() {
        val raw = "<p>Hello &amp; <b>world</b> &#39;test&#39;&nbsp;!</p>"
        assertEquals("Hello & world 'test' !", BriefingRssClient.cleanHtml(raw))
    }

    @Test
    fun parseDateMsHandlesRssAndAtomFormats() {
        val rss = BriefingRssClient.parseDateMs("Sun, 27 Dec 2026 05:30:00 +0000")
        val atom = BriefingRssClient.parseDateMs("2026-12-27T05:30:00Z")
        assertTrue(rss > 1_700_000_000_000L)
        assertTrue(atom > 1_700_000_000_000L)
        assertEquals(rss, atom)
    }

    @Test
    fun relativeTimeLabelFormatsCorrectly() {
        val now = 200_000_000L
        assertEquals("NOW", BriefingRssClient.relativeTimeLabel(now - 20_000L, now))
        assertEquals("15M", BriefingRssClient.relativeTimeLabel(now - 15 * 60_000L, now))
        assertEquals("3H", BriefingRssClient.relativeTimeLabel(now - 3 * 3_600_000L, now))
        assertEquals("2D", BriefingRssClient.relativeTimeLabel(now - 2 * 86_400_000L, now))
    }

    @Test
    fun weatherFormattingAndWmoLabels() {
        val sample = WeatherResult(tempC = 1.4, conditionLabel = WeatherGlanceClient.wmoCodeToLabel(2), lat = 0.0, lon = 0.0, cityLabel = "Toronto")
        assertEquals("1°C", sample.formatTemp(useFahrenheit = false))
        assertEquals("35°F", sample.formatTemp(useFahrenheit = true))
        assertEquals("Clear", WeatherGlanceClient.wmoCodeToLabel(0))
        assertEquals("Snow", WeatherGlanceClient.wmoCodeToLabel(71))
        assertEquals("Partly Cloudy", sample.conditionLabel)
    }

    @Test
    fun circadianResolvesTimeAndDndSlotsCorrectly() {
        val cfg = CircadianConfig(
            enabled = true,
            morningHour = 6,
            dayHour = 11,
            nightHour = 20,
            morningPackId = "m",
            dayPackId = "d",
            nightPackId = "n",
            focusPackId = "f",
        )
        assertEquals(CircadianSlot.MORNING, CircadianManager.resolveActiveSlot(7, false, cfg))
        assertEquals(CircadianSlot.DAY, CircadianManager.resolveActiveSlot(14, false, cfg))
        assertEquals(CircadianSlot.NIGHT, CircadianManager.resolveActiveSlot(22, false, cfg))
        assertEquals(CircadianSlot.NIGHT, CircadianManager.resolveActiveSlot(2, false, cfg))
        assertEquals(CircadianSlot.FOCUS, CircadianManager.resolveActiveSlot(14, true, cfg))
        assertEquals(CircadianSlot.DAY, CircadianManager.resolveActiveSlot(14, true, cfg.copy(focusPackId = null)))
    }

    @Test
    fun circadianComputesExactNextBoundaryDelay() {
        val cfg = CircadianConfig(enabled = true, morningHour = 6, dayHour = 11, nightHour = 20)
        val cal10 = java.util.Calendar.getInstance().apply {
            set(2026, 11, 27, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val d10 = CircadianManager.millisUntilNextBoundary(cal10, cfg)
        // Next boundary is 11:00:05 (~60 min)
        assertTrue("Expected ~1h, got $d10", d10 in 3_590_000L..3_620_000L)

        val cal22 = java.util.Calendar.getInstance().apply {
            set(2026, 11, 27, 22, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val d22 = CircadianManager.millisUntilNextBoundary(cal22, cfg)
        // Next boundary wraps to 06:00:05 next morning (~8h)
        assertTrue("Expected ~8h, got $d22", d22 in 28_790_000L..28_820_000L)
    }
}
