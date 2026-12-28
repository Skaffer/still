package com.still.theme.engine.haptics

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.still.theme.core.storage.StillDatabase
import com.still.theme.core.storage.StillPreferences
import com.still.theme.launcher.CircadianManager
import com.still.theme.launcher.MediaGlanceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Privacy-minimal opt-in NotificationListenerService:
 * ONLY checks package name (never reads notification title, text, or content) to play custom haptic patterns
 * and expose subtle unread indicator dots on Still Launcher.
 */
class StillNotificationListenerService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var player: HapticPreviewPlayer
    private lateinit var audioManager: AudioManager
    private var lastTriggerMs = 0L
    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private val mediaCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refreshActiveMedia()
        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshActiveMedia()
    }
    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener {
        refreshActiveMedia()
    }

    override fun onCreate() {
        super.onCreate()
        player = HapticPreviewPlayer(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshUnreadPackages()
        runCatching {
            val cn = ComponentName(this, StillNotificationListenerService::class.java)
            mediaSessionManager?.addOnActiveSessionsChangedListener(sessionsChangedListener, cn)
        }
        refreshActiveMedia()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        refreshUnreadPackages()
        refreshActiveMedia()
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

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        refreshUnreadPackages()
        refreshActiveMedia()
    }

    override fun onInterruptionFilterChanged(interruptionFilter: Int) {
        super.onInterruptionFilterChanged(interruptionFilter)
        scope.launch {
            CircadianManager.applyIfNeeded(applicationContext, force = false)
        }
    }

    private fun refreshActiveMedia() {
        runCatching {
            val cn = ComponentName(this, StillNotificationListenerService::class.java)
            val controllers = mediaSessionManager?.getActiveSessions(cn).orEmpty()
            val best = controllers.firstOrNull {
                it.playbackState?.state == PlaybackState.STATE_PLAYING
            } ?: controllers.firstOrNull()

            if (activeController?.sessionToken != best?.sessionToken) {
                runCatching { activeController?.unregisterCallback(mediaCallback) }
                activeController = best
                runCatching { best?.registerCallback(mediaCallback) }
            }

            if (best == null) {
                _activeMedia.value = null
                return
            }
            val meta = best.metadata
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.trim().orEmpty()
            val playing = best.playbackState?.state == PlaybackState.STATE_PLAYING
            _activeMedia.value = if (title.isNotBlank() && playing) {
                MediaGlanceInfo(title = title, artist = artist, packageName = best.packageName, isPlaying = true)
            } else {
                null
            }
        }
    }

    private fun refreshUnreadPackages() {
        runCatching {
            val active = activeNotifications ?: emptyArray()
            val pkgs = buildSet {
                for (n in active) {
                    val pkg = n.packageName ?: continue
                    if (pkg == packageName) continue
                    val notif = n.notification ?: continue
                    if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) continue
                    if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
                    add(pkg)
                }
            }
            _unreadPackages.value = pkgs
        }
    }

    override fun onDestroy() {
        runCatching { activeController?.unregisterCallback(mediaCallback) }
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val DEBOUNCE_MS = 1200L
        private val _unreadPackages = MutableStateFlow<Set<String>>(emptySet())
        val unreadPackages: StateFlow<Set<String>> = _unreadPackages.asStateFlow()

        private val _activeMedia = MutableStateFlow<MediaGlanceInfo?>(null)
        val activeMedia: StateFlow<MediaGlanceInfo?> = _activeMedia.asStateFlow()

        fun isPermissionGranted(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
}
