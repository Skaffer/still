package com.still.theme.wear

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class WatchConfigPayload(
    val clockStyle: String = "ANALOG", // "ANALOG" or "DIGITAL"
    val showBackgroundArt: Boolean = true,
    val backgroundDim: Float = 0.25f,
    val showSeconds: Boolean = true,
    val accentArgb: Int = 0xFFF0EEE8.toInt(),
    val isDarkBg: Boolean = true,
    val updatedAt: Long = 0L,
)

object WatchConfigStore {
    private const val PREFS = "still_watch_prefs"
    private const val KEY_CONFIG = "config_json"
    private const val BG_FILE = "watch_bg.png"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version.asStateFlow()

    fun saveConfig(context: Context, payload: WatchConfigPayload) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONFIG, json.encodeToString(payload))
            .apply()
        _version.value = System.currentTimeMillis()
    }

    fun loadConfig(context: Context): WatchConfigPayload {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CONFIG, null)
            ?: return WatchConfigPayload()
        return runCatching { json.decodeFromString<WatchConfigPayload>(raw) }.getOrDefault(WatchConfigPayload())
    }

    fun saveBackgroundBytes(context: Context, pngBytes: ByteArray) {
        File(context.filesDir, BG_FILE).writeBytes(pngBytes)
        _version.value = System.currentTimeMillis()
    }

    fun loadBackgroundBitmap(context: Context): Bitmap? {
        val f = File(context.filesDir, BG_FILE)
        if (!f.exists() || f.length() == 0L) return null
        return runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
    }
}
