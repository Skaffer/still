package com.still.theme.platform

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import com.still.theme.core.model.HapticSpec
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SyncedHapticMode
import com.still.theme.engine.haptics.HapticPatternSynthesizer
import com.still.theme.engine.sound.AcousticSynthEngine
import com.still.theme.engine.sound.OggHapticMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface SoundApplyResult {
    data class Applied(val uri: Uri, val embeddedHaptics: Boolean, val formatExt: String) : SoundApplyResult
    data class NeedsWriteSettingsPermission(val savedUri: Uri) : SoundApplyResult
    data class SavedWithPickerFallback(val savedUri: Uri, val reason: String) : SoundApplyResult
}

object SoundApplier {

    suspend fun generateAndApply(
        context: Context,
        soundSpec: SoundSpec,
        displayName: String,
        hapticSpec: HapticSpec? = null,
        embedHaptics: Boolean = true,
        syncedHapticMode: SyncedHapticMode? = null,
        timeWarmthOffset: Float = 0f,
    ): Result<SoundApplyResult> = withContext(Dispatchers.IO) {
        runCatching {
            val audio = AcousticSynthEngine.generate(soundSpec, timeWarmthOffset = timeWarmthOffset)
            val frames = audio.pcmStereo.size / 2
            val effectiveHapticSpec = when {
                syncedHapticMode == SyncedHapticMode.OFF -> null
                syncedHapticMode != null -> HapticPatternSynthesizer.fromAudioOnsets(
                    onsets = audio.onsets,
                    intensity = syncedHapticMode.intensity,
                    crispness = syncedHapticMode.crispness,
                )
                embedHaptics && hapticSpec != null -> hapticSpec
                else -> null
            }
            val hapticPcm = if (effectiveHapticSpec != null) {
                val events = HapticPatternSynthesizer.synthesize(effectiveHapticSpec)
                HapticPatternSynthesizer.renderHapticPcmTrack(events, frames, audio.sampleRate)
            } else {
                null
            }

            val encoded = OggHapticMuxer.encode(
                pcmStereo = audio.pcmStereo,
                sampleRate = audio.sampleRate,
                outputDir = context.cacheDir,
                hapticMonoTrack = hapticPcm,
            )

            val savedUri = saveToMediaStore(
                context = context,
                bytes = encoded.bytes,
                mode = soundSpec.mode,
                title = displayName,
                extension = encoded.extension,
                mimeType = encoded.mimeType,
            )

            val ringtoneType = when (soundSpec.mode) {
                SoundMode.NOTIFICATION -> RingtoneManager.TYPE_NOTIFICATION
                SoundMode.RINGTONE -> RingtoneManager.TYPE_RINGTONE
                SoundMode.ALARM -> RingtoneManager.TYPE_ALARM
            }

            if (!Settings.System.canWrite(context)) {
                return@runCatching SoundApplyResult.NeedsWriteSettingsPermission(savedUri)
            }

            try {
                RingtoneManager.setActualDefaultRingtoneUri(context, ringtoneType, savedUri)
                SoundApplyResult.Applied(savedUri, encoded.hasEmbeddedHaptics, encoded.extension)
            } catch (e: Exception) {
                SoundApplyResult.SavedWithPickerFallback(savedUri, e.message ?: "OEM blocked direct assignment")
            }
        }
    }

    fun openWriteSettingsPermission(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openRingtonePicker(context: Context, mode: SoundMode, existingUri: Uri?) {
        val type = when (mode) {
            SoundMode.NOTIFICATION -> RingtoneManager.TYPE_NOTIFICATION
            SoundMode.RINGTONE -> RingtoneManager.TYPE_RINGTONE
            SoundMode.ALARM -> RingtoneManager.TYPE_ALARM
        }
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select ${mode.displayName}")
            existingUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, it) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun saveToMediaStore(
        context: Context,
        bytes: ByteArray,
        mode: SoundMode,
        title: String,
        extension: String,
        mimeType: String,
    ): Uri {
        val folder = when (mode) {
            SoundMode.NOTIFICATION -> Environment.DIRECTORY_NOTIFICATIONS
            SoundMode.RINGTONE -> Environment.DIRECTORY_RINGTONES
            SoundMode.ALARM -> Environment.DIRECTORY_ALARMS
        }
        val safeTitle = title.replace(Regex("[^A-Za-z0-9_\\- ]"), "").trim().ifBlank { "Dawnward ${mode.displayName}" }
        val fileName = "${safeTitle.replace(' ', '_')}_${System.currentTimeMillis()}.$extension"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.TITLE, safeTitle)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Dawnward")
            put(MediaStore.Audio.Media.IS_NOTIFICATION, mode == SoundMode.NOTIFICATION)
            put(MediaStore.Audio.Media.IS_RINGTONE, mode == SoundMode.RINGTONE)
            put(MediaStore.Audio.Media.IS_ALARM, mode == SoundMode.ALARM)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create MediaStore entry")

        resolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
        } ?: error("Could not write audio bytes")

        values.clear()
        values.put(MediaStore.Audio.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }
}
