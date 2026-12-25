package com.still.theme.wear

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.SurfaceHolder
import androidx.wear.watchface.CanvasComplicationFactory
import androidx.wear.watchface.CanvasType
import androidx.wear.watchface.ComplicationSlot
import androidx.wear.watchface.ComplicationSlotsManager
import androidx.wear.watchface.DrawMode
import androidx.wear.watchface.RenderParameters
import androidx.wear.watchface.Renderer
import androidx.wear.watchface.WatchFace
import androidx.wear.watchface.WatchFaceService
import androidx.wear.watchface.WatchFaceType
import androidx.wear.watchface.WatchState
import androidx.wear.watchface.complications.ComplicationSlotBounds
import androidx.wear.watchface.complications.DefaultComplicationDataSourcePolicy
import androidx.wear.watchface.complications.SystemDataSources
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.rendering.CanvasComplicationDrawable
import androidx.wear.watchface.complications.rendering.ComplicationDrawable
import androidx.wear.watchface.style.CurrentUserStyleRepository
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class StillWatchFaceService : WatchFaceService() {

    override fun createComplicationSlotsManager(
        currentUserStyleRepository: CurrentUserStyleRepository,
    ): ComplicationSlotsManager {
        val drawableTop = ComplicationDrawable(this).apply {
            activeStyle.backgroundColor = Color.TRANSPARENT
            activeStyle.textColor = Color.parseColor("#ECEAE4")
            activeStyle.titleColor = Color.parseColor("#A6A39B")
            activeStyle.borderColor = Color.TRANSPARENT
            ambientStyle.backgroundColor = Color.TRANSPARENT
            ambientStyle.textColor = Color.parseColor("#8C8982")
            ambientStyle.titleColor = Color.parseColor("#66645E")
            ambientStyle.borderColor = Color.TRANSPARENT
        }
        val drawableLeft = ComplicationDrawable(this).apply {
            activeStyle.backgroundColor = Color.parseColor("#33111110")
            activeStyle.textColor = Color.parseColor("#F0EEE8")
            activeStyle.rangedValuePrimaryColor = Color.parseColor("#E6E4DD")
            activeStyle.rangedValueSecondaryColor = Color.parseColor("#3A3A36")
            activeStyle.rangedValueRingWidth = 3
            activeStyle.borderColor = Color.parseColor("#44F0EEE8")
            ambientStyle.backgroundColor = Color.TRANSPARENT
            ambientStyle.textColor = Color.parseColor("#888680")
            ambientStyle.rangedValuePrimaryColor = Color.parseColor("#66645E")
            ambientStyle.rangedValueSecondaryColor = Color.TRANSPARENT
            ambientStyle.borderColor = Color.parseColor("#22888680")
        }
        val drawableRight = ComplicationDrawable(this).apply {
            activeStyle.backgroundColor = Color.parseColor("#33111110")
            activeStyle.textColor = Color.parseColor("#F0EEE8")
            activeStyle.rangedValuePrimaryColor = Color.parseColor("#E6E4DD")
            activeStyle.rangedValueSecondaryColor = Color.parseColor("#3A3A36")
            activeStyle.rangedValueRingWidth = 3
            activeStyle.borderColor = Color.parseColor("#44F0EEE8")
            ambientStyle.backgroundColor = Color.TRANSPARENT
            ambientStyle.textColor = Color.parseColor("#888680")
            ambientStyle.rangedValuePrimaryColor = Color.parseColor("#66645E")
            ambientStyle.rangedValueSecondaryColor = Color.TRANSPARENT
            ambientStyle.borderColor = Color.parseColor("#22888680")
        }

        val topSlot = ComplicationSlot.createRoundRectComplicationSlotBuilder(
            id = ID_SLOT_TOP,
            canvasComplicationFactory = CanvasComplicationFactory { watchState, listener ->
                CanvasComplicationDrawable(drawableTop, watchState, listener)
            },
            supportedTypes = listOf(ComplicationType.SHORT_TEXT, ComplicationType.MONOCHROMATIC_IMAGE),
            defaultDataSourcePolicy = DefaultComplicationDataSourcePolicy(
                SystemDataSources.DATA_SOURCE_DATE,
                ComplicationType.SHORT_TEXT,
            ),
            bounds = ComplicationSlotBounds(RectF(0.30f, 0.14f, 0.70f, 0.28f)),
        ).build()

        val leftSlot = ComplicationSlot.createRoundRectComplicationSlotBuilder(
            id = ID_SLOT_LEFT,
            canvasComplicationFactory = CanvasComplicationFactory { watchState, listener ->
                CanvasComplicationDrawable(drawableLeft, watchState, listener)
            },
            supportedTypes = listOf(
                ComplicationType.RANGED_VALUE,
                ComplicationType.SHORT_TEXT,
                ComplicationType.MONOCHROMATIC_IMAGE,
            ),
            defaultDataSourcePolicy = DefaultComplicationDataSourcePolicy(
                SystemDataSources.DATA_SOURCE_WATCH_BATTERY,
                ComplicationType.RANGED_VALUE,
            ),
            bounds = ComplicationSlotBounds(RectF(0.11f, 0.40f, 0.31f, 0.60f)),
        ).build()

        val rightSlot = ComplicationSlot.createRoundRectComplicationSlotBuilder(
            id = ID_SLOT_RIGHT,
            canvasComplicationFactory = CanvasComplicationFactory { watchState, listener ->
                CanvasComplicationDrawable(drawableRight, watchState, listener)
            },
            supportedTypes = listOf(
                ComplicationType.RANGED_VALUE,
                ComplicationType.SHORT_TEXT,
                ComplicationType.MONOCHROMATIC_IMAGE,
            ),
            defaultDataSourcePolicy = DefaultComplicationDataSourcePolicy(
                SystemDataSources.DATA_SOURCE_STEP_COUNT,
                ComplicationType.SHORT_TEXT,
            ),
            bounds = ComplicationSlotBounds(RectF(0.69f, 0.40f, 0.89f, 0.60f)),
        ).build()

        return ComplicationSlotsManager(
            listOf(topSlot, leftSlot, rightSlot),
            currentUserStyleRepository,
        )
    }

    override suspend fun createWatchFace(
        surfaceHolder: SurfaceHolder,
        watchState: WatchState,
        complicationSlotsManager: ComplicationSlotsManager,
        currentUserStyleRepository: CurrentUserStyleRepository,
    ): WatchFace {
        val renderer = StillCanvasRenderer(
            context = this,
            surfaceHolder = surfaceHolder,
            watchState = watchState,
            complicationSlotsManager = complicationSlotsManager,
            currentUserStyleRepository = currentUserStyleRepository,
        )
        return WatchFace(WatchFaceType.ANALOG, renderer)
    }

    private class StillCanvasRenderer(
        private val context: StillWatchFaceService,
        surfaceHolder: SurfaceHolder,
        watchState: WatchState,
        private val complicationSlotsManager: ComplicationSlotsManager,
        currentUserStyleRepository: CurrentUserStyleRepository,
    ) : Renderer.CanvasRenderer2<Renderer.SharedAssets>(
        surfaceHolder = surfaceHolder,
        currentUserStyleRepository = currentUserStyleRepository,
        watchState = watchState,
        canvasType = CanvasType.HARDWARE,
        interactiveDrawModeUpdateDelayMillis = 16L,
        clearWithBackgroundTintBeforeRenderingHighlightLayer = false,
    ) {
        private var cachedVersion: Long = -1L
        private var config: WatchConfigPayload = WatchConfigStore.loadConfig(context)
        private var bgBitmap: Bitmap? = WatchConfigStore.loadBackgroundBitmap(context)

        private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val dimPaint = Paint()
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private val minPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val digitalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
        }
        private val digitalSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.2f
        }

        override suspend fun createSharedAssets(): SharedAssets = object : SharedAssets {
            override fun onDestroy() = Unit
        }

        private fun refreshIfNeeded() {
            val latest = WatchConfigStore.version.value
            if (latest != cachedVersion) {
                cachedVersion = latest
                config = WatchConfigStore.loadConfig(context)
                bgBitmap = WatchConfigStore.loadBackgroundBitmap(context)
            }
        }

        override fun render(
            canvas: Canvas,
            bounds: Rect,
            zonedDateTime: ZonedDateTime,
            sharedAssets: SharedAssets,
        ) {
            refreshIfNeeded()
            val isAmbient = renderParameters.drawMode == DrawMode.AMBIENT
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val radius = min(w, h) * 0.5f

            // Background: OLED pure black in Ambient (AOD), synced Still art in Active
            canvas.drawColor(Color.BLACK)
            if (!isAmbient && config.showBackgroundArt) {
                val bmp = bgBitmap
                if (bmp != null && !bmp.isRecycled) {
                    canvas.drawBitmap(bmp, null, bounds, bgPaint)
                }
                val dimAlpha = (config.backgroundDim.coerceIn(0f, 0.85f) * 255f).toInt()
                if (dimAlpha > 0) {
                    dimPaint.color = Color.argb(dimAlpha, 0, 0, 0)
                    canvas.drawRect(bounds, dimPaint)
                }
            }

            // Minimalist complications (always rendered cleanly behind hands)
            for ((_, slot) in complicationSlotsManager.complicationSlots) {
                if (slot.enabled) {
                    slot.render(canvas, zonedDateTime, renderParameters)
                }
            }

            val ink = if (isAmbient) {
                Color.parseColor("#B5B2AA")
            } else if (config.isDarkBg || config.backgroundDim >= 0.45f) {
                Color.parseColor("#F5F3EE")
            } else {
                Color.parseColor("#181816")
            }
            val accent = if (isAmbient) Color.parseColor("#6E6C66") else config.accentArgb

            if (config.clockStyle == "DIGITAL") {
                drawMinimalDigital(canvas, cx, cy, radius, zonedDateTime, ink, accent, isAmbient)
            } else {
                drawUltraThinAnalog(canvas, cx, cy, radius, zonedDateTime, ink, accent, isAmbient)
            }
        }

        private fun drawMinimalDigital(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            radius: Float,
            now: ZonedDateTime,
            ink: Int,
            accent: Int,
            isAmbient: Boolean,
        ) {
            val hour = now.hour % 12
            val displayHour = if (hour == 0) 12 else hour
            val timeStr = "%02d:%02d".format(displayHour, now.minute)
            digitalPaint.color = ink
            digitalPaint.textSize = radius * 0.42f
            if (isAmbient) {
                digitalPaint.style = Paint.Style.STROKE
                digitalPaint.strokeWidth = 2.2f
            } else {
                digitalPaint.style = Paint.Style.FILL
            }
            val yOffset = cy + digitalPaint.textSize * 0.34f
            canvas.drawText(timeStr, cx, yOffset, digitalPaint)

            if (!isAmbient && config.showSeconds) {
                digitalSubPaint.color = accent
                digitalSubPaint.alpha = 190
                digitalSubPaint.textSize = radius * 0.11f
                canvas.drawText(":%02d".format(now.second), cx, cy + radius * 0.56f, digitalSubPaint)
            }
        }

        private fun drawUltraThinAnalog(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            radius: Float,
            now: ZonedDateTime,
            ink: Int,
            accent: Int,
            isAmbient: Boolean,
        ) {
            // Whisper-thin 12 bezel ticks
            for (i in 0 until 12) {
                val angle = Math.toRadians(i * 30.0 - 90.0)
                val isCardinal = i % 3 == 0
                val inner = radius * if (isCardinal) 0.87f else 0.91f
                val outer = radius * 0.95f
                tickPaint.color = ink
                tickPaint.alpha = if (isAmbient) (if (isCardinal) 110 else 45) else (if (isCardinal) 170 else 75)
                tickPaint.strokeWidth = if (isCardinal) 2.2f else 1.2f
                canvas.drawLine(
                    cx + (cos(angle) * inner).toFloat(),
                    cy + (sin(angle) * inner).toFloat(),
                    cx + (cos(angle) * outer).toFloat(),
                    cy + (sin(angle) * outer).toFloat(),
                    tickPaint,
                )
            }

            val sec = now.second + now.nano / 1_000_000_000f
            val min = now.minute + sec / 60f
            val hr = (now.hour % 12) + min / 60f

            val hrAngle = Math.toRadians(hr * 30.0 - 90.0)
            val minAngle = Math.toRadians(min * 6.0 - 90.0)

            // Hour hairline
            hourPaint.color = ink
            hourPaint.strokeWidth = radius * 0.028f
            canvas.drawLine(
                cx,
                cy,
                cx + (cos(hrAngle) * radius * 0.48f).toFloat(),
                cy + (sin(hrAngle) * radius * 0.48f).toFloat(),
                hourPaint,
            )

            // Minute hairline
            minPaint.color = ink
            minPaint.strokeWidth = radius * 0.017f
            canvas.drawLine(
                cx,
                cy,
                cx + (cos(minAngle) * radius * 0.72f).toFloat(),
                cy + (sin(minAngle) * radius * 0.72f).toFloat(),
                minPaint,
            )

            // Sweep second hairline (active mode only)
            if (!isAmbient && config.showSeconds) {
                val secAngle = Math.toRadians(sec * 6.0 - 90.0)
                secPaint.color = accent
                secPaint.strokeWidth = radius * 0.009f
                canvas.drawLine(
                    cx - (cos(secAngle) * radius * 0.14f).toFloat(),
                    cy - (sin(secAngle) * radius * 0.14f).toFloat(),
                    cx + (cos(secAngle) * radius * 0.80f).toFloat(),
                    cy + (sin(secAngle) * radius * 0.80f).toFloat(),
                    secPaint,
                )
            }

            // Crisp minimal center pin
            centerPaint.color = if (isAmbient) Color.BLACK else ink
            centerPaint.style = Paint.Style.FILL
            canvas.drawCircle(cx, cy, radius * 0.030f, centerPaint)
            if (isAmbient) {
                centerPaint.color = ink
                centerPaint.style = Paint.Style.STROKE
                centerPaint.strokeWidth = 2f
                canvas.drawCircle(cx, cy, radius * 0.030f, centerPaint)
            }
        }

        override fun renderHighlightLayer(
            canvas: Canvas,
            bounds: Rect,
            zonedDateTime: ZonedDateTime,
            sharedAssets: SharedAssets,
        ) {
            canvas.drawColor(renderParameters.highlightLayer?.backgroundTint ?: Color.TRANSPARENT)
        }
    }

    companion object {
        const val ID_SLOT_TOP = 100
        const val ID_SLOT_LEFT = 101
        const val ID_SLOT_RIGHT = 102
    }
}
