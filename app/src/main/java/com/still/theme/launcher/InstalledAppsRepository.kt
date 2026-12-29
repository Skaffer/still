package com.still.theme.launcher

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Loads launchable apps via Android's Play-Store-friendly `<queries>` MAIN/LAUNCHER intent filter,
 * monitors install/uninstall changes, and provides calm system-action launchers.
 */
object InstalledAppsRepository {
    private val _apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val apps: StateFlow<List<InstalledApp>> = _apps.asStateFlow()

    @Volatile
    private var receiverRegistered = false

    @Volatile
    private var lastPackageSequence = -1

    private var launcherCallback: LauncherApps.Callback? = null
    private var packageReceiver: BroadcastReceiver? = null

    suspend fun refresh(context: Context): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        lastPackageSequence = runCatching { pm.getChangedPackages(0)?.sequenceNumber ?: lastPackageSequence }
            .getOrDefault(lastPackageSequence)
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val list = resolved.mapNotNull { info ->
            val ai = info.activityInfo ?: return@mapNotNull null
            val pkg = ai.packageName ?: return@mapNotNull null
            val label = runCatching { info.loadLabel(pm).toString().trim() }.getOrDefault(pkg)
                .ifBlank { pkg }
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()
            InstalledApp(
                packageName = pkg,
                activityName = ai.name,
                label = label,
                icon = icon,
            )
        }
            .distinctBy { "${it.packageName}/${it.activityName}" }
            .sortedWith(compareBy<InstalledApp> { it.sectionLetter == '#' }.thenBy { it.sortKey })

        _apps.value = list
        list
    }

    /**
     * O(1) check using PackageManager.getChangedPackages — refreshes only when an app was
     * actually installed, removed, or updated since the last scan.
     */
    suspend fun refreshIfChanged(context: Context) {
        if (_apps.value.isEmpty()) {
            refresh(context)
            return
        }
        val prevSeq = lastPackageSequence
        val changed = runCatching {
            context.packageManager.getChangedPackages(if (prevSeq >= 0) prevSeq else 0)
        }.getOrNull()
        if (changed != null && (prevSeq < 0 || changed.sequenceNumber != prevSeq || changed.packageNames.isNotEmpty())) {
            lastPackageSequence = changed.sequenceNumber
            refresh(context)
        }
    }

    fun registerPackageObserver(context: Context, onChanged: () -> Unit) {
        if (receiverRegistered) return
        val appCtx = context.applicationContext

        // Primary: official LauncherApps.Callback (most reliable on Android 13–17 for Play Store installs)
        val launcherApps = appCtx.getSystemService(LauncherApps::class.java)
        if (launcherApps != null) {
            val cb = object : LauncherApps.Callback() {
                override fun onPackageRemoved(packageName: String?, user: UserHandle?) = onChanged()
                override fun onPackageAdded(packageName: String?, user: UserHandle?) = onChanged()
                override fun onPackageChanged(packageName: String?, user: UserHandle?) = onChanged()
                override fun onPackagesAvailable(
                    packageNames: Array<out String>?,
                    user: UserHandle?,
                    replacing: Boolean,
                ) = onChanged()
                override fun onPackagesUnavailable(
                    packageNames: Array<out String>?,
                    user: UserHandle?,
                    replacing: Boolean,
                ) = onChanged()
            }
            runCatching {
                launcherApps.registerCallback(cb, Handler(Looper.getMainLooper()))
                launcherCallback = cb
            }
        }

        // Backup: system package broadcast receiver (RECEIVER_EXPORTED so system_server broadcasts arrive)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                onChanged()
            }
        }
        runCatching {
            ContextCompat.registerReceiver(appCtx, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            packageReceiver = receiver
        }
        receiverRegistered = (launcherCallback != null || packageReceiver != null)
    }

    /**
     * Picks up to 6 sensible starter favorites from what's actually installed on this phone
     * (never hardcodes missing packages).
     */
    fun suggestStarterFavorites(installed: List<InstalledApp>): List<String> {
        val preferred = listOf(
            "com.google.android.dialer",
            "com.google.android.apps.messaging",
            "com.google.android.GoogleCamera",
            "com.android.chrome",
            "com.google.android.gm",
            "com.google.android.apps.maps",
            "com.spotify.music",
            "com.whatsapp",
        )
        val byPkg = installed.map { it.packageName }.toSet()
        val picked = preferred.filter { it in byPkg }.toMutableList()
        if (picked.size < 5) {
            for (app in installed) {
                if (app.packageName !in picked && app.packageName != "com.sonnenwind.dawnward") {
                    picked += app.packageName
                }
                if (picked.size >= 5) break
            }
        }
        return picked.take(6)
    }

    fun launchApp(context: Context, app: InstalledApp): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(app.packageName, app.activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        context.startActivity(intent)
        true
    }.getOrElse {
        runCatching {
            val fallback = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return false
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallback)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(context: Context, packageName: String) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openCamera(context: Context) {
        val opened = runCatching {
            val camIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(camIntent)
            true
        }.getOrDefault(false)
        if (!opened) {
            val fallback = _apps.value.firstOrNull {
                it.packageName.contains("camera", ignoreCase = true) ||
                    it.label.equals("Camera", ignoreCase = true)
            }
            if (fallback != null) launchApp(context, fallback)
        }
    }

    /**
     * Opens Google Gemini directly, falling back gracefully to Voice Assistant / Google app.
     */
    fun openGemini(context: Context): Boolean {
        val candidates = listOf(
            context.packageManager.getLaunchIntentForPackage("com.google.android.apps.bard"),
            Intent(Intent.ACTION_VOICE_COMMAND),
            Intent("android.intent.action.ASSIST"),
            context.packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox"),
        ).filterNotNull()
        for (intent in candidates) {
            val ok = runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    fun openCalendar(context: Context, eventId: Long? = null) {
        val opened = if (eventId != null && eventId > 0L) {
            runCatching {
                val uri = android.content.ContentUris.withAppendedId(
                    android.provider.CalendarContract.Events.CONTENT_URI,
                    eventId,
                )
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        } else false
        if (!opened) {
            runCatching {
                val uri = android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    fun openPackage(context: Context, packageName: String) {
        if (packageName.isBlank()) return
        runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openWeatherSearch(context: Context, cityLabel: String) {
        val q = if (cityLabel.isNotBlank()) "weather $cityLabel" else "weather"
        openExternalUrl(context, "https://www.google.com/search?q=${java.net.URLEncoder.encode(q, "UTF-8")}")
    }

    /**
     * Opens Google Voice Search / Assistant directly.
     */
    fun openVoiceAssistant(context: Context): Boolean {
        val candidates = listOf(
            Intent(Intent.ACTION_VOICE_COMMAND),
            Intent("android.intent.action.VOICE_ASSIST"),
            Intent("android.intent.action.ASSIST"),
        )
        for (intent in candidates) {
            val ok = runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return openGemini(context)
    }

    /**
     * Jumps cleanly into the real Google App Discover feed.
     * NOTE: Uses explicit CATEGORY_LAUNCHER launch intent instead of bare ACTION_MAIN
     * (which on newer Pixels resolves to Gemini settings!).
     */
    fun openGoogleDiscover(context: Context): Boolean {
        val pkg = "com.google.android.googlequicksearchbox"
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        val candidates = buildList {
            // 1. Standard Google app launcher activity (opens Home / Discover tab directly)
            if (launch != null) add(launch)
            // 2. Explicit googleapp://discover deep link fallback
            add(Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://discover")).setPackage(pkg))
            // 3. Google News in browser fallback
            add(Intent(Intent.ACTION_VIEW, Uri.parse("https://news.google.com")))
        }
        for (intent in candidates) {
            val ok = runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    fun expandNotificationShade(context: Context) {
        runCatching {
            val sbService = context.getSystemService("statusbar") ?: return
            val sbManager = Class.forName("android.app.StatusBarManager")
            val expand = sbManager.getMethod("expandNotificationsPanel")
            expand.invoke(sbService)
        }
    }

    fun isDefaultHome(context: Context): Boolean {
        val rm = context.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
            return rm.isRoleHeld(RoleManager.ROLE_HOME)
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val res = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return res?.activityInfo?.packageName == context.packageName
    }

    fun openDefaultHomeSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openExternalUrl(context: Context, url: String) {
        runCatching {
            val clean = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(clean)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
