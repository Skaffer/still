package com.still.theme.launcher

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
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

        applyPackNow(context.applicationContext, prefs, pack, cfg.syncAudioHaptics)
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
        syncAudioHaptics: Boolean,
    ) {
        prefs.setActiveLiveWallpaper(pack.wallpaper)
        prefs.setLastSavedWallpaper(pack.wallpaper)
        prefs.setActivePack(pack)
        StillWidgetUpdater.refreshAll(context, pack.wallpaper)

        if (syncAudioHaptics) {
            prefs.setGlobalNotificationHaptic(pack.haptic)
            if (Settings.System.canWrite(context)) {
                runCatching {
                    SoundApplier.generateAndApply(
                        context = context,
                        soundSpec = pack.notification,
                        displayName = "${pack.name} Notification",
                        hapticSpec = pack.haptic,
                        embedHaptics = true,
                    )
                }
            }
        }
    }

    fun syncSchedule(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val req = PeriodicWorkRequestBuilder<CircadianWorker>(15L, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
    }
}

class CircadianWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        CircadianManager.applyIfNeeded(applicationContext, force = false)
        return Result.success()
    }
}
