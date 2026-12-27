package com.still.theme

import com.still.theme.launcher.BriefingRssClient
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
}
