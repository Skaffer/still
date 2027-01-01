package ca.sonnenwind.dawnward.wear

import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.wear.watchfacepush.WatchFacePushManagerFactory
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class WatchPushMeta(
    val token: String,
    val styleName: String = "",
    val paletteName: String = "",
    val summary: String = "",
    val timestampMs: Long = 0L,
)

@Serializable
data class WatchPushStatusAck(
    val ok: Boolean,
    val message: String = "",
    val summary: String = "",
    val needsPermission: Boolean = false,
)

object WatchFacePushCoordinator {
    const val PREFS_NAME = "dawnward_wear_prefs"
    const val KEY_LAST_SUMMARY = "last_summary"
    const val KEY_LAST_SYNCED_MS = "last_synced_ms"
    const val KEY_SLOT_ID = "slot_id"
    const val KEY_PENDING_TOKEN = "pending_token"
    const val KEY_PENDING_SUMMARY = "pending_summary"

    const val PATH_APK = "/dawnward/watchface/apk"
    const val PATH_META = "/dawnward/watchface/meta"
    const val PATH_STATUS = "/dawnward/watchface/status"
    const val PATH_REQUEST_SYNC = "/dawnward/watchface/request_sync"
    const val PERM_SET_ACTIVE = "com.google.wear.permission.SET_PUSHED_WATCH_FACE_AS_ACTIVE"

    private const val TAG = "DawnwardWearPush"
    private val json = Json { ignoreUnknownKeys = true }

    fun incomingApkFile(context: Context): File = File(context.cacheDir, "incoming_sync.apk")

    fun hasSetActivePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, PERM_SET_ACTIVE) == PackageManager.PERMISSION_GRANTED

    suspend fun applyPendingPush(
        context: Context,
        token: String,
        summary: String,
        sourceNodeId: String? = null,
    ): Result<Boolean> = runCatching {
        val apkFile = incomingApkFile(context)
        check(apkFile.exists() && apkFile.length() > 0L) { "No watch face bundle received yet." }

        val manager = WatchFacePushManagerFactory.createWatchFacePushManager(context)
        val existing = manager.listWatchFaces().installedWatchFaceDetails.firstOrNull()

        val slotId: String = try {
            ParcelFileDescriptor.open(apkFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                if (existing != null) {
                    manager.updateWatchFace(existing.slotId, pfd, token).slotId
                } else {
                    manager.addWatchFace(pfd, token).slotId
                }
            }
        } finally {
            // Prevent a future PATH_META message from pairing with a stale APK before the new channel closes.
            apkFile.delete()
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_SLOT_ID, slotId)
            .putString(KEY_LAST_SUMMARY, summary)
            .putLong(KEY_LAST_SYNCED_MS, System.currentTimeMillis())
            .remove(KEY_PENDING_TOKEN)
            .remove(KEY_PENDING_SUMMARY)
            .apply()

        var needsPermission = false
        val isActive = runCatching { manager.isWatchFaceActive(slotId) }.getOrDefault(false)
        if (!isActive) {
            if (hasSetActivePermission(context)) {
                runCatching { manager.setWatchFaceAsActive(slotId) }
                    .onFailure { Log.w(TAG, "setWatchFaceAsActive failed: ${it.message}") }
            } else {
                needsPermission = true
            }
        }

        sendStatusAck(
            context = context,
            targetNodeId = sourceNodeId,
            ack = WatchPushStatusAck(
                ok = true,
                summary = summary,
                needsPermission = needsPermission,
            ),
        )
        needsPermission
    }.onFailure { err ->
        Log.e(TAG, "applyPendingPush failed", err)
        sendStatusAck(
            context = context,
            targetNodeId = sourceNodeId,
            ack = WatchPushStatusAck(
                ok = false,
                message = err.message ?: "Failed to install watch face",
            ),
        )
    }

    suspend fun tryActivateExistingSlot(context: Context): Boolean = runCatching {
        val manager = WatchFacePushManagerFactory.createWatchFacePushManager(context)
        val slot = manager.listWatchFaces().installedWatchFaceDetails.firstOrNull() ?: return@runCatching false
        if (hasSetActivePermission(context)) {
            manager.setWatchFaceAsActive(slot.slotId)
            true
        } else {
            false
        }
    }.getOrDefault(false)

    suspend fun requestSyncFromPhone(context: Context): Boolean = runCatching {
        val nodes = Wearable.getNodeClient(context).connectedNodes.await()
        if (nodes.isEmpty()) return@runCatching false
        val msgClient = Wearable.getMessageClient(context)
        for (node in nodes) {
            msgClient.sendMessage(node.id, PATH_REQUEST_SYNC, ByteArray(0)).await()
        }
        true
    }.getOrDefault(false)

    private suspend fun sendStatusAck(
        context: Context,
        targetNodeId: String?,
        ack: WatchPushStatusAck,
    ) {
        runCatching {
            val payload = json.encodeToString(ack).toByteArray(Charsets.UTF_8)
            val msgClient = Wearable.getMessageClient(context)
            if (targetNodeId != null) {
                msgClient.sendMessage(targetNodeId, PATH_STATUS, payload).await()
            } else {
                val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                nodes.forEach { node ->
                    msgClient.sendMessage(node.id, PATH_STATUS, payload).await()
                }
            }
        }
    }
}

class DawnwardWearSyncService : WearableListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (channel.path != WatchFacePushCoordinator.PATH_APK) return
        val sourceNodeId = channel.nodeId
        scope.launch {
            runCatching {
                val channelClient = Wearable.getChannelClient(applicationContext)
                val outFile = WatchFacePushCoordinator.incomingApkFile(applicationContext)
                if (outFile.exists()) outFile.delete()
                val tmpFile = File(applicationContext.cacheDir, "incoming_sync.tmp")
                channelClient.getInputStream(channel).await().use { input ->
                    tmpFile.outputStream().use { out ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                }
                if (outFile.exists()) outFile.delete()
                tmpFile.renameTo(outFile)
                runCatching { channelClient.close(channel).await() }

                // If meta message beat the channel close, apply right away
                val prefs = applicationContext.getSharedPreferences(WatchFacePushCoordinator.PREFS_NAME, Context.MODE_PRIVATE)
                val pendingToken = prefs.getString(WatchFacePushCoordinator.KEY_PENDING_TOKEN, null)
                val pendingSummary = prefs.getString(WatchFacePushCoordinator.KEY_PENDING_SUMMARY, "").orEmpty()
                if (!pendingToken.isNullOrBlank()) {
                    WatchFacePushCoordinator.applyPendingPush(applicationContext, pendingToken, pendingSummary, sourceNodeId)
                }
            }.onFailure { err ->
                Log.e("DawnwardWearSync", "Channel receive failed", err)
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WatchFacePushCoordinator.PATH_META) return
        val sourceNodeId = messageEvent.sourceNodeId
        val payload = messageEvent.data.toString(Charsets.UTF_8)
        val meta = runCatching { json.decodeFromString<WatchPushMeta>(payload) }.getOrNull() ?: return

        scope.launch {
            val prefs = applicationContext.getSharedPreferences(WatchFacePushCoordinator.PREFS_NAME, Context.MODE_PRIVATE)
            val summary = meta.summary.ifBlank { "${meta.styleName} · ${meta.paletteName}".trim(' ', '·') }
            val apkFile = WatchFacePushCoordinator.incomingApkFile(applicationContext)
            if (apkFile.exists() && apkFile.length() > 0L) {
                WatchFacePushCoordinator.applyPendingPush(applicationContext, meta.token, summary, sourceNodeId)
            } else {
                prefs.edit()
                    .putString(WatchFacePushCoordinator.KEY_PENDING_TOKEN, meta.token)
                    .putString(WatchFacePushCoordinator.KEY_PENDING_SUMMARY, summary)
                    .apply()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
