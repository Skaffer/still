package com.still.theme.platform

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Environment
import android.provider.MediaStore
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.engine.wallpaper.OffscreenWallpaperRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object WatchSyncManager {
    private const val DEFAULT_DIM = 0.24f

    suspend fun exportWatchPng(
        context: Context,
        wallpaperSpec: WallpaperSpec,
        dayPhase: Float = 0.5f,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val size = 1024
            val rendered = OffscreenWallpaperRenderer.renderToBitmap(wallpaperSpec, size, size, dayPhase)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(Color.BLACK)

            val clip = Path().apply { addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawBitmap(rendered, 0f, 0f, null)
            rendered.recycle()

            val dimAlpha = (DEFAULT_DIM * 255f).toInt()
            if (dimAlpha > 0) {
                canvas.drawPaint(Paint().apply { color = Color.argb(dimAlpha, 0, 0, 0) })
            }
            canvas.restore()

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "still_watch_${wallpaperSpec.style.name.lowercase()}_${wallpaperSpec.seed}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Dawnward Watch")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create MediaStore image")
            resolver.openOutputStream(uri)?.use { stream ->
                out.compress(Bitmap.CompressFormat.PNG, 100, stream)
            } ?: error("Could not write PNG")
            out.recycle()

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            Unit
        }
    }
}
