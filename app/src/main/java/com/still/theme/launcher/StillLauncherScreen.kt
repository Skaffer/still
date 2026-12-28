package com.still.theme.launcher

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperStyle
import com.still.theme.core.storage.StillSettingsSnapshot
import com.still.theme.engine.haptics.StillNotificationListenerService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val ALPHA_LETTERS = ('A'..'Z').toList() + '#'

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StillLauncherScreen(
    settings: StillSettingsSnapshot,
    installedApps: List<InstalledApp>,
    unreadPackages: Set<String>,
    activeMedia: MediaGlanceInfo?,
    nextEvent: CalendarEventInfo?,
    articles: List<BriefingArticle>,
    isRefreshingBriefing: Boolean,
    briefingError: String?,
    weatherStatusMessage: String?,
    tiltProvider: () -> Pair<Float, Float>,
    hasLocationPermission: Boolean,
    hasCalendarPermission: Boolean,
    onOpenNotificationListenerSettings: () -> Unit,
    returnHomeSignal: Int,
    onForwardWallpaperTap: (Float, Float) -> Unit,
    onOpenApp: (InstalledApp) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onOpenGemini: () -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    onOpenCalendar: (Long?) -> Unit,
    onOpenWeather: () -> Unit,
    onOpenMediaApp: (String) -> Unit,
    onOpenGoogleDiscover: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onExpandNotifications: () -> Unit,
    onOpenAmbient: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenCircadianSettings: () -> Unit,
    onToggleCircadianEnabled: (Boolean) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onToggleAppInFolder: (String, String) -> Unit,
    onOpenDefaultHomeSettings: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleHidden: (String) -> Unit,
    onToggleMonochromeIcons: (Boolean) -> Unit,
    onClearLaunchHistory: () -> Unit,
    onSetCornerAction: (String) -> Unit,
    onSetHomeAlignment: (String) -> Unit,
    onToggleGlanceWeather: (Boolean) -> Unit,
    onToggleGlanceCalendar: (Boolean) -> Unit,
    onToggleGlanceMedia: (Boolean) -> Unit,
    onToggleGlanceBatteryAlarm: (Boolean) -> Unit,
    onToggleUseFahrenheit: (Boolean) -> Unit,
    onSetManualCity: (String) -> Unit,
    onAddRssFeed: (String, String) -> Unit,
    onRemoveRssFeed: (String) -> Unit,
    onRefreshBriefing: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val palette = MinimalPalettes.byId(settings.activeLiveWallpaper.paletteId)
    val isDark = palette.isDark
    val bgBase = Color(0xFF000000L or palette.bgHex)
    val primaryCol = Color(0xFF000000L or palette.primaryHex)
    val accent = Color(0xFF000000L or palette.accentHex)
    val ink = if (isDark) Color(0xFFF3EFE8) else Color(0xFF151513)
    val inkMuted = if (isDark) Color(0xFFB8B2A8) else Color(0xFF56524B)
    val inkSubtle = if (isDark) Color(0xFF837D73) else Color(0xFF8A857C)
    // Translucent palette-tinted glass so the live Still wallpaper glows softly behind Drawer & Briefing
    val glassBg = lerp(bgBase, primaryCol, if (isDark) 0.24f else 0.14f).copy(alpha = if (isDark) 0.78f else 0.86f)
    val cardBg = lerp(bgBase, primaryCol, if (isDark) 0.28f else 0.08f).copy(alpha = if (isDark) 0.94f else 0.97f)
    val hairline = accent.copy(alpha = if (isDark) 0.22f else 0.18f)
    val textShadow = if (isDark) Shadow(Color.Black.copy(alpha = 0.58f), blurRadius = 12f) else Shadow.None

    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 2 })
    var showDrawer by remember { mutableStateOf(false) }
    val drawerPullFractionState = remember { mutableFloatStateOf(0f) }
    var focusSearchOnOpen by remember { mutableStateOf(false) }
    var showHomeMenu by remember { mutableStateOf(false) }
    var showAddFeedDialog by remember { mutableStateOf(false) }
    var showCornerPicker by remember { mutableStateOf(false) }
    var showFoldersSheet by remember { mutableStateOf(false) }
    var expandedFolderId by remember { mutableStateOf<String?>(null) }
    var actionMenuApp by remember { mutableStateOf<InstalledApp?>(null) }

    // Smoothly hide Home foreground text whenever the translucent Drawer or Briefing is open
    // (only the live Still wallpaper stays glowing behind the tinted glass!).
    // Uses a draw-phase lambda for drawerPullFraction so dragging never recomposes StillLauncherScreen!
    // Smoothly fade Home out as the App Drawer glides open (no abrupt 1-frame vanish)
    LaunchedEffect(showDrawer) {
        if (showDrawer) {
            val anim = Animatable(drawerPullFractionState.floatValue)
            anim.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) {
                drawerPullFractionState.floatValue = value
            }
        }
    }

    val homeAlphaProvider: () -> Float = {
        when {
            showDrawer -> drawerPullFractionState.floatValue.coerceIn(0f, 1f)
            pagerState.currentPage == 0 -> 0f
            else -> (1f - (-pagerState.currentPageOffsetFraction).coerceIn(0f, 1f))
        }
    }

    val frequentApps = remember(installedApps, settings.launcherAppLaunchCounts, settings.launcherFavorites, settings.launcherHiddenApps) {
        val counts = settings.launcherAppLaunchCounts
        if (counts.isEmpty()) emptyList()
        else {
            val favs = settings.launcherFavorites.toSet()
            val hidden = settings.launcherHiddenApps
            installedApps
                .filter { it.packageName !in favs && it.packageName !in hidden && (counts[it.packageName] ?: 0) > 0 }
                .sortedByDescending { counts[it.packageName] ?: 0 }
                .take(4)
        }
    }

    var timeText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var batteryPct by remember { mutableIntStateOf(-1) }
    var nextAlarmText by remember { mutableStateOf<String?>(null) }

    DisposableEffect(context) {
        val dateFmt = SimpleDateFormat("EEE · MMM d", Locale.getDefault())
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

        fun updateClockSnapshot() {
            val now = Date()
            val is24 = DateFormat.is24HourFormat(context)
            val timeFmt = SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault())
            timeText = timeFmt.format(now)
            dateText = dateFmt.format(now).uppercase(Locale.getDefault())
            batteryPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            nextAlarmText = runCatching {
                val info = am?.nextAlarmClock ?: return@runCatching null
                val aFmt = SimpleDateFormat(if (is24) "HH:mm" else "h:mm a", Locale.getDefault())
                aFmt.format(Date(info.triggerTime))
            }.getOrNull()
        }

        updateClockSnapshot()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                updateClockSnapshot()
            }
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(returnHomeSignal) {
        if (returnHomeSignal > 0) {
            showDrawer = false
            drawerPullFractionState.floatValue = 1f
            showHomeMenu = false
            showFoldersSheet = false
            expandedFolderId = null
            actionMenuApp = null
            if (pagerState.currentPage != 1) {
                pagerState.animateScrollToPage(1)
            }
        }
    }

    val favoriteApps = remember(installedApps, settings.launcherFavorites) {
        val byPkg = installedApps.associateBy { it.packageName }
        settings.launcherFavorites.mapNotNull { byPkg[it] }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            userScrollEnabled = !showDrawer,
        ) { page ->
            when (page) {
                0 -> StillBriefingPage(
                    dateText = dateText,
                    batteryPct = batteryPct,
                    nextAlarmText = nextAlarmText,
                    feeds = settings.launcherRssFeeds,
                    articles = articles,
                    isRefreshing = isRefreshingBriefing,
                    errorText = briefingError,
                    ink = ink,
                    inkMuted = inkMuted,
                    inkSubtle = inkSubtle,
                    accent = accent,
                    overlayBg = glassBg,
                    cardBg = cardBg,
                    hairline = hairline,
                    onAddFeedClick = { showAddFeedDialog = true },
                    onQuickAddSuggestion = { suggestion -> onAddRssFeed(suggestion.url, suggestion.title) },
                    onRemoveFeed = onRemoveRssFeed,
                    onRefresh = onRefreshBriefing,
                    onOpenArticle = { url -> if (url.isNotBlank()) onOpenExternalUrl(url) },
                    onOpenDiscover = onOpenGoogleDiscover,
                )

                1 -> StillHomePage(
                    contentAlphaProvider = homeAlphaProvider,
                    wallpaperStyle = settings.activeLiveWallpaper.style,
                    homeAlignment = settings.launcherHomeAlignment,
                    tiltProvider = tiltProvider,
                    timeText = timeText,
                    dateText = dateText,
                    batteryPct = batteryPct,
                    nextAlarmText = nextAlarmText,
                    weatherTemp = if (settings.glanceShowWeather) settings.glanceCachedTempText else "",
                    weatherCondition = if (settings.glanceShowWeather) settings.glanceCachedCondition else "",
                    nextEvent = if (settings.glanceShowCalendar) nextEvent else null,
                    activeMedia = if (settings.glanceShowMedia) activeMedia else null,
                    showBatteryAlarm = settings.glanceShowBatteryAlarm,
                    favoriteApps = favoriteApps,
                    folders = settings.launcherFolders,
                    expandedFolderId = expandedFolderId,
                    onToggleFolder = { id ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        expandedFolderId = if (expandedFolderId == id) null else id
                    },
                    unreadPackages = unreadPackages,
                    showMonochromeIcons = settings.launcherShowMonochromeIcons,
                    hasBriefingFeeds = settings.launcherRssFeeds.isNotEmpty(),
                    ink = ink,
                    inkMuted = inkMuted,
                    inkSubtle = inkSubtle,
                    accent = accent,
                    textShadow = textShadow,
                    onEmptyTap = { x, y -> onForwardWallpaperTap(x, y) },
                    onEmptyDoubleTap = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onOpenAmbient()
                    },
                    onEmptyLongPress = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        showHomeMenu = true
                    },
                    onSwipeUp = {
                        focusSearchOnOpen = false
                        showDrawer = true
                    },
                    onSwipeDown = onExpandNotifications,
                    onOpenApp = { app ->
                        expandedFolderId = null
                        onOpenApp(app)
                    },
                    onLongPressApp = { app ->
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        actionMenuApp = app
                    },
                    onOpenWeather = onOpenWeather,
                    onOpenCalendar = onOpenCalendar,
                    onOpenMediaApp = onOpenMediaApp,
                    onSearchClick = {
                        focusSearchOnOpen = true
                        showDrawer = true
                    },
                    cornerAction = settings.launcherCornerAction,
                    installedApps = installedApps,
                    onCornerClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        val action = settings.launcherCornerAction
                        when {
                            action == "GEMINI" -> onOpenGemini()
                            action == "VOICE" -> onOpenVoiceAssistant()
                            action == "AMBIENT" -> onOpenAmbient()
                            action.startsWith("APP:") -> {
                                val pkg = action.removePrefix("APP:")
                                val target = installedApps.firstOrNull { it.packageName == pkg }
                                if (target != null) onOpenApp(target)
                            }
                            else -> Unit
                        }
                    },
                    onCornerLongClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        showCornerPicker = true
                    },
                    onBriefingCueClick = {
                        scope.launch { pagerState.animateScrollToPage(0) }
                    },
                )
            }
        }

        // Translucent frosted palette-tinted App Drawer overlay (Home smoothly fades & recedes behind!)
        AnimatedVisibility(
            visible = showDrawer,
            enter = fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 6 },
            exit = fadeOut(tween(180, easing = FastOutSlowInEasing)),
        ) {
            StillAppDrawerOverlay(
                installedApps = installedApps,
                frequentApps = frequentApps,
                favoritePackages = settings.launcherFavorites.toSet(),
                hiddenPackages = settings.launcherHiddenApps,
                unreadPackages = unreadPackages,
                showMonochromeIcons = settings.launcherShowMonochromeIcons,
                autoFocusSearch = focusSearchOnOpen,
                ink = ink,
                inkMuted = inkMuted,
                inkSubtle = inkSubtle,
                accent = accent,
                overlayBg = glassBg,
                hairline = hairline,
                onPullProgressChanged = { frac -> drawerPullFractionState.floatValue = frac },
                onDismiss = {
                    // Keep Home alpha pinned at current pull progress (no dip-to-0 blink!)
                    drawerPullFractionState.floatValue = 1f
                    showDrawer = false
                },
                onLaunchApp = { app ->
                    drawerPullFractionState.floatValue = 1f
                    showDrawer = false
                    onOpenApp(app)
                },
                onLongPressApp = { app ->
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    actionMenuApp = app
                },
            )
        }
    }

    // Long-press Home customization sheet with clean 3-tab pill switcher (HOME · GLANCE · LAYOUT)
    if (showHomeMenu) {
        var cityInput by remember(settings.glanceManualCity) { mutableStateOf(settings.glanceManualCity) }
        var menuTab by remember { mutableIntStateOf(0) } // 0=Home, 1=Glance, 2=Layout
        val notifGranted = remember(showHomeMenu) { StillNotificationListenerService.isPermissionGranted(context) }

        ModalBottomSheet(
            onDismissRequest = { showHomeMenu = false },
            containerColor = cardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("HOME", "GLANCE", "LAYOUT").forEachIndexed { idx, label ->
                        val active = menuTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(100.dp))
                                .background(if (active) accent.copy(alpha = 0.18f) else Color.Transparent)
                                .border(1.dp, if (active) accent else hairline, RoundedCornerShape(100.dp))
                                .clickable { menuTab = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                                color = if (active) accent else inkMuted,
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(hairline))

                when (menuTab) {
                    0 -> {
                        SheetActionRow("Open Still Studio", "Wallpapers, sounds, haptics & watch", ink, inkMuted) {
                            showHomeMenu = false
                            onOpenStudio()
                        }
                        SheetActionRow("Open Ambient / Focus", "Drifting OLED clock, timer & breathing", ink, inkMuted) {
                            showHomeMenu = false
                            onOpenAmbient()
                        }
                        SheetActionRow("Manage Briefing Feeds", "${settings.launcherRssFeeds.size} RSS source(s)", ink, inkMuted) {
                            showHomeMenu = false
                            showAddFeedDialog = true
                        }
                        SheetActionRow("Manage Inline Folders", "${settings.launcherFolders.size} folder(s) on Home", ink, inkMuted) {
                            showHomeMenu = false
                            showFoldersSheet = true
                        }
                        val activeCircadianSlot = remember(settings.circadianConfig) {
                            CircadianManager.resolveActiveSlot(
                                hourOfDay = CircadianManager.currentHourOfDay(),
                                isDndActive = false,
                                config = settings.circadianConfig,
                            )
                        }
                        SheetActionRow(
                            title = if (settings.circadianConfig.enabled) "Circadian Still · ${activeCircadianSlot.displayName}" else "Circadian Still · Off",
                            subtitle = "Auto-switch wallpaper, tint & sound by time of day or DND",
                            ink = ink,
                            inkMuted = inkMuted,
                        ) {
                            showHomeMenu = false
                            onOpenCircadianSettings()
                        }
                        SheetActionRow("Switch Default Launcher", "Return to Pixel Launcher anytime", ink, inkMuted) {
                            showHomeMenu = false
                            onOpenDefaultHomeSettings()
                        }
                    }

                    1 -> {
                        SheetToggleRow("Weather (Open-Meteo)", "Zero API key · approximate or manual city", settings.glanceShowWeather, ink, inkMuted, onToggleGlanceWeather)
                        if (settings.glanceShowWeather) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = cityInput,
                                    onValueChange = { cityInput = it },
                                    label = { Text("City (fallback)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { onSetManualCity(cityInput) }) {
                                    Text("SET", color = accent)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (hasLocationPermission) "Auto location enabled" else "Use approximate location",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasLocationPermission) accent else inkMuted,
                                    modifier = Modifier.clickable(enabled = !hasLocationPermission) { onRequestLocationPermission() },
                                )
                                Text(
                                    text = if (settings.glanceUseFahrenheit) "°F  (TAP FOR °C)" else "°C  (TAP FOR °F)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = inkMuted,
                                    modifier = Modifier.clickable { onToggleUseFahrenheit(!settings.glanceUseFahrenheit) },
                                )
                            }
                            weatherStatusMessage?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = accent)
                            }
                        }

                        SheetToggleRow(
                            "Next Calendar Event",
                            if (hasCalendarPermission) "Shows upcoming events (next 18h)" else "Tap to grant Calendar permission",
                            settings.glanceShowCalendar,
                            ink,
                            inkMuted,
                            onToggleGlanceCalendar,
                        )
                        SheetToggleRow("Now Playing", "Active media line + breathing hairline pulse", settings.glanceShowMedia, ink, inkMuted, onToggleGlanceMedia)
                        if (!notifGranted) {
                            Text(
                                text = "ENABLE NOTIFICATION ACCESS FOR DOTS & NOW PLAYING →",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.0.sp),
                                color = accent,
                                modifier = Modifier
                                    .clickable {
                                        showHomeMenu = false
                                        onOpenNotificationListenerSettings()
                                    }
                                    .padding(vertical = 4.dp),
                            )
                        }
                        SheetToggleRow("Battery & Next Alarm", "Subtle status line under clock", settings.glanceShowBatteryAlarm, ink, inkMuted, onToggleGlanceBatteryAlarm)
                    }

                    else -> {
                        Text(
                            text = "HOME ALIGNMENT",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                            color = inkSubtle,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("AUTO" to "Auto", "LEFT" to "Left", "CENTER" to "Center", "RIGHT" to "Right").forEach { (key, label) ->
                                val selected = settings.launcherHomeAlignment == key
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(if (selected) accent.copy(alpha = 0.18f) else Color.Transparent)
                                        .border(1.dp, if (selected) accent else hairline, RoundedCornerShape(100.dp))
                                        .clickable { onSetHomeAlignment(key) }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) accent else inkMuted,
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(hairline))
                        SheetToggleRow("Monochrome app icons", "Subtle tinted icons beside favorite names", settings.launcherShowMonochromeIcons, ink, inkMuted, onToggleMonochromeIcons)
                        val cornerSummary = when {
                            settings.launcherCornerAction == "GEMINI" -> "Gemini"
                            settings.launcherCornerAction == "VOICE" -> "Voice Assistant"
                            settings.launcherCornerAction == "AMBIENT" -> "Ambient / Focus"
                            settings.launcherCornerAction == "NONE" -> "Hidden"
                            settings.launcherCornerAction.startsWith("APP:") -> {
                                val pkg = settings.launcherCornerAction.removePrefix("APP:")
                                installedApps.firstOrNull { it.packageName == pkg }?.label ?: pkg
                            }
                            else -> "Gemini"
                        }
                        SheetActionRow("Bottom-right button", "Currently: $cornerSummary", ink, inkMuted) {
                            showHomeMenu = false
                            showCornerPicker = true
                        }
                        if (settings.launcherAppLaunchCounts.isNotEmpty()) {
                            SheetActionRow("Clear frequent apps history", "Resets the local Frequent row in the App Drawer", ink, inkMuted) {
                                onClearLaunchHistory()
                                showHomeMenu = false
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
            }
        }
    }

    // Per-app long-press sheet
    actionMenuApp?.let { app ->
        val isFav = app.packageName in settings.launcherFavorites
        val isHidden = app.packageName in settings.launcherHiddenApps
        ModalBottomSheet(
            onDismissRequest = { actionMenuApp = null },
            containerColor = cardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(app.label, style = MaterialTheme.typography.titleLarge, color = ink)
                Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = inkSubtle)
                Spacer(modifier = Modifier.height(4.dp))
                SheetActionRow(
                    title = if (isFav) "Remove from Home" else "Pin to Home",
                    subtitle = if (isFav) "Keep in App Drawer only" else "Show in your minimal favorites list",
                    ink = ink,
                    inkMuted = inkMuted,
                ) {
                    onToggleFavorite(app.packageName)
                    actionMenuApp = null
                }
                if (settings.launcherFolders.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(hairline))
                    Text("FOLDERS", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp), color = inkSubtle)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        settings.launcherFolders.forEach { folder ->
                            val inside = app.packageName in folder.packages
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(if (inside) accent.copy(alpha = 0.2f) else Color.Transparent)
                                    .border(1.dp, if (inside) accent else hairline, RoundedCornerShape(100.dp))
                                    .clickable {
                                        onToggleAppInFolder(folder.id, app.packageName)
                                        actionMenuApp = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = if (inside) "✓ ${folder.name}" else "+ ${folder.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (inside) accent else inkMuted,
                                )
                            }
                        }
                    }
                }
                SheetActionRow(
                    title = if (isHidden) "Unhide app" else "Hide from App Drawer",
                    subtitle = if (isHidden) "Restore to alphabetical drawer" else "Accessible via 'Show hidden' in drawer",
                    ink = ink,
                    inkMuted = inkMuted,
                ) {
                    onToggleHidden(app.packageName)
                    actionMenuApp = null
                }
                SheetActionRow(
                    title = "App Info",
                    subtitle = "Storage, permissions & uninstall",
                    ink = ink,
                    inkMuted = inkMuted,
                ) {
                    onOpenAppInfo(app.packageName)
                    actionMenuApp = null
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showFoldersSheet) {
        var newName by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showFoldersSheet = false },
            containerColor = cardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("INLINE FOLDERS", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp), color = inkSubtle)
                Text(
                    "Folders sit beside your Home favorites and expand smoothly inline. Long-press any app to add or remove it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = inkMuted,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New folder name") },
                        placeholder = { Text("e.g. Audio, Transit") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            onCreateFolder(newName)
                            newName = ""
                        },
                    ) { Text("ADD", color = accent) }
                }
                settings.launcherFolders.forEach { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, hairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(folder.name, style = MaterialTheme.typography.bodyMedium, color = ink)
                            Text("${folder.packages.size} app(s)", style = MaterialTheme.typography.labelSmall, color = inkSubtle)
                        }
                        IconButton(onClick = {
                            if (expandedFolderId == folder.id) expandedFolderId = null
                            onDeleteFolder(folder.id)
                        }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Delete folder", tint = inkMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    if (showCornerPicker) {
        ModalBottomSheet(
            onDismissRequest = { showCornerPicker = false },
            containerColor = cardBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("BOTTOM-RIGHT BUTTON", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp), color = inkSubtle)
                SheetActionRow(
                    title = if (settings.launcherCornerAction == "GEMINI") "Gemini  ✓" else "Gemini",
                    subtitle = "Quick launch Google Gemini",
                    ink = ink,
                    inkMuted = inkMuted,
                ) { onSetCornerAction("GEMINI"); showCornerPicker = false }
                SheetActionRow(
                    title = if (settings.launcherCornerAction == "VOICE") "Voice Assistant  ✓" else "Voice Assistant",
                    subtitle = "Open voice command / assistant",
                    ink = ink,
                    inkMuted = inkMuted,
                ) { onSetCornerAction("VOICE"); showCornerPicker = false }
                SheetActionRow(
                    title = if (settings.launcherCornerAction == "AMBIENT") "Ambient / Focus  ✓" else "Ambient / Focus",
                    subtitle = "Open drifting OLED clock & focus timer",
                    ink = ink,
                    inkMuted = inkMuted,
                ) { onSetCornerAction("AMBIENT"); showCornerPicker = false }
                SheetActionRow(
                    title = if (settings.launcherCornerAction == "NONE") "Hidden  ✓" else "Hidden",
                    subtitle = "Keep bottom-right corner completely empty",
                    ink = ink,
                    inkMuted = inkMuted,
                ) { onSetCornerAction("NONE"); showCornerPicker = false }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(hairline))
                Text("OR PICK ANY APP", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp), color = inkSubtle)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(installedApps) { app ->
                        val key = "APP:${app.packageName}"
                        val selected = settings.launcherCornerAction == key
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSetCornerAction(key); showCornerPicker = false }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (app.icon != null) {
                                MonochromeAppIcon(drawable = app.icon, tint = ink, sizeDp = 20)
                            }
                            Text(
                                text = if (selected) "${app.label}  ✓" else app.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selected) accent else ink,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAddFeedDialog) {
        var urlInput by remember { mutableStateOf("") }
        var titleInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFeedDialog = false },
            containerColor = cardBg,
            title = { Text("Add RSS / Atom Feed", color = ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Feed URL") },
                        placeholder = { Text("https://example.com/rss.xml") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (BriefingRssClient.OPTIONAL_SUGGESTIONS.any { s -> settings.launcherRssFeeds.none { it.url == s.url } }) {
                        Text("OPTIONAL QUICK-ADD", style = MaterialTheme.typography.labelSmall, color = inkSubtle)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BriefingRssClient.OPTIONAL_SUGGESTIONS
                                .filter { s -> settings.launcherRssFeeds.none { it.url == s.url } }
                                .forEach { sug ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(100.dp))
                                            .border(1.dp, hairline, RoundedCornerShape(100.dp))
                                            .clickable {
                                                onAddRssFeed(sug.url, sug.title)
                                                showAddFeedDialog = false
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text("+ ${sug.title}", style = MaterialTheme.typography.labelSmall, color = ink)
                                    }
                                }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = urlInput.isNotBlank(),
                    onClick = {
                        onAddRssFeed(urlInput, titleInput)
                        showAddFeedDialog = false
                    },
                ) { Text("Add", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { showAddFeedDialog = false }) { Text("Cancel", color = inkMuted) }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StillHomePage(
    contentAlphaProvider: () -> Float,
    wallpaperStyle: WallpaperStyle,
    homeAlignment: String,
    tiltProvider: () -> Pair<Float, Float>,
    timeText: String,
    dateText: String,
    batteryPct: Int,
    nextAlarmText: String?,
    weatherTemp: String,
    weatherCondition: String,
    nextEvent: CalendarEventInfo?,
    activeMedia: MediaGlanceInfo?,
    showBatteryAlarm: Boolean,
    favoriteApps: List<InstalledApp>,
    folders: List<HomeFolder>,
    expandedFolderId: String?,
    onToggleFolder: (String) -> Unit,
    unreadPackages: Set<String>,
    showMonochromeIcons: Boolean,
    hasBriefingFeeds: Boolean,
    ink: Color,
    inkMuted: Color,
    inkSubtle: Color,
    accent: Color,
    textShadow: Shadow,
    onEmptyTap: (Float, Float) -> Unit,
    onEmptyDoubleTap: () -> Unit,
    onEmptyLongPress: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onOpenApp: (InstalledApp) -> Unit,
    onLongPressApp: (InstalledApp) -> Unit,
    onOpenWeather: () -> Unit,
    onOpenCalendar: (Long?) -> Unit,
    onOpenMediaApp: (String) -> Unit,
    onSearchClick: () -> Unit,
    cornerAction: String,
    installedApps: List<InstalledApp>,
    onCornerClick: () -> Unit,
    onCornerLongClick: () -> Unit,
    onBriefingCueClick: () -> Unit,
) {
    val context = LocalContext.current
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }
    var triggeredDrag by remember { mutableStateOf(false) }

    // Wallpaper-aware negative-space composition (user can override with LEFT / CENTER / RIGHT)
    val effectiveAlign = when (homeAlignment) {
        "LEFT" -> "LEFT"
        "CENTER" -> "CENTER"
        "RIGHT" -> "RIGHT"
        else -> if (wallpaperStyle == WallpaperStyle.SOLAR_CORONA) "CENTER" else "LEFT"
    }
    val headerTopPad = when (wallpaperStyle) {
        WallpaperStyle.SOLAR_CORONA -> 54.dp
        WallpaperStyle.CREST_HORIZON -> 48.dp
        WallpaperStyle.LUMINOUS_RIBBONS -> 38.dp
        WallpaperStyle.PHOENIX_PLUME -> 42.dp
    }
    val favoritesTopPad = when (wallpaperStyle) {
        WallpaperStyle.SOLAR_CORONA -> 210.dp
        WallpaperStyle.CREST_HORIZON -> 92.dp
        WallpaperStyle.LUMINOUS_RIBBONS -> 132.dp
        WallpaperStyle.PHOENIX_PLUME -> 108.dp
    }
    val hAlign = when (effectiveAlign) {
        "CENTER" -> Alignment.CenterHorizontally
        "RIGHT" -> Alignment.End
        else -> Alignment.Start
    }
    val headerBoxAlign = when (effectiveAlign) {
        "CENTER" -> Alignment.TopCenter
        "RIGHT" -> Alignment.TopEnd
        else -> Alignment.TopStart
    }
    val favoritesBoxAlign = when (effectiveAlign) {
        "CENTER" -> Alignment.Center
        "RIGHT" -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }
    val textAlign = when (effectiveAlign) {
        "CENTER" -> TextAlign.Center
        "RIGHT" -> TextAlign.End
        else -> TextAlign.Start
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset -> onEmptyTap(offset.x, offset.y) },
                    onDoubleTap = { onEmptyDoubleTap() },
                    onLongPress = { onEmptyLongPress() },
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        accumulatedDrag = 0f
                        triggeredDrag = false
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (triggeredDrag) return@detectVerticalDragGestures
                        accumulatedDrag += dragAmount
                        if (accumulatedDrag < -72f) {
                            change.consume()
                            triggeredDrag = true
                            onSwipeUp()
                        } else if (accumulatedDrag > 68f) {
                            change.consume()
                            triggeredDrag = true
                            onSwipeDown()
                        }
                    },
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp)
            .graphicsLayer {
                val a = contentAlphaProvider()
                alpha = a
                // Subtle depth settle as Home yields smoothly to Drawer / Briefing
                val s = 0.968f + 0.032f * a
                scaleX = s
                scaleY = s
            },
    ) {
        // Ultra-thin Watch-Face header + customizable At a Glance (subtle floating tilt depth)
        Column(
            modifier = Modifier
                .align(headerBoxAlign)
                .padding(top = headerTopPad)
                .graphicsLayer {
                    val (tx, ty) = tiltProvider()
                    translationX = tx * -12f
                    translationY = ty * -8f
                },
            horizontalAlignment = hAlign,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = timeText.ifBlank { "10:09" },
                style = TextStyle(
                    color = ink,
                    fontSize = 68.sp,
                    fontWeight = FontWeight.Thin,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = (-1.5).sp,
                    shadow = textShadow,
                ),
                textAlign = textAlign,
            )

            // Line 1: Date · Weather · Battery / Alarm
            val line1Parts = buildList {
                if (dateText.isNotBlank()) add(dateText)
                if (weatherTemp.isNotBlank()) {
                    val w = if (weatherCondition.isNotBlank()) "$weatherTemp ${weatherCondition.uppercase()}" else weatherTemp
                    add(w)
                }
                if (showBatteryAlarm) {
                    if (batteryPct in 0..100) add("$batteryPct%")
                    if (!nextAlarmText.isNullOrBlank()) add("⏰ $nextAlarmText")
                }
            }
            Text(
                text = line1Parts.joinToString("  ·  "),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.8.sp,
                    shadow = textShadow,
                ),
                color = inkMuted,
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpenWeather,
                ),
            )

            // Line 2: Next Calendar Event (when enabled & present)
            nextEvent?.let { ev ->
                val is24 = DateFormat.is24HourFormat(context)
                val evTime = if (ev.isAllDay) {
                    "ALL DAY"
                } else {
                    SimpleDateFormat(if (is24) "HH:mm" else "h:mm a", Locale.getDefault()).format(Date(ev.startMs))
                }
                Text(
                    text = "$evTime  ·  ${ev.title}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        letterSpacing = 0.4.sp,
                        shadow = textShadow,
                    ),
                    color = ink.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onOpenCalendar(ev.eventId) },
                        ),
                )
            }

            // Line 3: Now Playing + subtle breathing accent hairline pulse
            activeMedia?.let { media ->
                val mediaLabel = if (media.artist.isNotBlank()) "${media.title}  ·  ${media.artist}" else media.title
                Column(
                    horizontalAlignment = hAlign,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onOpenMediaApp(media.packageName) },
                        ),
                ) {
                    Text(
                        text = mediaLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.8.sp,
                            shadow = textShadow,
                        ),
                        color = accent.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    MediaPulseLine(accent = accent)
                }
            }
        }

        // Minimalist vertical typography favorites with subtle floating counter-parallax
        Column(
            modifier = Modifier
                .align(favoritesBoxAlign)
                .padding(top = favoritesTopPad, bottom = 74.dp)
                .graphicsLayer {
                    val (tx, ty) = tiltProvider()
                    translationX = tx * -8f
                    translationY = ty * -6f
                },
            horizontalAlignment = hAlign,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            favoriteApps.forEach { app ->
                val hasUnread = app.packageName in unreadPackages
                Row(
                    modifier = Modifier
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onOpenApp(app) },
                            onLongClick = { onLongPressApp(app) },
                        )
                        .padding(vertical = 2.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (showMonochromeIcons && app.icon != null) {
                        MonochromeAppIcon(drawable = app.icon, tint = ink, sizeDp = 20)
                    }
                    Text(
                        text = app.label,
                        style = TextStyle(
                            color = ink.copy(alpha = 0.94f),
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Light,
                            fontFamily = FontFamily.SansSerif,
                            letterSpacing = 0.4.sp,
                            shadow = textShadow,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hasUnread) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                    }
                }
            }

            // Minimal inline accordion folders (expand smoothly with subtle hairline rail)
            folders.forEach { folder ->
                val isExpanded = expandedFolderId == folder.id
                val folderApps = remember(folder.packages, installedApps) {
                    val byPkg = installedApps.associateBy { it.packageName }
                    folder.packages.mapNotNull { byPkg[it] }
                }
                val hasUnreadInside = folder.packages.any { it in unreadPackages }
                Column(horizontalAlignment = hAlign) {
                    Row(
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onToggleFolder(folder.id) },
                            )
                            .padding(vertical = 2.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (isExpanded) "−" else "+",
                            style = TextStyle(
                                color = accent.copy(alpha = 0.85f),
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Monospace,
                                shadow = textShadow,
                            ),
                        )
                        Text(
                            text = folder.name,
                            style = TextStyle(
                                color = if (isExpanded) accent else ink.copy(alpha = 0.88f),
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Light,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = 0.6.sp,
                                shadow = textShadow,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (hasUnreadInside && !isExpanded) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            // Subtle vertical accent hairline guide rail
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(((folderApps.size.coerceAtLeast(1)) * 34).dp)
                                    .background(accent.copy(alpha = 0.45f))
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (folderApps.isEmpty()) {
                                    Text(
                                        text = "Long-press any app to add",
                                        style = MaterialTheme.typography.labelSmall.copy(shadow = textShadow),
                                        color = inkSubtle,
                                    )
                                } else {
                                    folderApps.forEach { fApp ->
                                        val fUnread = fApp.packageName in unreadPackages
                                        Row(
                                            modifier = Modifier
                                                .combinedClickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                    onClick = { onOpenApp(fApp) },
                                                    onLongClick = { onLongPressApp(fApp) },
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            if (showMonochromeIcons && fApp.icon != null) {
                                                MonochromeAppIcon(drawable = fApp.icon, tint = ink, sizeDp = 17)
                                            }
                                            Text(
                                                text = fApp.label,
                                                style = TextStyle(
                                                    color = ink.copy(alpha = 0.88f),
                                                    fontSize = 18.sp,
                                                    fontWeight = FontWeight.Light,
                                                    shadow = textShadow,
                                                ),
                                                maxLines = 1,
                                            )
                                            if (fUnread) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(accent)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quiet bottom corner affordances: Search (left) & Gemini (right — Camera removed!)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .border(1.dp, ink.copy(alpha = 0.16f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "Search apps",
                    tint = ink.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
            }

            if (hasBriefingFeeds) {
                Text(
                    text = "← BRIEFING  ·  APPS ↑",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        letterSpacing = 1.6.sp,
                        shadow = textShadow,
                    ),
                    color = inkSubtle.copy(alpha = 0.72f),
                    modifier = Modifier.clickable(onClick = onBriefingCueClick),
                )
            }

            if (cornerAction == "NONE") {
                Spacer(modifier = Modifier.size(42.dp))
            } else {
                val cornerApp = remember(cornerAction, installedApps) {
                    if (cornerAction.startsWith("APP:")) {
                        val pkg = cornerAction.removePrefix("APP:")
                        installedApps.firstOrNull { it.packageName == pkg }
                    } else null
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .border(1.dp, accent.copy(alpha = 0.32f), CircleShape)
                        .combinedClickable(
                            onClick = onCornerClick,
                            onLongClick = onCornerLongClick,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        cornerApp?.icon != null -> {
                            MonochromeAppIcon(drawable = cornerApp.icon, tint = accent, sizeDp = 19)
                        }
                        cornerAction == "VOICE" -> {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = "Voice Assistant",
                                tint = accent.copy(alpha = 0.90f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        cornerAction == "AMBIENT" -> {
                            Icon(
                                imageVector = Icons.Outlined.NightsStay,
                                contentDescription = "Ambient Mode",
                                tint = accent.copy(alpha = 0.90f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = "Open Gemini",
                                tint = accent.copy(alpha = 0.90f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StillAppDrawerOverlay(
    installedApps: List<InstalledApp>,
    frequentApps: List<InstalledApp>,
    favoritePackages: Set<String>,
    hiddenPackages: Set<String>,
    unreadPackages: Set<String>,
    showMonochromeIcons: Boolean,
    autoFocusSearch: Boolean,
    ink: Color,
    inkMuted: Color,
    inkSubtle: Color,
    accent: Color,
    overlayBg: Color,
    hairline: Color,
    onPullProgressChanged: (Float) -> Unit,
    onDismiss: () -> Unit,
    onLaunchApp: (InstalledApp) -> Unit,
    onLongPressApp: (InstalledApp) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var scrubLetter by remember { mutableStateOf<Char?>(null) }
    var scrubberHeightPx by remember { mutableFloatStateOf(1f) }
    val view = LocalView.current

    // Jitter-free 120 Hz pull-down-to-close with continuous glide-down & fade-out:
    // 1. Measures finger movement in PointerEventPass.Initial on the FIXED outer Box so
    //    pointer coordinates are pure screen-space (zero feedback loop with translationY!).
    // 2. Uses GPU-only RenderNode translationY & alpha (zero display-list re-record) and allows
    //    dragging smoothly past the threshold while fading seamlessly to 0 on release.
    // 3. Disables Android 12+ EdgeEffect stretch on the drawer LazyColumn so there is no
    //    tug-of-war between list overscroll and drawer pull.
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val dismissThresholdPx = remember(density) { with(density) { 125.dp.toPx() } }
    val scrubberReservePx = remember(density) { with(density) { 36.dp.toPx() } }
    val headerReservePx = remember(density) { with(density) { 100.dp.toPx() } }
    var containerHeightPx by remember { mutableFloatStateOf(with(density) { 800.dp.toPx() }) }
    val fadeSpanPx = dismissThresholdPx * 2.5f
    val pullRawState = remember { mutableFloatStateOf(0f) }
    val exitFadeState = remember { mutableFloatStateOf(1f) }
    val pullAnim = remember { Animatable(0f) }
    val settleJobHolder = remember { object { var job: Job? = null; var dismissing = false } }
    var triggeredHaptic by remember { mutableStateOf(false) }

    fun updatePullRaw(next: Float) {
        if (settleJobHolder.dismissing) return
        settleJobHolder.job?.cancel()
        settleJobHolder.job = null
        exitFadeState.floatValue = 1f
        val clamped = next.coerceIn(0f, containerHeightPx)
        pullRawState.floatValue = clamped
        val prog = (clamped / (dismissThresholdPx * 1.45f)).coerceIn(0f, 1f)
        onPullProgressChanged(prog)
        if (clamped >= dismissThresholdPx && !triggeredHaptic) {
            triggeredHaptic = true
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else if (clamped < dismissThresholdPx) {
            triggeredHaptic = false
        }
    }

    fun settleOrDismiss(velocityY: Float = 0f) {
        if (settleJobHolder.dismissing) return
        val current = pullRawState.floatValue
        if (current <= 0f) return
        val shouldDismiss = current >= dismissThresholdPx ||
            (current >= dismissThresholdPx * 0.45f && velocityY > 1600f)
        if (shouldDismiss) {
            settleJobHolder.dismissing = true
            settleJobHolder.job?.cancel()
            val startFadeProg = (current / fadeSpanPx).coerceIn(0f, 1f)
            val alreadyInvisible = startFadeProg >= 0.99f
            if (alreadyInvisible) {
                onPullProgressChanged(1f)
                onDismiss()
                return
            }
            // Continue gliding downward past release point while fading smoothly to 0
            val extraMomentum = (velocityY * 0.08f).coerceIn(0f, dismissThresholdPx * 1.4f)
            val targetY = maxOf(current + dismissThresholdPx * 1.45f + extraMomentum, fadeSpanPx * 1.05f)
                .coerceAtMost(containerHeightPx * 1.15f)
            val distance = (targetY - current).coerceAtLeast(1f)
            val durationMs = ((distance / (dismissThresholdPx * 2.2f)) * 210f).toInt().coerceIn(150, 260)
            settleJobHolder.job = scope.launch {
                pullAnim.snapTo(current)
                pullAnim.animateTo(
                    targetValue = targetY,
                    animationSpec = tween(durationMillis = durationMs, easing = LinearOutSlowInEasing),
                ) {
                    pullRawState.floatValue = value
                    val t = ((value - current) / distance).coerceIn(0f, 1f)
                    exitFadeState.floatValue = (1f - t)
                    val homeProg = maxOf(
                        (value / (dismissThresholdPx * 1.45f)).coerceIn(0f, 1f),
                        t,
                    )
                    onPullProgressChanged(homeProg)
                }
                exitFadeState.floatValue = 0f
                onPullProgressChanged(1f)
                onDismiss()
            }
        } else {
            triggeredHaptic = false
            settleJobHolder.job?.cancel()
            settleJobHolder.job = scope.launch {
                pullAnim.snapTo(current)
                pullAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium),
                ) {
                    pullRawState.floatValue = value
                    onPullProgressChanged((value / (dismissThresholdPx * 1.45f)).coerceIn(0f, 1f))
                }
            }
        }
    }

    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) {
            delay(120L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val filtered = remember(installedApps, query, hiddenPackages, showHidden) {
        val q = query.trim().lowercase()
        installedApps.filter { app ->
            val hiddenOk = showHidden || app.packageName !in hiddenPackages
            val queryOk = q.isEmpty() || fuzzyMatches(app.sortKey, q)
            hiddenOk && queryOk
        }
    }

    val groupedRows = remember(filtered, query) {
        if (query.isNotBlank()) {
            filtered.map { DrawerRow.AppItem(it) }
        } else {
            buildList<DrawerRow> {
                var lastLetter: Char? = null
                for (app in filtered) {
                    val letter = app.sectionLetter
                    if (letter != lastLetter) {
                        add(DrawerRow.Header(letter))
                        lastLetter = letter
                    }
                    add(DrawerRow.AppItem(app))
                }
            }
        }
    }

    val letterToIndex = remember(groupedRows, frequentApps, query) {
        val headerOffset = if (query.isEmpty() && frequentApps.isNotEmpty()) 1 else 0
        buildMap {
            groupedRows.forEachIndexed { idx, row ->
                if (row is DrawerRow.Header) put(row.letter, idx + headerOffset)
            }
        }
    }

    // Outer Box stays FIXED so PointerEventPass.Initial always reads raw screen-space coordinates.
    val showScrubber = query.isEmpty()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                containerHeightPx = coords.size.height.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(listState, dismissThresholdPx, showScrubber) {
                val touchSlop = viewConfig.touchSlop
                val velocityTracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (settleJobHolder.dismissing) return@awaitEachGesture
                    if (showScrubber && down.position.x >= size.width - scrubberReservePx) {
                        return@awaitEachGesture
                    }
                    val pointerId = down.id
                    val downX = down.position.x
                    val downY = down.position.y
                    val inHeaderZone = downY < headerReservePx
                    var lastY = downY
                    var axisLocked = false
                    var pullingDrawer = pullRawState.floatValue > 0f
                    if (pullingDrawer) {
                        settleJobHolder.job?.cancel()
                        settleJobHolder.job = null
                    }
                    velocityTracker.resetTracking()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            if (pullingDrawer) {
                                change.consume()
                                settleOrDismiss(velocityTracker.calculateVelocity().y)
                            } else if (pullRawState.floatValue > 0f) {
                                settleOrDismiss(0f)
                            }
                            break
                        }

                        val curY = change.position.y
                        val dy = curY - lastY
                        val totalDx = change.position.x - downX
                        val totalDy = curY - downY
                        lastY = curY
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        if (!pullingDrawer) {
                            if (!axisLocked) {
                                if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy) * 1.15f) {
                                    // Horizontal swipe (e.g. Frequent row) — let child own it.
                                    break
                                }
                                if (abs(totalDy) > touchSlop) {
                                    axisLocked = true
                                }
                            }
                            val atTop = listState.firstVisibleItemIndex == 0 &&
                                listState.firstVisibleItemScrollOffset == 0
                            if (axisLocked && (atTop || inHeaderZone) && dy > 0f) {
                                pullingDrawer = true
                                change.consume()
                                updatePullRaw(pullRawState.floatValue + dy)
                            }
                        } else {
                            val next = pullRawState.floatValue + dy
                            if (next <= 0f) {
                                updatePullRaw(0f)
                                pullingDrawer = false
                            } else {
                                change.consume()
                                updatePullRaw(next)
                            }
                        }
                    }
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val raw = pullRawState.floatValue
                    val fadeProg = (raw / fadeSpanPx).coerceIn(0f, 1f)
                    translationY = raw * 0.92f
                    alpha = ((1f - fadeProg * fadeProg) * exitFadeState.floatValue).coerceIn(0f, 1f)
                }
                .drawBehind {
                    val raw = pullRawState.floatValue
                    val dragProg = (raw / dismissThresholdPx).coerceIn(0f, 1f)
                    val baseAlpha = (overlayBg.alpha * (1f - dragProg * 0.48f)).coerceIn(0.28f, 1f)
                    val glassCol = overlayBg.copy(alpha = baseAlpha)
                    if (raw <= 1f) {
                        drawRect(color = glassCol)
                    } else {
                        // Soft feathered top gradient edge — eliminates the sharp horizontal cut line!
                        val featherRatio = (raw / (dismissThresholdPx * 0.55f)).coerceIn(0f, 1f)
                        val featherTop = 96.dp.toPx() * featherRatio
                        val featherBot = 52.dp.toPx() * featherRatio
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.34f to glassCol.copy(alpha = baseAlpha * 0.22f),
                                0.72f to glassCol.copy(alpha = baseAlpha * 0.72f),
                                1f to glassCol,
                                startY = -featherTop,
                                endY = featherBot,
                            ),
                            topLeft = Offset(0f, -featherTop),
                            size = Size(size.width, featherTop + featherBot),
                        )
                        drawRect(
                            color = glassCol,
                            topLeft = Offset(0f, featherBot - 1f),
                            size = Size(size.width, (size.height - featherBot + 2f).coerceAtLeast(0f)),
                        )
                    }
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Pull handle + search bar (dragging down anywhere in header or list closes smoothly!)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 2.dp)
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(inkMuted.copy(alpha = if (triggeredHaptic) 0.85f else 0.32f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = inkSubtle, modifier = Modifier.size(18.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("Search apps…", color = inkSubtle, fontSize = 16.sp, fontWeight = FontWeight.Light)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.Normal),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = {
                                filtered.firstOrNull()?.let(onLaunchApp)
                            }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }
                    IconButton(
                        onClick = {
                            if (query.isNotEmpty()) query = "" else onDismiss()
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = inkMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(hairline))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                @OptIn(ExperimentalFoundationApi::class)
                CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 24.dp, end = 44.dp, top = 16.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                    // 100% local on-device Frequent strip at top of App Drawer
                    if (query.isEmpty() && frequentApps.isNotEmpty()) {
                        item(key = "frequent_strip") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "FREQUENT",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 1.6.sp,
                                    ),
                                    color = inkSubtle,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    frequentApps.forEach { app ->
                                        val hasUnread = app.packageName in unreadPackages
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(100.dp))
                                                .background(ink.copy(alpha = 0.06f))
                                                .border(
                                                    1.dp,
                                                    if (hasUnread) accent.copy(alpha = 0.55f) else hairline,
                                                    RoundedCornerShape(100.dp),
                                                )
                                                .combinedClickable(
                                                    onClick = { onLaunchApp(app) },
                                                    onLongClick = { onLongPressApp(app) },
                                                )
                                                .padding(horizontal = 13.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (showMonochromeIcons && app.icon != null) {
                                                MonochromeAppIcon(drawable = app.icon, tint = ink, sizeDp = 15)
                                            }
                                            Text(
                                                text = app.label,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Light,
                                                color = ink,
                                                maxLines = 1,
                                            )
                                            if (hasUnread) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(accent)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(
                        items = groupedRows,
                        key = { row ->
                            when (row) {
                                is DrawerRow.Header -> "h_${row.letter}"
                                is DrawerRow.AppItem -> "a_${row.app.packageName}"
                            }
                        },
                    ) { row ->
                        when (row) {
                            is DrawerRow.Header -> {
                                Text(
                                    text = row.letter.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 1.5.sp,
                                    ),
                                    color = accent.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                                )
                            }
                            is DrawerRow.AppItem -> {
                                val app = row.app
                                val isFav = app.packageName in favoritePackages
                                val hasUnread = app.packageName in unreadPackages
                                val isHidden = app.packageName in hiddenPackages
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { onLaunchApp(app) },
                                            onLongClick = { onLongPressApp(app) },
                                        )
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (showMonochromeIcons && app.icon != null) {
                                        MonochromeAppIcon(drawable = app.icon, tint = ink, sizeDp = 22)
                                    }
                                    Text(
                                        text = app.label,
                                        color = if (isHidden) inkSubtle else ink,
                                        fontSize = 18.sp,
                                        fontWeight = if (isFav) FontWeight.Normal else FontWeight.Light,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (hasUnread) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                    } else if (isFav) {
                                        Text("PIN", style = MaterialTheme.typography.labelSmall, color = inkSubtle)
                                    }
                                }
                            }
                        }
                    }

                    if (hiddenPackages.isNotEmpty() && query.isEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (showHidden) "HIDE ${hiddenPackages.size} HIDDEN APPS" else "SHOW ${hiddenPackages.size} HIDDEN APPS",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                                color = inkSubtle,
                                modifier = Modifier
                                    .clickable { showHidden = !showHidden }
                                    .padding(vertical = 10.dp),
                            )
                        }
                    }
                }
                }

                if (query.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight(0.84f)
                            .width(28.dp)
                            .onGloballyPositioned { scrubberHeightPx = it.size.height.toFloat().coerceAtLeast(1f) }
                            .pointerInput(letterToIndex) {
                                detectVerticalDragGestures(
                                    onDragEnd = { scrubLetter = null },
                                    onDragCancel = { scrubLetter = null },
                                    onVerticalDrag = { change, _ ->
                                        change.consume()
                                        val frac = (change.position.y / scrubberHeightPx).coerceIn(0f, 0.999f)
                                        val letter = ALPHA_LETTERS[(frac * ALPHA_LETTERS.size).toInt()]
                                        if (letter != scrubLetter) {
                                            scrubLetter = letter
                                            letterToIndex[letter]?.let { idx ->
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                scope.launch { listState.scrollToItem(idx) }
                                            }
                                        }
                                    },
                                )
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ALPHA_LETTERS.forEach { ch ->
                            val active = ch == scrubLetter
                            val exists = ch in letterToIndex
                            Text(
                                text = ch.toString(),
                                fontSize = if (active) 11.sp else 9.sp,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Light,
                                color = when {
                                    active -> accent
                                    exists -> inkMuted
                                    else -> inkSubtle.copy(alpha = 0.25f)
                                },
                                modifier = Modifier.clickable(enabled = exists) {
                                    letterToIndex[ch]?.let { idx ->
                                        scope.launch { listState.scrollToItem(idx) }
                                    }
                                },
                            )
                        }
                    }
                }

                scrubLetter?.let { ch ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(ink.copy(alpha = 0.12f))
                            .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = ch.toString(), fontSize = 26.sp, fontWeight = FontWeight.Thin, color = ink)
                    }
                }
            }
        }
    }
}

private sealed interface DrawerRow {
    data class Header(val letter: Char) : DrawerRow
    data class AppItem(val app: InstalledApp) : DrawerRow
}

@Composable
private fun StillBriefingPage(
    dateText: String,
    batteryPct: Int,
    nextAlarmText: String?,
    feeds: List<RssFeedSource>,
    articles: List<BriefingArticle>,
    isRefreshing: Boolean,
    errorText: String?,
    ink: Color,
    inkMuted: Color,
    inkSubtle: Color,
    accent: Color,
    overlayBg: Color,
    cardBg: Color,
    hairline: Color,
    onAddFeedClick: () -> Unit,
    onQuickAddSuggestion: (RssFeedSource) -> Unit,
    onRemoveFeed: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenArticle: (String) -> Unit,
    onOpenDiscover: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(overlayBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "BRIEFING",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.4.sp),
                    color = inkSubtle,
                )
                val statusLine = buildList {
                    if (dateText.isNotBlank()) add(dateText)
                    if (batteryPct in 0..100) add("$batteryPct%")
                    if (!nextAlarmText.isNullOrBlank()) add("ALARM $nextAlarmText")
                }.joinToString("  ·  ")
                Text(statusLine, style = MaterialTheme.typography.bodySmall, color = inkMuted)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (feeds.isNotEmpty()) {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh feeds", tint = ink, modifier = Modifier.size(19.dp))
                    }
                }
                IconButton(onClick = onAddFeedClick) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add RSS feed", tint = ink, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (isRefreshing) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = accent,
                trackColor = hairline,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(cardBg.copy(alpha = 0.68f))
                .border(1.dp, hairline, RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenDiscover)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Google Discover", style = MaterialTheme.typography.bodyMedium, color = ink)
                Text("Open your Google news feed directly", style = MaterialTheme.typography.labelSmall, color = inkSubtle)
            }
            Icon(Icons.Outlined.ArrowOutward, contentDescription = "Open Discover", tint = inkMuted, modifier = Modifier.size(18.dp))
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (feeds.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                feeds.forEach { feed ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .border(1.dp, hairline, RoundedCornerShape(100.dp))
                            .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(feed.title, style = MaterialTheme.typography.labelSmall, color = inkMuted)
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Remove ${feed.title}",
                            tint = inkSubtle,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onRemoveFeed(feed.url) },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        errorText?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = accent)
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (feeds.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "A quiet space for what you choose to read.",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Light),
                    color = ink,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "No feeds yet. Tap + to paste any RSS or Atom URL, or opt in to a clean starter source below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = inkMuted,
                )
                Spacer(modifier = Modifier.height(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BriefingRssClient.OPTIONAL_SUGGESTIONS.forEach { sug ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, hairline, RoundedCornerShape(12.dp))
                                .clickable { onQuickAddSuggestion(sug) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(sug.title, style = MaterialTheme.typography.bodyMedium, color = ink)
                            Text("+ ADD", style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                items(articles) { article ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, hairline, RoundedCornerShape(14.dp))
                            .clickable { onOpenArticle(article.link) }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val meta = buildList {
                            add(article.sourceTitle.uppercase(Locale.getDefault()))
                            val rel = BriefingRssClient.relativeTimeLabel(article.publishedMs)
                            if (rel.isNotEmpty()) add(rel)
                        }.joinToString("  ·  ")
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = inkSubtle)
                        Text(
                            text = article.title,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Light),
                            color = ink,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (article.summary.isNotBlank()) {
                            Text(
                                text = article.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = inkMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaPulseLine(accent: Color) {
    val pulseTransition = rememberInfiniteTransition(label = "media_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
        label = "pulse_alpha",
    )
    Box(
        modifier = Modifier
            .width(68.dp)
            .height(1.dp)
            .background(accent.copy(alpha = pulseAlpha))
    )
}

@Composable
private fun SheetActionRow(
    title: String,
    subtitle: String,
    ink: Color,
    inkMuted: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = ink)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = inkMuted)
    }
}

@Composable
private fun SheetToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    ink: Color,
    inkMuted: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = inkMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MonochromeAppIcon(drawable: Drawable, tint: Color, sizeDp: Int) {
    val bmp = remember(drawable) {
        runCatching { drawable.toBitmap(width = 72, height = 72).asImageBitmap() }.getOrNull()
    }
    if (bmp != null) {
        val grayscale = remember {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        }
        Image(
            bitmap = bmp,
            contentDescription = null,
            colorFilter = grayscale,
            alpha = 0.82f,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .border(1.dp, tint.copy(alpha = 0.35f), CircleShape)
        )
    }
}

private fun fuzzyMatches(target: String, query: String): Boolean {
    if (target.contains(query)) return true
    var qi = 0
    for (ch in target) {
        if (ch == query[qi]) {
            qi++
            if (qi == query.length) return true
        }
    }
    return false
}
