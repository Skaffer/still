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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.still.theme.core.model.CuratedMotifs
import com.still.theme.core.model.GeneratedAudio
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SoundTimbre
import com.still.theme.core.model.WallpaperStyle
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MinimalPillSelector
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.components.TactileSlider
import com.still.theme.ui.components.WaveformVisualizer
import com.still.theme.ui.theme.StillThemeDefaults

@Composable
fun SoundStudioScreen(
    viewModel: StillViewModel,
    activeMode: SoundMode,
    spec: SoundSpec,
    activeWallpaperStyle: WallpaperStyle,
    generatedAudio: GeneratedAudio?,
    embedHaptics: Boolean,
    isBusy: Boolean,
) {
    val c = StillThemeDefaults.colors
    val isPlaying by viewModel.soundPlayer.isPlaying.collectAsState()
    val progress by viewModel.soundPlayer.progress.collectAsState()
    val motifOptions = CuratedMotifs.forMode(activeMode, spec.timbre)
    val activeMotif = CuratedMotifs.resolve(activeMode, spec.motifId, spec.timbre)
    val matchedVoice = SoundTimbre.forWallpaper(activeWallpaperStyle)
    val isMatchedToWallpaper = spec.timbre == matchedVoice

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned mode switcher + waveform/playback card (matches Wallpaper Studio ergonomics)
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
                    Text(
                        text = "${spec.timbre.displayName} · ${activeMotif.name}",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink,
                    )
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
                        .height(54.dp),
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
                    MonochromeButton(
                        text = "Assign as Default ${activeMode.displayName}",
                        onClick = { viewModel.assignCurrentSound() },
                        loading = isBusy,
                        modifier = Modifier.weight(1f).height(44.dp),
                    )
                }
            }
        }

        HairlineDivider()

        // Scrollable controls tray underneath
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("SIGNATURE VOICE", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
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

            item {
                Text("MOTIF", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                Spacer(modifier = Modifier.height(8.dp))
                MinimalPillSelector(
                    items = motifOptions,
                    selected = activeMotif,
                    label = { it.name },
                    onSelect = { m -> viewModel.updateActiveSound(autoPreview = true) { it.copy(motifId = m.id) } },
                )
            }

            item {
                HairlineDivider()
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TactileSlider(
                        label = "Pitch",
                        value = spec.pitch,
                        onValueChange = { v -> viewModel.updateActiveSound { it.copy(pitch = v) } },
                        onValueChangeFinished = { viewModel.previewActiveSound() },
                    )
                    TactileSlider(
                        label = "Warmth",
                        value = spec.warmth,
                        onValueChange = { v -> viewModel.updateActiveSound { it.copy(warmth = v) } },
                        onValueChangeFinished = { viewModel.previewActiveSound() },
                    )
                    TactileSlider(
                        label = "Speed",
                        value = spec.speedDecay,
                        onValueChange = { v -> viewModel.updateActiveSound { it.copy(speedDecay = v) } },
                        onValueChangeFinished = { viewModel.previewActiveSound() },
                    )
                    TactileSlider(
                        label = "Space",
                        value = spec.space,
                        onValueChange = { v -> viewModel.updateActiveSound { it.copy(space = v) } },
                        onValueChangeFinished = { viewModel.previewActiveSound() },
                    )
                }
            }

            item {
                HairlineDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Embed Synced Haptics", style = MaterialTheme.typography.titleMedium, color = c.ink)
                        Text(
                            "Embeds haptic channel when supported; otherwise saves clean stereo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkMuted,
                        )
                    }
                    Switch(
                        checked = embedHaptics,
                        onCheckedChange = { viewModel.setEmbedHaptics(it) },
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}
