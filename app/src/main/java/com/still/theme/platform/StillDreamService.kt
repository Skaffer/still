package com.still.theme.platform

import android.app.AlarmManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.opengl.GLSurfaceView
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.storage.StillPreferences
import com.still.theme.engine.wallpaper.WallpaperGlRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Native Android Charging Screen Saver (Daydream) — selectable under Settings -> Display -> Screen saver -> Still Ambient.
 * Renders the user's active Still shader calmly at 15 FPS behind a whisper-thin palette-tinted drifting OLED clock.
 */
class StillDreamService : DreamService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var glView: GLSurfaceView? = null
    private var clockText: TextView? = null
    private var dateText: TextView? = null
    private var overlayColumn: LinearLayout? = null
    private var tickCount = 0
    private var dreaming = false

    private val dateFmt = SimpleDateFormat("EEE · MMM d", Locale.getDefault())

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateClockAndDrift()
            handler.postDelayed(this, 10_000L)
        }
    }

    // Gentle 15 FPS overnight GL pacing (~66 ms) saves power & heat while keeping shader alive
    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!dreaming) return
            glView?.requestRender()
            handler.postDelayed(this, 66L)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        val renderer = WallpaperGlRenderer(animate = true)
        val surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
        glView = surface
        root.addView(surface, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))

        // Gentle OLED dim scrim (protects display during overnight charging)
        val scrim = View(this).apply {
            setBackgroundColor(Color.argb(156, 6, 6, 5))
        }
        root.addView(scrim, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        overlayColumn = col

        val tvTime = TextView(this).apply {
            setTextColor(Color.parseColor("#E6DDD0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 76f)
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        clockText = tvTime

        val tvDate = TextView(this).apply {
            setTextColor(Color.parseColor("#9A8F82"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            letterSpacing = 0.20f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
        }
        dateText = tvDate

        col.addView(tvTime)
        col.addView(tvDate)

        root.addView(col, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER,
        ))

        setContentView(root)
        window?.insetsController?.let {
            it.hide(WindowInsets.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        // Observe live so overnight Circadian Still transitions update automatically
        scope.launch {
            StillPreferences(applicationContext).snapshot
                .map { Triple(it.activeLiveWallpaper, it.refreshSchedule, it.dayPhase) }
                .distinctUntilChanged()
                .collectLatest { (wp, sched, phase) ->
                    val effectivePhase = StillLiveWallpaperService.computeEffectiveDayPhase(sched, phase)
                    renderer.updateSpec(wp, effectivePhase)
                    applyPaletteTint(wp.paletteId)
                    glView?.requestRender()
                }
        }
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        dreaming = true
        glView?.onResume()
        glView?.requestRender()
        updateClockAndDrift()
        handler.postDelayed(tickRunnable, 10_000L)
        handler.postDelayed(frameRunnable, 66L)
    }

    override fun onDreamingStopped() {
        dreaming = false
        handler.removeCallbacks(tickRunnable)
        handler.removeCallbacks(frameRunnable)
        glView?.onPause()
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        dreaming = false
        handler.removeCallbacks(tickRunnable)
        handler.removeCallbacks(frameRunnable)
        scope.cancel()
        glView = null
        super.onDetachedFromWindow()
    }

    private fun applyPaletteTint(paletteId: Int) {
        val pal = MinimalPalettes.byId(paletteId)
        val accentInt = (0xFF000000L or pal.accentHex).toInt()
        val timeColor = blendRgb(Color.parseColor("#EAE6DF"), accentInt, 0.22f)
        val metaColor = blendRgb(Color.parseColor("#9C968C"), accentInt, 0.45f)
        clockText?.setTextColor(timeColor)
        dateText?.setTextColor(metaColor)
    }

    private fun blendRgb(a: Int, b: Int, t: Float): Int {
        val inv = 1f - t
        val r = (Color.red(a) * inv + Color.red(b) * t).toInt().coerceIn(0, 255)
        val g = (Color.green(a) * inv + Color.green(b) * t).toInt().coerceIn(0, 255)
        val bl = (Color.blue(a) * inv + Color.blue(b) * t).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, bl)
    }

    private fun updateClockAndDrift() {
        val now = Date()
        val is24 = DateFormat.is24HourFormat(this)
        val timeFmt = SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault())
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val am = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nextAlarm = runCatching {
            val info = am?.nextAlarmClock ?: return@runCatching null
            SimpleDateFormat(if (is24) "HH:mm" else "h:mm a", Locale.getDefault()).format(Date(info.triggerTime))
        }.getOrNull()

        val parts = buildList {
            add(dateFmt.format(now).uppercase(Locale.getDefault()))
            if (pct in 0..100) add("$pct%")
            if (!nextAlarm.isNullOrBlank()) add("⏰ $nextAlarm")
        }
        clockText?.text = timeFmt.format(now)
        dateText?.text = parts.joinToString("  ·  ")

        // Gentle slow OLED burn-in drift (~±16px wander)
        val angle = tickCount * 0.45
        overlayColumn?.translationX = (sin(angle) * 14f).toFloat()
        overlayColumn?.translationY = (cos(angle * 0.7) * 22f).toFloat()
        tickCount++
    }
}
