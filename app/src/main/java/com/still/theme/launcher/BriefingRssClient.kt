package com.still.theme.launcher

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Minimal, zero-tracking RSS 2.0 & Atom reader for Still Briefing (-1 page).
 * Fetches user-chosen feeds directly over OkHttp with a lightweight local disk cache.
 */
object BriefingRssClient {
    private const val CACHE_FILE = "still_briefing_cache.json"
    private const val MAX_ITEMS_PER_FEED = 12

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val OPTIONAL_SUGGESTIONS: List<RssFeedSource> = listOf(
        RssFeedSource("https://feeds.bbci.co.uk/news/world/rss.xml", "BBC World"),
        RssFeedSource("https://feeds.npr.org/1001/rss.xml", "NPR News"),
        RssFeedSource("https://feeds.arstechnica.com/arstechnica/index", "Ars Technica"),
        RssFeedSource("https://news.ycombinator.com/rss", "Hacker News"),
    )

    fun normalizeFeedUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun loadCache(context: Context): List<BriefingArticle> = runCatching {
        val file = File(context.filesDir, CACHE_FILE)
        if (!file.exists()) return emptyList()
        json.decodeFromString<List<BriefingArticle>>(file.readText())
    }.getOrDefault(emptyList())

    private fun saveCache(context: Context, articles: List<BriefingArticle>) {
        runCatching {
            val file = File(context.filesDir, CACHE_FILE)
            file.writeText(json.encodeToString(articles.take(60)))
        }
    }

    suspend fun fetchAll(
        context: Context,
        feeds: List<RssFeedSource>,
    ): Result<List<BriefingArticle>> = withContext(Dispatchers.IO) {
        if (feeds.isEmpty()) {
            saveCache(context, emptyList())
            return@withContext Result.success(emptyList())
        }
        val allArticles = mutableListOf<BriefingArticle>()
        var anySuccess = false
        var lastError: Throwable? = null

        for (feed in feeds) {
            runCatching {
                val req = Request.Builder()
                    .url(feed.url)
                    .header("User-Agent", "StillLauncher/1.1 (RSS Reader)")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} from ${feed.title}")
                    val body = resp.body?.string().orEmpty()
                    val parsed = parseFeedXml(body, fallbackSourceTitle = feed.title)
                    allArticles.addAll(parsed.take(MAX_ITEMS_PER_FEED))
                    anySuccess = true
                }
            }.onFailure { lastError = it }
        }

        if (!anySuccess && lastError != null) {
            return@withContext Result.failure(lastError!!)
        }
        val sorted = allArticles
            .distinctBy { it.link.ifBlank { it.title } }
            .sortedByDescending { it.publishedMs }
            .take(48)
        saveCache(context, sorted)
        Result.success(sorted)
    }

    internal fun parseFeedXml(xmlText: String, fallbackSourceTitle: String): List<BriefingArticle> {
        val articles = mutableListOf<BriefingArticle>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xmlText.trim()))

        var inItem = false
        var inFeedHeader = true
        var channelTitle = fallbackSourceTitle.ifBlank { "Feed" }
        var currentTag = ""

        var title = ""
        var link = ""
        var dateStr = ""
        var summary = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.lowercase(Locale.US)
                    currentTag = tag
                    when (tag) {
                        "item", "entry" -> {
                            inItem = true
                            inFeedHeader = false
                            title = ""
                            link = ""
                            dateStr = ""
                            summary = ""
                        }
                        "link" -> {
                            if (inItem) {
                                val href = parser.getAttributeValue(null, "href")
                                val rel = parser.getAttributeValue(null, "rel")
                                if (!href.isNullOrBlank() && (rel.isNullOrBlank() || rel == "alternate")) {
                                    link = href.trim()
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val txt = parser.text?.trim().orEmpty()
                    if (txt.isNotEmpty()) {
                        if (inItem) {
                            when (currentTag) {
                                "title" -> if (title.isEmpty()) title = txt
                                "link" -> if (link.isEmpty()) link = txt
                                "pubdate", "published", "updated", "dc:date" -> if (dateStr.isEmpty()) dateStr = txt
                                "description", "summary", "content" -> if (summary.isEmpty()) summary = txt
                            }
                        } else if (inFeedHeader && currentTag == "title" && fallbackSourceTitle.isBlank()) {
                            channelTitle = txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.lowercase(Locale.US)
                    if (tag == "item" || tag == "entry") {
                        val cleanTitle = cleanHtml(title)
                        val cleanSummary = cleanHtml(summary).take(140)
                        if (cleanTitle.isNotBlank()) {
                            articles += BriefingArticle(
                                title = cleanTitle,
                                link = link.trim(),
                                sourceTitle = channelTitle,
                                publishedMs = parseDateMs(dateStr),
                                summary = cleanSummary,
                            )
                        }
                        inItem = false
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return articles
    }

    internal fun cleanHtml(raw: String): String =
        raw.replace(Regex("<[^>]*>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    internal fun parseDateMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        )
        for (pat in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pat, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(raw.trim())?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    fun relativeTimeLabel(publishedMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (publishedMs <= 0L) return ""
        val diffMin = ((nowMs - publishedMs) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> "NOW"
            diffMin < 60L -> "${diffMin}M"
            diffMin < 1440L -> "${diffMin / 60L}H"
            else -> "${diffMin / 1440L}D"
        }
    }
}
