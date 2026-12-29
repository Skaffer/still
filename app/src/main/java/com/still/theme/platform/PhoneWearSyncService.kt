package com.still.theme.platform

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.serialization.json.Json

/**
 * Listens for requests ("Sync Now") and push status acknowledgements from the Pixel Watch companion.
 */
class PhoneWearSyncService : WearableListenerService() {
    private val json = Json { ignoreUnknownKeys = true }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            WatchPushClient.PATH_REQUEST_SYNC -> {
                WatchSyncWorker.enqueueNow(applicationContext)
            }
            WatchPushClient.PATH_STATUS -> {
                val payload = messageEvent.data.toString(Charsets.UTF_8)
                val ack = runCatching {
                    json.decodeFromString<WatchPushStatusAck>(payload)
                }.getOrNull()
                if (ack != null) {
                    WatchPushStatusBus.emit(ack)
                }
            }
        }
    }
}
