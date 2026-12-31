package com.still.theme.ui.screens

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.ThemePack
import com.still.theme.engine.wallpaper.CachedWallpaperThumbnail
import com.still.theme.launcher.CircadianConfig
import com.still.theme.launcher.CircadianSlot
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.theme.StillThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveThemeSheet(
    activePack: ThemePack,
    existingSaved: ThemePack?,
    circadianConfig: CircadianConfig,
    editingSlot: CircadianSlot?,
    dayPhase: Float,
    isLiveWallpaperActive: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, saveAsNew: Boolean, assignedSlots: Set<CircadianSlot>, applyWallpaperNow: Boolean) -> Unit,
) {
    val c = StillThemeDefaults.colors
    val palette = MinimalPalettes.byId(activePack.wallpaper.paletteId)
    val suggestedNewName = remember(activePack.wallpaper.style, activePack.wallpaper.paletteId, activePack.seed) {
        "${activePack.wallpaper.style.displayName} · ${palette.name}"
    }

    var saveAsNew by remember(existingSaved?.id) { mutableStateOf(existingSaved == null) }
    var nameText by remember(activePack.id, existingSaved?.name) {
        mutableStateOf(existingSaved?.name ?: suggestedNewName)
    }

    val initialSlots = remember(activePack.id, editingSlot, circadianConfig) {
        buildSet {
            CircadianSlot.entries.forEach { slot ->
                if (circadianConfig.packIdFor(slot) == activePack.id) add(slot)
            }
            if (editingSlot != null) add(editingSlot)
        }
    }
    var selectedSlots by remember(activePack.id, editingSlot) { mutableStateOf(initialSlots) }
    var applyNow by remember { mutableStateOf(false) }

    val primaryLabel = when {
        existingSaved != null && !saveAsNew && selectedSlots.isNotEmpty() ->
            "Update & Assign (${selectedSlots.size})"
        existingSaved != null && !saveAsNew ->
            "Update Theme"
        selectedSlots.isNotEmpty() ->
            "Save & Assign (${selectedSlots.joinToString(", ") { it.shortLabel() }})"
        else ->
            "Save to Library"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header with mini cached shader preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(78.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, c.hairline, RoundedCornerShape(10.dp)),
                ) {
                    CachedWallpaperThumbnail(
                        spec = activePack.wallpaper,
                        dayPhase = editingSlot?.previewDayPhase ?: dayPhase,
                        widthPx = 112,
                        heightPx = 200,
                        modifier = Modifier.fillMaxSize(),
                        contentDescription = activePack.name,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (existingSaved != null && !saveAsNew) "UPDATE THEME" else "SAVE THEME",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp),
                        color = c.inkSubtle,
                    )
                    Text(
                        text = activePack.wallpaper.style.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${palette.name} · ${activePack.notification.timbre.displayName} · ${activePack.haptic.style.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Update vs Save as New toggle (prevents accidentally overwriting a saved theme!)
            if (existingSaved != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SaveModePill(
                        text = "Update \"${existingSaved.name}\"",
                        selected = !saveAsNew,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            saveAsNew = false
                            if (nameText == suggestedNewName) nameText = existingSaved.name
                        },
                    )
                    SaveModePill(
                        text = "Save as New",
                        selected = saveAsNew,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            saveAsNew = true
                            if (nameText == existingSaved.name) nameText = suggestedNewName
                        },
                    )
                }
            }

            // Editable Name field
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                label = { Text("Theme name") },
                placeholder = { Text(suggestedNewName) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Direct "Add to Today" multi-select slot chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ADD TO TODAY TIMELINE (OPTIONAL)",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                    color = c.inkSubtle,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircadianSlot.entries.forEach { slot ->
                        val checked = slot in selectedSlots
                        val subLabel = circadianConfig.startHourFor(slot)?.let { "%02d:00".format(it) } ?: "DND"
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (checked) c.ink else c.surfaceElevated)
                                .border(
                                    width = 1.dp,
                                    color = if (checked) c.ink else c.hairline,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    selectedSlots = if (checked) selectedSlots - slot else selectedSlots + slot
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = slot.shortLabel(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = if (checked) c.canvas else c.ink,
                                maxLines = 1,
                            )
                            Text(
                                text = subLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (checked) c.canvas.copy(alpha = 0.72f) else c.inkSubtle,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            HairlineDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { applyNow = !applyNow },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isLiveWallpaperActive) "Update live wallpaper now" else "Apply wallpaper now",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink,
                    )
                    Text(
                        text = "Also keeps your phone screen in sync with this save.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkSubtle,
                    )
                }
                Checkbox(checked = applyNow, onCheckedChange = { applyNow = it })
            }

            MonochromeButton(
                text = primaryLabel,
                onClick = {
                    val finalName = nameText.trim().ifBlank { suggestedNewName }
                    onSave(finalName, saveAsNew, selectedSlots, applyNow)
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SaveModePill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = StillThemeDefaults.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(100.dp))
            .background(if (selected) c.ink else c.surfaceElevated)
            .border(1.dp, if (selected) c.ink else c.hairline, RoundedCornerShape(100.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) c.canvas else c.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun CircadianSlot.shortLabel(): String = when (this) {
    CircadianSlot.MORNING -> "Morning"
    CircadianSlot.DAY -> "Day"
    CircadianSlot.NIGHT -> "Night"
    CircadianSlot.FOCUS -> "Focus"
}
