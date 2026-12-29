package com.still.theme.platform

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WatchClockStyle
import com.still.theme.core.storage.StillPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

sealed interface WatchConnectionState {
    data object Checking : WatchConnectionState
    data class Connected(val nodeId: String, val displayName: String) : WatchConnectionState
    data object CompanionMissing : WatchConnectionState
    data object Disconnected : WatchConnectionState
}

sealed interface WatchPushState {
    data object Idle : WatchPushState
    data class Progress(val label: String) : WatchPushState
    data class Synced(val summary: String) : WatchPushState
    data class Error(val message: String) : WatchPushState
}

@Serializable
data class WatchPushMeta(
    val token: String,
    val styleName: String,
    val paletteName: String,
    val summary: String,
    val timestampMs: Long,
)

@Serializable
data class WatchPushStatusAck(
    val ok: Boolean,
    val message: String = "",
    val summary: String = "",
    val needsPermission: Boolean = false,
)

object WatchPushStatusBus {
    private val _acks = MutableSharedFlow<WatchPushStatusAck>(extraBufferCapacity = 8)
    val acks: SharedFlow<WatchPushStatusAck> = _acks.asSharedFlow()

    fun emit(ack: WatchPushStatusAck) {
        _acks.tryEmit(ack)
    }
}

object WatchPushClient {
    const val CAPABILITY_COMPANION = "dawnward_watch_companion"
    const val PATH_APK = "/dawnward/watchface/apk"
    const val PATH_META = "/dawnward/watchface/meta"
    const val PATH_STATUS = "/dawnward/watchface/status"
    const val PATH_REQUEST_SYNC = "/dawnward/watchface/request_sync"

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkConnection(context: Context): WatchConnectionState = withContext(Dispatchers.IO) {
        runCatching {
            val capInfo = Wearable.getCapabilityClient(context)
                .getCapability(CAPABILITY_COMPANION, CapabilityClient.FILTER_REACHABLE)
                .await()
            val best = capInfo.nodes.firstOrNull { it.isNearby } ?: capInfo.nodes.firstOrNull()
            if (best != null) {
                return@runCatching WatchConnectionState.Connected(best.id, best.displayName)
            }
            val anyNodes = Wearable.getNodeClient(context).connectedNodes.await()
            if (anyNodes.isNotEmpty()) {
                WatchConnectionState.CompanionMissing
            } else {
                WatchConnectionState.Disconnected
            }
        }.getOrElse {
            WatchConnectionState.Disconnected
        }
    }

    suspend fun pushActiveWatchFace(
        context: Context,
        spec: WallpaperSpec,
        dayPhase: Float,
        clockStyle: WatchClockStyle,
        showSeconds: Boolean,
        bgDim: Float,
        onProgress: (WatchPushState) -> Unit = {},
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = checkConnection(context)
            val node = when (conn) {
                is WatchConnectionState.Connected -> conn
                WatchConnectionState.CompanionMissing -> error("Install the Dawnward companion app on your watch first.")
                else -> error("No connected Wear OS watch found.")
            }

            onProgress(WatchPushState.Progress("Rendering shader…"))
            val built = WatchFaceApkBuilder.buildAndValidate(
                context = context,
                wallpaperSpec = spec,
                dayPhase = dayPhase,
                clockStyle = clockStyle,
                showSeconds = showSeconds,
                bgDim = bgDim,
            ).getOrThrow()

            val palette = MinimalPalettes.byId(spec.paletteId)
            val summary = "${spec.style.displayName} · ${palette.name}"

            onProgress(WatchPushState.Progress("Transferring to ${node.displayName}…"))
            val channelClient = Wearable.getChannelClient(context)
            val channel = channelClient.openChannel(node.nodeId, PATH_APK).await()
            try {
                val outStream = channelClient.getOutputStream(channel).await()
                outStream.use { out ->
                    built.apkFile.inputStream().use { input ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                }
            } finally {
                runCatching { channelClient.close(channel).await() }
            }

            onProgress(WatchPushState.Progress("Applying on watch…"))
            val meta = WatchPushMeta(
                token = built.validationToken,
                styleName = spec.style.displayName,
                paletteName = palette.name,
                summary = summary,
                timestampMs = System.currentTimeMillis(),
            )
            val metaBytes = json.encodeToString(meta).toByteArray(Charsets.UTF_8)
            Wearable.getMessageClient(context)
                .sendMessage(node.nodeId, PATH_META, metaBytes)
                .await()

            StillPreferences(context).setWatchLastSynced(summary, meta.timestampMs)
            onProgress(WatchPushState.Synced(summary))
            summary
        }.onFailure { err ->
            onProgress(WatchPushState.Error(err.message ?: "Watch sync failed"))
        }
    }
}
