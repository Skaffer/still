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

@Serializable
data class HomeFolder(
    val id: String,
    val name: String,
    val packages: List<String> = emptyList(),
)

@Serializable
enum class CircadianSlot(
    val displayName: String,
    val previewDayPhase: Float,
    val soundWarmthOffset: Float,
) {
    MORNING("Morning", 0.26f, 0.00f),
    DAY("Day", 0.56f, -0.10f),
    NIGHT("Night", 0.06f, 0.26f),
    FOCUS("Focus / DND", 0.18f, 0.20f),
}

@Serializable
data class CircadianConfig(
    val enabled: Boolean = false,
    val morningHour: Int = 6,
    val dayHour: Int = 11,
    val nightHour: Int = 20,
    val morningPackId: String? = null,
    val dayPackId: String? = null,
    val nightPackId: String? = null,
    val focusPackId: String? = null,
    val syncAudioHaptics: Boolean = false,
    val lastAppliedSlotName: String = "",
    val lastAppliedPackId: String = "",
) {
    fun packIdFor(slot: CircadianSlot): String? = when (slot) {
        CircadianSlot.MORNING -> morningPackId
        CircadianSlot.DAY -> dayPackId
        CircadianSlot.NIGHT -> nightPackId
        CircadianSlot.FOCUS -> focusPackId
    }

    fun startHourFor(slot: CircadianSlot): Int? = when (slot) {
        CircadianSlot.MORNING -> morningHour.coerceIn(0, 23)
        CircadianSlot.DAY -> dayHour.coerceIn(0, 23)
        CircadianSlot.NIGHT -> nightHour.coerceIn(0, 23)
        CircadianSlot.FOCUS -> null
    }

    fun endHourFor(slot: CircadianSlot): Int? = when (slot) {
        CircadianSlot.MORNING -> dayHour.coerceIn(0, 23)
        CircadianSlot.DAY -> nightHour.coerceIn(0, 23)
        CircadianSlot.NIGHT -> morningHour.coerceIn(0, 23)
        CircadianSlot.FOCUS -> null
    }

    fun timeRangeLabel(slot: CircadianSlot): String {
        val start = startHourFor(slot) ?: return "DND"
        val end = endHourFor(slot) ?: return "%02d:00".format(start)
        return "%02d:00 – %02d:00".format(start, end)
    }

    fun withPack(slot: CircadianSlot, packId: String?): CircadianConfig = when (slot) {
        CircadianSlot.MORNING -> copy(morningPackId = packId)
        CircadianSlot.DAY -> copy(dayPackId = packId)
        CircadianSlot.NIGHT -> copy(nightPackId = packId)
        CircadianSlot.FOCUS -> copy(focusPackId = packId)
    }

    fun withStartHour(slot: CircadianSlot, hour: Int): CircadianConfig {
        val h = hour.coerceIn(0, 23)
        return when (slot) {
            CircadianSlot.MORNING -> copy(morningHour = h)
            CircadianSlot.DAY -> copy(dayHour = h)
            CircadianSlot.NIGHT -> copy(nightHour = h)
            CircadianSlot.FOCUS -> this
        }
    }
}
