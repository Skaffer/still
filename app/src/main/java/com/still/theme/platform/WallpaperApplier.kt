package com.still.theme.platform

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WallpaperTarget
import com.still.theme.core.storage.StillPreferences
import com.still.theme.engine.wallpaper.OffscreenWallpaperRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object WallpaperApplier {

    suspend fun applyStatic(
        context: Context,
        spec: WallpaperSpec,
        target: WallpaperTarget,
        dayPhase: Float = 0.5f,
    ): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val dm = context.resources.displayMetrics
            val width = dm.widthPixels.coerceAtLeast(720)
            val height = dm.heightPixels.coerceAtLeast(1280)
            val bitmap = OffscreenWallpaperRenderer.renderToBitmap(spec, width, height, dayPhase)
            try {
                val wm = WallpaperManager.getInstance(context)
                val flags = when (target) {
                    WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                    WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                    WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                }
                wm.setBitmap(bitmap, null, true, flags)
                Unit
            } finally {
                bitmap.recycle()
            }
        }
    }

    suspend fun applyLive(context: Context, spec: WallpaperSpec): Result<Unit> = runCatching {
        StillPreferences(context).setActiveLiveWallpaper(spec)
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(context, StillLiveWallpaperService::class.java),
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
