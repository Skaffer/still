package com.still.theme.platform

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.os.Bundle
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import com.still.theme.engine.haptics.HapticPreviewPlayer
import com.still.theme.core.model.RefreshSchedule
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.storage.StillPreferences
import com.still.theme.engine.wallpaper.MaterialYouPreviewExtractor
import com.still.theme.engine.wallpaper.WallpaperGlRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos
import kotlin.math.PI

class StillLiveWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = StillWallpaperEngine()

    inner class StillWallpaperEngine : Engine(), SensorEventListener {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val powerManager by lazy { getSystemService(Context.POWER_SERVICE) as PowerManager }
        private val sensorManager by lazy { getSystemService(Context.SENSOR_SERVICE) as SensorManager }
        private val hapticFeedback by lazy { HapticPreviewPlayer(applicationContext) }
        private val gravitySensor: Sensor? by lazy {
            sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        }

        private val running = AtomicBoolean(false)
        private val visible = AtomicBoolean(false)
        private val frameWakeLock = Object()
        private var renderThread: Thread? = null
        private var prefsJob: Job? = null
        private var currentHolder: SurfaceHolder? = null
        private var surfaceWidth = 1
        private var surfaceHeight = 1

        @Volatile
        private var lastTapMs = 0L

        @Volatile
        private var lastRawTouchMs = 0L

        @Volatile
        private var lastRawTouchX = 0f

        @Volatile
        private var lastRawTouchY = 0f

        @Volatile
        private var activeSpec = WallpaperSpec()

        @Volatile
        private var activeDayPhase = 0.5f

        @Volatile
        private var schedule = RefreshSchedule.OFF

        @Volatile
        private var targetTiltX = 0f

        @Volatile
        private var targetTiltY = 0f

        @Volatile
        private var baseTiltX = 0f

        @Volatile
        private var baseTiltY = 0f

        @Volatile
        private var baselineInitialized = false

        @Volatile
        private var pageOffsetX = 0f

        private var renderer: WallpaperGlRenderer? = null

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            val prefs = StillPreferences(applicationContext)
            prefsJob = scope.launch {
                prefs.snapshot
                    .map { Triple(it.activeLiveWallpaper, it.refreshSchedule, it.dayPhase) }
                    .distinctUntilChanged()
                    .collectLatest { (wp, sched, phase) ->
                        val prevPalette = activeSpec.paletteId
                        val prevShift = activeSpec.accentShift
                        val prevTilt = activeSpec.tiltParallax
                        activeSpec = wp
                        schedule = sched
                        activeDayPhase = computeEffectiveDayPhase(sched, phase)
                        renderer?.updateSpec(activeSpec, activeDayPhase)
                        if (prevTilt != wp.tiltParallax) {
                            updateSensorRegistration()
                        }
                        wakeRenderLoop()
                        if (prevPalette != activeSpec.paletteId || prevShift != activeSpec.accentShift) {
                            notifyColorsChanged()
                        }
                    }
            }
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            currentHolder = holder
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            currentHolder = holder
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
            wakeRenderLoop()
            startRenderLoop()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            this.visible.set(visible)
            updateSensorRegistration()
            if (visible) {
                if (schedule == RefreshSchedule.TIME_OF_DAY || schedule == RefreshSchedule.BOTH) {
                    activeDayPhase = currentDayPhaseFromClock()
                    renderer?.updateSpec(activeSpec, activeDayPhase)
                }
                wakeRenderLoop()
                startRenderLoop()
            } else {
                stopRenderLoop()
            }
        }

        override fun onComputeColors(): WallpaperColors {
            return MaterialYouPreviewExtractor.toWallpaperColors(activeSpec, activeDayPhase)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            stopRenderLoop()
            currentHolder = null
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            stopRenderLoop()
            unregisterSensors()
            prefsJob?.cancel()
            scope.cancel()
            super.onDestroy()
        }

        override fun onTouchEvent(event: MotionEvent) {
            super.onTouchEvent(event)
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                lastRawTouchMs = System.currentTimeMillis()
                lastRawTouchX = event.x
                lastRawTouchY = event.y
                triggerTapRipple(event.x, event.y)
            }
        }

        override fun onCommand(
            action: String?,
            x: Int,
            y: Int,
            z: Int,
            extras: Bundle?,
            resultRequested: Boolean,
        ): Bundle? {
            if (action == WallpaperManager.COMMAND_TAP) {
                // Suppress delayed COMMAND_TAP echoes of a raw ACTION_DOWN (e.g. Compose double-tap timeout)
                val dt = System.currentTimeMillis() - lastRawTouchMs
                val dx = x.toFloat() - lastRawTouchX
                val dy = y.toFloat() - lastRawTouchY
                val echoedRawTouch = dt in 0L..650L && (dx * dx + dy * dy) <= 120f * 120f
                if (!echoedRawTouch) {
                    triggerTapRipple(x.toFloat(), y.toFloat())
                }
            }
            return super.onCommand(action, x, y, z, extras, resultRequested)
        }

        private fun triggerTapRipple(x: Float, y: Float) {
            if (!activeSpec.touchRipples || powerManager.isPowerSaveMode) return
            val now = System.currentTimeMillis()
            if (now - lastTapMs <= 120L) return
            lastTapMs = now
            val u = (x / surfaceWidth.coerceAtLeast(1)).coerceIn(0f, 1f)
            val v = (1f - y / surfaceHeight.coerceAtLeast(1)).coerceIn(0f, 1f)
            renderer?.triggerTouch(u, v)
            wakeRenderLoop()
            hapticFeedback.playTapFeedback(intensity = 0.14f, crispness = 0.32f)
        }

        private fun wakeRenderLoop() {
            synchronized(frameWakeLock) {
                frameWakeLock.notifyAll()
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int,
        ) {
            super.onOffsetsChanged(xOffset, yOffset, xOffsetStep, yOffsetStep, xPixelOffset, yPixelOffset)
            if (!activeSpec.tiltParallax) return
            val next = (xOffset - 0.5f) * 0.8f
            if (kotlin.math.abs(next - pageOffsetX) > 0.002f) {
                pageOffsetX = next
                wakeRenderLoop()
            }
        }

        override fun onSensorChanged(event: SensorEvent) {
            if (!activeSpec.tiltParallax) return
            val gx = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
            val gy = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
            if (!baselineInitialized) {
                baseTiltX = gx
                baseTiltY = gy
                baselineInitialized = true
            } else {
                // Slowly re-center baseline to natural resting phone angle
                baseTiltX += (gx - baseTiltX) * 0.012f
                baseTiltY += (gy - baseTiltY) * 0.012f
            }
            val nextX = (-(gx - baseTiltX) * 2.2f).coerceIn(-1f, 1f)
            val nextY = ((gy - baseTiltY) * 2.2f).coerceIn(-1f, 1f)
            if (kotlin.math.abs(nextX - targetTiltX) > 0.006f || kotlin.math.abs(nextY - targetTiltY) > 0.006f) {
                targetTiltX = nextX
                targetTiltY = nextY
                wakeRenderLoop()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

        private fun updateSensorRegistration() {
            if (visible.get() && activeSpec.tiltParallax && !powerManager.isPowerSaveMode) {
                baselineInitialized = false
                gravitySensor?.let {
                    sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
                }
            } else {
                unregisterSensors()
                renderer?.updateTilt(0f, 0f)
                wakeRenderLoop()
            }
        }

        private fun unregisterSensors() {
            sensorManager.unregisterListener(this)
        }

        private fun startRenderLoop() {
            if (!visible.get() || currentHolder == null) return
            if (running.getAndSet(true)) return

            renderThread = Thread({
                var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
                var context: EGLContext = EGL14.EGL_NO_CONTEXT
                var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
                val glRenderer = WallpaperGlRenderer(activeSpec, animate = true)
                renderer = glRenderer

                try {
                    val holder = currentHolder ?: return@Thread
                    display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
                    if (display == EGL14.EGL_NO_DISPLAY) return@Thread
                    val vers = IntArray(2)
                    EGL14.eglInitialize(display, vers, 0, vers, 1)

                    val attribs = intArrayOf(
                        EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT or 0x00000040,
                        EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                        EGL14.EGL_RED_SIZE, 8,
                        EGL14.EGL_GREEN_SIZE, 8,
                        EGL14.EGL_BLUE_SIZE, 8,
                        EGL14.EGL_ALPHA_SIZE, 8,
                        EGL14.EGL_NONE,
                    )
                    val configs = arrayOfNulls<EGLConfig>(1)
                    val num = IntArray(1)
                    if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0) || num[0] == 0) {
                        val fallback = intArrayOf(
                            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                            EGL14.EGL_RED_SIZE, 8,
                            EGL14.EGL_GREEN_SIZE, 8,
                            EGL14.EGL_BLUE_SIZE, 8,
                            EGL14.EGL_ALPHA_SIZE, 8,
                            EGL14.EGL_NONE,
                        )
                        EGL14.eglChooseConfig(display, fallback, 0, configs, 0, 1, num, 0)
                    }
                    val cfg = configs[0] ?: return@Thread
                    context = EGL14.eglCreateContext(
                        display,
                        cfg,
                        EGL14.EGL_NO_CONTEXT,
                        intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE),
                        0,
                    )
                    eglSurface = EGL14.eglCreateWindowSurface(display, cfg, holder.surface, intArrayOf(EGL14.EGL_NONE), 0)
                    if (eglSurface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) {
                        return@Thread
                    }

                    // Adaptive vsync-friendly pacing:
                    // - 60 Hz when actively tilting or swiping (buttery parallax without starving SystemUI/Launcher)
                    // - 30 Hz when resting calmly (identical look for gentle drift, cuts GPU load dramatically)
                    // - Static 2 Hz in Battery Saver
                    EGL14.eglSwapInterval(display, 1)

                    glRenderer.initGlResources()
                    var lastW = surfaceWidth
                    var lastH = surfaceHeight
                    glRenderer.setSize(lastW, lastH)
                    glRenderer.updateSpec(activeSpec, activeDayPhase)
                    val startNs = System.nanoTime()
                    var lastFrameNs = startNs
                    var smoothTiltX = 0f
                    var smoothTiltY = 0f
                    var lastActiveParallaxNs = startNs

                    while (running.get() && visible.get()) {
                        val frameStartNs = System.nanoTime()
                        val dt = ((frameStartNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                        lastFrameNs = frameStartNs

                        val powerSave = powerManager.isPowerSaveMode
                        if (surfaceWidth != lastW || surfaceHeight != lastH) {
                            lastW = surfaceWidth
                            lastH = surfaceHeight
                            glRenderer.setSize(lastW, lastH)
                        }
                        glRenderer.updateSpec(activeSpec, activeDayPhase)

                        // Frame-rate-independent exponential smoothing inside the render loop eliminates sensor step jitter
                        var isParallaxMoving = false
                        if (activeSpec.tiltParallax && !powerSave) {
                            val blend = (1.0 - kotlin.math.exp((-dt * 11.0f).toDouble())).toFloat()
                            val goalX = (targetTiltX + pageOffsetX).coerceIn(-1f, 1f)
                            val goalY = targetTiltY.coerceIn(-1f, 1f)
                            val dx = goalX - smoothTiltX
                            val dy = goalY - smoothTiltY
                            isParallaxMoving = kotlin.math.abs(dx) > 0.004f || kotlin.math.abs(dy) > 0.004f
                            if (isParallaxMoving) {
                                lastActiveParallaxNs = frameStartNs
                            }
                            smoothTiltX += dx * blend
                            smoothTiltY += dy * blend
                            glRenderer.updateTilt(smoothTiltX, smoothTiltY)
                        } else {
                            smoothTiltX = 0f
                            smoothTiltY = 0f
                            glRenderer.updateTilt(0f, 0f)
                        }

                        val elapsed = if (powerSave) 1.6f else (frameStartNs - startNs) / 1_000_000_000f
                        glRenderer.renderFrame(elapsed)
                        EGL14.eglSwapBuffers(display, eglSurface)

                        if (powerSave) {
                            synchronized(frameWakeLock) { frameWakeLock.wait(500L) }
                        } else {
                            val recentlyMoved = (frameStartNs - lastActiveParallaxNs) < 600_000_000L
                            val touchActive = glRenderer.isTouchAnimating()
                            val activeInteraction = isParallaxMoving || recentlyMoved || touchActive
                            val isStaticHold = !activeInteraction && activeSpec.motionSpeed <= 0.01f
                            if (isStaticHold) {
                                // True 0 Hz static hold until spec, tilt, swipe, or tap wakes us
                                synchronized(frameWakeLock) { frameWakeLock.wait(2000L) }
                            } else {
                                // 60 Hz during tilt/swipe/tap; calm 20 Hz when resting gently
                                val targetFrameMs = if (activeInteraction) 16L else 50L
                                val frameMs = (System.nanoTime() - frameStartNs) / 1_000_000L
                                if (frameMs < targetFrameMs) {
                                    synchronized(frameWakeLock) {
                                        frameWakeLock.wait(targetFrameMs - frameMs)
                                    }
                                }
                            }
                        }
                    }
                } catch (_: InterruptedException) {
                    // Clean exit
                } catch (_: Throwable) {
                    // Avoid crashing wallpaper host process
                } finally {
                    glRenderer.release()
                    renderer = null
                    if (display != EGL14.EGL_NO_DISPLAY) {
                        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                        if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
                        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                        EGL14.eglTerminate(display)
                    }
                    running.set(false)
                }
            }, "StillLiveWallpaperGL")
            renderThread?.start()
        }

        private fun stopRenderLoop() {
            running.set(false)
            wakeRenderLoop()
            renderThread?.interrupt()
            renderThread = null
        }
    }

    companion object {
        fun currentDayPhaseFromClock(): Float {
            val cal = Calendar.getInstance()
            val hour = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f
            // Smooth cosine curve: 0.0 at midnight, 0.5 around midday, ~0.95 at noon brightness
            val normalized = 0.5 - 0.5 * cos((hour / 24.0) * 2.0 * PI)
            return normalized.toFloat().coerceIn(0f, 1f)
        }

        fun computeEffectiveDayPhase(schedule: RefreshSchedule, storedPhase: Float): Float =
            if (schedule == RefreshSchedule.TIME_OF_DAY || schedule == RefreshSchedule.BOTH) {
                currentDayPhaseFromClock()
            } else {
                storedPhase
            }
    }
}
