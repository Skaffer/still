package com.still.theme.engine.haptics

import android.app.Notification
import android.content.Context
import android.media.AudioManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.still.theme.core.storage.StillDatabase
import com.still.theme.core.storage.StillPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Privacy-minimal opt-in NotificationListenerService:
 * ONLY checks package name (never reads notification title, text, or content) to play custom haptic patterns.
 */
class StillNotificationListenerService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var player: HapticPreviewPlayer
    private lateinit var audioManager: AudioManager
    private var lastTriggerMs = 0L

    override fun onCreate() {
        super.onCreate()
        player = HapticPreviewPlayer(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (pkg == packageName) return
        val notif = sbn.notification ?: return
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if (currentInterruptionFilter == INTERRUPTION_FILTER_NONE) return

        val now = System.currentTimeMillis()
        if (now - lastTriggerMs < DEBOUNCE_MS) return

        scope.launch {
            val prefs = StillPreferences(applicationContext).snapshot.first()
            if (!prefs.notificationListenerEnabled) return@launch
            if (prefs.vibrateOnlyModeOnly && audioManager.ringerMode != AudioManager.RINGER_MODE_VIBRATE) {
                return@launch
            }

            val rule = StillDatabase.get(applicationContext).appHapticRuleDao().getForPackage(pkg)
            if (rule != null && !rule.enabled) return@launch
            val spec = rule?.toHapticSpec() ?: prefs.globalNotificationHaptic
            lastTriggerMs = System.currentTimeMillis()
            player.play(spec)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val DEBOUNCE_MS = 1200L

        fun isPermissionGranted(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
}
