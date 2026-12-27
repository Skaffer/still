package com.still.theme.engine.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.still.theme.core.model.GeneratedAudio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SoundPreviewPlayer {
    private var track: AudioTrack? = null
    private var progressJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main.immediate)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    fun play(audio: GeneratedAudio, loop: Boolean = false) {
        stop()
        val byteSize = audio.pcmStereo.size * 2
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(audio.sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()

        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(byteSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        audioTrack.write(audio.pcmStereo, 0, audio.pcmStereo.size)
        val totalFrames = audio.pcmStereo.size / 2
        if (loop) {
            audioTrack.setLoopPoints(0, totalFrames, -1)
        }
        track = audioTrack
        _isPlaying.value = true
        audioTrack.play()

        val durationMs = audio.durationMs.coerceAtLeast(100)
        val startedAt = System.currentTimeMillis()
        progressJob = scope.launch {
            while (_isPlaying.value) {
                val elapsed = (System.currentTimeMillis() - startedAt)
                if (!loop && elapsed >= durationMs + 80) {
                    stop()
                    break
                }
                _progress.value = ((elapsed % durationMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                delay(32L)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        val old = track
        track = null
        _isPlaying.value = false
        _progress.value = 0f
        if (old != null) {
            // Mute softly before tearing down AudioTrack so rapid switching never pops/crackles
            runCatching { old.setVolume(0f) }
            scope.launch {
                delay(24L)
                runCatching {
                    old.pause()
                    old.flush()
                    old.release()
                }
            }
        }
    }
}
