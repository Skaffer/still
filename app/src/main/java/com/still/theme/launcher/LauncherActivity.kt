package com.still.theme.launcher

import android.Manifest
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import kotlin.math.abs

/**
 * Minimalist Home Screen (`CATEGORY_HOME`) built into Still.
 * Renders transparently over Still's Live Wallpaper with wallpaper-aware negative-space layouts,
 * subtle floating tilt parallax, At a Glance (Weather / Calendar / Now Playing), Gemini quick access,
 * translucent palette-tinted glass overlays, and private RSS Briefing.
 */
class LauncherActivity : ComponentActivity(), SensorEventListener {
    private lateinit var prefs: StillPreferences
    private var sensorManager: SensorManager? = null
    private var tiltSensor: Sensor? = null

    private val homeSignal = MutableStateFlow(0)
    private val isRefreshingBriefing = MutableStateFlow(false)
    private val articles = MutableStateFlow<List<BriefingArticle>>(emptyList())
    private val briefingError = MutableStateFlow<String?>(null)
    private val nextEvent = MutableStateFlow<CalendarEventInfo?>(null)
    private val weatherStatusMessage = MutableStateFlow<String?>(null)
    private val tiltState = mutableStateOf(0f to 0f)
    private var smoothTiltX = 0f
    private var smoothTiltY = 0f

    private val settings by lazy {
        prefs.snapshot.stateIn(
            lifecycleScope,
            SharingStarted.Eagerly,
            StillSettingsSnapshot(),
        )
    }

    @Deprecated("Overrides deprecated Activity callback without adding androidx.fragment")
    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED
        when (requestCode) {
            REQ_LOCATION -> {
                if (granted) {
                    lifecycleScope.launch { refreshWeather(force = true) }
                } else {
                    weatherStatusMessage.value = "Location skipped — enter a city manually"
                }
            }
            REQ_CALENDAR -> {
                if (granted) {
                    lifecycleScope.launch { refreshCalendar() }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = StillPreferences(applicationContext)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        tiltSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        enableEdgeToEdge()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                homeSignal.value += 1
            }
        })

        articles.value = BriefingRssClient.loadCache(applicationContext)
        lifecycleScope.launch {
            val installed = InstalledAppsRepository.refresh(applicationContext)
            val snap = settings.value
            if (snap.launcherFavorites.isEmpty() && installed.isNotEmpty()) {
                prefs.setLauncherFavorites(InstalledAppsRepository.suggestStarterFavorites(installed))
            }
            if (snap.launcherRssFeeds.isNotEmpty()) refreshBriefing()
            if (snap.glanceShowCalendar) refreshCalendar()
            if (snap.glanceShowWeather) refreshWeather(force = false)
            CircadianManager.applyIfNeeded(applicationContext, force = false)
            CircadianManager.syncSchedule(applicationContext, snap.circadianConfig.enabled, snap.circadianConfig)
        }
        InstalledAppsRepository.registerPackageObserver(applicationContext) {
            lifecycleScope.launch { InstalledAppsRepository.refresh(applicationContext) }
        }

        setContent {
            val snap by settings.collectAsState()
            val apps by InstalledAppsRepository.apps.collectAsState()
            val unread by StillNotificationListenerService.unreadPackages.collectAsState()
            val activeMedia by StillNotificationListenerService.activeMedia.collectAsState()
            val briefingList by articles.collectAsState()
            val refreshing by isRefreshingBriefing.collectAsState()
            val feedErr by briefingError.collectAsState()
            val upcomingEvent by nextEvent.collectAsState()
            val weatherMsg by weatherStatusMessage.collectAsState()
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
                    activeMedia = activeMedia,
                    nextEvent = upcomingEvent,
                    articles = briefingList,
                    isRefreshingBriefing = refreshing,
                    briefingError = feedErr,
                    weatherStatusMessage = weatherMsg,
                    tiltProvider = {
                        if (snap.activeLiveWallpaper.tiltParallax) tiltState.value else (0f to 0f)
                    },
                    hasLocationPermission = WeatherGlanceClient.hasCoarseLocationPermission(this@LauncherActivity),
                    hasCalendarPermission = CalendarGlanceProvider.hasPermission(this@LauncherActivity),
                    onOpenNotificationListenerSettings = {
                        runCatching {
                            startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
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
                    onOpenApp = { app ->
                        val ok = InstalledAppsRepository.launchApp(this@LauncherActivity, app)
                        if (ok) {
                            lifecycleScope.launch { prefs.recordLauncherAppLaunch(app.packageName) }
                        }
                    },
                    onOpenAppInfo = { pkg -> InstalledAppsRepository.openAppInfo(this@LauncherActivity, pkg) },
                    onOpenGemini = { InstalledAppsRepository.openGemini(this@LauncherActivity) },
                    onOpenVoiceAssistant = { InstalledAppsRepository.openVoiceAssistant(this@LauncherActivity) },
                    onOpenCalendar = { eventId -> InstalledAppsRepository.openCalendar(this@LauncherActivity, eventId) },
                    onOpenWeather = { InstalledAppsRepository.openWeatherSearch(this@LauncherActivity, settings.value.glanceWeatherCityLabel) },
                    onOpenMediaApp = { pkg -> InstalledAppsRepository.openPackage(this@LauncherActivity, pkg) },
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
                    onOpenCircadianSettings = {
                        startActivity(
                            Intent(this@LauncherActivity, MainActivity::class.java).apply {
                                putExtra(MainActivity.EXTRA_OPEN_PACKS, true)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                    },
                    onToggleCircadianEnabled = { enabled ->
                        lifecycleScope.launch {
                            val updated = settings.value.circadianConfig.copy(enabled = enabled)
                            prefs.setCircadianConfig(updated)
                            CircadianManager.syncSchedule(applicationContext, enabled)
                            if (enabled) CircadianManager.applyIfNeeded(applicationContext, force = true)
                        }
                    },
                    onCreateFolder = { name ->
                        val clean = name.trim()
                        if (clean.isNotBlank()) {
                            lifecycleScope.launch {
                                val next = settings.value.launcherFolders + HomeFolder(
                                    id = "fld_${System.currentTimeMillis()}",
                                    name = clean,
                                )
                                prefs.setLauncherFolders(next)
                            }
                        }
                    },
                    onDeleteFolder = { folderId ->
                        lifecycleScope.launch {
                            prefs.setLauncherFolders(settings.value.launcherFolders.filterNot { it.id == folderId })
                        }
                    },
                    onToggleAppInFolder = { folderId, pkg ->
                        lifecycleScope.launch {
                            val updated = settings.value.launcherFolders.map { folder ->
                                if (folder.id != folderId) {
                                    folder.copy(packages = folder.packages.filterNot { it == pkg })
                                } else {
                                    val nextPkgs = if (pkg in folder.packages) {
                                        folder.packages.filterNot { it == pkg }
                                    } else {
                                        folder.packages + pkg
                                    }
                                    folder.copy(packages = nextPkgs)
                                }
                            }
                            prefs.setLauncherFolders(updated)
                        }
                    },
                    onOpenDefaultHomeSettings = {
                        InstalledAppsRepository.openDefaultHomeSettings(this@LauncherActivity)
                    },
                    onRequestLocationPermission = {
                        requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOCATION)
                    },
                    onRequestCalendarPermission = {
                        requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQ_CALENDAR)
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
                                prefs.setLauncherFavorites(settings.value.launcherFavorites.filterNot { it == pkg })
                            }
                            prefs.setLauncherHiddenApps(current)
                        }
                    },
                    onToggleMonochromeIcons = { enabled ->
                        lifecycleScope.launch { prefs.setLauncherShowMonochromeIcons(enabled) }
                    },
                    onClearLaunchHistory = {
                        lifecycleScope.launch { prefs.clearLauncherLaunchCounts() }
                    },
                    onSetCornerAction = { action ->
                        lifecycleScope.launch { prefs.setLauncherCornerAction(action) }
                    },
                    onSetHomeAlignment = { align ->
                        lifecycleScope.launch { prefs.setLauncherHomeAlignment(align) }
                    },
                    onToggleGlanceWeather = { enabled ->
                        lifecycleScope.launch {
                            prefs.setGlanceShowWeather(enabled)
                            if (enabled) refreshWeather(force = true)
                        }
                    },
                    onToggleGlanceCalendar = { enabled ->
                        lifecycleScope.launch {
                            prefs.setGlanceShowCalendar(enabled)
                            if (enabled) {
                                if (CalendarGlanceProvider.hasPermission(this@LauncherActivity)) {
                                    refreshCalendar()
                                } else {
                                    requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQ_CALENDAR)
                                }
                            } else {
                                nextEvent.value = null
                            }
                        }
                    },
                    onToggleGlanceMedia = { enabled ->
                        lifecycleScope.launch { prefs.setGlanceShowMedia(enabled) }
                    },
                    onToggleGlanceBatteryAlarm = { enabled ->
                        lifecycleScope.launch { prefs.setGlanceShowBatteryAlarm(enabled) }
                    },
                    onToggleUseFahrenheit = { useF ->
                        lifecycleScope.launch {
                            prefs.setGlanceUseFahrenheit(useF)
                            refreshWeather(force = true)
                        }
                    },
                    onSetManualCity = { city ->
                        lifecycleScope.launch {
                            if (city.isBlank()) return@launch
                            weatherStatusMessage.value = "Looking up $city…"
                            WeatherGlanceClient.geocodeCity(city)
                                .onSuccess { (lat, lon, label) ->
                                    prefs.setGlanceLocation(manualCity = city, lat = lat, lon = lon, label = label)
                                    weatherStatusMessage.value = "Updated to $label"
                                    refreshWeather(force = true)
                                }
                                .onFailure {
                                    weatherStatusMessage.value = it.message ?: "City not found"
                                }
                        }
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
        tiltSensor?.let { sensor ->
            sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        lifecycleScope.launch {
            if (InstalledAppsRepository.apps.value.isEmpty()) {
                InstalledAppsRepository.refresh(applicationContext)
            }
            CircadianManager.applyIfNeeded(applicationContext, force = false)
            if (settings.value.glanceShowCalendar) refreshCalendar()
            if (settings.value.glanceShowWeather) refreshWeather(force = false)
        }
    }

    override fun onPause() {
        sensorManager?.unregisterListener(this)
        super.onPause()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.values.size < 2) return
        val targetX = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
        val targetY = ((event.values[1] - 4.5f) / 9.81f).coerceIn(-1f, 1f)
        smoothTiltX += (targetX - smoothTiltX) * 0.12f
        smoothTiltY += (targetY - smoothTiltY) * 0.12f
        val (prevX, prevY) = tiltState.value
        if (abs(smoothTiltX - prevX) > 0.004f || abs(smoothTiltY - prevY) > 0.004f) {
            tiltState.value = smoothTiltX to smoothTiltY
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homeSignal.value += 1
    }

    private suspend fun refreshCalendar() {
        nextEvent.value = CalendarGlanceProvider.nextUpcomingEvent(applicationContext)
    }

    private suspend fun refreshWeather(force: Boolean) {
        val snap = settings.value
        val now = System.currentTimeMillis()
        val cacheAgeMs = now - snap.glanceCachedWeatherMs
        if (!force && snap.glanceCachedTempText.isNotBlank() && cacheAgeMs in 0L..(30 * 60_000L)) {
            return
        }
        val coords: Pair<Double, Double>? = WeatherGlanceClient.getLastCoarseLocation(applicationContext)
            ?: if (snap.glanceWeatherLat != null && snap.glanceWeatherLon != null) {
                snap.glanceWeatherLat to snap.glanceWeatherLon
            } else {
                null
            }
        if (coords == null) return
        WeatherGlanceClient.fetchCurrentWeather(coords.first, coords.second, snap.glanceWeatherCityLabel)
            .onSuccess { res ->
                prefs.setGlanceWeatherCache(
                    tempText = res.formatTemp(snap.glanceUseFahrenheit),
                    condition = res.conditionLabel,
                    updatedMs = System.currentTimeMillis(),
                )
                weatherStatusMessage.value = null
            }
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

    companion object {
        private const val REQ_LOCATION = 401
        private const val REQ_CALENDAR = 402
    }
}
