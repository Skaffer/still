package com.still.theme.engine.wallpaper

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperSpec
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Serialized in-memory LRU cache of low-resolution GLSL shader thumbnails rendered via
 * [OffscreenWallpaperRenderer]. Ensures zero EGL14 contention and zero GPU cost while scrolling.
 */
object WallpaperThumbnailCache {
    private const val MAX_CACHE_BYTES = 16 * 1024 * 1024 // ~16 MB (~64-90 phone-ratio thumbs)
    private val renderDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "DawnwardThumbRenderer").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private fun keyFor(
        spec: WallpaperSpec,
        dayPhase: Float,
        width: Int,
        height: Int,
    ): String {
        val phaseBucket = (dayPhase.coerceIn(0f, 1f) * 20f).roundToInt()
        return buildString {
            append(spec.style.name).append('|')
            append(spec.paletteId).append('|')
            append((spec.accentShift * 20f).roundToInt()).append('|')
            append((spec.scale * 20f).roundToInt()).append('|')
            append((spec.complexity * 20f).roundToInt()).append('|')
            append((spec.softness * 20f).roundToInt()).append('|')
            append((spec.offsetX * 20f).roundToInt()).append('|')
            append((spec.offsetY * 20f).roundToInt()).append('|')
            append(spec.seed).append('|')
            append(phaseBucket).append('|')
            append(width).append('x').append(height)
        }
    }

    fun getCached(
        spec: WallpaperSpec,
        dayPhase: Float,
        width: Int,
        height: Int,
    ): Bitmap? = synchronized(cache) {
        cache.get(keyFor(spec, dayPhase, width, height))?.takeUnless { it.isRecycled }
    }

    suspend fun getOrRender(
        spec: WallpaperSpec,
        dayPhase: Float,
        width: Int = 144,
        height: Int = 288,
    ): Bitmap? {
        val key = keyFor(spec, dayPhase, width, height)
        synchronized(cache) {
            cache.get(key)?.takeUnless { it.isRecycled }?.let { return it }
        }
        return withContext(renderDispatcher) {
            synchronized(cache) {
                cache.get(key)?.takeUnless { it.isRecycled }?.let { return@withContext it }
            }
            val rendered = runCatching {
                OffscreenWallpaperRenderer.renderToBitmap(
                    spec = spec,
                    width = width,
                    height = height,
                    dayPhase = dayPhase.coerceIn(0f, 1f),
                    timeSeconds = 2.2f,
                )
            }.getOrNull()
            if (rendered != null) {
                synchronized(cache) {
                    cache.put(key, rendered)
                }
            }
            rendered
        }
    }
}

/**
 * Lightweight Compose thumbnail backed by [WallpaperThumbnailCache].
 * Immediately paints a matching palette gradient while the shader renders once off-thread.
 */
@Composable
fun CachedWallpaperThumbnail(
    spec: WallpaperSpec,
    dayPhase: Float,
    modifier: Modifier = Modifier,
    widthPx: Int = 144,
    heightPx: Int = 288,
    contentDescription: String? = null,
) {
    val palette = remember(spec.paletteId) { MinimalPalettes.byId(spec.paletteId) }
    var bitmap by remember(spec, dayPhase, widthPx, heightPx) {
        mutableStateOf(WallpaperThumbnailCache.getCached(spec, dayPhase, widthPx, heightPx))
    }

    LaunchedEffect(spec, dayPhase, widthPx, heightPx) {
        if (bitmap == null) {
            bitmap = WallpaperThumbnailCache.getOrRender(spec, dayPhase, widthPx, heightPx)
        }
    }

    Crossfade(targetState = bitmap, modifier = modifier, label = "wallpaper_thumb") { bmp ->
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF000000L or palette.bgHex),
                                Color(0xFF000000L or palette.primaryHex).copy(alpha = 0.72f),
                                Color(0xFF000000L or palette.accentHex).copy(alpha = 0.45f),
                            )
                        )
                    )
            )
        }
    }
}
