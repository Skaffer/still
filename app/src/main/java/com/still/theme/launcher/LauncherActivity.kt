package com.still.theme.launcher

import android.app.WallpaperManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.still.theme.MainActivity
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.storage.StillPreferences
import com.still.theme.core.storage.StillSettingsSnapshot
import com.still.theme.engine.haptics.StillNotificationListenerService
import com.still.theme.ui.theme.StillTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Optional minimalist Home Screen (`CATEGORY_HOME`) living inside Still.
 * Renders transparently over Still's Live Wallpaper (zero duplicate GPU cost) and forwards
 * empty-space taps straight to the live wallpaper engine for organic silk/ember/rim-light reactions.
 */
class LauncherActivity : ComponentActivity() {
    private lateinit var prefs: StillPreferences
    private val homeSignal = MutableStateFlow(0)
    private val isRefreshingBriefing = MutableStateFlow(false)
    private val articles = MutableStateFlow<List<BriefingArticle>>(emptyList())
    private val briefingError = MutableStateFlow<String?>(null)

    private val settings by lazy {
        prefs.snapshot.stateIn(
            lifecycleScope,
            SharingStarted.Eagerly,
            StillSettingsSnapshot(),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = StillPreferences(applicationContext)
        enableEdgeToEdge()

        // Never exit the home screen when pressing Back; route it to close drawer / return to Home.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                homeSignal.value += 1
            }
        })

        // Load cached briefing & installed apps right away
        articles.value = BriefingRssClient.loadCache(applicationContext)
        lifecycleScope.launch {
            val installed = InstalledAppsRepository.refresh(applicationContext)
            // Seed starter favorites once if user has none configured yet
            val snap = settings.value
            if (snap.launcherFavorites.isEmpty() && installed.isNotEmpty()) {
                prefs.setLauncherFavorites(InstalledAppsRepository.suggestStarterFavorites(installed))
            }
            if (snap.launcherRssFeeds.isNotEmpty()) {
                refreshBriefing()
            }
        }
        InstalledAppsRepository.registerPackageObserver(applicationContext) {
            lifecycleScope.launch { InstalledAppsRepository.refresh(applicationContext) }
        }

        setContent {
            val snap by settings.collectAsState()
            val apps by InstalledAppsRepository.apps.collectAsState()
            val unread by StillNotificationListenerService.unreadPackages.collectAsState()
            val briefingList by articles.collectAsState()
            val refreshing by isRefreshingBriefing.collectAsState()
            val feedErr by briefingError.collectAsState()
            val signal by homeSignal.collectAsState()

            val palette = MinimalPalettes.byId(snap.activeLiveWallpaper.paletteId)
            val isDark = palette.isDark
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }

            StillTheme(darkTheme = isDark) {
                StillLauncherScreen(
                    settings = snap,
                    installedApps = apps,
                    unreadPackages = unread,
                    articles = briefingList,
                    isRefreshingBriefing = refreshing,
                    briefingError = feedErr,
                    returnHomeSignal = signal,
                    onForwardWallpaperTap = { x, y ->
                        runCatching {
                            val wm = WallpaperManager.getInstance(this@LauncherActivity)
                            wm.sendWallpaperCommand(
                                window.decorView.windowToken,
                                WallpaperManager.COMMAND_TAP,
                                x.toInt(),
                                y.toInt(),
                                0,
                                null,
                            )
                        }
                    },
                    onOpenApp = { app -> InstalledAppsRepository.launchApp(this@LauncherActivity, app) },
                    onOpenAppInfo = { pkg -> InstalledAppsRepository.openAppInfo(this@LauncherActivity, pkg) },
                    onOpenCamera = { InstalledAppsRepository.openCamera(this@LauncherActivity) },
                    onOpenGoogleDiscover = { InstalledAppsRepository.openGoogleDiscover(this@LauncherActivity) },
                    onOpenExternalUrl = { url -> InstalledAppsRepository.openExternalUrl(this@LauncherActivity, url) },
                    onExpandNotifications = { InstalledAppsRepository.expandNotificationShade(this@LauncherActivity) },
                    onOpenAmbient = {
                        startActivity(
                            Intent(this@LauncherActivity, MainActivity::class.java).apply {
                                putExtra(MainActivity.EXTRA_OPEN_AMBIENT, true)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                    },
                    onOpenStudio = {
                        startActivity(
                            Intent(this@LauncherActivity, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                    },
                    onOpenDefaultHomeSettings = {
                        InstalledAppsRepository.openDefaultHomeSettings(this@LauncherActivity)
                    },
                    onToggleFavorite = { pkg ->
                        lifecycleScope.launch {
                            val current = settings.value.launcherFavorites.toMutableList()
                            if (pkg in current) current.remove(pkg) else if (current.size < 9) current.add(pkg)
                            prefs.setLauncherFavorites(current)
                        }
                    },
                    onToggleHidden = { pkg ->
                        lifecycleScope.launch {
                            val current = settings.value.launcherHiddenApps.toMutableSet()
                            if (pkg in current) {
                                current.remove(pkg)
                            } else {
                                current.add(pkg)
                                val favs = settings.value.launcherFavorites.filterNot { it == pkg }
                                prefs.setLauncherFavorites(favs)
                            }
                            prefs.setLauncherHiddenApps(current)
                        }
                    },
                    onToggleMonochromeIcons = { enabled ->
                        lifecycleScope.launch { prefs.setLauncherShowMonochromeIcons(enabled) }
                    },
                    onAddRssFeed = { rawUrl, rawTitle ->
                        lifecycleScope.launch {
                            val url = BriefingRssClient.normalizeFeedUrl(rawUrl)
                            if (url.isBlank()) return@launch
                            val title = rawTitle.trim().ifBlank {
                                runCatching {
                                    android.net.Uri.parse(url).host?.removePrefix("www.") ?: "Feed"
                                }.getOrDefault("Feed")
                            }
                            val updated = (settings.value.launcherRssFeeds + RssFeedSource(url, title)).distinctBy { it.url }
                            prefs.setLauncherRssFeeds(updated)
                            refreshBriefing(updated)
                        }
                    },
                    onRemoveRssFeed = { url ->
                        lifecycleScope.launch {
                            val updated = settings.value.launcherRssFeeds.filterNot { it.url == url }
                            prefs.setLauncherRssFeeds(updated)
                            refreshBriefing(updated)
                        }
                    },
                    onRefreshBriefing = {
                        lifecycleScope.launch { refreshBriefing() }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            InstalledAppsRepository.refresh(applicationContext)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing Home returns cleanly to Page 1 (Home) and closes drawer/sheets.
        homeSignal.value += 1
    }

    private suspend fun refreshBriefing(overrideFeeds: List<RssFeedSource>? = null) {
        val feeds = overrideFeeds ?: settings.value.launcherRssFeeds
        if (feeds.isEmpty()) {
            articles.value = emptyList()
            briefingError.value = null
            return
        }
        isRefreshingBriefing.value = true
        briefingError.value = null
        BriefingRssClient.fetchAll(applicationContext, feeds)
            .onSuccess { articles.value = it }
            .onFailure { briefingError.value = it.message ?: "Could not refresh feeds" }
        isRefreshingBriefing.value = false
    }
}
