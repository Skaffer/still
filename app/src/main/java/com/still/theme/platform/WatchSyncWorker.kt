package com.still.theme.platform

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.still.theme.core.storage.StillPreferences
import kotlinx.coroutines.flow.first

/**
 * Background worker pushing the latest saved Dawnward wallpaper & watch settings to the watch.
 */
class WatchSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = StillPreferences(applicationContext)
        val snap = prefs.snapshot.first()
        val phase = StillLiveWallpaperService.computeEffectiveDayPhase(snap.refreshSchedule, snap.dayPhase)
        val res = WatchPushClient.pushActiveWatchFace(
            context = applicationContext,
            spec = snap.activeLiveWallpaper,
            dayPhase = phase,
            clockStyle = snap.watchClockStyle,
            showSeconds = snap.watchShowSeconds,
            bgDim = snap.watchBgDim,
        )
        return if (res.isSuccess) Result.success() else Result.success()
    }

    companion object {
        private const val WORK_NAME = "dawnward_watch_push_sync"

        fun enqueueNow(context: Context) {
            val req = OneTimeWorkRequestBuilder<WatchSyncWorker>().build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, req)
        }
    }
}
