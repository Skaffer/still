package com.still.theme.launcher

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.still.theme.core.model.ThemePack
import com.still.theme.core.storage.StillDatabase
import com.still.theme.core.storage.StillPreferences
import com.still.theme.platform.SoundApplier
import com.still.theme.platform.StillWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Circadian Still — calm automatic mood & pack switching across Morning, Day, Night, and Focus/DND.
 * Switches Live Wallpaper, Home ink/glass tint, and widgets immediately — plus optional notification
 * sound & haptic syncing when WRITE_SETTINGS is granted.
 */
object CircadianManager {
    private const val WORK_NAME = "still_circadian_sync"

    fun resolveActiveSlot(
        hourOfDay: Int,
        isDndActive: Boolean,
        config: CircadianConfig,
    ): CircadianSlot {
        if (isDndActive && !config.focusPackId.isNullOrBlank()) {
            return CircadianSlot.FOCUS
        }
        val m = config.morningHour.coerceIn(0, 23)
        val d = config.dayHour.coerceIn(0, 23)
        val n = config.nightHour.coerceIn(0, 23)
        val h = hourOfDay.coerceIn(0, 23)
        return when {
            m < d && d < n -> when {
                h in m until d -> CircadianSlot.MORNING
                h in d until n -> CircadianSlot.DAY
                else -> CircadianSlot.NIGHT
            }
            else -> {
                // Fallback for unconventional hour order: pick most recent passed boundary
                val candidates = listOf(
                    CircadianSlot.MORNING to m,
                    CircadianSlot.DAY to d,
                    CircadianSlot.NIGHT to n,
                )
                candidates.minByOrNull { (_, start) -> (h - start + 24) % 24 }?.first
                    ?: CircadianSlot.DAY
            }
        }
    }

    fun isDndActive(context: Context): Boolean = runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        val filter = nm.currentInterruptionFilter
        filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }.getOrDefault(false)

    fun currentHourOfDay(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    /**
     * Checks the current time & DND state and applies the assigned pack if the active slot changed.
     * Returns the newly applied [CircadianSlot] (or null if unchanged / no pack assigned).
     */
    suspend fun applyIfNeeded(
        context: Context,
        force: Boolean = false,
        overrideSlot: CircadianSlot? = null,
    ): CircadianSlot? = withContext(Dispatchers.IO) {
        val prefs = StillPreferences(context.applicationContext)
        val snap = prefs.snapshot.first()
        val cfg = snap.circadianConfig
        if (!force && !cfg.enabled) return@withContext null

        val targetSlot = overrideSlot ?: resolveActiveSlot(
            hourOfDay = currentHourOfDay(),
            isDndActive = isDndActive(context),
            config = cfg,
        )
        val packId = cfg.packIdFor(targetSlot) ?: return@withContext null

        if (!force && cfg.lastAppliedSlotName == targetSlot.name && cfg.lastAppliedPackId == packId) {
            return@withContext null
        }

        val savedEntities = StillDatabase.get(context.applicationContext).themePackDao().observeAll().first()
        val pack = savedEntities.firstOrNull { it.id == packId }?.toModel() ?: return@withContext null

        applyPackNow(context.applicationContext, prefs, pack, targetSlot, cfg.syncAudioHaptics)
        prefs.setCircadianConfig(
            cfg.copy(
                lastAppliedSlotName = targetSlot.name,
                lastAppliedPackId = pack.id,
            )
        )
        targetSlot
    }

    private suspend fun applyPackNow(
        context: Context,
        prefs: StillPreferences,
        pack: ThemePack,
        slot: CircadianSlot,
        syncAudioHaptics: Boolean,
    ) {
        prefs.setActiveLiveWallpaper(pack.wallpaper)
        prefs.setLastSavedWallpaper(pack.wallpaper)
        prefs.setActivePack(pack)
        StillWidgetUpdater.refreshAll(context, pack.wallpaper)

        if (prefs.snapshot.first().watchAutoSync) {
            com.still.theme.platform.WatchSyncWorker.enqueueNow(context)
        }

        if (syncAudioHaptics) {
            val snap = prefs.snapshot.first()
            val hapticMode = snap.syncedHapticMode
            val audio = com.still.theme.engine.sound.AcousticSynthEngine.generate(
                pack.notification,
                timeWarmthOffset = slot.soundWarmthOffset,
            )
            if (hapticMode != com.still.theme.core.model.SyncedHapticMode.OFF) {
                val syncedSpec = com.still.theme.engine.haptics.HapticPatternSynthesizer.fromAudioOnsets(
                    onsets = audio.onsets,
                    intensity = hapticMode.intensity,
                    crispness = hapticMode.crispness,
                )
                prefs.setGlobalNotificationHaptic(syncedSpec)
            }
            if (Settings.System.canWrite(context)) {
                runCatching {
                    SoundApplier.generateAndApply(
                        context = context,
                        soundSpec = pack.notification,
                        displayName = "${pack.name} ${slot.displayName} Notification",
                        hapticSpec = pack.haptic,
                        embedHaptics = hapticMode != com.still.theme.core.model.SyncedHapticMode.OFF,
                        syncedHapticMode = hapticMode,
                        timeWarmthOffset = slot.soundWarmthOffset,
                    )
                }
            }
        }
    }

    /**
     * Computes milliseconds from `now` until the next Circadian slot boundary (Morning / Day / Night).
     * Always returns at least 60 seconds so WorkManager never tight-loops on exact boundary timestamps.
     */
    fun millisUntilNextBoundary(now: Calendar, config: CircadianConfig): Long {
        val boundaries = listOf(
            config.morningHour.coerceIn(0, 23),
            config.dayHour.coerceIn(0, 23),
            config.nightHour.coerceIn(0, 23),
        ).distinct().sorted()

        val nowMs = now.timeInMillis
        var bestDelay = Long.MAX_VALUE
        for (hour in boundaries) {
            val cand = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 5)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMs + 10_000L) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            val diff = cand.timeInMillis - nowMs
            if (diff in 1L until bestDelay) {
                bestDelay = diff
            }
        }
        return if (bestDelay == Long.MAX_VALUE) TimeUnit.HOURS.toMillis(6L) else bestDelay.coerceAtLeast(60_000L)
    }

    fun syncSchedule(context: Context, enabled: Boolean, configOverride: CircadianConfig? = null) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val cfg = configOverride ?: CircadianConfig()
        val delayMs = millisUntilNextBoundary(Calendar.getInstance(), cfg)
        val req = OneTimeWorkRequestBuilder<CircadianWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }
}

class CircadianWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        CircadianManager.applyIfNeeded(applicationContext, force = false)
        val cfg = StillPreferences(applicationContext).snapshot.first().circadianConfig
        CircadianManager.syncSchedule(applicationContext, enabled = cfg.enabled, configOverride = cfg)
        return Result.success()
    }
}
