package com.still.theme.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.ThemePack
import com.still.theme.engine.wallpaper.CachedWallpaperThumbnail
import com.still.theme.launcher.CircadianConfig
import com.still.theme.launcher.CircadianManager
import com.still.theme.launcher.CircadianSlot
import com.still.theme.ui.StudioTab
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.theme.StillThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PacksScreen(
    viewModel: StillViewModel,
    activePack: ThemePack,
    savedPacks: List<ThemePack>,
    circadianConfig: CircadianConfig,
    watchAutoSync: Boolean,
    isBusy: Boolean,
) {
    val c = StillThemeDefaults.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showApplySheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var editingSlotSheet by remember { mutableStateOf<CircadianSlot?>(null) }
    var libraryExpanded by remember { mutableStateOf(false) }

    val packsById = remember(savedPacks) { savedPacks.associateBy { it.id } }
    val isDnd = remember(circadianConfig) { CircadianManager.isDndActive(context) }
    val activeSlot = remember(circadianConfig, isDnd) {
        CircadianManager.resolveActiveSlot(CircadianManager.currentHourOfDay(), isDnd, circadianConfig)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Compact "Now Active" header + Auto-Shift switch
        item {
            Spacer(modifier = Modifier.height(2.dp))
            TodayHeaderCard(
                activePack = activePack,
                activeSlot = activeSlot,
                config = circadianConfig,
                watchAutoSync = watchAutoSync,
                onToggleAutoShift = { on -> viewModel.updateCircadianConfig { it.copy(enabled = on) } },
                onTapActive = { showApplySheet = true },
            )
        }

        // 2. Vertical Time-of-Day Timeline (Morning · Day · Night · Focus/DND)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "DAILY SCHEDULE",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp),
                        color = c.inkSubtle,
                    )
                    Text(
                        text = if (circadianConfig.enabled) "LIVE" else "PAUSED",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                        color = if (circadianConfig.enabled) c.positive else c.inkSubtle,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))

                CircadianSlot.entries.forEachIndexed { idx, slot ->
                    val assignedPack = circadianConfig.packIdFor(slot)?.let { packsById[it] }
                    val isNow = activeSlot == slot
                    TimelineSlotRow(
                        slot = slot,
                        timeRange = circadianConfig.timeRangeLabel(slot),
                        pack = assignedPack,
                        isNow = isNow,
                        autoShiftEnabled = circadianConfig.enabled,
                        isFirst = idx == 0,
                        isLast = idx == CircadianSlot.entries.lastIndex,
                        onOpenSlotSheet = { editingSlotSheet = slot },
                        onEnterEditMode = { viewModel.startEditingSlot(slot, StudioTab.WALLPAPER) },
                        onApplySlot = { viewModel.previewCircadianSlot(slot) },
                        onUseActive = { viewModel.assignActivePackToCircadianSlot(slot) },
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            viewModel.updateCircadianConfig { it.copy(syncAudioHaptics = !it.syncAudioHaptics) }
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sync notification sound & haptics on shift", style = MaterialTheme.typography.bodySmall, color = c.inkMuted)
                        Text("Requires Modify system settings", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                    }
                    Switch(
                        checked = circadianConfig.syncAudioHaptics,
                        onCheckedChange = { on -> viewModel.updateCircadianConfig { it.copy(syncAudioHaptics = on) } },
                    )
                }
            }
        }

        // 3. Clean Collapsible Saved Themes section with + New and Share pills
        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(1.dp, c.hairline, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { libraryExpanded = !libraryExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "SAVED THEMES (${savedPacks.size})",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                            color = c.ink,
                        )
                        Icon(
                            imageVector = if (libraryExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (libraryExpanded) "Collapse" else "Expand",
                            tint = c.inkSubtle,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "+ NEW",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                            color = c.ink,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                .clickable {
                                    viewModel.generateNewCohesivePack()
                                    viewModel.selectTab(StudioTab.WALLPAPER)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                        Text(
                            text = "SHARE",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                            color = c.inkMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                .clickable { showShareSheet = true }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = libraryExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HairlineDivider()
                        if (savedPacks.isEmpty()) {
                            Text(
                                text = "No saved themes yet. Tap + New to craft one or Save from any studio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSubtle,
                            )
                        } else {
                            savedPacks.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEach { pack ->
                                        SavedPackCard(
                                            pack = pack,
                                            isActive = pack.id == activePack.id,
                                            onSelect = { viewModel.loadPack(pack) },
                                            onDelete = { viewModel.deletePack(pack.id) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    // Slot Sheet (adjust hours, jump into unmistakable Edit Mode, or pick a saved theme)
    editingSlotSheet?.let { slot ->
        val currentPackId = circadianConfig.packIdFor(slot)
        val currentPack = currentPackId?.let { packsById[it] }
        val startHour = circadianConfig.startHourFor(slot)
        ModalBottomSheet(
            onDismissRequest = { editingSlotSheet = null },
            containerColor = c.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "${slot.displayName.uppercase()} SCHEDULE",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp),
                            color = c.inkSubtle,
                        )
                        Text(
                            text = circadianConfig.timeRangeLabel(slot),
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                        )
                    }
                    if (currentPack != null) {
                        Text(
                            text = "APPLY NOW",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.ink,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .border(1.dp, c.ink.copy(alpha = 0.45f), RoundedCornerShape(100.dp))
                                .clickable {
                                    viewModel.previewCircadianSlot(slot)
                                    editingSlotSheet = null
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                if (startHour != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surfaceElevated)
                            .border(1.dp, c.hairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Starts at %02d:00".format(startHour), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { viewModel.updateCircadianConfig { it.withStartHour(slot, (startHour + 23) % 24) } }) {
                                Text("−1H")
                            }
                            TextButton(onClick = { viewModel.updateCircadianConfig { it.withStartHour(slot, (startHour + 1) % 24) } }) {
                                Text("+1H")
                            }
                        }
                    }
                }

                // Direct entry into unmistakable Today Edit Mode
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (currentPack != null) "CUSTOMIZE IN EDIT MODE" else "CREATE THEME FOR ${slot.displayName.uppercase()}",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                        color = c.inkSubtle,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StudioJumpChip("Wallpaper", Icons.Outlined.Wallpaper, Modifier.weight(1f)) {
                            editingSlotSheet = null
                            viewModel.startEditingSlot(slot, StudioTab.WALLPAPER)
                        }
                        StudioJumpChip("Sound", Icons.Outlined.GraphicEq, Modifier.weight(1f)) {
                            editingSlotSheet = null
                            viewModel.startEditingSlot(slot, StudioTab.SOUND)
                        }
                        StudioJumpChip("Watch", Icons.Outlined.Watch, Modifier.weight(1f)) {
                            editingSlotSheet = null
                            viewModel.startEditingSlot(slot, StudioTab.WATCH)
                        }
                    }
                }

                HairlineDivider()
                Text(
                    text = "OR PICK A SAVED THEME",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                    color = c.inkSubtle,
                )

                // Quick-fill active pack option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceElevated)
                        .border(1.dp, c.hairline, RoundedCornerShape(12.dp))
                        .clickable {
                            viewModel.assignActivePackToCircadianSlot(slot)
                            editingSlotSheet = null
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(30.dp)
                            .height(54.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .border(1.dp, c.hairline, RoundedCornerShape(7.dp)),
                    ) {
                        CachedWallpaperThumbnail(
                            spec = activePack.wallpaper,
                            dayPhase = slot.previewDayPhase,
                            widthPx = 96,
                            heightPx = 172,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Use active theme", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        Text(
                            text = "Saves ${activePack.name} & assigns to ${slot.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.inkSubtle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("ASSIGN", style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                }

                // Saved packs with mini thumbnails
                savedPacks.forEach { pack ->
                    val selected = pack.id == currentPackId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) c.ink else c.hairline,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                viewModel.updateCircadianConfig { it.withPack(slot, pack.id) }
                                editingSlotSheet = null
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(30.dp)
                                .height(54.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .border(1.dp, c.hairline, RoundedCornerShape(7.dp)),
                        ) {
                            CachedWallpaperThumbnail(
                                spec = pack.wallpaper,
                                dayPhase = slot.previewDayPhase,
                                widthPx = 96,
                                heightPx = 172,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selected) "${pack.name}  ✓" else pack.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${pack.wallpaper.style.displayName} · ${pack.notification.timbre.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkSubtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // None / Unassign option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            viewModel.updateCircadianConfig { it.withPack(slot, null) }
                            editingSlotSheet = null
                        }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (currentPackId == null) "None (unassigned)  ✓" else "Clear assignment (None)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showApplySheet) {
        var staticWp by remember { mutableStateOf(true) }
        var liveWp by remember { mutableStateOf(false) }
        var notify by remember { mutableStateOf(true) }
        var ring by remember { mutableStateOf(true) }
        var alarm by remember { mutableStateOf(false) }
        var haptic by remember { mutableStateOf(true) }

        ModalBottomSheet(
            onDismissRequest = { showApplySheet = false },
            containerColor = c.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Apply ${activePack.name}", style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text(
                    "Choose which parts of this theme to assign natively in Android.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                ApplyToggleRow("Static Wallpaper (Home & Lock)", staticWp) {
                    staticWp = it
                    if (it) liveWp = false
                }
                ApplyToggleRow("Live Wallpaper (Opens Picker)", liveWp) {
                    liveWp = it
                    if (it) staticWp = false
                }
                ApplyToggleRow("Notification Sound", notify) { notify = it }
                ApplyToggleRow("Ringtone", ring) { ring = it }
                ApplyToggleRow("Gentle Alarm", alarm) { alarm = it }
                ApplyToggleRow("Synced Haptics", haptic) { haptic = it }
                Spacer(modifier = Modifier.height(10.dp))
                MonochromeButton(
                    text = "Apply Selected",
                    onClick = {
                        showApplySheet = false
                        viewModel.applyPack(staticWp, liveWp, ring, notify, alarm, haptic)
                    },
                    loading = isBusy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showShareSheet) {
        val seedCode = remember(activePack) { viewModel.exportSeedCode() }
        val qrBitmap = remember(activePack) { viewModel.buildQrCardBitmap() }
        var importText by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showShareSheet = false },
            containerColor = c.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Share / Import Theme Seed", style = MaterialTheme.typography.titleMedium, color = c.ink)
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = "Theme Pack QR Code",
                    modifier = Modifier
                        .size(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, c.hairline, RoundedCornerShape(14.dp)),
                )
                Text(
                    text = seedCode,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                    maxLines = 2,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MonochromeButton(
                        text = "Copy Code",
                        onClick = { clipboard.setText(AnnotatedString(seedCode)) },
                        outlined = true,
                        modifier = Modifier.weight(1f),
                    )
                    MonochromeButton(
                        text = "Share Card",
                        onClick = { viewModel.shareQrCard() },
                        modifier = Modifier.weight(1f),
                    )
                }
                HairlineDivider()
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    label = { Text("Paste STILL1- seed code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                MonochromeButton(
                    text = "Import Seed",
                    onClick = {
                        if (viewModel.importSeedCode(importText)) {
                            showShareSheet = false
                        }
                    },
                    enabled = importText.isNotBlank(),
                    outlined = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun TodayHeaderCard(
    activePack: ThemePack,
    activeSlot: CircadianSlot,
    config: CircadianConfig,
    watchAutoSync: Boolean,
    onToggleAutoShift: (Boolean) -> Unit,
    onTapActive: () -> Unit,
) {
    val c = StillThemeDefaults.colors
    val syncBadges = remember(config.syncAudioHaptics, watchAutoSync) {
        buildList {
            if (config.syncAudioHaptics) add("Sound & haptic sync")
            if (watchAutoSync) add("Watch auto-sync")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(c.surfaceElevated)
            .border(1.dp, c.hairline, RoundedCornerShape(20.dp))
            .clickable(onClick = onTapActive)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(70.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, c.hairline, RoundedCornerShape(10.dp)),
            ) {
                CachedWallpaperThumbnail(
                    spec = activePack.wallpaper,
                    dayPhase = activeSlot.previewDayPhase,
                    widthPx = 108,
                    heightPx = 192,
                    modifier = Modifier.fillMaxSize(),
                    contentDescription = activePack.name,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (config.enabled) "NOW · ${activeSlot.displayName.uppercase()}" else "AUTO-SHIFT PAUSED",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                    color = if (config.enabled) c.positive else c.inkSubtle,
                )
                Text(
                    text = activePack.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (syncBadges.isNotEmpty()) {
                        syncBadges.joinToString(" · ")
                    } else {
                        "${activePack.wallpaper.style.displayName} · ${activePack.notification.timbre.displayName}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Switch(checked = config.enabled, onCheckedChange = onToggleAutoShift)
                Text(
                    text = "AUTO",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 1.2.sp),
                    color = c.inkSubtle,
                )
            }
        }
    }
}

@Composable
private fun TimelineSlotRow(
    slot: CircadianSlot,
    timeRange: String,
    pack: ThemePack?,
    isNow: Boolean,
    autoShiftEnabled: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onOpenSlotSheet: () -> Unit,
    onEnterEditMode: () -> Unit,
    onApplySlot: () -> Unit,
    onUseActive: () -> Unit,
) {
    val c = StillThemeDefaults.colors
    val palette = pack?.let { MinimalPalettes.byId(it.wallpaper.paletteId) }
    val accentColor = palette?.let { Color(0xFF000000L or it.accentHex) } ?: c.ink
    val highlight = isNow && autoShiftEnabled

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left vertical timeline rail + glowing NOW dot
        Column(
            modifier = Modifier
                .width(22.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .weight(1f)
                    .background(if (isFirst) Color.Transparent else c.hairline)
            )
            Box(
                modifier = Modifier
                    .size(if (highlight) 14.dp else 8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            highlight -> accentColor.copy(alpha = 0.24f)
                            pack != null -> accentColor.copy(alpha = 0.55f)
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        width = if (highlight) 1.5.dp else 1.dp,
                        color = when {
                            highlight -> accentColor
                            pack != null -> accentColor
                            else -> c.hairline
                        },
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (highlight) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .weight(1f)
                    .background(if (isLast) Color.Transparent else c.hairline)
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Main Slot Card
        val cardShape = RoundedCornerShape(18.dp)
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 5.dp)
                .clip(cardShape)
                .background(if (highlight) c.surfaceElevated else c.surface)
                .border(
                    width = if (highlight) 1.25.dp else 1.dp,
                    color = if (highlight) accentColor.copy(alpha = 0.55f) else c.hairline,
                    shape = cardShape,
                )
                .clickable(onClick = onOpenSlotSheet)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (pack != null) {
                Box(
                    modifier = Modifier
                        .width(54.dp)
                        .height(94.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .border(1.dp, c.hairline, RoundedCornerShape(11.dp)),
                ) {
                    CachedWallpaperThumbnail(
                        spec = pack.wallpaper,
                        dayPhase = slot.previewDayPhase,
                        widthPx = 144,
                        heightPx = 256,
                        modifier = Modifier.fillMaxSize(),
                        contentDescription = "${slot.displayName} theme preview",
                    )
                }
            } else {
                val dashColor = c.inkSubtle.copy(alpha = 0.45f)
                Box(
                    modifier = Modifier
                        .width(54.dp)
                        .height(94.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .drawBehind {
                            drawRoundRect(
                                color = dashColor,
                                cornerRadius = CornerRadius(11.dp.toPx(), 11.dp.toPx()),
                                style = Stroke(
                                    width = 1.2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                                ),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Assign theme",
                        tint = c.inkSubtle,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = timeRange,
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = if (highlight) accentColor else c.inkSubtle,
                    )
                    if (isNow) {
                        Text(
                            text = if (autoShiftEnabled) "NOW" else "CURRENT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                letterSpacing = 1.4.sp,
                            ),
                            color = if (autoShiftEnabled) accentColor else c.inkSubtle,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(
                                    if (autoShiftEnabled) accentColor.copy(alpha = 0.14f) else c.surfaceElevated
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (autoShiftEnabled) accentColor.copy(alpha = 0.45f) else c.hairline,
                                    shape = RoundedCornerShape(100.dp),
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }

                Text(
                    text = slot.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink,
                )

                if (pack != null) {
                    Text(
                        text = pack.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${pack.wallpaper.style.displayName} · ${pack.notification.timbre.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkSubtle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "EDIT",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                            color = c.ink,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                .clickable(onClick = onEnterEditMode)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                        Text(
                            text = "APPLY",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                            color = c.inkMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                .clickable(onClick = onApplySlot)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                } else {
                    Text(
                        text = "Tap to set time or assign",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSubtle,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "CREATE",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                            color = c.ink,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                .clickable(onClick = onEnterEditMode)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                        Text(
                            text = "USE ACTIVE",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.2.sp),
                            color = c.inkMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                .clickable(onClick = onUseActive)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioJumpChip(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = StillThemeDefaults.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.surfaceElevated)
            .border(1.dp, c.hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = c.ink, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = c.inkMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun ApplyToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = StillThemeDefaults.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.ink)
        Checkbox(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SavedPackCard(
    pack: ThemePack,
    isActive: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StillThemeDefaults.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceElevated)
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) c.ink else c.hairline,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onSelect)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.35f)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, c.hairline, RoundedCornerShape(10.dp)),
        ) {
            CachedWallpaperThumbnail(
                spec = pack.wallpaper,
                dayPhase = 0.5f,
                widthPx = 192,
                heightPx = 144,
                modifier = Modifier.fillMaxSize(),
                contentDescription = pack.name,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f))
                        )
                    )
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(pack.name, style = MaterialTheme.typography.bodyMedium, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    pack.wallpaper.style.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkSubtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete pack",
                    tint = c.inkSubtle,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
