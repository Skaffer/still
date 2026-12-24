package com.still.theme.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.RefreshSchedule
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WallpaperStyle
import com.still.theme.core.model.WallpaperTarget
import com.still.theme.engine.wallpaper.MaterialYouPreviewExtractor
import com.still.theme.platform.StillLiveWallpaperService
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MaterialYouSwatches
import com.still.theme.ui.components.MinimalPillSelector
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.components.TactileSlider
import com.still.theme.ui.components.WallpaperPreviewSurface
import com.still.theme.ui.theme.StillThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperStudioScreen(
    viewModel: StillViewModel,
    spec: WallpaperSpec,
    refreshSchedule: RefreshSchedule,
    dayPhase: Float,
    isBusy: Boolean,
) {
    val c = StillThemeDefaults.colors
    val dm = androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics
    val phoneAspectRatio = (dm.widthPixels.toFloat() / dm.heightPixels.coerceAtLeast(1).toFloat()).coerceIn(0.38f, 0.7f)
    var showTargetSheet by remember { mutableStateOf(false) }

    val effectivePhase = StillLiveWallpaperService.computeEffectiveDayPhase(refreshSchedule, dayPhase)
    val swatches = remember(spec.paletteId, spec.accentShift, effectivePhase) {
        MaterialYouPreviewExtractor.extract(spec, effectivePhase)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .height(340.dp)
                        .aspectRatio(phoneAspectRatio)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, c.hairline, RoundedCornerShape(24.dp)),
                ) {
                    WallpaperPreviewSurface(
                        spec = spec,
                        dayPhase = effectivePhase,
                        modifier = Modifier.fillMaxSize(),
                    )
                    MaterialYouSwatches(
                        swatches = swatches,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(c.surface.copy(alpha = 0.88f))
                            .border(1.dp, c.hairline.copy(alpha = 0.7f), CircleShape)
                            .clickable { viewModel.randomizeWallpaperSeed() }
                            .padding(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Casino,
                            contentDescription = "Randomize Seed",
                            tint = c.ink,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .background(c.surface.copy(alpha = 0.86f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "SEED ${spec.seed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.inkMuted,
                        )
                    }
                }
            }
        }

        // Apply Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MonochromeButton(
                    text = "Set Static",
                    onClick = { showTargetSheet = true },
                    modifier = Modifier.weight(1f),
                    loading = isBusy,
                )
                MonochromeButton(
                    text = "Set Live",
                    onClick = { viewModel.applyLiveWallpaper() },
                    modifier = Modifier.weight(1f),
                    outlined = true,
                )
            }
        }

        // Style Selector (8 styles)
        item {
            Text("STYLE (8)", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalPillSelector(
                items = WallpaperStyle.entries,
                selected = spec.style,
                label = { it.displayName },
                onSelect = { style -> viewModel.updateWallpaper { it.copy(style = style) } },
            )
        }

        // Curated Palettes
        item {
            val activePalette = MinimalPalettes.byId(spec.paletteId)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("PALETTE", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                Text(activePalette.name, style = MaterialTheme.typography.labelSmall, color = c.ink)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MinimalPalettes.ALL.forEach { pal ->
                    val selected = pal.id == spec.paletteId
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) c.ink else c.hairline,
                                shape = CircleShape,
                            )
                            .padding(if (selected) 3.dp else 0.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF000000L or pal.secondaryHex))
                            .clickable {
                                viewModel.updateWallpaper { it.copy(paletteId = pal.id) }
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(16.dp)
                                .background(Color(0xFF000000L or pal.accentHex))
                        )
                    }
                }
            }
        }

        // 4 Style Sliders + Accent Shift
        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TactileSlider(
                    label = spec.style.scaleLabel,
                    value = spec.scale,
                    onValueChange = { v -> viewModel.updateWallpaper { it.copy(scale = v) } },
                )
                TactileSlider(
                    label = spec.style.complexityLabel,
                    value = spec.complexity,
                    onValueChange = { v -> viewModel.updateWallpaper { it.copy(complexity = v) } },
                )
                TactileSlider(
                    label = spec.style.softnessLabel,
                    value = spec.softness,
                    onValueChange = { v -> viewModel.updateWallpaper { it.copy(softness = v) } },
                )
                TactileSlider(
                    label = spec.style.motionLabel,
                    value = spec.motionSpeed,
                    onValueChange = { v -> viewModel.updateWallpaper { it.copy(motionSpeed = v) } },
                )
                TactileSlider(
                    label = "Accent Tweak",
                    value = spec.accentShift,
                    valueRange = -1f..1f,
                    readoutText = "${(spec.accentShift * 100).toInt()}",
                    onValueChange = { v -> viewModel.updateWallpaper { it.copy(accentShift = v) } },
                )
            }
        }

        // Live Parallax & Auto-Refresh
        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tilt Parallax", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(
                        "Subtle live drift on device tilt (pauses in Battery Saver).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted,
                    )
                }
                Switch(
                    checked = spec.tiltParallax,
                    onCheckedChange = { on -> viewModel.updateWallpaper { it.copy(tiltParallax = on) } },
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("AUTO-REFRESH SCHEDULE", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalPillSelector(
                items = RefreshSchedule.entries,
                selected = refreshSchedule,
                label = { it.displayName },
                onSelect = { viewModel.setRefreshSchedule(it) },
            )
        }

        item { Spacer(modifier = Modifier.height(28.dp)) }
    }

    if (showTargetSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTargetSheet = false },
            containerColor = c.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Assign Static Wallpaper", style = MaterialTheme.typography.titleMedium, color = c.ink)
                Text(
                    "Renders at exact native display resolution using the GLSL shader.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkMuted,
                )
                Spacer(modifier = Modifier.height(6.dp))
                WallpaperTarget.entries.forEach { target ->
                    MonochromeButton(
                        text = target.displayName,
                        onClick = {
                            showTargetSheet = false
                            viewModel.applyStaticWallpaper(target)
                        },
                        outlined = target != WallpaperTarget.BOTH,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}
