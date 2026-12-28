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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.ThemePack
import com.still.theme.engine.wallpaper.MaterialYouPreviewExtractor
import com.still.theme.launcher.CircadianConfig
import com.still.theme.launcher.CircadianManager
import com.still.theme.launcher.CircadianSlot
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MaterialYouSwatches
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.components.WallpaperPreviewSurface
import com.still.theme.ui.theme.StillThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PacksScreen(
    viewModel: StillViewModel,
    activePack: ThemePack,
    savedPacks: List<ThemePack>,
    circadianConfig: CircadianConfig,
    isBusy: Boolean,
) {
    val c = StillThemeDefaults.colors
    val dm = androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics
    val phoneAspectRatio = (dm.widthPixels.toFloat() / dm.heightPixels.coerceAtLeast(1).toFloat()).coerceIn(0.38f, 0.7f)
    val clipboard = LocalClipboardManager.current
    var showApplySheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var editingSlot by remember { mutableStateOf<CircadianSlot?>(null) }

    val swatches = remember(activePack.wallpaper.paletteId, activePack.wallpaper.accentShift) {
        MaterialYouPreviewExtractor.extract(activePack.wallpaper)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "COHESIVE THEME PACK",
                style = MaterialTheme.typography.labelSmall,
                color = c.inkSubtle,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = activePack.name,
                style = MaterialTheme.typography.headlineMedium,
                color = c.ink,
            )
        }

        // Hero Preview Card (exact phone aspect ratio)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(c.surfaceElevated)
                    .border(1.dp, c.hairline, RoundedCornerShape(22.dp))
                    .padding(vertical = 18.dp, horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .height(236.dp)
                            .aspectRatio(phoneAspectRatio)
                            .clip(RoundedCornerShape(18.dp))
                            .border(1.dp, c.hairline, RoundedCornerShape(18.dp)),
                    ) {
                        WallpaperPreviewSurface(
                            spec = activePack.wallpaper,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MaterialYouSwatches(swatches = swatches)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("WALLPAPER", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                            Text(activePack.wallpaper.style.displayName, style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("SOUND", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                            Text(activePack.ringtone.timbre.displayName, style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("HAPTIC", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                            Text(activePack.haptic.style.displayName, style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        }
                    }
                }
            }
        }

        // Action Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MonochromeButton(
                    text = "Generate",
                    onClick = { viewModel.generateNewCohesivePack() },
                    modifier = Modifier.weight(1f),
                    outlined = true,
                )
                MonochromeButton(
                    text = "Apply Pack",
                    onClick = { showApplySheet = true },
                    modifier = Modifier.weight(1f),
                    loading = isBusy,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MonochromeButton(
                    text = "Save",
                    onClick = { viewModel.saveActivePack() },
                    modifier = Modifier.weight(1f),
                    outlined = true,
                )
                MonochromeButton(
                    text = "Seed / QR",
                    onClick = { showShareSheet = true },
                    modifier = Modifier.weight(1f),
                    outlined = true,
                )
            }
        }

        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(14.dp))
            CircadianStillCard(
                config = circadianConfig,
                savedPacks = savedPacks,
                onToggleEnabled = { on -> viewModel.updateCircadianConfig { it.copy(enabled = on) } },
                onToggleAudioSync = { on -> viewModel.updateCircadianConfig { it.copy(syncAudioHaptics = on) } },
                onEditSlot = { slot -> editingSlot = slot },
                onPreviewSlot = { slot -> viewModel.previewCircadianSlot(slot) },
            )
        }

        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "SAVED LIBRARY (${savedPacks.size})",
                style = MaterialTheme.typography.labelSmall,
                color = c.inkSubtle,
            )
        }

        // 2-column grid of saved packs
        val rows = savedPacks.chunked(2)
        items(rows.size) { rowIdx ->
            val pair = rows[rowIdx]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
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

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    editingSlot?.let { slot ->
        val currentPackId = circadianConfig.packIdFor(slot)
        val startHour = when (slot) {
            CircadianSlot.MORNING -> circadianConfig.morningHour
            CircadianSlot.DAY -> circadianConfig.dayHour
            CircadianSlot.NIGHT -> circadianConfig.nightHour
            CircadianSlot.FOCUS -> null
        }
        ModalBottomSheet(
            onDismissRequest = { editingSlot = null },
            containerColor = c.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("${slot.displayName.uppercase()} THEME", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp), color = c.inkSubtle)
                if (startHour != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Starts at %02d:00".format(startHour), style = MaterialTheme.typography.bodyMedium, color = c.ink)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { viewModel.updateCircadianConfig { it.withStartHour(slot, (startHour + 23) % 24) } }) {
                                Text("−1H")
                            }
                            TextButton(onClick = { viewModel.updateCircadianConfig { it.withStartHour(slot, (startHour + 1) % 24) } }) {
                                Text("+1H")
                            }
                        }
                    }
                    HairlineDivider()
                }
                Text("ASSIGNED PACK", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.updateCircadianConfig { it.withPack(slot, null) }
                            editingSlot = null
                        }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(if (currentPackId == null) "None  ✓" else "None", style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
                }
                savedPacks.forEach { pack ->
                    val pal = MinimalPalettes.byId(pack.wallpaper.paletteId)
                    val selected = pack.id == currentPackId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, if (selected) c.ink else c.hairline, RoundedCornerShape(10.dp))
                            .clickable {
                                viewModel.updateCircadianConfig { it.withPack(slot, pack.id) }
                                editingSlot = null
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF000000L or pal.accentHex))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (selected) "${pack.name}  ✓" else pack.name, style = MaterialTheme.typography.bodyMedium, color = c.ink)
                            Text(pack.wallpaper.style.displayName, style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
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
                    "Choose which parts of this pack to assign natively in Android.",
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
                ApplyToggleRow("Global Notification Haptic", haptic) { haptic = it }
                Spacer(modifier = Modifier.height(10.dp))
                MonochromeButton(
                    text = "Apply Selected",
                    onClick = {
                        showApplySheet = false
                        viewModel.applyPack(staticWp, liveWp, ring, notify, alarm, haptic)
                    },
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
                Text("Share / Import Seed", style = MaterialTheme.typography.titleMedium, color = c.ink)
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
private fun CircadianStillCard(
    config: CircadianConfig,
    savedPacks: List<ThemePack>,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleAudioSync: (Boolean) -> Unit,
    onEditSlot: (CircadianSlot) -> Unit,
    onPreviewSlot: (CircadianSlot) -> Unit,
) {
    val c = StillThemeDefaults.colors
    val byId = remember(savedPacks) { savedPacks.associateBy { it.id } }
    val activeSlot = remember(config) {
        CircadianManager.resolveActiveSlot(CircadianManager.currentHourOfDay(), false, config)
    }
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surface)
            .border(1.dp, c.hairline, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("CIRCADIAN STILL", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp), color = c.inkSubtle)
                Text(
                    text = if (config.enabled) "Active · ${activeSlot.displayName}" else "Auto-shift by time of day & DND",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = c.inkSubtle,
                    modifier = Modifier.size(20.dp),
                )
                Switch(checked = config.enabled, onCheckedChange = onToggleEnabled)
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HairlineDivider()

                CircadianSlot.entries.forEach { slot ->
                    val pack = config.packIdFor(slot)?.let { byId[it] }
                    val pal = pack?.let { MinimalPalettes.byId(it.wallpaper.paletteId) }
                    val timeLabel = when (slot) {
                        CircadianSlot.MORNING -> "%02d:00".format(config.morningHour)
                        CircadianSlot.DAY -> "%02d:00".format(config.dayHour)
                        CircadianSlot.NIGHT -> "%02d:00".format(config.nightHour)
                        CircadianSlot.FOCUS -> "DND"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditSlot(slot) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (config.enabled && activeSlot == slot) c.ink else c.inkSubtle,
                            modifier = Modifier.width(42.dp),
                        )
                        if (pal != null) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF000000L or pal.accentHex))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(slot.displayName, style = MaterialTheme.typography.bodyMedium, color = c.ink)
                            Text(
                                text = pack?.let { "${it.name} · ${it.wallpaper.style.displayName}" } ?: "Tap to assign pack",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkSubtle,
                                maxLines = 1,
                            )
                        }
                        if (pack != null) {
                            Text(
                                text = "TEST",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkMuted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                    .clickable { onPreviewSlot(slot) }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                HairlineDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Also sync notification sound & haptic", style = MaterialTheme.typography.bodySmall, color = c.ink)
                        Text("Requires Modify system settings", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                    }
                    Switch(checked = config.syncAudioHaptics, onCheckedChange = onToggleAudioSync)
                }
            }
        }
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
    val pal = MinimalPalettes.byId(pack.wallpaper.paletteId)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) c.ink else c.hairline,
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onSelect)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Minimal palette strip preview (fast & battery-free for list items)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp)),
        ) {
            listOf(pal.bgHex, pal.primaryHex, pal.secondaryHex, pal.accentHex).forEach { hex ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(Color(0xFF000000L or hex))
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(pack.name, style = MaterialTheme.typography.bodyMedium, color = c.ink, maxLines = 1)
                Text(
                    pack.wallpaper.style.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkSubtle,
                    maxLines = 1,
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
