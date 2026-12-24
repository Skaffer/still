package com.still.theme.engine.wallpaper

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import com.still.theme.core.model.WallpaperSpec
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Headless EGL14 PBuffer renderer that exports any WallpaperSpec at exact screen resolution
 * using the exact same GLSL shader program as previews and Live Wallpaper.
 */
object OffscreenWallpaperRenderer {

    fun renderToBitmap(
        spec: WallpaperSpec,
        width: Int,
        height: Int,
        dayPhase: Float = 0.5f,
        timeSeconds: Float = 2.0f,
    ): Bitmap {
        val safeW = width.coerceIn(64, 4096)
        val safeH = height.coerceIn(64, 4096)

        val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        require(display != EGL14.EGL_NO_DISPLAY) { "EGL display unavailable" }
        val version = IntArray(2)
        EGL14.eglInitialize(display, version, 0, version, 1)

        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        val renderer = WallpaperGlRenderer(spec, animate = false)

        try {
            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT or 0x00000040, // ES3
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
                val fallbackAttribs = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_NONE,
                )
                EGL14.eglChooseConfig(display, fallbackAttribs, 0, configs, 0, 1, numConfigs, 0)
            }
            val config = configs[0] ?: error("No suitable EGL config for offscreen export")

            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
                EGL14.EGL_NONE,
            )
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "Failed to create EGL3 context" }

            val pbufferAttribs = intArrayOf(
                EGL14.EGL_WIDTH, safeW,
                EGL14.EGL_HEIGHT, safeH,
                EGL14.EGL_NONE,
            )
            surface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "Failed to create EGL PBuffer surface" }

            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" }

            renderer.initGlResources()
            renderer.setSize(safeW, safeH)
            renderer.updateSpec(spec, dayPhase)
            renderer.renderFrame(timeSeconds)
            GLES30.glFinish()

            val pixelBuf = ByteBuffer.allocateDirect(safeW * safeH * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, safeW, safeH, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixelBuf)
            pixelBuf.rewind()

            val raw = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
            raw.copyPixelsFromBuffer(pixelBuf)

            // Flip Y axis (OpenGL origin is bottom-left, Android Bitmap is top-left)
            val matrix = android.graphics.Matrix().apply { postScale(1f, -1f) }
            val flipped = Bitmap.createBitmap(raw, 0, 0, safeW, safeH, matrix, false)
            if (flipped !== raw) raw.recycle()
            return flipped
        } finally {
            renderer.release()
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
    }
}
