package com.still.theme.platform

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.opengl.GLSurfaceView
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.still.theme.core.storage.StillPreferences
import com.still.theme.engine.wallpaper.WallpaperGlRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Native Android Charging Screen Saver (Daydream) — selectable under Settings -> Display -> Screen saver -> Still Ambient.
 * Renders the user's active Still shader softly behind a whisper-thin drifting OLED clock.
 */
class StillDreamService : DreamService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var glView: GLSurfaceView? = null
    private var clockText: TextView? = null
    private var dateText: TextView? = null
    private var overlayColumn: LinearLayout? = null
    private var tickCount = 0

    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFmt = SimpleDateFormat("EEE · MMM d", Locale.getDefault())

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateClockAndDrift()
            handler.postDelayed(this, 10_000L)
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
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        glView = surface
        root.addView(surface, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))

        // Gentle OLED dim scrim (protects display during overnight charging)
        val scrim = View(this).apply {
            setBackgroundColor(Color.argb(150, 6, 6, 5))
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
            setTextColor(Color.parseColor("#D8C8B4"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 76f)
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        clockText = tvTime

        val tvDate = TextView(this).apply {
            setTextColor(Color.parseColor("#8A7E70"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            letterSpacing = 0.22f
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

        scope.launch {
            val snap = StillPreferences(applicationContext).snapshot.first()
            val phase = StillLiveWallpaperService.computeEffectiveDayPhase(snap.refreshSchedule, snap.dayPhase)
            renderer.updateSpec(snap.activeLiveWallpaper, phase)
        }
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        glView?.onResume()
        updateClockAndDrift()
        handler.postDelayed(tickRunnable, 10_000L)
    }

    override fun onDreamingStopped() {
        handler.removeCallbacks(tickRunnable)
        glView?.onPause()
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(tickRunnable)
        scope.cancel()
        glView = null
        super.onDetachedFromWindow()
    }

    private fun updateClockAndDrift() {
        val now = Date()
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val pctSuffix = if (pct in 0..100) "  ·  $pct%" else ""
        clockText?.text = timeFmt.format(now)
        dateText?.text = "${dateFmt.format(now).uppercase(Locale.getDefault())}$pctSuffix"

        // Gentle slow OLED burn-in drift (~±16px wander)
        val angle = tickCount * 0.45
        overlayColumn?.translationX = (sin(angle) * 14f).toFloat()
        overlayColumn?.translationY = (cos(angle * 0.7) * 22f).toFloat()
        tickCount++
    }
}
