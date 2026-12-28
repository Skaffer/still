package com.still.theme.engine.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.still.theme.core.model.GeneratedAudio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Reusable warm `MODE_STREAM` audio preview player.
 * Avoids tearing down/re-creating `AudioTrack` HAL patches between rapid preview taps
 * (eliminating Pixel speaker pops/crackles from HAL patch thrashing), and auto-releases
 * cleanly after 6 seconds of silence.
 */
class SoundPreviewPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var track: AudioTrack? = null
    private var currentSampleRate = 0
    private var writerJob: Job? = null
    private var progressJob: Job? = null

    @Volatile
    private var queuedRequest: PlayRequest? = null

    @Volatile
    private var activeStopRequested = false

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private data class PlayRequest(
        val audio: GeneratedAudio,
        val loop: Boolean,
        val startedAtMs: Long,
        val token: Long,
    )

    @Volatile
    private var tokenCounter = 0L

    fun play(audio: GeneratedAudio, loop: Boolean = false) {
        val token = ++tokenCounter
        val req = PlayRequest(
            audio = audio,
            loop = loop,
            startedAtMs = System.currentTimeMillis(),
            token = token,
        )
        queuedRequest = req
        activeStopRequested = false
        _isPlaying.value = true
        _progress.value = 0f

        ensureWriterRunning(audio.sampleRate)
        startProgressTicker(req)
    }

    fun stop() {
        tokenCounter++
        queuedRequest = null
        activeStopRequested = true
        progressJob?.cancel()
        progressJob = null
        _isPlaying.value = false
        _progress.value = 0f
    }

    fun release() {
        stop()
        writerJob?.cancel()
        writerJob = null
        releaseTrack()
        scope.cancel()
        mainScope.cancel()
    }

    private fun startProgressTicker(req: PlayRequest) {
        progressJob?.cancel()
        val durationMs = req.audio.durationMs.coerceAtLeast(100)
        progressJob = mainScope.launch {
            while (isActive && tokenCounter == req.token && _isPlaying.value) {
                val elapsed = System.currentTimeMillis() - req.startedAtMs
                if (!req.loop && elapsed >= durationMs) {
                    _progress.value = 1f
                    _isPlaying.value = false
                    break
                }
                _progress.value = ((elapsed % durationMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                delay(32L)
            }
        }
    }

    private fun ensureWriterRunning(sampleRate: Int) {
        if (writerJob?.isActive == true && currentSampleRate == sampleRate) return
        writerJob?.cancel()
        currentSampleRate = sampleRate
        writerJob = scope.launch {
            val audioTrack = createOrReuseTrack(sampleRate) ?: return@launch
            val chunkShorts = 2048 // 1024 stereo frames ≈ 21 ms at 48 kHz
            val silence = ShortArray(chunkShorts)
            val scratch = ShortArray(chunkShorts)

            var playingReq: PlayRequest? = null
            var pos = 0
            var idleMs = 0L
            val chunkMs = ((chunkShorts / 2) * 1000L / sampleRate).coerceAtLeast(10L)

            while (isActive) {
                val incoming = queuedRequest
                if (incoming != null && incoming.token != playingReq?.token) {
                    // Gently fade out the tail of the prior sound if switching mid-play
                    val prev = playingReq
                    if (prev != null && pos < prev.audio.pcmStereo.size) {
                        val fadeSamples = minOf(256, chunkShorts, prev.audio.pcmStereo.size - pos)
                        val pairs = fadeSamples / 2
                        for (i in 0 until pairs) {
                            val g = 1f - (i.toFloat() / pairs.coerceAtLeast(1))
                            scratch[i * 2] = (prev.audio.pcmStereo[pos + i * 2] * g).toInt().toShort()
                            scratch[i * 2 + 1] = (prev.audio.pcmStereo[pos + i * 2 + 1] * g).toInt().toShort()
                        }
                        audioTrack.write(scratch, 0, pairs * 2, AudioTrack.WRITE_BLOCKING)
                    }
                    playingReq = incoming
                    queuedRequest = null
                    activeStopRequested = false
                    pos = 0
                    idleMs = 0L
                }

                if (activeStopRequested && playingReq != null) {
                    val pcm = playingReq.audio.pcmStereo
                    if (pos < pcm.size) {
                        val fadeSamples = minOf(256, chunkShorts, pcm.size - pos)
                        val pairs = fadeSamples / 2
                        for (i in 0 until pairs) {
                            val g = 1f - (i.toFloat() / pairs.coerceAtLeast(1))
                            scratch[i * 2] = (pcm[pos + i * 2] * g).toInt().toShort()
                            scratch[i * 2 + 1] = (pcm[pos + i * 2 + 1] * g).toInt().toShort()
                        }
                        audioTrack.write(scratch, 0, pairs * 2, AudioTrack.WRITE_BLOCKING)
                    }
                    playingReq = null
                    activeStopRequested = false
                    pos = 0
                }

                val current = playingReq
                if (current != null) {
                    val pcm = current.audio.pcmStereo
                    val remaining = pcm.size - pos
                    if (remaining <= 0) {
                        if (current.loop) {
                            pos = 0
                        } else {
                            playingReq = null
                            if (tokenCounter == current.token) {
                                _isPlaying.value = false
                                _progress.value = 0f
                            }
                        }
                    } else {
                        val n = minOf(remaining, chunkShorts)
                        audioTrack.write(pcm, pos, n, AudioTrack.WRITE_BLOCKING)
                        pos += n
                        idleMs = 0L
                    }
                } else {
                    audioTrack.write(silence, 0, chunkShorts, AudioTrack.WRITE_BLOCKING)
                    idleMs += chunkMs
                    if (idleMs >= IDLE_RELEASE_MS && queuedRequest == null) {
                        break
                    }
                }
            }
            releaseTrack()
        }
    }

    private fun createOrReuseTrack(sampleRate: Int): AudioTrack? {
        val existing = track
        if (existing != null && currentSampleRate == sampleRate && existing.state == AudioTrack.STATE_INITIALIZED) {
            return existing
        }
        releaseTrack()
        return runCatching {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(8192)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also {
                    it.play()
                    track = it
                }
        }.getOrNull()
    }

    private fun releaseTrack() {
        val t = track
        track = null
        runCatching {
            t?.pause()
            t?.flush()
            t?.release()
        }
    }

    companion object {
        private const val IDLE_RELEASE_MS = 6_000L
    }
}
