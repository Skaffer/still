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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.still.theme.core.model.CuratedMotifs
import com.still.theme.core.model.GeneratedAudio
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundMotif
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SoundTimbre
import com.still.theme.core.model.SyncedHapticMode
import com.still.theme.core.model.WallpaperStyle
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MinimalPillSelector
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.components.TactileSlider
import com.still.theme.ui.components.WaveformVisualizer
import com.still.theme.ui.theme.StillThemeDefaults
import kotlin.math.roundToInt

@Composable
fun SoundStudioScreen(
    viewModel: StillViewModel,
    activeMode: SoundMode,
    spec: SoundSpec,
    activeWallpaperStyle: WallpaperStyle,
    generatedAudio: GeneratedAudio?,
    syncedHapticMode: SyncedHapticMode,
    editingSlotLabel: String? = null,
    isBusy: Boolean,
) {
    val c = StillThemeDefaults.colors
    val isPlaying by viewModel.soundPlayer.isPlaying.collectAsState()
    val progress by viewModel.soundPlayer.progress.collectAsState()
    val motifOptions = CuratedMotifs.forMode(activeMode, spec.timbre)
    val activeMotif = CuratedMotifs.resolve(activeMode, spec.motifId, spec.timbre)
    val matchedVoice = SoundTimbre.forWallpaper(activeWallpaperStyle)
    val isMatchedToWallpaper = spec.timbre == matchedVoice
    val isEditingSlot = editingSlotLabel != null

    val toneValue = (1f - spec.warmth).coerceIn(0f, 1f)
    val toneReadout = when {
        toneValue < 0.34f -> "Velvet"
        toneValue < 0.68f -> "Balanced"
        else -> "Bright"
    }
    val semitoneShift = ((spec.pitch.coerceIn(0f, 1f) - 0.5f) * 12f).roundToInt()
    val pitchReadout = when {
        semitoneShift > 0 -> "+$semitoneShift st"
        semitoneShift < 0 -> "$semitoneShift st"
        else -> "Natural"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned mode switcher + crisp playback card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MinimalPillSelector(
                items = SoundMode.entries,
                selected = activeMode,
                label = { it.displayName },
                onSelect = { viewModel.selectSoundMode(it) },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(1.dp, c.hairline, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${spec.timbre.displayName} · ${activeMotif.name}",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (activeMotif.subtitle.isNotBlank()) {
                            Text(
                                text = activeMotif.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkMuted,
                                maxLines = 1,
                            )
                        }
                    }
                    val durText = generatedAudio?.let { "%.2fs".format(it.durationMs / 1000f) } ?: "—"
                    Text(
                        text = durText,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkSubtle,
                    )
                }

                WaveformVisualizer(
                    samples = generatedAudio?.waveformPreview ?: List(48) { 0.12f },
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surfaceElevated)
                            .border(1.dp, c.hairline, RoundedCornerShape(12.dp))
                            .clickable { viewModel.toggleSoundPlayback() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlaying) "Stop" else "Play",
                            tint = c.ink,
                        )
                    }
                    if (isEditingSlot) {
                        Text(
                            text = "Tap any sound card below to audition for $editingSlotLabel. Tap DONE above to save.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkMuted,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        MonochromeButton(
                            text = "Set Default ${activeMode.displayName}",
                            onClick = { viewModel.assignCurrentSound() },
                            loading = isBusy,
                            modifier = Modifier.weight(1f).height(44.dp),
                        )
                    }
                }
            }
        }

        HairlineDivider()

        // Streamlined controls tray: Voice, 2x2 Tactile Sound Cards, 2 Dramatic Sliders, Synced Haptics
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "SIGNATURE INSTRUMENT",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                        color = c.inkSubtle,
                    )
                    if (!isMatchedToWallpaper) {
                        Text(
                            text = "MATCH ${matchedVoice.displayName.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.ink,
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                .clickable { viewModel.matchSoundVoiceToWallpaper(autoPreview = true) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    } else {
                        Text(
                            text = "MATCHES WALLPAPER",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.positive,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                MinimalPillSelector(
                    items = SoundTimbre.entries,
                    selected = spec.timbre,
                    label = { it.displayName },
                    onSelect = { t -> viewModel.updateActiveSound(autoPreview = true) { it.copy(timbre = t) } },
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = spec.timbre.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
            }

            // 2x2 Tactile Sound Cards — tap any card to audition instantly with live synced haptic pulse
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SOUNDS · TAP TO AUDITION",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                        color = c.inkSubtle,
                    )
                    val rows = motifOptions.chunked(2)
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { motif ->
                                SoundCardTile(
                                    motif = motif,
                                    selected = motif.id == activeMotif.id,
                                    onClick = {
                                        viewModel.updateActiveSound(autoPreview = true) {
                                            it.copy(motifId = motif.id)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Just 2 wide, immediately audible controls: Tone & Pitch
            item {
                HairlineDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TactileSlider(
                        label = "Tone",
                        value = toneValue,
                        readoutText = toneReadout,
                        onValueChange = { v -> viewModel.updateActiveSound { it.copy(warmth = (1f - v).coerceIn(0f, 1f)) } },
                        onValueChangeFinished = { viewModel.previewActiveSound() },
                    )
                    TactileSlider(
                        label = "Pitch",
                        value = spec.pitch,
                        readoutText = pitchReadout,
                        onValueChange = { v -> viewModel.updateActiveSound { it.copy(pitch = v) } },
                        onValueChangeFinished = { viewModel.previewActiveSound() },
                    )
                }
            }

            // Clean 3-state Synced Haptics selector (replaces the entire old Haptics tab!)
            item {
                HairlineDivider()
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surface)
                        .border(1.dp, c.hairline, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "SYNCED HAPTICS",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                            color = c.inkSubtle,
                        )
                        Text(
                            text = "Automatically pulses in exact rhythm with your sound.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkMuted,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SyncedHapticMode.entries.forEach { mode ->
                            val selected = mode == syncedHapticMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(if (selected) c.ink else c.surfaceElevated)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) c.ink else c.hairline,
                                        shape = RoundedCornerShape(100.dp),
                                    )
                                    .clickable { viewModel.setSyncedHapticMode(mode) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = mode.displayName.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                                    color = if (selected) c.canvas else c.inkMuted,
                                )
                            }
                        }
                    }
                    Text(
                        text = "Need haptics in Vibrate-only mode too? Enable Notification Listener in Settings.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkSubtle,
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SoundCardTile(
    motif: SoundMotif,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StillThemeDefaults.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) c.surfaceElevated else c.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) c.ink else c.hairline,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = motif.name,
            style = MaterialTheme.typography.bodyMedium,
            color = c.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (motif.subtitle.isNotBlank()) {
            Text(
                text = motif.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) c.inkMuted else c.inkSubtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
