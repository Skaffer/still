package com.still.theme.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.screens.AmbientFocusDialog
import com.still.theme.ui.screens.PacksScreen
import com.still.theme.ui.screens.SaveThemeSheet
import com.still.theme.ui.screens.SettingsSheet
import com.still.theme.ui.screens.SoundStudioScreen
import com.still.theme.ui.screens.WallpaperStudioScreen
import com.still.theme.ui.screens.WatchStudioScreen
import com.still.theme.ui.theme.StillThemeDefaults

@Composable
fun StillApp(
    viewModel: StillViewModel,
    openAmbientSignal: Int = 0,
) {
    val c = StillThemeDefaults.colors
    val selectedTab by viewModel.selectedTab.collectAsState()
    val activePack by viewModel.activePack.collectAsState()
    val savedPacks by viewModel.savedPacks.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val activeSoundMode by viewModel.activeSoundMode.collectAsState()
    val generatedAudio by viewModel.generatedAudio.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val showSettings by viewModel.showSettingsSheet.collectAsState()
    val showSaveSheet by viewModel.showSaveThemeSheet.collectAsState()
    val editingSlot by viewModel.editingSlot.collectAsState()
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsState()
    val isLiveWallpaperActive by viewModel.isLiveWallpaperActive.collectAsState()
    val hasUpdate by viewModel.hasAvailableUpdate.collectAsState()
    val pendingWrite by viewModel.pendingWriteSettings.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAmbient by remember { mutableStateOf(false) }

    val inSlotEditMode = editingSlot != null

    BackHandler(enabled = inSlotEditMode) {
        viewModel.cancelSlotEdit()
    }

    LaunchedEffect(openAmbientSignal) {
        if (openAmbientSignal > 0) showAmbient = true
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        containerColor = c.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val slot = editingSlot
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (slot != null) c.surfaceElevated else c.canvas)
                    .statusBarsPadding()
            ) {
                if (slot != null) {
                    // Unmistakable Today Slot Edit Mode bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(c.positive)
                            )
                            Column {
                                Text(
                                    text = "EDITING ${slot.displayName.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 1.8.sp,
                                    ),
                                    color = c.ink,
                                )
                                Text(
                                    text = settings.circadianConfig.timeRangeLabel(slot),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.inkMuted,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "CANCEL",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                                color = c.inkMuted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                    .clickable { viewModel.cancelSlotEdit() }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                            Text(
                                text = "DONE",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                                color = c.canvas,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(c.ink)
                                    .clickable { viewModel.commitSlotEdit() }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                } else {
                    // Clean Standalone Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(c.ink)
                            )
                            Text(
                                text = "DAWNWARD",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 3.2.sp,
                                    fontSize = 15.sp,
                                ),
                                color = c.ink,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (selectedTab != StudioTab.TODAY) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(if (hasUnsavedChanges) c.ink else c.surfaceElevated)
                                        .border(
                                            width = 1.dp,
                                            color = if (hasUnsavedChanges) c.ink else c.hairline,
                                            shape = RoundedCornerShape(100.dp),
                                        )
                                        .clickable { viewModel.setShowSaveThemeSheet(true) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (hasUnsavedChanges) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(c.positive)
                                        )
                                    }
                                    Text(
                                        text = "SAVE",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                                        color = if (hasUnsavedChanges) c.canvas else c.inkMuted,
                                    )
                                }
                                Spacer(modifier = Modifier.size(4.dp))
                            }
                            IconButton(onClick = { showAmbient = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.NightsStay,
                                    contentDescription = "Ambient & Focus Mode",
                                    tint = c.ink,
                                )
                            }
                            Box {
                                IconButton(onClick = { viewModel.setShowSettingsSheet(true) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = "Settings & Updates",
                                        tint = c.ink,
                                    )
                                }
                                if (hasUpdate) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 10.dp, end = 10.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(c.positive)
                                    )
                                }
                            }
                        }
                    }
                }
                HairlineDivider()
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.canvas)
                    .navigationBarsPadding()
            ) {
                HairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    if (!inSlotEditMode) {
                        BottomTabItem(StudioTab.TODAY, Icons.Outlined.Schedule, selectedTab == StudioTab.TODAY) {
                            viewModel.selectTab(StudioTab.TODAY)
                        }
                    }
                    BottomTabItem(StudioTab.WALLPAPER, Icons.Outlined.Wallpaper, selectedTab == StudioTab.WALLPAPER) {
                        viewModel.selectTab(StudioTab.WALLPAPER)
                    }
                    BottomTabItem(StudioTab.SOUND, Icons.Outlined.GraphicEq, selectedTab == StudioTab.SOUND) {
                        viewModel.selectTab(StudioTab.SOUND)
                    }
                    BottomTabItem(StudioTab.WATCH, Icons.Outlined.Watch, selectedTab == StudioTab.WATCH) {
                        viewModel.selectTab(StudioTab.WATCH)
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                StudioTab.TODAY -> PacksScreen(
                    viewModel = viewModel,
                    activePack = activePack,
                    savedPacks = savedPacks,
                    circadianConfig = settings.circadianConfig,
                    watchAutoSync = settings.watchAutoSync,
                    isBusy = isBusy,
                )
                StudioTab.WALLPAPER -> WallpaperStudioScreen(
                    viewModel = viewModel,
                    spec = activePack.wallpaper,
                    refreshSchedule = settings.refreshSchedule,
                    dayPhase = editingSlot?.previewDayPhase ?: settings.dayPhase,
                    editingSlotLabel = editingSlot?.displayName,
                    isBusy = isBusy,
                )
                StudioTab.SOUND -> SoundStudioScreen(
                    viewModel = viewModel,
                    activeMode = activeSoundMode,
                    spec = viewModel.activeSoundSpec(),
                    activeWallpaperStyle = activePack.wallpaper.style,
                    generatedAudio = generatedAudio,
                    syncedHapticMode = settings.syncedHapticMode,
                    editingSlotLabel = editingSlot?.displayName,
                    isBusy = isBusy,
                )
                StudioTab.WATCH -> WatchStudioScreen(
                    viewModel = viewModel,
                    wallpaperSpec = activePack.wallpaper,
                    dayPhase = editingSlot?.previewDayPhase ?: settings.dayPhase,
                    editingSlotLabel = editingSlot?.displayName,
                    isBusy = isBusy,
                )
            }
        }
    }

    if (showSaveSheet) {
        val existingSaved = savedPacks.firstOrNull { it.id == activePack.id }
        SaveThemeSheet(
            activePack = activePack,
            existingSaved = existingSaved,
            circadianConfig = settings.circadianConfig,
            editingSlot = editingSlot,
            dayPhase = settings.dayPhase,
            isLiveWallpaperActive = isLiveWallpaperActive,
            onDismiss = { viewModel.setShowSaveThemeSheet(false) },
            onSave = { name, saveAsNew, assignedSlots, applyNow ->
                viewModel.saveTheme(name, saveAsNew, assignedSlots, applyNow)
            },
        )
    }

    if (showSettings) {
        SettingsSheet(
            viewModel = viewModel,
            settings = settings,
            onDismiss = { viewModel.setShowSettingsSheet(false) },
        )
    }

    if (showAmbient) {
        AmbientFocusDialog(
            viewModel = viewModel,
            wallpaperSpec = activePack.wallpaper,
            dayPhase = settings.dayPhase,
            onDismiss = { showAmbient = false },
        )
    }

    pendingWrite?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.clearPendingWriteSettings() },
            title = { Text("Allow system settings") },
            text = {
                Text(
                    "Your ${pending.mode.displayName} sound was saved to Android's library. " +
                        "To set it as default automatically, allow 'Modify system settings' — or open the system picker."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearPendingWriteSettings()
                    viewModel.openWriteSettings()
                }) {
                    Text("Grant Access")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.openRingtonePickerForPending() }) {
                    Text("Open Picker")
                }
            },
        )
    }
}

@Composable
private fun BottomTabItem(
    tab: StudioTab,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = StillThemeDefaults.colors
    val tint = if (selected) c.ink else c.inkSubtle
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(imageVector = icon, contentDescription = tab.label, tint = tint, modifier = Modifier.size(21.dp))
        Text(
            text = tab.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = tint,
        )
    }
}
