package com.still.theme.platform

import android.app.WallpaperManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.still.theme.core.model.RefreshSchedule
import com.still.theme.core.model.WallpaperTarget
import com.still.theme.core.storage.StillPreferences
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class DailyRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = StillPreferences(applicationContext)
        val snap = prefs.snapshot.first()
        if (snap.refreshSchedule == RefreshSchedule.OFF) return Result.success()

        var spec = snap.activeLiveWallpaper
        if (snap.refreshSchedule == RefreshSchedule.DAILY_SEED || snap.refreshSchedule == RefreshSchedule.BOTH) {
            val nextSeed = (spec.seed * 31 + 17) and 0x7FFF
            spec = spec.copy(seed = nextSeed.coerceAtLeast(1))
            prefs.setActiveLiveWallpaper(spec)
        }

        val dayPhase = StillLiveWallpaperService.computeEffectiveDayPhase(snap.refreshSchedule, snap.dayPhase)
        prefs.setDayPhase(dayPhase)

        // If the user is NOT using StillLiveWallpaperService, re-apply static wallpaper cleanly.
        val wm = WallpaperManager.getInstance(applicationContext)
        val liveInfo = wm.wallpaperInfo
        val isStillLive = liveInfo?.packageName == applicationContext.packageName
        if (!isStillLive) {
            WallpaperApplier.applyStatic(applicationContext, spec, WallpaperTarget.BOTH, dayPhase)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "still_daily_wallpaper_refresh"

        fun syncSchedule(context: Context, schedule: RefreshSchedule) {
            val wm = WorkManager.getInstance(context)
            if (schedule == RefreshSchedule.OFF) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val intervalHours = when (schedule) {
                RefreshSchedule.DAILY_SEED -> 24L
                RefreshSchedule.TIME_OF_DAY, RefreshSchedule.BOTH -> 3L
                RefreshSchedule.OFF -> return
            }
            val req = PeriodicWorkRequestBuilder<DailyRefreshWorker>(intervalHours, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
