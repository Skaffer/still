package com.still.theme.platform

import android.app.PendingIntent
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.still.theme.MainActivity
import com.still.theme.R
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WallpaperTarget
import com.still.theme.core.storage.StillPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.random.Random

object StillWidgetUpdater {

    fun refreshAll(context: Context, specOverride: WallpaperSpec? = null) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            val spec = specOverride ?: StillPreferences(context.applicationContext).snapshot.first().activeLiveWallpaper
            applyToClockWidgets(context.applicationContext, spec)
            applyToShuffleWidgets(context.applicationContext, spec)
        }
    }

    fun applyToClockWidgets(context: Context, spec: WallpaperSpec) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, StillClockWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val palette = MinimalPalettes.byId(spec.paletteId)
        val bgRes = if (palette.isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        val ink = Color.parseColor(if (palette.isDark) "#F2EFE9" else "#161614")
        val muted = Color.parseColor(if (palette.isDark) "#ABA79E" else "#5E5B54")
        val accent = (0xFF000000L or palette.accentHex).toInt()

        val openPending = PendingIntent.getActivity(
            context,
            2001,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        ids.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_still_clock).apply {
                setInt(R.id.widget_clock_root, "setBackgroundResource", bgRes)
                setTextColor(R.id.widget_clock_time, ink)
                setTextColor(R.id.widget_clock_date, muted)
                setTextColor(R.id.widget_clock_style, accent)
                setTextViewText(R.id.widget_clock_style, "  ·  ${spec.style.displayName.uppercase()}")
                setOnClickPendingIntent(R.id.widget_clock_root, openPending)
            }
            manager.updateAppWidget(widgetId, views)
        }
    }

    fun applyToShuffleWidgets(context: Context, spec: WallpaperSpec) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, StillShuffleWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val palette = MinimalPalettes.byId(spec.paletteId)
        val bgRes = if (palette.isDark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
        val ink = Color.parseColor(if (palette.isDark) "#F2EFE9" else "#161614")
        val muted = Color.parseColor(if (palette.isDark) "#ABA79E" else "#5E5B54")

        val openPending = PendingIntent.getActivity(
            context,
            2002,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val shufflePending = PendingIntent.getBroadcast(
            context,
            2003,
            Intent(context, StillShuffleWidgetProvider::class.java).apply {
                action = StillShuffleWidgetProvider.ACTION_SHUFFLE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        ids.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_still_shuffle).apply {
                setInt(R.id.widget_shuffle_root, "setBackgroundResource", bgRes)
                setTextColor(R.id.widget_shuffle_title, ink)
                setTextColor(R.id.widget_shuffle_sub, muted)
                setTextViewText(R.id.widget_shuffle_title, spec.style.displayName)
                setTextViewText(R.id.widget_shuffle_sub, "${palette.name.uppercase()} · #${spec.seed}")
                setInt(R.id.widget_shuffle_btn, "setColorFilter", ink)
                setOnClickPendingIntent(R.id.widget_shuffle_open, openPending)
                setOnClickPendingIntent(R.id.widget_shuffle_btn, shufflePending)
            }
            manager.updateAppWidget(widgetId, views)
        }
    }
}

class StillClockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        StillWidgetUpdater.refreshAll(context)
    }
}

class StillShuffleWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        StillWidgetUpdater.refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_SHUFFLE) {
            val pending = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val prefs = StillPreferences(context.applicationContext)
                    val snap = prefs.snapshot.first()
                    val nextSeed = Random.nextInt(100, 99999)
                    val updated = snap.activeLiveWallpaper.copy(seed = nextSeed)
                    prefs.setActiveLiveWallpaper(updated)

                    val wm = WallpaperManager.getInstance(context.applicationContext)
                    val isStillLive = wm.wallpaperInfo?.packageName == context.packageName
                    if (!isStillLive) {
                        val phase = StillLiveWallpaperService.computeEffectiveDayPhase(snap.refreshSchedule, snap.dayPhase)
                        WallpaperApplier.applyStatic(context.applicationContext, updated, WallpaperTarget.BOTH, phase)
                    }
                    StillWidgetUpdater.applyToClockWidgets(context.applicationContext, updated)
                    StillWidgetUpdater.applyToShuffleWidgets(context.applicationContext, updated)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_SHUFFLE = "com.sonnenwind.dawnward.ACTION_WIDGET_SHUFFLE"
    }
}
