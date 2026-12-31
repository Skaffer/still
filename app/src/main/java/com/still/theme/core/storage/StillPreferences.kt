package com.still.theme.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.still.theme.BuildConfig
import com.still.theme.core.model.HapticSpec
import com.still.theme.core.model.RefreshSchedule
import com.still.theme.core.model.SyncedHapticMode
import com.still.theme.core.model.ThemePack
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WatchClockStyle
import com.still.theme.launcher.CircadianConfig
import com.still.theme.launcher.HomeFolder
import com.still.theme.launcher.RssFeedSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.stillDataStore: DataStore<Preferences> by preferencesDataStore(name = "still_prefs")

data class StillSettingsSnapshot(
    val activeLiveWallpaper: WallpaperSpec = WallpaperSpec(),
    val lastSavedWallpaper: WallpaperSpec? = null,
    val persistedActivePack: ThemePack? = null,
    val lastTabName: String = "TODAY",
    val refreshSchedule: RefreshSchedule = RefreshSchedule.OFF,
    val dayPhase: Float = 0.5f,
    val embedHapticsInAudio: Boolean = true,
    val syncedHapticMode: SyncedHapticMode = SyncedHapticMode.SOFT,
    val notificationListenerEnabled: Boolean = false,
    val vibrateOnlyModeOnly: Boolean = false,
    val globalNotificationHaptic: HapticSpec = HapticSpec(),
    val lastUpdateCheckMs: Long = 0L,
    val githubOwner: String = BuildConfig.GITHUB_OWNER,
    val githubRepo: String = BuildConfig.GITHUB_REPO,
    val launcherFavorites: List<String> = emptyList(),
    val launcherHiddenApps: Set<String> = emptySet(),
    val launcherShowMonochromeIcons: Boolean = false,
    val launcherRssFeeds: List<RssFeedSource> = emptyList(),
    val launcherAppLaunchCounts: Map<String, Int> = emptyMap(),
    val launcherCornerAction: String = "GEMINI",
    val launcherHomeAlignment: String = "AUTO",
    val launcherFolders: List<HomeFolder> = emptyList(),
    val circadianConfig: CircadianConfig = CircadianConfig(),
    val launcherShowSecondsOrAlarm: Boolean = true,
    val glanceShowWeather: Boolean = true,
    val glanceShowCalendar: Boolean = true,
    val glanceShowMedia: Boolean = true,
    val glanceShowBatteryAlarm: Boolean = true,
    val glanceUseFahrenheit: Boolean = false,
    val glanceManualCity: String = "",
    val glanceWeatherLat: Double? = null,
    val glanceWeatherLon: Double? = null,
    val glanceWeatherCityLabel: String = "",
    val glanceCachedTempText: String = "",
    val glanceCachedCondition: String = "",
    val glanceCachedWeatherMs: Long = 0L,
    val watchClockStyle: WatchClockStyle = WatchClockStyle.ANALOG,
    val watchShowSeconds: Boolean = true,
    val watchBgDim: Float = 0.24f,
    val watchAutoSync: Boolean = false,
    val watchLastSyncedSummary: String = "",
    val watchLastSyncedAtMs: Long = 0L,
)

class StillPreferences(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val ACTIVE_LIVE_WALLPAPER = stringPreferencesKey("active_live_wallpaper")
        val LAST_SAVED_WALLPAPER = stringPreferencesKey("last_saved_wallpaper")
        val ACTIVE_PACK_JSON = stringPreferencesKey("active_pack_json")
        val LAST_TAB = stringPreferencesKey("last_tab")
        val REFRESH_SCHEDULE = stringPreferencesKey("refresh_schedule")
        val DAY_PHASE = floatPreferencesKey("day_phase")
        val EMBED_HAPTICS = booleanPreferencesKey("embed_haptics")
        val SYNCED_HAPTIC_MODE = stringPreferencesKey("synced_haptic_mode")
        val NLS_ENABLED = booleanPreferencesKey("nls_enabled")
        val VIBRATE_ONLY_MODE_ONLY = booleanPreferencesKey("vibrate_only_mode_only")
        val GLOBAL_NOTIF_HAPTIC = stringPreferencesKey("global_notif_haptic")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        val GITHUB_OWNER = stringPreferencesKey("github_owner")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val LAUNCHER_FAVORITES = stringPreferencesKey("launcher_favorites")
        val LAUNCHER_HIDDEN = stringPreferencesKey("launcher_hidden")
        val LAUNCHER_MONO_ICONS = booleanPreferencesKey("launcher_mono_icons")
        val LAUNCHER_RSS_FEEDS = stringPreferencesKey("launcher_rss_feeds")
        val LAUNCHER_LAUNCH_COUNTS = stringPreferencesKey("launcher_launch_counts")
        val LAUNCHER_CORNER_ACTION = stringPreferencesKey("launcher_corner_action")
        val LAUNCHER_HOME_ALIGNMENT = stringPreferencesKey("launcher_home_alignment")
        val LAUNCHER_FOLDERS = stringPreferencesKey("launcher_folders")
        val CIRCADIAN_CONFIG = stringPreferencesKey("circadian_config")
        val GLANCE_SHOW_WEATHER = booleanPreferencesKey("glance_show_weather")
        val GLANCE_SHOW_CALENDAR = booleanPreferencesKey("glance_show_calendar")
        val GLANCE_SHOW_MEDIA = booleanPreferencesKey("glance_show_media")
        val GLANCE_SHOW_BATTERY_ALARM = booleanPreferencesKey("glance_show_battery_alarm")
        val GLANCE_USE_F = booleanPreferencesKey("glance_use_f")
        val GLANCE_MANUAL_CITY = stringPreferencesKey("glance_manual_city")
        val GLANCE_LAT = floatPreferencesKey("glance_lat")
        val GLANCE_LON = floatPreferencesKey("glance_lon")
        val GLANCE_CITY_LABEL = stringPreferencesKey("glance_city_label")
        val GLANCE_TEMP_TEXT = stringPreferencesKey("glance_temp_text")
        val GLANCE_CONDITION = stringPreferencesKey("glance_condition")
        val GLANCE_WEATHER_MS = longPreferencesKey("glance_weather_ms")
        val WATCH_CLOCK_STYLE = stringPreferencesKey("watch_clock_style")
        val WATCH_SHOW_SECONDS = booleanPreferencesKey("watch_show_seconds")
        val WATCH_BG_DIM = floatPreferencesKey("watch_bg_dim")
        val WATCH_AUTO_SYNC = booleanPreferencesKey("watch_auto_sync")
        val WATCH_LAST_SYNCED_SUMMARY = stringPreferencesKey("watch_last_synced_summary")
        val WATCH_LAST_SYNCED_AT_MS = longPreferencesKey("watch_last_synced_at_ms")
    }

    val snapshot: Flow<StillSettingsSnapshot> = context.stillDataStore.data.map { prefs ->
        val wp = prefs[Keys.ACTIVE_LIVE_WALLPAPER]?.let {
            runCatching { json.decodeFromString<WallpaperSpec>(it) }.getOrNull()
        } ?: WallpaperSpec()

        val savedWp = prefs[Keys.LAST_SAVED_WALLPAPER]?.let {
            runCatching { json.decodeFromString<WallpaperSpec>(it) }.getOrNull()
        }

        val pack = prefs[Keys.ACTIVE_PACK_JSON]?.let {
            runCatching { json.decodeFromString<ThemePack>(it) }.getOrNull()
        }

        val sched = prefs[Keys.REFRESH_SCHEDULE]?.let { name ->
            RefreshSchedule.entries.firstOrNull { it.name == name }
        } ?: RefreshSchedule.OFF

        val globalHaptic = prefs[Keys.GLOBAL_NOTIF_HAPTIC]?.let {
            runCatching { json.decodeFromString<HapticSpec>(it) }.getOrNull()
        } ?: HapticSpec()

        val favorites = prefs[Keys.LAUNCHER_FAVORITES]?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
        } ?: emptyList()

        val hidden = prefs[Keys.LAUNCHER_HIDDEN]?.let {
            runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull()
        } ?: emptySet()

        val rssFeeds = prefs[Keys.LAUNCHER_RSS_FEEDS]?.let {
            runCatching { json.decodeFromString<List<RssFeedSource>>(it) }.getOrNull()
        } ?: emptyList()

        val launchCounts = prefs[Keys.LAUNCHER_LAUNCH_COUNTS]?.let {
            runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull()
        } ?: emptyMap()

        val folders = prefs[Keys.LAUNCHER_FOLDERS]?.let {
            runCatching { json.decodeFromString<List<HomeFolder>>(it) }.getOrNull()
        } ?: emptyList()

        val circadian = prefs[Keys.CIRCADIAN_CONFIG]?.let {
            runCatching { json.decodeFromString<CircadianConfig>(it) }.getOrNull()
        } ?: CircadianConfig()

        val watchClock = prefs[Keys.WATCH_CLOCK_STYLE]?.let { name ->
            WatchClockStyle.entries.firstOrNull { it.name == name }
        } ?: WatchClockStyle.ANALOG

        val embedHaptics = prefs[Keys.EMBED_HAPTICS] ?: true
        val syncedHaptic = prefs[Keys.SYNCED_HAPTIC_MODE]?.let { name ->
            SyncedHapticMode.entries.firstOrNull { it.name == name }
        } ?: if (embedHaptics) SyncedHapticMode.SOFT else SyncedHapticMode.OFF

        StillSettingsSnapshot(
            activeLiveWallpaper = wp,
            lastSavedWallpaper = savedWp,
            persistedActivePack = pack,
            lastTabName = prefs[Keys.LAST_TAB] ?: "TODAY",
            refreshSchedule = sched,
            dayPhase = prefs[Keys.DAY_PHASE] ?: 0.5f,
            embedHapticsInAudio = embedHaptics,
            syncedHapticMode = syncedHaptic,
            notificationListenerEnabled = prefs[Keys.NLS_ENABLED] ?: false,
            vibrateOnlyModeOnly = prefs[Keys.VIBRATE_ONLY_MODE_ONLY] ?: false,
            globalNotificationHaptic = globalHaptic,
            lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
            githubOwner = prefs[Keys.GITHUB_OWNER]?.takeIf { it.isNotBlank() } ?: BuildConfig.GITHUB_OWNER,
            githubRepo = prefs[Keys.GITHUB_REPO]?.takeIf { it.isNotBlank() } ?: BuildConfig.GITHUB_REPO,
            launcherFavorites = favorites,
            launcherHiddenApps = hidden,
            launcherShowMonochromeIcons = prefs[Keys.LAUNCHER_MONO_ICONS] ?: false,
            launcherRssFeeds = rssFeeds,
            launcherAppLaunchCounts = launchCounts,
            launcherCornerAction = prefs[Keys.LAUNCHER_CORNER_ACTION] ?: "GEMINI",
            launcherHomeAlignment = prefs[Keys.LAUNCHER_HOME_ALIGNMENT] ?: "AUTO",
            launcherFolders = folders,
            circadianConfig = circadian,
            glanceShowWeather = prefs[Keys.GLANCE_SHOW_WEATHER] ?: true,
            glanceShowCalendar = prefs[Keys.GLANCE_SHOW_CALENDAR] ?: true,
            glanceShowMedia = prefs[Keys.GLANCE_SHOW_MEDIA] ?: true,
            glanceShowBatteryAlarm = prefs[Keys.GLANCE_SHOW_BATTERY_ALARM] ?: true,
            glanceUseFahrenheit = prefs[Keys.GLANCE_USE_F] ?: false,
            glanceManualCity = prefs[Keys.GLANCE_MANUAL_CITY] ?: "",
            glanceWeatherLat = prefs[Keys.GLANCE_LAT]?.toDouble(),
            glanceWeatherLon = prefs[Keys.GLANCE_LON]?.toDouble(),
            glanceWeatherCityLabel = prefs[Keys.GLANCE_CITY_LABEL] ?: "",
            glanceCachedTempText = prefs[Keys.GLANCE_TEMP_TEXT] ?: "",
            glanceCachedCondition = prefs[Keys.GLANCE_CONDITION] ?: "",
            glanceCachedWeatherMs = prefs[Keys.GLANCE_WEATHER_MS] ?: 0L,
            watchClockStyle = watchClock,
            watchShowSeconds = prefs[Keys.WATCH_SHOW_SECONDS] ?: true,
            watchBgDim = (prefs[Keys.WATCH_BG_DIM] ?: 0.24f).coerceIn(0f, 0.45f),
            watchAutoSync = prefs[Keys.WATCH_AUTO_SYNC] ?: false,
            watchLastSyncedSummary = prefs[Keys.WATCH_LAST_SYNCED_SUMMARY] ?: "",
            watchLastSyncedAtMs = prefs[Keys.WATCH_LAST_SYNCED_AT_MS] ?: 0L,
        )
    }

    suspend fun setActiveLiveWallpaper(spec: WallpaperSpec) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_LIVE_WALLPAPER] = json.encodeToString(spec)
        }
    }

    suspend fun setLastSavedWallpaper(spec: WallpaperSpec) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAST_SAVED_WALLPAPER] = json.encodeToString(spec)
        }
    }

    suspend fun setActivePack(pack: ThemePack) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PACK_JSON] = json.encodeToString(pack)
        }
    }

    suspend fun setLastTab(tabName: String) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAST_TAB] = tabName
        }
    }

    suspend fun setRefreshSchedule(schedule: RefreshSchedule) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.REFRESH_SCHEDULE] = schedule.name
        }
    }

    suspend fun setDayPhase(phase: Float) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.DAY_PHASE] = phase.coerceIn(0f, 1f)
        }
    }

    suspend fun setEmbedHapticsInAudio(enabled: Boolean) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.EMBED_HAPTICS] = enabled
            prefs[Keys.SYNCED_HAPTIC_MODE] = if (enabled) SyncedHapticMode.SOFT.name else SyncedHapticMode.OFF.name
        }
    }

    suspend fun setSyncedHapticMode(mode: SyncedHapticMode) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.SYNCED_HAPTIC_MODE] = mode.name
            prefs[Keys.EMBED_HAPTICS] = mode != SyncedHapticMode.OFF
        }
    }

    suspend fun setNotificationListenerEnabled(enabled: Boolean) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.NLS_ENABLED] = enabled
        }
    }

    suspend fun setVibrateOnlyModeOnly(enabled: Boolean) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.VIBRATE_ONLY_MODE_ONLY] = enabled
        }
    }

    suspend fun setGlobalNotificationHaptic(spec: HapticSpec) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.GLOBAL_NOTIF_HAPTIC] = json.encodeToString(spec)
        }
    }

    suspend fun setLastUpdateCheckMs(ts: Long) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK] = ts
        }
    }

    suspend fun setGithubTarget(owner: String, repo: String) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.GITHUB_OWNER] = owner.trim()
            prefs[Keys.GITHUB_REPO] = repo.trim()
        }
    }

    suspend fun setLauncherFavorites(packages: List<String>) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAUNCHER_FAVORITES] = json.encodeToString(packages.distinct().take(9))
        }
    }

    suspend fun setLauncherHiddenApps(packages: Set<String>) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAUNCHER_HIDDEN] = json.encodeToString(packages)
        }
    }

    suspend fun setLauncherShowMonochromeIcons(enabled: Boolean) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAUNCHER_MONO_ICONS] = enabled
        }
    }

    suspend fun setLauncherRssFeeds(feeds: List<RssFeedSource>) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAUNCHER_RSS_FEEDS] = json.encodeToString(feeds.distinctBy { it.url })
        }
    }

    suspend fun recordLauncherAppLaunch(packageName: String) {
        if (packageName.isBlank()) return
        context.stillDataStore.edit { prefs ->
            val current = prefs[Keys.LAUNCHER_LAUNCH_COUNTS]?.let {
                runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull()
            }?.toMutableMap() ?: mutableMapOf()
            current[packageName] = (current[packageName] ?: 0) + 1
            // Keep map bounded cleanly to top 80 packages
            val trimmed = if (current.size > 80) {
                current.entries.sortedByDescending { it.value }.take(80).associate { it.key to it.value }
            } else {
                current
            }
            prefs[Keys.LAUNCHER_LAUNCH_COUNTS] = json.encodeToString(trimmed)
        }
    }

    suspend fun clearLauncherLaunchCounts() {
        context.stillDataStore.edit { prefs ->
            prefs.remove(Keys.LAUNCHER_LAUNCH_COUNTS)
        }
    }

    suspend fun setLauncherCornerAction(action: String) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAUNCHER_CORNER_ACTION] = action.ifBlank { "GEMINI" }
        }
    }

    suspend fun setLauncherHomeAlignment(alignment: String) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAUNCHER_HOME_ALIGNMENT] = alignment.ifBlank { "AUTO" }
        }
    }

    suspend fun setLauncherFolders(folders: List<HomeFolder>) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.LAUNCHER_FOLDERS] = json.encodeToString(folders)
        }
    }

    suspend fun setCircadianConfig(config: CircadianConfig) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.CIRCADIAN_CONFIG] = json.encodeToString(config)
        }
    }

    suspend fun setGlanceShowWeather(enabled: Boolean) {
        context.stillDataStore.edit { it[Keys.GLANCE_SHOW_WEATHER] = enabled }
    }

    suspend fun setGlanceShowCalendar(enabled: Boolean) {
        context.stillDataStore.edit { it[Keys.GLANCE_SHOW_CALENDAR] = enabled }
    }

    suspend fun setGlanceShowMedia(enabled: Boolean) {
        context.stillDataStore.edit { it[Keys.GLANCE_SHOW_MEDIA] = enabled }
    }

    suspend fun setGlanceShowBatteryAlarm(enabled: Boolean) {
        context.stillDataStore.edit { it[Keys.GLANCE_SHOW_BATTERY_ALARM] = enabled }
    }

    suspend fun setGlanceUseFahrenheit(enabled: Boolean) {
        context.stillDataStore.edit { it[Keys.GLANCE_USE_F] = enabled }
    }

    suspend fun setGlanceLocation(manualCity: String, lat: Double?, lon: Double?, label: String) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.GLANCE_MANUAL_CITY] = manualCity.trim()
            if (lat != null && lon != null) {
                prefs[Keys.GLANCE_LAT] = lat.toFloat()
                prefs[Keys.GLANCE_LON] = lon.toFloat()
            }
            prefs[Keys.GLANCE_CITY_LABEL] = label.trim()
        }
    }

    suspend fun setGlanceWeatherCache(tempText: String, condition: String, updatedMs: Long, label: String? = null) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.GLANCE_TEMP_TEXT] = tempText
            prefs[Keys.GLANCE_CONDITION] = condition
            prefs[Keys.GLANCE_WEATHER_MS] = updatedMs
            if (!label.isNullOrBlank()) prefs[Keys.GLANCE_CITY_LABEL] = label.trim()
        }
    }

    suspend fun setWatchClockStyle(style: WatchClockStyle) {
        context.stillDataStore.edit { it[Keys.WATCH_CLOCK_STYLE] = style.name }
    }

    suspend fun setWatchShowSeconds(show: Boolean) {
        context.stillDataStore.edit { it[Keys.WATCH_SHOW_SECONDS] = show }
    }

    suspend fun setWatchBgDim(dim: Float) {
        context.stillDataStore.edit { it[Keys.WATCH_BG_DIM] = dim.coerceIn(0f, 0.45f) }
    }

    suspend fun setWatchAutoSync(enabled: Boolean) {
        context.stillDataStore.edit { it[Keys.WATCH_AUTO_SYNC] = enabled }
    }

    suspend fun setWatchLastSynced(summary: String, timestampMs: Long) {
        context.stillDataStore.edit { prefs ->
            prefs[Keys.WATCH_LAST_SYNCED_SUMMARY] = summary
            prefs[Keys.WATCH_LAST_SYNCED_AT_MS] = timestampMs
        }
    }
}
