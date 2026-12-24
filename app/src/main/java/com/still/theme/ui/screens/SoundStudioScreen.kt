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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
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
import com.still.theme.core.model.GeneratedAudio
import com.still.theme.core.model.MusicalScale
import com.still.theme.core.model.SoundMode
import com.still.theme.core.model.SoundSpec
import com.still.theme.core.model.SoundTimbre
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
    generatedAudio: GeneratedAudio?,
    embedHaptics: Boolean,
    isBusy: Boolean,
) {
    val c = StillThemeDefaults.colors
    val isPlaying by viewModel.soundPlayer.isPlaying.collectAsState()
    val progress by viewModel.soundPlayer.progress.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            MinimalPillSelector(
                items = SoundMode.entries,
                selected = activeMode,
                label = { it.displayName },
                onSelect = { viewModel.selectSoundMode(it) },
            )
        }

        // Waveform & Playback Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.surface)
                    .border(1.dp, c.hairline, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(spec.timbre.displayName, style = MaterialTheme.typography.titleMedium, color = c.ink)
                        val durText = generatedAudio?.let { "%.1fs".format(it.durationMs / 1000f) } ?: "—"
                        Text(
                            "${activeMode.displayName.uppercase()} · $durText · SEED ${spec.seed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.inkSubtle,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.surfaceElevated)
                            .clickable { viewModel.randomizeSoundSeed() }
                            .padding(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Casino,
                            contentDescription = "Randomize Seed",
                            tint = c.ink,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                WaveformVisualizer(
                    samples = generatedAudio?.waveformPreview ?: List(48) { 0.15f },
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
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
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Timbre Selector (Digital-first for Notifications, full palette for Ringtones/Alarms)
        item {
            val isNotif = activeMode == SoundMode.NOTIFICATION
            Text(
                text = if (isNotif) "DIGITAL TONE" else "SOUND TIMBRE",
                style = MaterialTheme.typography.labelSmall,
                color = c.inkSubtle,
            )
            Spacer(modifier = Modifier.height(8.dp))
            val timbreOptions = if (isNotif) {
                SoundTimbre.DIGITAL_LIST
            } else {
                SoundTimbre.MUSICAL_LIST
            }
            MinimalPillSelector(
                items = timbreOptions,
                selected = spec.timbre,
                label = { it.displayName },
                onSelect = { t -> viewModel.updateActiveSound { it.copy(timbre = t) } },
            )
        }

        // Scale Selector
        item {
            Text("MUSICAL SCALE", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalPillSelector(
                items = MusicalScale.entries,
                selected = spec.scale,
                label = { it.displayName },
                onSelect = { s -> viewModel.updateActiveSound { it.copy(scale = s) } },
            )
        }

        // 4 Simple Acoustic Sliders
        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TactileSlider(
                    label = "Tone / Warmth",
                    value = spec.warmth,
                    onValueChange = { v -> viewModel.updateActiveSound { it.copy(warmth = v) } },
                )
                TactileSlider(
                    label = "Pitch",
                    value = spec.pitch,
                    onValueChange = { v -> viewModel.updateActiveSound { it.copy(pitch = v) } },
                )
                TactileSlider(
                    label = "Speed / Decay",
                    value = spec.speedDecay,
                    onValueChange = { v -> viewModel.updateActiveSound { it.copy(speedDecay = v) } },
                )
                TactileSlider(
                    label = "Complexity",
                    value = spec.complexity,
                    onValueChange = { v -> viewModel.updateActiveSound { it.copy(complexity = v) } },
                )
            }
        }

        // Audio-coupled haptic embedding toggle
        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Embed Synced Haptics", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(
                        "Writes an ANDROID_HAPTIC channel inside exported OGG tones for Pixel & stock Android.",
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

        item { Spacer(modifier = Modifier.height(28.dp)) }
    }
}
