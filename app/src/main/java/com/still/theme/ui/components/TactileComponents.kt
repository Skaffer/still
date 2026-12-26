package com.still.theme.ui.components

import android.opengl.GLSurfaceView
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.still.theme.core.model.HapticEvent
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.engine.wallpaper.MaterialYouPreviewSwatches
import com.still.theme.engine.wallpaper.WallpaperGlRenderer
import com.still.theme.ui.theme.StillThemeDefaults
import kotlin.math.roundToInt

@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    val c = StillThemeDefaults.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(c.hairline)
    )
}

@Composable
fun TactileSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    readoutText: String? = null,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val c = StillThemeDefaults.colors
    val view = LocalView.current
    var widthPx by remember { mutableFloatStateOf(1f) }
    var lastTickStep by remember { mutableIntStateOf(-1) }

    val normalized = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    val displayText = readoutText ?: "${(normalized * 100f).roundToInt()}"

    fun updateFromFraction(frac: Float) {
        val clamped = frac.coerceIn(0f, 1f)
        val step = (clamped * 20f).roundToInt()
        if (step != lastTickStep) {
            lastTickStep = step
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        val mapped = valueRange.start + clamped * (valueRange.endInclusive - valueRange.start)
        onValueChange(mapped)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = c.inkMuted,
            )
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelMedium,
                color = c.ink,
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        updateFromFraction(offset.x / widthPx)
                        onValueChangeFinished?.invoke()
                    }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures(
                        onDragEnd = { onValueChangeFinished?.invoke() },
                        onDragCancel = { onValueChangeFinished?.invoke() },
                    ) { change, _ ->
                        change.consume()
                        updateFromFraction(change.position.x / widthPx)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerY = size.height / 2f
                val pad = 8.dp.toPx()
                val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
                val thumbX = pad + normalized * usableW

                // Subtle hairline tick marks
                for (i in 0..10) {
                    val tx = pad + (i / 10f) * usableW
                    val tickH = if (i % 5 == 0) 6.dp.toPx() else 3.dp.toPx()
                    drawLine(
                        color = c.hairline,
                        start = Offset(tx, centerY - tickH),
                        end = Offset(tx, centerY + tickH),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // Hairline base track
                drawLine(
                    color = c.hairline,
                    start = Offset(pad, centerY),
                    end = Offset(pad + usableW, centerY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Active ink fill
                drawLine(
                    color = c.ink,
                    start = Offset(pad, centerY),
                    end = Offset(thumbX, centerY),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Precision vertical pill thumb
                val tw = 10.dp.toPx()
                val th = 22.dp.toPx()
                drawRoundRect(
                    color = c.surface,
                    topLeft = Offset(thumbX - tw / 2f, centerY - th / 2f),
                    size = Size(tw, th),
                    cornerRadius = CornerRadius(tw / 2f, tw / 2f),
                )
                drawRoundRect(
                    color = c.ink,
                    topLeft = Offset(thumbX - tw / 2f, centerY - th / 2f),
                    size = Size(tw, th),
                    cornerRadius = CornerRadius(tw / 2f, tw / 2f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx()),
                )
            }
        }
    }
}

@Composable
fun <T> MinimalPillSelector(
    items: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StillThemeDefaults.colors
    val view = LocalView.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            val isSelected = item == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(if (isSelected) c.accent else c.surface)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) c.accent else c.hairline,
                        shape = RoundedCornerShape(100.dp),
                    )
                    .clickable {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelect(item)
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(item),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) c.onAccent else c.inkMuted,
                )
            }
        }
    }
}

@Composable
fun MonochromeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    loading: Boolean = false,
    enabled: Boolean = true,
) {
    val c = StillThemeDefaults.colors
    val bg = when {
        outlined -> Color.Transparent
        !enabled -> c.surfaceElevated
        else -> c.accent
    }
    val fg = when {
        outlined -> c.ink
        !enabled -> c.inkSubtle
        else -> c.onAccent
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .then(
                if (outlined) Modifier.border(1.dp, c.hairline, RoundedCornerShape(12.dp))
                else Modifier
            )
            .clickable(enabled = enabled && !loading, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = fg,
            )
        } else {
            Text(
                text = text.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = fg,
            )
        }
    }
}

@Composable
fun MaterialYouSwatches(
    swatches: MaterialYouPreviewSwatches,
    modifier: Modifier = Modifier,
) {
    val c = StillThemeDefaults.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(100.dp))
            .background(c.surface.copy(alpha = 0.86f))
            .border(1.dp, c.hairline.copy(alpha = 0.7f), RoundedCornerShape(100.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "YOU",
            style = MaterialTheme.typography.labelSmall,
            color = c.inkMuted,
        )
        swatches.asList().forEach { argb ->
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(0.75.dp, Color.Black.copy(alpha = 0.14f), CircleShape)
            )
        }
    }
}

@Composable
fun WaveformVisualizer(
    samples: List<Float>,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val c = StillThemeDefaults.colors
    Canvas(modifier = modifier) {
        if (samples.isEmpty()) return@Canvas
        val barCount = samples.size
        val gap = 3.dp.toPx()
        val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val midY = size.height / 2f

        samples.forEachIndexed { idx, amp ->
            val normIdx = idx.toFloat() / barCount.coerceAtLeast(1)
            val isActive = progress > 0f && normIdx <= progress
            val h = (amp * size.height * 0.88f).coerceAtLeast(4.dp.toPx())
            val x = idx * (barW + gap)
            drawRoundRect(
                color = if (isActive) c.ink else c.hairline,
                topLeft = Offset(x, midY - h / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}

@Composable
fun HapticTimelineVisualizer(
    events: List<HapticEvent>,
    modifier: Modifier = Modifier,
) {
    val c = StillThemeDefaults.colors
    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        drawLine(
            color = c.hairline,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx(),
        )
        if (events.isEmpty()) return@Canvas

        var totalMs = 0
        val segments = mutableListOf<Triple<Int, Int, Float>>()
        for (ev in events) {
            totalMs += ev.delayMs
            segments += Triple(totalMs, ev.durationMs, ev.amplitude)
            totalMs += ev.durationMs
        }
        val denom = totalMs.coerceAtLeast(400).toFloat()

        segments.forEach { (startMs, durMs, amp) ->
            val x = (startMs / denom) * size.width
            val w = ((durMs / denom) * size.width).coerceAtLeast(5.dp.toPx())
            val h = (amp * size.height * 0.8f).coerceAtLeast(10.dp.toPx())
            drawRoundRect(
                color = c.ink.copy(alpha = (0.35f + amp * 0.65f).coerceIn(0.35f, 1f)),
                topLeft = Offset(x, midY - h / 2f),
                size = Size(w, h),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
        }
    }
}

@Composable
fun WallpaperPreviewSurface(
    spec: WallpaperSpec,
    dayPhase: Float = 0.5f,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    enableTouchRipples: Boolean = false,
) {
    val renderer = remember { WallpaperGlRenderer(spec, animate = animate) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    var glViewRef by remember { mutableIntStateOf(0) }
    val viewHolder = remember { mutableListOf<GLSurfaceView>() }

    LaunchedEffect(spec, dayPhase) {
        renderer.updateSpec(spec, dayPhase)
    }

    DisposableEffect(lifecycleOwner, glViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val glView = viewHolder.firstOrNull() ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    AndroidView(
        modifier = modifier.then(
            if (enableTouchRipples && spec.touchRipples) {
                Modifier.pointerInput(spec.touchRipples) {
                    detectTapGestures { offset ->
                        val u = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val v = (1f - offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        renderer.triggerTouch(u, v)
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            } else {
                Modifier
            }
        ),
        factory = { context ->
            GLSurfaceView(context).apply {
                setEGLContextClientVersion(3)
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                preserveEGLContextOnPause = true
                viewHolder.clear()
                viewHolder.add(this)
                glViewRef++
            }
        },
        update = {
            renderer.updateSpec(spec, dayPhase)
        },
    )
}
