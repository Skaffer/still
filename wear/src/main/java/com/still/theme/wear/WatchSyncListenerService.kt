package com.still.theme.wear

import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.serialization.json.Json

class WatchSyncListenerService : WearableListenerService() {
    private val json = Json { ignoreUnknownKeys = true }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val events = dataEvents.map { it.freeze() }
        for (event in events) {
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == PATH_WATCH_FACE) {
                val map = DataMapItem.fromDataItem(event.dataItem).dataMap
                map.getString(KEY_CONFIG_JSON)?.let { raw ->
                    runCatching { json.decodeFromString<WatchConfigPayload>(raw) }.getOrNull()?.let { payload ->
                        WatchConfigStore.saveConfig(applicationContext, payload)
                    }
                }
                val asset: Asset? = map.getAsset(KEY_BG_ASSET)
                if (asset != null) {
                    val bytes = readAssetBytes(asset)
                    if (bytes != null && bytes.isNotEmpty()) {
                        WatchConfigStore.saveBackgroundBytes(applicationContext, bytes)
                    }
                }
            }
        }
    }

    private fun readAssetBytes(asset: Asset): ByteArray? = runCatching {
        val client = Wearable.getDataClient(applicationContext)
        val fd = client.getFdForAsset(asset).let { task ->
            com.google.android.gms.tasks.Tasks.await(task)
        }
        fd.inputStream.use { it.readBytes() }
    }.getOrNull()

    companion object {
        const val PATH_WATCH_FACE = "/still/watch_face"
        const val KEY_CONFIG_JSON = "config_json"
        const val KEY_BG_ASSET = "bg_png"
    }
}
