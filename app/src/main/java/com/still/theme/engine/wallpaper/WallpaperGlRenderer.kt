package com.still.theme.engine.wallpaper

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WallpaperStyle
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Shared OpenGL ES 3.0 renderer used by Compose live previews, offscreen static export, and StillLiveWallpaperService.
 */
class WallpaperGlRenderer(
    initialSpec: WallpaperSpec = WallpaperSpec(),
    private val animate: Boolean = true,
) : GLSurfaceView.Renderer {

    @Volatile
    private var currentSpec: WallpaperSpec = initialSpec

    @Volatile
    private var dayPhase: Float = 0.5f

    @Volatile
    private var tiltX: Float = 0f

    @Volatile
    private var tiltY: Float = 0f

    @Volatile
    private var touchX: Float = 0.5f

    @Volatile
    private var touchY: Float = 0.5f

    @Volatile
    private var touchStartNs: Long = 0L

    @Volatile
    private var width: Int = 1

    @Volatile
    private var height: Int = 1

    private var startTimeNs: Long = System.nanoTime()
    private var compiledStyle: WallpaperStyle? = null
    private var programId: Int = 0
    private var quadBuffer: FloatBuffer? = null

    private var uResolutionLoc = -1
    private var uTimeLoc = -1
    private var uScaleLoc = -1
    private var uComplexityLoc = -1
    private var uSoftnessLoc = -1
    private var uMotionLoc = -1
    private var uOffsetLoc = -1
    private var uSeedLoc = -1
    private var uTiltLoc = -1
    private var uTouchPosLoc = -1
    private var uTouchAgeLoc = -1
    private var uBgLoc = -1
    private var uPrimaryLoc = -1
    private var uSecondaryLoc = -1
    private var uAccentLoc = -1

    fun updateSpec(spec: WallpaperSpec, dayPhase: Float = this.dayPhase) {
        this.currentSpec = spec
        this.dayPhase = dayPhase
    }

    fun updateTilt(x: Float, y: Float) {
        this.tiltX = x.coerceIn(-1f, 1f)
        this.tiltY = y.coerceIn(-1f, 1f)
    }

    /**
     * Trigger a calm touch ripple at normalized OpenGL UV coordinates ([0..1], bottom-up Y).
     */
    fun triggerTouch(uvX: Float, uvY: Float) {
        this.touchX = uvX.coerceIn(0f, 1f)
        this.touchY = uvY.coerceIn(0f, 1f)
        this.touchStartNs = System.nanoTime()
    }

    fun isTouchAnimating(): Boolean {
        val ts = touchStartNs
        return ts != 0L && (System.nanoTime() - ts) < 1_550_000_000L
    }

    fun resetClock() {
        startTimeNs = System.nanoTime()
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        initGlResources()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = width.coerceAtLeast(1)
        this.height = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, this.width, this.height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val elapsedSec = if (animate) {
            (System.nanoTime() - startTimeNs) / 1_000_000_000f
        } else {
            1.6f // pleasing deterministic frame for static exports
        }
        renderFrame(elapsedSec)
    }

    fun initGlResources() {
        val vertices = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f,
        )
        quadBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(vertices)
        quadBuffer?.position(0)
        compiledStyle = null
        programId = 0
        startTimeNs = System.nanoTime()
    }

    fun setSize(width: Int, height: Int) {
        this.width = width.coerceAtLeast(1)
        this.height = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, this.width, this.height)
    }

    fun renderFrame(elapsedSeconds: Float) {
        val spec = currentSpec
        if (compiledStyle != spec.style || programId == 0) {
            rebuildProgram(spec.style)
        }
        if (programId == 0) {
            val palette = MinimalPalettes.byId(spec.paletteId).colorsWithShift(spec.accentShift, dayPhase)
            GLES30.glClearColor(palette.bg[0], palette.bg[1], palette.bg[2], 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }

        val palette = MinimalPalettes.byId(spec.paletteId).colorsWithShift(spec.accentShift, dayPhase)
        val effectiveTime = elapsedSeconds * (0.25f + spec.motionSpeed * 1.45f)

        GLES30.glUseProgram(programId)
        GLES30.glUniform2f(uResolutionLoc, width.toFloat(), height.toFloat())
        GLES30.glUniform1f(uTimeLoc, effectiveTime)
        GLES30.glUniform1f(uScaleLoc, spec.scale)
        GLES30.glUniform1f(uComplexityLoc, spec.complexity)
        GLES30.glUniform1f(uSoftnessLoc, spec.softness)
        GLES30.glUniform1f(uMotionLoc, spec.motionSpeed)
        GLES30.glUniform2f(uOffsetLoc, spec.offsetX.coerceIn(-1f, 1f), spec.offsetY.coerceIn(-1f, 1f))
        GLES30.glUniform1f(uSeedLoc, spec.seed.toFloat())
        GLES30.glUniform2f(
            uTiltLoc,
            if (spec.tiltParallax) tiltX else 0f,
            if (spec.tiltParallax) tiltY else 0f,
        )
        val ts = touchStartNs
        val touchAge = if (spec.touchRipples && ts != 0L) {
            ((System.nanoTime() - ts) / 1_000_000_000f).coerceAtLeast(0f)
        } else {
            99f
        }
        GLES30.glUniform2f(uTouchPosLoc, touchX, touchY)
        GLES30.glUniform1f(uTouchAgeLoc, touchAge)
        GLES30.glUniform3f(uBgLoc, palette.bg[0], palette.bg[1], palette.bg[2])
        GLES30.glUniform3f(uPrimaryLoc, palette.primary[0], palette.primary[1], palette.primary[2])
        GLES30.glUniform3f(uSecondaryLoc, palette.secondary[0], palette.secondary[1], palette.secondary[2])
        GLES30.glUniform3f(uAccentLoc, palette.accent[0], palette.accent[1], palette.accent[2])

        quadBuffer?.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, quadBuffer)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(0)
    }

    fun release() {
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
        compiledStyle = null
    }

    private fun rebuildProgram(style: WallpaperStyle) {
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, WallpaperShaders.VERTEX_SHADER)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, WallpaperShaders.fragmentShaderFor(style))
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES30.glDeleteShader(vs)
            if (fs != 0) GLES30.glDeleteShader(fs)
            return
        }

        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)

        if (linkStatus[0] == 0) {
            Log.e(TAG, "Program link failed for $style: ${GLES30.glGetProgramInfoLog(program)}")
            GLES30.glDeleteProgram(program)
            return
        }

        programId = program
        compiledStyle = style
        uResolutionLoc = GLES30.glGetUniformLocation(program, "uResolution")
        uTimeLoc = GLES30.glGetUniformLocation(program, "uTime")
        uScaleLoc = GLES30.glGetUniformLocation(program, "uScale")
        uComplexityLoc = GLES30.glGetUniformLocation(program, "uComplexity")
        uSoftnessLoc = GLES30.glGetUniformLocation(program, "uSoftness")
        uMotionLoc = GLES30.glGetUniformLocation(program, "uMotion")
        uOffsetLoc = GLES30.glGetUniformLocation(program, "uOffset")
        uSeedLoc = GLES30.glGetUniformLocation(program, "uSeed")
        uTiltLoc = GLES30.glGetUniformLocation(program, "uTilt")
        uTouchPosLoc = GLES30.glGetUniformLocation(program, "uTouchPos")
        uTouchAgeLoc = GLES30.glGetUniformLocation(program, "uTouchAge")
        uBgLoc = GLES30.glGetUniformLocation(program, "uBg")
        uPrimaryLoc = GLES30.glGetUniformLocation(program, "uPrimary")
        uSecondaryLoc = GLES30.glGetUniformLocation(program, "uSecondary")
        uAccentLoc = GLES30.glGetUniformLocation(program, "uAccent")
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile error (type=$type): ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val TAG = "StillGlRenderer"
    }
}
