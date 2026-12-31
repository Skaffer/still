package com.still.theme.ui

import android.app.Application
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.still.theme.core.codec.QrCodeRenderer
import com.still.theme.core.codec.SeedCodec
import com.still.theme.core.model.CohesiveThemeGenerator
import com.still.theme.core.model.GeneratedAudio
import com.still.theme.core.model.HapticEvent
import com.still.theme.core.model.HapticSpec
import com.still.theme.core.model.HapticStyle
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.RefreshSchedule
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SyncedHapticMode
import com.still.theme.core.model.ThemePack
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WallpaperTarget
import com.still.theme.core.model.WatchClockStyle
import com.still.theme.core.storage.AppHapticRuleEntity
import com.still.theme.core.storage.StillDatabase
import com.still.theme.core.storage.StillPreferences
import com.still.theme.core.storage.StillSettingsSnapshot
import com.still.theme.core.storage.ThemePackEntity
import com.still.theme.engine.haptics.HapticPatternSynthesizer
import com.still.theme.engine.haptics.HapticPreviewPlayer
import com.still.theme.engine.haptics.StillNotificationListenerService
import com.still.theme.engine.sound.AcousticSynthEngine
import com.still.theme.engine.sound.SoundPreviewPlayer
import com.still.theme.platform.DailyRefreshWorker
import com.still.theme.platform.DownloadState
import com.still.theme.platform.SoundApplyResult
import com.still.theme.platform.SoundApplier
import com.still.theme.platform.StillLiveWallpaperService
import com.still.theme.platform.StillWidgetUpdater
import com.still.theme.platform.UpdateCheckResult
import com.still.theme.platform.UpdateInfo
import com.still.theme.platform.UpdateManager
import com.still.theme.platform.WallpaperApplier
import com.still.theme.platform.WatchConnectionState
import com.still.theme.platform.WatchPushClient
import com.still.theme.platform.WatchPushState
import com.still.theme.platform.WatchPushStatusBus
import com.still.theme.platform.WatchSyncManager
import com.still.theme.platform.WatchSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

enum class StudioTab(val label: String) {
    TODAY("Today"),
    WALLPAPER("Wallpaper"),
    SOUND("Sound"),
    WATCH("Watch"),
}

data class PendingWriteSettings(
    val mode: SoundMode,
    val savedUri: Uri,
)

class StillViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val db = StillDatabase.get(context)
    private val prefs = StillPreferences(context)
    private val updateManager = UpdateManager(context)
    val soundPlayer = SoundPreviewPlayer()
    val hapticPlayer = HapticPreviewPlayer(context)

    private val _selectedTab = MutableStateFlow(StudioTab.TODAY)
    val selectedTab: StateFlow<StudioTab> = _selectedTab.asStateFlow()

    private val _activePack = MutableStateFlow(CohesiveThemeGenerator.generatePack(seed = 1042, moodIndex = 0))
    val activePack: StateFlow<ThemePack> = _activePack.asStateFlow()

    private val _isLiveWallpaperActive = MutableStateFlow(false)
    val isLiveWallpaperActive: StateFlow<Boolean> = _isLiveWallpaperActive.asStateFlow()

    private val _canRevertWallpaper = MutableStateFlow(false)
    val canRevertWallpaper: StateFlow<Boolean> = _canRevertWallpaper.asStateFlow()

    private var lastSavedWallpaper: WallpaperSpec? = null
    private var standalonePackSnapshot: ThemePack? = null
    private var persistPackJob: Job? = null

    private val _activeSoundMode = MutableStateFlow(SoundMode.NOTIFICATION)
    val activeSoundMode: StateFlow<SoundMode> = _activeSoundMode.asStateFlow()

    private val _generatedAudio = MutableStateFlow<GeneratedAudio?>(null)
    val generatedAudio: StateFlow<GeneratedAudio?> = _generatedAudio.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    private val _showSaveThemeSheet = MutableStateFlow(false)
    val showSaveThemeSheet: StateFlow<Boolean> = _showSaveThemeSheet.asStateFlow()

    private val _editingSlot = MutableStateFlow<com.still.theme.launcher.CircadianSlot?>(null)
    val editingSlot: StateFlow<com.still.theme.launcher.CircadianSlot?> = _editingSlot.asStateFlow()

    private val _pendingWriteSettings = MutableStateFlow<PendingWriteSettings?>(null)
    val pendingWriteSettings: StateFlow<PendingWriteSettings?> = _pendingWriteSettings.asStateFlow()

    private val _updateCheckState = MutableStateFlow<UpdateCheckResult?>(null)
    val updateCheckState: StateFlow<UpdateCheckResult?> = _updateCheckState.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadState?>(null)
    val downloadState: StateFlow<DownloadState?> = _downloadState.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _watchDownloadState = MutableStateFlow<DownloadState?>(null)
    val watchDownloadState: StateFlow<DownloadState?> = _watchDownloadState.asStateFlow()

    private val _watchConnectionState = MutableStateFlow<WatchConnectionState>(WatchConnectionState.Checking)
    val watchConnectionState: StateFlow<WatchConnectionState> = _watchConnectionState.asStateFlow()

    private val _watchPushState = MutableStateFlow<WatchPushState>(WatchPushState.Idle)
    val watchPushState: StateFlow<WatchPushState> = _watchPushState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val savedPacks: StateFlow<List<ThemePack>> = db.themePackDao()
        .observeAll()
        .map { list -> list.map { it.toModel() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val appHapticRules: StateFlow<List<AppHapticRuleEntity>> = db.appHapticRuleDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<StillSettingsSnapshot> = prefs.snapshot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StillSettingsSnapshot())

    val hasAvailableUpdate: StateFlow<Boolean> = _updateCheckState
        .map { it is UpdateCheckResult.Available }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val hasUnsavedChanges: StateFlow<Boolean> = combine(_activePack, savedPacks) { active, saved ->
        val match = saved.firstOrNull { it.id == active.id } ?: return@combine true
        match.wallpaper != active.wallpaper ||
            match.notification != active.notification ||
            match.ringtone != active.ringtone ||
            match.alarm != active.alarm ||
            match.haptic != active.haptic
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private var synthJob: Job? = null

    init {
        refreshLiveWallpaperActiveStatus()
        viewModelScope.launch {
            WatchPushStatusBus.acks.collect { ack ->
                if (ack.ok) {
                    val label = ack.summary.ifBlank { "Watch updated" }
                    _watchPushState.value = WatchPushState.Synced(label)
                    _messages.tryEmit(
                        if (ack.needsPermission) "Synced! Open Dawnward on watch to set active."
                        else "Watch updated: $label"
                    )
                } else {
                    val msg = ack.message.ifBlank { "Watch rejected update" }
                    _watchPushState.value = WatchPushState.Error(msg)
                    _messages.tryEmit(msg)
                }
            }
        }
        viewModelScope.launch {
            val snap = prefs.snapshot.first()
            // Restore persisted active setup so Still always opens right where you left off
            val restoredPack = snap.persistedActivePack
                ?: CohesiveThemeGenerator.generatePack(seed = 1042, moodIndex = 0).copy(wallpaper = snap.activeLiveWallpaper)
            _activePack.value = restoredPack
            lastSavedWallpaper = snap.lastSavedWallpaper ?: restoredPack.wallpaper
            _canRevertWallpaper.value = false

            val mappedTabName = when (snap.lastTabName) {
                "PACKS" -> "TODAY"
                "HAPTICS" -> "SOUND"
                else -> snap.lastTabName
            }
            StudioTab.entries.firstOrNull { it.name == mappedTabName }?.let { tab ->
                _selectedTab.value = tab
            }
            resynthesizeActiveSound()

            // Quiet throttled update check on launch (every 6h)
            val sixHoursMs = 6L * 60L * 60L * 1000L
            if (System.currentTimeMillis() - snap.lastUpdateCheckMs > sixHoursMs) {
                checkForUpdates(silent = true)
            }
        }
    }

    fun refreshLiveWallpaperActiveStatus() {
        val wm = WallpaperManager.getInstance(context)
        _isLiveWallpaperActive.value = wm.wallpaperInfo?.packageName == context.packageName
    }

    private fun schedulePersistActivePack(syncLiveIfActive: Boolean = false) {
        // Never overwrite standalone persisted draft or live wallpaper while editing a Today slot
        if (_editingSlot.value != null) return
        persistPackJob?.cancel()
        persistPackJob = viewModelScope.launch(Dispatchers.IO) {
            delay(110L)
            val pack = _activePack.value
            prefs.setActivePack(pack)
            if (syncLiveIfActive) {
                val liveNow = WallpaperManager.getInstance(context).wallpaperInfo?.packageName == context.packageName
                _isLiveWallpaperActive.value = liveNow
                if (liveNow) {
                    prefs.setActiveLiveWallpaper(pack.wallpaper)
                    StillWidgetUpdater.refreshAll(context, pack.wallpaper)
                }
            }
        }
    }

    fun selectTab(tab: StudioTab) {
        if (tab != StudioTab.SOUND) soundPlayer.stop()
        _selectedTab.value = tab
        if (tab == StudioTab.WALLPAPER) refreshLiveWallpaperActiveStatus()
        if (tab == StudioTab.WATCH) refreshWatchConnection()
        if (_editingSlot.value == null) {
            viewModelScope.launch { prefs.setLastTab(tab.name) }
        }
    }

    fun setShowSettingsSheet(show: Boolean) {
        _showSettingsSheet.value = show
    }

    fun clearPendingWriteSettings() {
        _pendingWriteSettings.value = null
    }

    fun setShowSaveThemeSheet(show: Boolean) {
        _showSaveThemeSheet.value = show
    }

    fun clearEditingSlot() {
        _editingSlot.value = null
    }

    // --- Cohesive Packs ---
    fun generateNewCohesivePack() {
        val nextSeed = Random.nextInt(100, 99999)
        _activePack.value = CohesiveThemeGenerator.generatePack(seed = nextSeed)
        _editingSlot.value = null
        soundPlayer.stop()
        resynthesizeActiveSound()
        schedulePersistActivePack(syncLiveIfActive = true)
        _canRevertWallpaper.value = lastSavedWallpaper != null && _activePack.value.wallpaper != lastSavedWallpaper
        _messages.tryEmit("New draft: ${_activePack.value.name}")
    }

    fun loadPack(pack: ThemePack, preserveEditingSlot: Boolean = false) {
        _activePack.value = pack
        if (!preserveEditingSlot) _editingSlot.value = null
        soundPlayer.stop()
        resynthesizeActiveSound()
        schedulePersistActivePack(syncLiveIfActive = true)
        _canRevertWallpaper.value = lastSavedWallpaper != null && pack.wallpaper != lastSavedWallpaper
        _messages.tryEmit("Loaded ${pack.name}")
    }

    fun saveTheme(
        name: String,
        saveAsNew: Boolean,
        assignedSlots: Set<com.still.theme.launcher.CircadianSlot>,
        applyWallpaperNow: Boolean,
    ) {
        viewModelScope.launch {
            val current = _activePack.value
            val existing = savedPacks.value.firstOrNull { it.id == current.id }
            val creatingNew = saveAsNew || existing == null
            val finalPack = if (creatingNew) {
                current.copy(
                    id = "pack_${System.currentTimeMillis()}_${Random.nextInt(10, 99)}",
                    name = name,
                    createdAt = System.currentTimeMillis(),
                )
            } else {
                current.copy(
                    id = existing!!.id,
                    name = name,
                    createdAt = existing.createdAt,
                )
            }

            withContext(Dispatchers.IO) {
                db.themePackDao().upsert(ThemePackEntity.fromModel(finalPack))
            }
            _activePack.value = finalPack
            prefs.setActivePack(finalPack)

            var nextCfg = settings.value.circadianConfig
            if (creatingNew) {
                for (slot in assignedSlots) {
                    nextCfg = nextCfg.withPack(slot, finalPack.id)
                }
            } else {
                for (slot in com.still.theme.launcher.CircadianSlot.entries) {
                    when {
                        slot in assignedSlots -> nextCfg = nextCfg.withPack(slot, finalPack.id)
                        nextCfg.packIdFor(slot) == finalPack.id -> nextCfg = nextCfg.withPack(slot, null)
                    }
                }
            }
            prefs.setCircadianConfig(nextCfg)
            com.still.theme.launcher.CircadianManager.syncSchedule(context, nextCfg.enabled, nextCfg)

            _showSaveThemeSheet.value = false
            _editingSlot.value = null

            if (applyWallpaperNow) {
                if (_isLiveWallpaperActive.value) {
                    applyLiveWallpaper()
                } else {
                    applyStaticWallpaper(WallpaperTarget.BOTH)
                }
            }

            val slotSummary = if (assignedSlots.isNotEmpty()) {
                " → ${assignedSlots.joinToString(", ") { it.displayName }}"
            } else {
                ""
            }
            val verb = if (creatingNew) "Saved" else "Updated"
            _messages.tryEmit("$verb \"${finalPack.name}\"$slotSummary")
        }
    }

    fun deletePack(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.themePackDao().deleteById(id)
        }
    }

    fun exportSeedCode(): String = SeedCodec.encode(_activePack.value)

    fun importSeedCode(code: String): Boolean {
        val decoded = SeedCodec.decode(code)
        return decoded.fold(
            onSuccess = { pack ->
                loadPack(pack)
                viewModelScope.launch(Dispatchers.IO) {
                    db.themePackDao().upsert(ThemePackEntity.fromModel(pack))
                }
                _messages.tryEmit("Imported ${pack.name}")
                true
            },
            onFailure = { err ->
                _messages.tryEmit(err.message ?: "Invalid seed code")
                false
            },
        )
    }

    fun buildQrCardBitmap(): Bitmap {
        val pack = _activePack.value
        val code = SeedCodec.encode(pack)
        val accent = MinimalPalettes.byId(pack.wallpaper.paletteId).accentHex
        return QrCodeRenderer.renderCard(pack.name, code, accentHex = accent)
    }

    fun shareQrCard() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bitmap = buildQrCardBitmap()
                val dir = File(context.cacheDir, "share").apply { mkdirs() }
                val file = File(dir, "still_${_activePack.value.seed}.png")
                file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "Dawnward Theme Pack: ${_activePack.value.name}\n${exportSeedCode()}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val chooser = Intent.createChooser(sendIntent, "Share Dawnward Pack").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }.onFailure {
                _messages.tryEmit("Unable to share QR card")
            }
        }
    }

    fun applyPack(
        applyWallpaperStatic: Boolean,
        applyWallpaperLive: Boolean,
        applyRingtone: Boolean,
        applyNotification: Boolean,
        applyAlarm: Boolean,
        applyGlobalHaptic: Boolean,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val pack = _activePack.value
            val snap = settings.value
            val results = mutableListOf<String>()

            if (applyWallpaperStatic) {
                val phase = StillLiveWallpaperService.computeEffectiveDayPhase(snap.refreshSchedule, snap.dayPhase)
                WallpaperApplier.applyStatic(context, pack.wallpaper, WallpaperTarget.BOTH, phase)
                    .onSuccess { results += "Wallpaper" }
                    .onFailure { results += "Wallpaper failed" }
            }
            if (applyWallpaperLive) {
                WallpaperApplier.applyLive(context, pack.wallpaper)
                results += "Live picker opened"
            }
            if (applyNotification) {
                SoundApplier.generateAndApply(
                    context,
                    pack.notification,
                    "${pack.name} Notify",
                    pack.haptic,
                    snap.embedHapticsInAudio,
                ).onSuccess { res ->
                    when (res) {
                        is SoundApplyResult.Applied -> results += "Notify"
                        is SoundApplyResult.NeedsWriteSettingsPermission -> {
                            _pendingWriteSettings.value = PendingWriteSettings(SoundMode.NOTIFICATION, res.savedUri)
                            results += "Notify saved (permission needed)"
                        }
                        is SoundApplyResult.SavedWithPickerFallback -> results += "Notify saved"
                    }
                }
            }
            if (applyRingtone) {
                SoundApplier.generateAndApply(
                    context,
                    pack.ringtone,
                    "${pack.name} Ring",
                    pack.haptic,
                    snap.embedHapticsInAudio,
                ).onSuccess { res ->
                    if (res is SoundApplyResult.Applied) results += "Ringtone"
                    else if (res is SoundApplyResult.NeedsWriteSettingsPermission) {
                        _pendingWriteSettings.value = PendingWriteSettings(SoundMode.RINGTONE, res.savedUri)
                    }
                }
            }
            if (applyAlarm) {
                SoundApplier.generateAndApply(
                    context,
                    pack.alarm,
                    "${pack.name} Alarm",
                    pack.haptic,
                    snap.embedHapticsInAudio,
                ).onSuccess { res ->
                    if (res is SoundApplyResult.Applied) results += "Alarm"
                }
            }
            if (applyGlobalHaptic) {
                prefs.setGlobalNotificationHaptic(pack.haptic)
                results += "Haptic"
            }

            _isBusy.value = false
            _messages.tryEmit(
                if (results.isEmpty()) "Select at least one item"
                else "Applied: ${results.joinToString(", ")}"
            )
        }
    }

    // --- Wallpaper Studio ---
    fun updateWallpaper(transform: (WallpaperSpec) -> WallpaperSpec) {
        var styleChangedTo: com.still.theme.core.model.WallpaperStyle? = null
        _activePack.update { pack ->
            val updated = transform(pack.wallpaper)
            if (updated.style != pack.wallpaper.style) {
                styleChangedTo = updated.style
                val matched = com.still.theme.core.model.SoundTimbre.forWallpaper(updated.style)
                pack.copy(
                    wallpaper = updated,
                    notification = pack.notification.copy(timbre = matched),
                    ringtone = pack.ringtone.copy(timbre = matched),
                    alarm = pack.alarm.copy(timbre = matched),
                )
            } else {
                pack.copy(wallpaper = updated)
            }
        }
        val current = _activePack.value.wallpaper
        _canRevertWallpaper.value = lastSavedWallpaper != null && current != lastSavedWallpaper
        if (styleChangedTo != null) {
            resynthesizeActiveSound(autoPlay = false)
        }
        schedulePersistActivePack(syncLiveIfActive = true)
    }

    fun matchSoundVoiceToWallpaper(autoPreview: Boolean = true) {
        val matched = com.still.theme.core.model.SoundTimbre.forWallpaper(_activePack.value.wallpaper.style)
        _activePack.update { pack ->
            pack.copy(
                notification = pack.notification.copy(timbre = matched),
                ringtone = pack.ringtone.copy(timbre = matched),
                alarm = pack.alarm.copy(timbre = matched),
            )
        }
        resynthesizeActiveSound(autoPlay = autoPreview)
        schedulePersistActivePack(syncLiveIfActive = false)
    }

    fun revertWallpaper() {
        val saved = lastSavedWallpaper ?: return
        _activePack.update { it.copy(wallpaper = saved) }
        _canRevertWallpaper.value = false
        schedulePersistActivePack(syncLiveIfActive = true)
        _messages.tryEmit("Reverted to saved wallpaper")
    }

    fun randomizeWallpaperSeed() {
        updateWallpaper { it.copy(seed = Random.nextInt(10, 99999)) }
    }

    fun applyStaticWallpaper(target: WallpaperTarget) {
        viewModelScope.launch {
            _isBusy.value = true
            val snap = settings.value
            val phase = StillLiveWallpaperService.computeEffectiveDayPhase(snap.refreshSchedule, snap.dayPhase)
            val wp = _activePack.value.wallpaper
            prefs.setActiveLiveWallpaper(wp)
            prefs.setLastSavedWallpaper(wp)
            prefs.setActivePack(_activePack.value)
            lastSavedWallpaper = wp
            _canRevertWallpaper.value = false
            StillWidgetUpdater.refreshAll(context, wp)
            if (snap.watchAutoSync) WatchSyncWorker.enqueueNow(context)
            WallpaperApplier.applyStatic(context, wp, target, phase)
                .onSuccess {
                    refreshLiveWallpaperActiveStatus()
                    _messages.tryEmit("Applied to ${target.displayName}")
                }
                .onFailure { _messages.tryEmit("Wallpaper error: ${it.message}") }
            _isBusy.value = false
        }
    }

    fun applyLiveWallpaper() {
        viewModelScope.launch {
            val wp = _activePack.value.wallpaper
            prefs.setActiveLiveWallpaper(wp)
            prefs.setLastSavedWallpaper(wp)
            prefs.setActivePack(_activePack.value)
            lastSavedWallpaper = wp
            _canRevertWallpaper.value = false
            StillWidgetUpdater.refreshAll(context, wp)
            if (settings.value.watchAutoSync) WatchSyncWorker.enqueueNow(context)
            if (_isLiveWallpaperActive.value) {
                _messages.tryEmit("Live wallpaper saved & updated")
            } else {
                WallpaperApplier.applyLive(context, wp)
                    .onFailure { _messages.tryEmit("Live wallpaper unavailable: ${it.message}") }
            }
        }
    }

    fun setRefreshSchedule(schedule: RefreshSchedule) {
        viewModelScope.launch {
            prefs.setRefreshSchedule(schedule)
            DailyRefreshWorker.syncSchedule(context, schedule)
            _messages.tryEmit("Refresh schedule: ${schedule.displayName}")
        }
    }

    // --- Sound Studio ---
    fun selectSoundMode(mode: SoundMode) {
        soundPlayer.stop()
        _activeSoundMode.value = mode
        resynthesizeActiveSound()
    }

    fun activeSoundSpec(): SoundSpec = when (_activeSoundMode.value) {
        SoundMode.NOTIFICATION -> _activePack.value.notification
        SoundMode.RINGTONE -> _activePack.value.ringtone
        SoundMode.ALARM -> _activePack.value.alarm
    }

    fun updateActiveSound(autoPreview: Boolean = false, transform: (SoundSpec) -> SoundSpec) {
        val mode = _activeSoundMode.value
        _activePack.update { pack ->
            when (mode) {
                SoundMode.NOTIFICATION -> pack.copy(notification = transform(pack.notification))
                SoundMode.RINGTONE -> pack.copy(ringtone = transform(pack.ringtone))
                SoundMode.ALARM -> pack.copy(alarm = transform(pack.alarm))
            }
        }
        resynthesizeActiveSound(autoPlay = autoPreview)
        schedulePersistActivePack(syncLiveIfActive = false)
    }

    private fun playSyncedPreviewHapticIfEnabled(audio: GeneratedAudio) {
        if (_activeSoundMode.value != SoundMode.NOTIFICATION) return
        val mode = settings.value.syncedHapticMode
        if (mode == SyncedHapticMode.OFF) return
        val spec = HapticPatternSynthesizer.fromAudioOnsets(
            onsets = audio.onsets,
            intensity = mode.intensity,
            crispness = mode.crispness,
        )
        hapticPlayer.play(spec)
    }

    fun previewActiveSound() {
        viewModelScope.launch {
            val audio = withContext(Dispatchers.Default) {
                AcousticSynthEngine.generate(activeSoundSpec()).also { _generatedAudio.value = it }
            }
            soundPlayer.play(audio, loop = false)
            playSyncedPreviewHapticIfEnabled(audio)
        }
    }

    private fun resynthesizeActiveSound(autoPlay: Boolean = false) {
        val spec = activeSoundSpec()
        synthJob?.cancel()
        synthJob = viewModelScope.launch(Dispatchers.Default) {
            val audio = AcousticSynthEngine.generate(spec)
            _generatedAudio.value = audio
            if (autoPlay) {
                withContext(Dispatchers.Main) {
                    soundPlayer.play(audio, loop = false)
                    playSyncedPreviewHapticIfEnabled(audio)
                }
            }
        }
    }

    fun toggleSoundPlayback() {
        if (soundPlayer.isPlaying.value) {
            soundPlayer.stop()
            hapticPlayer.cancel()
            return
        }
        viewModelScope.launch {
            val audio = _generatedAudio.value ?: withContext(Dispatchers.Default) {
                AcousticSynthEngine.generate(activeSoundSpec()).also { _generatedAudio.value = it }
            }
            val shouldLoop = _activeSoundMode.value != SoundMode.NOTIFICATION
            soundPlayer.play(audio, loop = shouldLoop)
            playSyncedPreviewHapticIfEnabled(audio)
        }
    }

    fun setEmbedHaptics(enabled: Boolean) {
        viewModelScope.launch { prefs.setEmbedHapticsInAudio(enabled) }
    }

    fun setSyncedHapticMode(mode: SyncedHapticMode) {
        viewModelScope.launch {
            prefs.setSyncedHapticMode(mode)
            if (mode != SyncedHapticMode.OFF) {
                val audio = _generatedAudio.value ?: withContext(Dispatchers.Default) {
                    AcousticSynthEngine.generate(_activePack.value.notification)
                }
                val synced = HapticPatternSynthesizer.fromAudioOnsets(
                    onsets = audio.onsets,
                    intensity = mode.intensity,
                    crispness = mode.crispness,
                )
                _activePack.update { it.copy(haptic = synced) }
                prefs.setGlobalNotificationHaptic(synced)
                hapticPlayer.play(synced)
            } else {
                hapticPlayer.cancel()
            }
        }
    }

    fun assignCurrentSound() {
        viewModelScope.launch {
            _isBusy.value = true
            val spec = activeSoundSpec()
            val pack = _activePack.value
            val snap = settings.value
            val hapticMode = snap.syncedHapticMode
            val title = "${pack.name} ${spec.mode.displayName}"
            SoundApplier.generateAndApply(
                context = context,
                soundSpec = spec,
                displayName = title,
                hapticSpec = pack.haptic,
                embedHaptics = hapticMode != SyncedHapticMode.OFF,
                syncedHapticMode = hapticMode,
            ).onSuccess { res ->
                if (hapticMode != SyncedHapticMode.OFF) {
                    val audio = _generatedAudio.value ?: withContext(Dispatchers.Default) {
                        AcousticSynthEngine.generate(spec)
                    }
                    val synced = HapticPatternSynthesizer.fromAudioOnsets(
                        onsets = audio.onsets,
                        intensity = hapticMode.intensity,
                        crispness = hapticMode.crispness,
                    )
                    prefs.setGlobalNotificationHaptic(synced)
                }
                when (res) {
                    is SoundApplyResult.Applied -> {
                        val hTag = if (res.embeddedHaptics) " + ${hapticMode.displayName.lowercase()} haptics" else ""
                        _messages.tryEmit("Set ${spec.mode.displayName} (${res.formatExt.uppercase()}$hTag)")
                    }
                    is SoundApplyResult.NeedsWriteSettingsPermission -> {
                        _pendingWriteSettings.value = PendingWriteSettings(spec.mode, res.savedUri)
                    }
                    is SoundApplyResult.SavedWithPickerFallback -> {
                        SoundApplier.openRingtonePicker(context, spec.mode, res.savedUri)
                        _messages.tryEmit("Saved to system library — pick it in chooser")
                    }
                }
            }.onFailure { err ->
                _messages.tryEmit("Sound error: ${err.message}")
            }
            _isBusy.value = false
        }
    }

    fun openWriteSettings() = SoundApplier.openWriteSettingsPermission(context)

    // --- Circadian Still ---
    fun updateCircadianConfig(transform: (com.still.theme.launcher.CircadianConfig) -> com.still.theme.launcher.CircadianConfig) {
        viewModelScope.launch {
            val next = transform(settings.value.circadianConfig)
            prefs.setCircadianConfig(next)
            com.still.theme.launcher.CircadianManager.syncSchedule(context, next.enabled, next)
            if (next.enabled) {
                com.still.theme.launcher.CircadianManager.applyIfNeeded(context, force = false)
            }
        }
    }

    fun assignActivePackToCircadianSlot(slot: com.still.theme.launcher.CircadianSlot) {
        viewModelScope.launch {
            val pack = _activePack.value
            val alreadySaved = savedPacks.value.any { it.id == pack.id }
            if (!alreadySaved) {
                db.themePackDao().upsert(ThemePackEntity.fromModel(pack))
            }
            val next = settings.value.circadianConfig.withPack(slot, pack.id)
            prefs.setCircadianConfig(next)
            com.still.theme.launcher.CircadianManager.syncSchedule(context, next.enabled, next)
            _messages.tryEmit("Assigned \"${pack.name}\" to ${slot.displayName}")
        }
    }

    fun startEditingSlot(
        slot: com.still.theme.launcher.CircadianSlot,
        targetTab: StudioTab = StudioTab.WALLPAPER,
    ) {
        if (_editingSlot.value == null) {
            standalonePackSnapshot = _activePack.value
        }
        val assignedId = settings.value.circadianConfig.packIdFor(slot)
        val existing = assignedId?.let { id -> savedPacks.value.firstOrNull { it.id == id } }
        val draft = existing ?: _activePack.value.copy(
            id = "slot_${slot.name.lowercase()}_${System.currentTimeMillis()}",
            name = "${slot.displayName} · ${_activePack.value.wallpaper.style.displayName}",
            createdAt = System.currentTimeMillis(),
        )
        _editingSlot.value = slot
        _activePack.value = draft
        soundPlayer.stop()
        resynthesizeActiveSound(autoPlay = false)
        selectTab(if (targetTab == StudioTab.TODAY) StudioTab.WALLPAPER else targetTab)
    }

    fun commitSlotEdit() {
        val slot = _editingSlot.value ?: return
        viewModelScope.launch {
            val edited = _activePack.value
            withContext(Dispatchers.IO) {
                db.themePackDao().upsert(ThemePackEntity.fromModel(edited))
            }
            val nextCfg = settings.value.circadianConfig.withPack(slot, edited.id)
            prefs.setCircadianConfig(nextCfg)
            com.still.theme.launcher.CircadianManager.syncSchedule(context, nextCfg.enabled, nextCfg)

            val isActiveNow = nextCfg.enabled &&
                com.still.theme.launcher.CircadianManager.resolveActiveSlot(
                    com.still.theme.launcher.CircadianManager.currentHourOfDay(),
                    com.still.theme.launcher.CircadianManager.isDndActive(context),
                    nextCfg,
                ) == slot

            val priorStandalone = standalonePackSnapshot
            _editingSlot.value = null
            standalonePackSnapshot = null

            if (isActiveNow) {
                com.still.theme.launcher.CircadianManager.applyIfNeeded(context, force = true, overrideSlot = slot)
                _activePack.value = edited
            } else if (priorStandalone != null) {
                _activePack.value = priorStandalone
            }
            soundPlayer.stop()
            resynthesizeActiveSound(autoPlay = false)
            selectTab(StudioTab.TODAY)
            _messages.tryEmit("Saved ${slot.displayName} theme")
        }
    }

    fun cancelSlotEdit() {
        if (_editingSlot.value == null) return
        val priorStandalone = standalonePackSnapshot
        _editingSlot.value = null
        standalonePackSnapshot = null
        if (priorStandalone != null) {
            _activePack.value = priorStandalone
        }
        soundPlayer.stop()
        hapticPlayer.cancel()
        resynthesizeActiveSound(autoPlay = false)
        selectTab(StudioTab.TODAY)
    }

    fun editCircadianSlotPackInTab(
        pack: ThemePack,
        targetTab: StudioTab,
        slot: com.still.theme.launcher.CircadianSlot,
    ) {
        if (_editingSlot.value == null) {
            standalonePackSnapshot = _activePack.value
        }
        _editingSlot.value = slot
        _activePack.value = pack
        soundPlayer.stop()
        resynthesizeActiveSound(autoPlay = false)
        selectTab(if (targetTab == StudioTab.TODAY) StudioTab.WALLPAPER else targetTab)
    }

    fun previewCircadianSlot(slot: com.still.theme.launcher.CircadianSlot) {
        viewModelScope.launch {
            val applied = com.still.theme.launcher.CircadianManager.applyIfNeeded(context, force = true, overrideSlot = slot)
            if (applied != null) {
                val packId = settings.value.circadianConfig.packIdFor(slot)
                savedPacks.value.firstOrNull { it.id == packId }?.let { _activePack.value = it }
                _messages.tryEmit("Previewing ${slot.displayName} theme")
            } else {
                _messages.tryEmit("Assign a saved pack to ${slot.displayName} first")
            }
        }
    }

    fun openRingtonePickerForPending() {
        val pending = _pendingWriteSettings.value ?: return
        SoundApplier.openRingtonePicker(context, pending.mode, pending.savedUri)
        _pendingWriteSettings.value = null
    }

    // --- Haptics Studio ---
    fun updateHaptic(transform: (HapticSpec) -> HapticSpec) {
        _activePack.update { pack ->
            val updated = transform(pack.haptic)
            pack.copy(haptic = updated)
        }
        viewModelScope.launch {
            prefs.setGlobalNotificationHaptic(_activePack.value.haptic)
            prefs.setActivePack(_activePack.value)
        }
    }

    fun autoMatchHapticToActiveSound() {
        viewModelScope.launch(Dispatchers.Default) {
            val spec = activeSoundSpec()
            val audio = _generatedAudio.value ?: AcousticSynthEngine.generate(spec)
            val current = _activePack.value.haptic
            val synced = HapticPatternSynthesizer.fromAudioOnsets(
                onsets = audio.onsets,
                intensity = current.intensity,
                crispness = current.crispness,
            )
            _activePack.update { it.copy(haptic = synced) }
            prefs.setGlobalNotificationHaptic(synced)
            hapticPlayer.play(synced)
            _messages.tryEmit("Matched vibration to ${spec.mode.displayName}")
        }
    }

    fun saveCustomTapEvents(events: List<HapticEvent>) {
        if (events.isEmpty()) return
        updateHaptic { it.copy(style = HapticStyle.CUSTOM_TAP, customEvents = events) }
        _messages.tryEmit("Recorded ${events.size} taps")
    }

    fun testHaptic() {
        hapticPlayer.play(_activePack.value.haptic)
    }

    fun setNotificationListenerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setNotificationListenerEnabled(enabled)
            if (enabled && !StillNotificationListenerService.isPermissionGranted(context)) {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    fun setVibrateOnlyModeOnly(enabled: Boolean) {
        viewModelScope.launch { prefs.setVibrateOnlyModeOnly(enabled) }
    }

    fun upsertAppHapticRule(packageName: String, label: String, spec: HapticSpec) {
        viewModelScope.launch(Dispatchers.IO) {
            db.appHapticRuleDao().upsert(AppHapticRuleEntity.create(packageName, label, spec, enabled = true))
            _messages.tryEmit("Saved custom vibration for $label")
        }
    }

    fun deleteAppHapticRule(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.appHapticRuleDao().delete(packageName)
        }
    }

    fun isNotificationListenerGranted(): Boolean =
        StillNotificationListenerService.isPermissionGranted(context)

    // --- Watch Studio (Pixel Watch 2) ---
    fun openDreamSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_DREAM_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            _messages.tryEmit("Open Settings → Display → Screen saver → Dawnward Ambient")
        }
    }

    fun refreshWatchConnection() {
        viewModelScope.launch {
            _watchConnectionState.value = WatchConnectionState.Checking
            _watchConnectionState.value = WatchPushClient.checkConnection(context)
        }
    }

    fun setWatchClockStyle(style: WatchClockStyle) {
        viewModelScope.launch { prefs.setWatchClockStyle(style) }
    }

    fun setWatchShowSeconds(show: Boolean) {
        viewModelScope.launch { prefs.setWatchShowSeconds(show) }
    }

    fun setWatchBgDim(dim: Float) {
        viewModelScope.launch { prefs.setWatchBgDim(dim) }
    }

    fun setWatchAutoSync(enabled: Boolean) {
        viewModelScope.launch { prefs.setWatchAutoSync(enabled) }
    }

    fun syncWatchFaceNow() {
        viewModelScope.launch {
            val snap = settings.value
            val phase = StillLiveWallpaperService.computeEffectiveDayPhase(snap.refreshSchedule, snap.dayPhase)
            WatchPushClient.pushActiveWatchFace(
                context = context,
                spec = _activePack.value.wallpaper,
                dayPhase = phase,
                clockStyle = snap.watchClockStyle,
                showSeconds = snap.watchShowSeconds,
                bgDim = snap.watchBgDim,
                onProgress = { st -> _watchPushState.value = st },
            ).onSuccess { summary ->
                _messages.tryEmit("Sent $summary to watch")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Watch sync failed")
            }
        }
    }

    fun openPixelWatchApp() {
        runCatching {
            val launch = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.wear.companion")
                ?: context.packageManager.getLaunchIntentForPackage("com.google.android.wearable.app")
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
            } else {
                _messages.tryEmit("Pixel Watch app not found")
            }
        }.onFailure {
            _messages.tryEmit("Could not open Pixel Watch app")
        }
    }

    fun exportWatchPng() {
        viewModelScope.launch {
            _isBusy.value = true
            val snap = settings.value
            val phase = StillLiveWallpaperService.computeEffectiveDayPhase(snap.refreshSchedule, snap.dayPhase)
            WatchSyncManager.exportWatchPng(context, _activePack.value.wallpaper, phase)
                .onSuccess { _messages.tryEmit("Saved to Pictures/Dawnward Watch") }
                .onFailure { err -> _messages.tryEmit("Export error: ${err.message}") }
            _isBusy.value = false
        }
    }

    fun downloadAndShareWatchApk() {
        viewModelScope.launch {
            val snap = settings.value
            _watchDownloadState.value = DownloadState.Downloading(0f, 0L, 1L)
            val infoRes = updateManager.fetchLatestWearApkInfo(snap.githubOwner, snap.githubRepo)
            val info = infoRes.getOrElse { err ->
                _watchDownloadState.value = DownloadState.Error(err.message ?: "Watch APK unavailable")
                _messages.tryEmit(err.message ?: "Watch APK unavailable")
                return@launch
            }
            updateManager.downloadWearApkToShareCache(info).collect { state ->
                if (state is DownloadState.ReadyToInstall) {
                    val saved = withContext(Dispatchers.IO) {
                        updateManager.saveFileToDocuments(state.apkFile, info.apkName)
                    }
                    saved.onSuccess { path ->
                        _watchDownloadState.value = state
                        _messages.tryEmit("Saved to $path")
                    }.onFailure { err ->
                        val msg = err.message ?: "Could not save to Documents"
                        _watchDownloadState.value = DownloadState.Error(msg)
                        _messages.tryEmit(msg)
                    }
                } else {
                    _watchDownloadState.value = state
                    if (state is DownloadState.Error) {
                        _messages.tryEmit(state.message)
                    }
                }
            }
        }
    }

    // --- Remote Auto-Updater ---
    fun updateGithubTarget(owner: String, repo: String) {
        viewModelScope.launch {
            prefs.setGithubTarget(owner, repo)
            _messages.tryEmit("Updated release repo to $owner/$repo")
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _isCheckingUpdate.value = true
            val snap = settings.value
            val result = updateManager.checkForUpdate(snap.githubOwner, snap.githubRepo)
            prefs.setLastUpdateCheckMs(System.currentTimeMillis())
            _updateCheckState.value = result
            if (!silent) {
                _isCheckingUpdate.value = false
                when (result) {
                    is UpdateCheckResult.Available -> _messages.tryEmit("Update ${result.info.versionTag} available")
                    is UpdateCheckResult.UpToDate -> _messages.tryEmit("You're on the latest version")
                    is UpdateCheckResult.NotConfigured -> _messages.tryEmit("Set your GitHub owner/repo in Settings")
                    is UpdateCheckResult.Error -> _messages.tryEmit(result.message)
                }
            }
        }
    }

    fun downloadAndInstallUpdate(info: UpdateInfo) {
        viewModelScope.launch {
            updateManager.downloadAndVerify(info).collect { state ->
                _downloadState.value = state
                when (state) {
                    is DownloadState.ReadyToInstall -> {
                        updateManager.installApkViaSession(state.apkFile)
                            .onFailure { _messages.tryEmit("Installer error: ${it.message}") }
                    }
                    is DownloadState.NeedsInstallPermission -> {
                        updateManager.openInstallPermissionSettings()
                        _messages.tryEmit("Allow 'Install unknown apps' then tap Install")
                    }
                    is DownloadState.Error -> _messages.tryEmit(state.message)
                    else -> Unit
                }
            }
        }
    }

    override fun onCleared() {
        soundPlayer.release()
        hapticPlayer.cancel()
        super.onCleared()
    }
}
