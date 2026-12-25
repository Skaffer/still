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
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WatchFaceSpec
import com.still.theme.engine.wallpaper.OffscreenWallpaperRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream

@Serializable
private data class WatchSyncPayload(
    val clockStyle: String,
    val showBackgroundArt: Boolean,
    val backgroundDim: Float,
    val showSeconds: Boolean,
    val accentArgb: Int,
    val isDarkBg: Boolean,
    val updatedAt: Long,
)

object WatchSyncManager {
    private const val PATH_WATCH_FACE = "/still/watch_face"
    private const val KEY_CONFIG_JSON = "config_json"
    private const val KEY_BG_ASSET = "bg_png"
    private val json = Json { encodeDefaults = true }

    suspend fun syncToWatch(
        context: Context,
        wallpaperSpec: WallpaperSpec,
        watchSpec: WatchFaceSpec,
        dayPhase: Float = 0.5f,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val palette = MinimalPalettes.byId(wallpaperSpec.paletteId)
            val accentColor = (0xFF000000L or palette.accentHex).toInt()
            val payload = WatchSyncPayload(
                clockStyle = watchSpec.clockStyle.name,
                showBackgroundArt = watchSpec.showBackgroundArt,
                backgroundDim = watchSpec.backgroundDim,
                showSeconds = watchSpec.showSeconds,
                accentArgb = accentColor,
                isDarkBg = palette.isDark,
                updatedAt = System.currentTimeMillis(),
            )

            val putReq = PutDataMapRequest.create(PATH_WATCH_FACE).apply {
                dataMap.putString(KEY_CONFIG_JSON, json.encodeToString(payload))
                if (watchSpec.showBackgroundArt) {
                    val bmp = OffscreenWallpaperRenderer.renderToBitmap(wallpaperSpec, 450, 450, dayPhase)
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
                    bmp.recycle()
                    dataMap.putAsset(KEY_BG_ASSET, Asset.createFromBytes(baos.toByteArray()))
                }
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context).putDataItem(putReq).await()

            val nodeCount = runCatching {
                Wearable.getNodeClient(context).connectedNodes.await().size
            }.getOrDefault(0)
            if (nodeCount > 0) "Synced to Pixel Watch ($nodeCount connected)"
            else "Queued for Pixel Watch (open watch when nearby)"
        }
    }

    suspend fun exportWatchPng(
        context: Context,
        wallpaperSpec: WallpaperSpec,
        watchSpec: WatchFaceSpec,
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

            val dimAlpha = (watchSpec.backgroundDim.coerceIn(0f, 0.85f) * 255f).toInt()
            if (dimAlpha > 0) {
                canvas.drawPaint(Paint().apply { color = Color.argb(dimAlpha, 0, 0, 0) })
            }
            canvas.restore()

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "still_watch_${wallpaperSpec.style.name.lowercase()}_${wallpaperSpec.seed}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Still Watch")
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
