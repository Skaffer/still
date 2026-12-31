package com.still.theme.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    editingSlotLabel: String? = null,
    isBusy: Boolean,
) {
    val c = StillThemeDefaults.colors
    val dm = LocalContext.current.resources.displayMetrics
    val phoneAspectRatio = (dm.widthPixels.toFloat() / dm.heightPixels.coerceAtLeast(1).toFloat()).coerceIn(0.38f, 0.7f)
    var showTargetSheet by remember { mutableStateOf(false) }
    var showFullscreenPreview by remember { mutableStateOf(false) }
    var fineTuneExpanded by remember { mutableStateOf(false) }
    val isLiveActive by viewModel.isLiveWallpaperActive.collectAsState()
    val canRevert by viewModel.canRevertWallpaper.collectAsState()
    val isEditingSlot = editingSlotLabel != null

    val effectivePhase = StillLiveWallpaperService.computeEffectiveDayPhase(refreshSchedule, dayPhase)
    val swatches = remember(spec.paletteId, spec.accentShift, effectivePhase) {
        MaterialYouPreviewExtractor.extract(spec, effectivePhase)
    }
    val activePalette = MinimalPalettes.byId(spec.paletteId)

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned preview & primary controls — always visible while adjusting sliders
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .height(216.dp)
                    .aspectRatio(phoneAspectRatio)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, c.hairline, RoundedCornerShape(18.dp)),
            ) {
                WallpaperPreviewSurface(
                    spec = spec,
                    dayPhase = effectivePhase,
                    enableTouchRipples = true,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(c.surface.copy(alpha = 0.85f))
                        .clickable { showFullscreenPreview = true }
                        .padding(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.OpenInFull,
                        contentDescription = "Expand preview",
                        tint = c.ink,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = spec.style.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = c.ink,
                            maxLines = 1,
                        )
                        Text(
                            text = "${activePalette.name} · #${spec.seed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.inkSubtle,
                            maxLines = 1,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (canRevert) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(c.surfaceElevated)
                                    .border(1.dp, c.hairline, CircleShape)
                                    .clickable { viewModel.revertWallpaper() }
                                    .padding(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                                    contentDescription = "Revert to saved",
                                    tint = c.ink,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(c.surfaceElevated)
                                .border(1.dp, c.hairline, CircleShape)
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
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MaterialYouSwatches(swatches = swatches)
                    if (isLiveActive) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(c.positive.copy(alpha = 0.14f))
                                .border(1.dp, c.positive.copy(alpha = 0.4f), RoundedCornerShape(100.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text("LIVE", style = MaterialTheme.typography.labelSmall, color = c.positive)
                        }
                    }
                }

                if (isEditingSlot) {
                    Text(
                        text = "Editing $editingSlotLabel theme. Tap DONE above to save to your schedule.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkMuted,
                    )
                } else {
                    MonochromeButton(
                        text = "Set Static",
                        onClick = { showTargetSheet = true },
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        loading = isBusy,
                    )
                    MonochromeButton(
                        text = if (isLiveActive) "Update Live" else "Set Live",
                        onClick = { viewModel.applyLiveWallpaper() },
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        outlined = true,
                    )
                }
            }
        }

        HairlineDivider()

        // Scrollable controls tray underneath the pinned preview
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                MinimalPillSelector(
                    items = WallpaperStyle.entries,
                    selected = spec.style,
                    label = { it.displayName },
                    onSelect = { style -> viewModel.updateWallpaper { it.copy(style = style) } },
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    MinimalPalettes.ALL.forEach { pal ->
                        val selected = pal.id == spec.paletteId
                        Box(
                            modifier = Modifier
                                .size(30.dp)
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
                                    .size(13.dp)
                                    .background(Color(0xFF000000L or pal.accentHex))
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                }
            }

            item {
                HairlineDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surface)
                        .border(1.dp, c.hairline, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { fineTuneExpanded = !fineTuneExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("FINE TUNE", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                            Text(
                                text = "Position, tilt parallax, touch reaction & daylight",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkMuted,
                            )
                        }
                        Icon(
                            imageVector = if (fineTuneExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (fineTuneExpanded) "Collapse Fine Tune" else "Expand Fine Tune",
                            tint = c.inkSubtle,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    AnimatedVisibility(
                        visible = fineTuneExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HairlineDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("POSITION", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                                if (spec.offsetX != 0f || spec.offsetY != 0f) {
                                    Text(
                                        text = "CENTER",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.inkMuted,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(100.dp))
                                            .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                                            .clickable {
                                                viewModel.updateWallpaper { it.copy(offsetX = 0f, offsetY = 0f) }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            TactileSlider(
                                label = "Horizontal",
                                value = spec.offsetX,
                                valueRange = -1f..1f,
                                readoutText = "${(spec.offsetX * 100).toInt()}",
                                onValueChange = { v -> viewModel.updateWallpaper { it.copy(offsetX = v) } },
                            )
                            TactileSlider(
                                label = "Vertical",
                                value = spec.offsetY,
                                valueRange = -1f..1f,
                                readoutText = "${(spec.offsetY * 100).toInt()}",
                                onValueChange = { v -> viewModel.updateWallpaper { it.copy(offsetY = v) } },
                            )
                            HairlineDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Tilt Parallax", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                                    Text(
                                        "Subtle live drift on device tilt.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.inkSubtle,
                                    )
                                }
                                Switch(
                                    checked = spec.tiltParallax,
                                    onCheckedChange = { on -> viewModel.updateWallpaper { it.copy(tiltParallax = on) } },
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Touch Reaction", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                                    Text(
                                        "Style-specific pulse when tapping empty space.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.inkSubtle,
                                    )
                                }
                                Switch(
                                    checked = spec.touchRipples,
                                    onCheckedChange = { on -> viewModel.updateWallpaper { it.copy(touchRipples = on) } },
                                )
                            }
                            HairlineDivider()
                            Text("DAYLIGHT SHIFT", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                            MinimalPillSelector(
                                items = RefreshSchedule.entries,
                                selected = refreshSchedule,
                                label = { it.displayName },
                                onSelect = { viewModel.setRefreshSchedule(it) },
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showFullscreenPreview) {
        Dialog(
            onDismissRequest = { showFullscreenPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
            ) {
                WallpaperPreviewSurface(
                    spec = spec,
                    dayPhase = effectivePhase,
                    enableTouchRipples = true,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 42.dp, end = 20.dp)
                        .clip(CircleShape)
                        .background(c.surface.copy(alpha = 0.85f))
                        .border(1.dp, c.hairline.copy(alpha = 0.6f), CircleShape)
                        .clickable { showFullscreenPreview = false }
                        .padding(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close preview",
                        tint = c.ink,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 36.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(c.surface.copy(alpha = 0.82f))
                        .border(1.dp, c.hairline.copy(alpha = 0.6f), RoundedCornerShape(100.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = if (spec.touchRipples) "TAP ANYWHERE FOR RIPPLE" else "FULLSCREEN PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.ink,
                    )
                }
            }
        }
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
