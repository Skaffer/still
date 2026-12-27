package com.still.theme.launcher

import android.graphics.drawable.Drawable
import kotlinx.serialization.Serializable

data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Drawable? = null,
    val sortKey: String = label.lowercase(),
) {
    val sectionLetter: Char
        get() {
            val first = label.trim().firstOrNull()?.uppercaseChar() ?: '#'
            return if (first in 'A'..'Z') first else '#'
        }
}

@Serializable
data class RssFeedSource(
    val url: String,
    val title: String,
)

@Serializable
data class BriefingArticle(
    val title: String,
    val link: String,
    val sourceTitle: String,
    val publishedMs: Long = 0L,
    val summary: String = "",
)
