package com.still.theme.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WatchClockStyle
import com.still.theme.core.model.WatchFaceSpec
import com.still.theme.platform.DownloadState
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MinimalPillSelector
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.components.TactileSlider
import com.still.theme.ui.components.WallpaperPreviewSurface
import com.still.theme.ui.theme.StillThemeDefaults
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WatchStudioScreen(
    viewModel: StillViewModel,
    wallpaperSpec: WallpaperSpec,
    watchSpec: WatchFaceSpec,
    dayPhase: Float,
    isBusy: Boolean,
) {
    val c = StillThemeDefaults.colors
    var previewAmbient by remember { mutableStateOf(false) }
    val watchDl by viewModel.watchDownloadState.collectAsState()
    val palette = MinimalPalettes.byId(wallpaperSpec.paletteId)
    val inkColor = if (previewAmbient) {
        Color(0xFFB5B2AA)
    } else if (palette.isDark || watchSpec.backgroundDim >= 0.45f) {
        Color(0xFFF5F3EE)
    } else {
        Color(0xFF181816)
    }
    val accentColor = if (previewAmbient) Color(0xFF6E6C66) else Color(0xFF000000L or palette.accentHex)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                // Circular Pixel Watch 2 live preview
                Box(
                    modifier = Modifier
                        .size(244.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(8.dp, Color(0xFF232321), CircleShape)
                        .border(1.dp, c.hairline, CircleShape)
                        .clickable { previewAmbient = !previewAmbient },
                    contentAlignment = Alignment.Center,
                ) {
                    if (!previewAmbient && watchSpec.showBackgroundArt) {
                        WallpaperPreviewSurface(
                            spec = wallpaperSpec,
                            dayPhase = dayPhase,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = watchSpec.backgroundDim.coerceIn(0f, 0.85f)))
                        )
                    }

                    // Preview complication slots (Top Date + Left Battery + Right Steps)
                    Text(
                        text = "THU 24",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp, fontSize = 9.sp),
                        color = inkColor.copy(alpha = if (previewAmbient) 0.55f else 0.82f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 34.dp),
                    )
                    WatchComplicationRingPreview(
                        valueText = "89",
                        progress = 0.89f,
                        ink = inkColor,
                        ambient = previewAmbient,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 24.dp),
                    )
                    WatchComplicationRingPreview(
                        valueText = "6.4k",
                        progress = 0.64f,
                        ink = inkColor,
                        ambient = previewAmbient,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 24.dp),
                    )

                    if (watchSpec.clockStyle == WatchClockStyle.DIGITAL) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "10:09",
                                color = inkColor,
                                fontSize = 44.sp,
                                fontWeight = FontWeight.Thin,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = 1.sp,
                            )
                            if (!previewAmbient && watchSpec.showSeconds) {
                                Text(
                                    text = ":32",
                                    color = accentColor.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    } else {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val r = size.minDimension / 2f

                            for (i in 0 until 12) {
                                val a = Math.toRadians(i * 30.0 - 90.0)
                                val card = i % 3 == 0
                                val inner = r * if (card) 0.84f else 0.88f
                                val outer = r * 0.92f
                                drawLine(
                                    color = inkColor.copy(alpha = if (previewAmbient) (if (card) 0.45f else 0.2f) else (if (card) 0.7f else 0.35f)),
                                    start = Offset(cx + (cos(a) * inner).toFloat(), cy + (sin(a) * inner).toFloat()),
                                    end = Offset(cx + (cos(a) * outer).toFloat(), cy + (sin(a) * outer).toFloat()),
                                    strokeWidth = if (card) 2.2f else 1.2f,
                                    cap = StrokeCap.Round,
                                )
                            }

                            // Minimal 10:09 hands
                            val hrA = Math.toRadians((10.15 * 30.0) - 90.0)
                            val minA = Math.toRadians((9.0 * 6.0) - 90.0)
                            drawLine(
                                color = inkColor,
                                start = Offset(cx, cy),
                                end = Offset(cx + (cos(hrA) * r * 0.46f).toFloat(), cy + (sin(hrA) * r * 0.46f).toFloat()),
                                strokeWidth = r * 0.03f,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = inkColor,
                                start = Offset(cx, cy),
                                end = Offset(cx + (cos(minA) * r * 0.68f).toFloat(), cy + (sin(minA) * r * 0.68f).toFloat()),
                                strokeWidth = r * 0.018f,
                                cap = StrokeCap.Round,
                            )
                            if (!previewAmbient && watchSpec.showSeconds) {
                                val secA = Math.toRadians((32.0 * 6.0) - 90.0)
                                drawLine(
                                    color = accentColor,
                                    start = Offset(cx - (cos(secA) * r * 0.14f).toFloat(), cy - (sin(secA) * r * 0.14f).toFloat()),
                                    end = Offset(cx + (cos(secA) * r * 0.76f).toFloat(), cy + (sin(secA) * r * 0.76f).toFloat()),
                                    strokeWidth = r * 0.01f,
                                    cap = StrokeCap.Round,
                                )
                            }
                            drawCircle(
                                color = if (previewAmbient) Color.Black else inkColor,
                                radius = r * 0.032f,
                                center = Offset(cx, cy),
                            )
                            if (previewAmbient) {
                                drawCircle(
                                    color = inkColor,
                                    radius = r * 0.032f,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 2f),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (previewAmbient) "ALWAYS-ON PREVIEW · TAP FOR ACTIVE" else "ACTIVE PREVIEW · TAP FOR AOD",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkSubtle,
                )
            }
        }

        // Primary Watch actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MonochromeButton(
                    text = "Open Watch App",
                    onClick = { viewModel.openPixelWatchApp() },
                    modifier = Modifier.weight(1f),
                )
                MonochromeButton(
                    text = "Export PNG",
                    onClick = { viewModel.exportWatchPng() },
                    outlined = true,
                    loading = isBusy,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Clock Style selector
        item {
            Text("CLOCK STYLE", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Spacer(modifier = Modifier.height(8.dp))
            MinimalPillSelector(
                items = WatchClockStyle.entries,
                selected = watchSpec.clockStyle,
                label = { it.displayName },
                onSelect = { st -> viewModel.updateWatchSpec { it.copy(clockStyle = st) } },
            )
        }

        // Art & AOD controls
        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Match Wallpaper Art", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(
                        "Uses ${wallpaperSpec.style.displayName} behind the hands (pure black in AOD).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted,
                    )
                }
                Switch(
                    checked = watchSpec.showBackgroundArt,
                    onCheckedChange = { on -> viewModel.updateWatchSpec { it.copy(showBackgroundArt = on) } },
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            TactileSlider(
                label = "Background Dim",
                value = watchSpec.backgroundDim,
                valueRange = 0f..0.85f,
                readoutText = "${(watchSpec.backgroundDim * 100).toInt()}%",
                onValueChange = { v -> viewModel.updateWatchSpec { it.copy(backgroundDim = v) } },
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Show Seconds", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(
                        "Displayed in Active mode only (hidden in Always-On to save battery).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted,
                    )
                }
                Switch(
                    checked = watchSpec.showSeconds,
                    onCheckedChange = { on -> viewModel.updateWatchSpec { it.copy(showSeconds = on) } },
                )
            }
        }

        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(10.dp))
            Text("COMPLICATIONS", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Wear OS 7 uses Google's Watch Face Format (WFF). After installing still-wear-v*.apk from Documents/Still, long-press your watch face → Add new → Still Minimal. Customize Background (Phoenix Amber / Obsidian / Cobalt, Circuit Trace, Horizon Mist, Pure Black), Clock Style (Analog / Digital), Accent, Seconds, and all 3 complication slots right on your watch or in the Pixel Watch app!",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted,
            )
            Spacer(modifier = Modifier.height(14.dp))
            HairlineDivider()
            Spacer(modifier = Modifier.height(10.dp))
            Text("WATCH APP INSTALLER", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Downloads the latest signed Wear OS APK straight to Documents/Still so you can select it in Wear Installer 2 or Bugjaeger.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted,
            )
            Spacer(modifier = Modifier.height(10.dp))
            val downloading = watchDl is DownloadState.Downloading || watchDl is DownloadState.Verifying
            MonochromeButton(
                text = "Download Watch APK",
                onClick = { viewModel.downloadAndShareWatchApk() },
                outlined = true,
                loading = downloading,
                modifier = Modifier.fillMaxWidth(),
            )
            when (val st = watchDl) {
                is DownloadState.Downloading -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                    Text("Downloading ${(st.progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                }
                is DownloadState.Verifying -> {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Verifying SHA-256 checksum…", style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                }
                is DownloadState.ReadyToInstall -> {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (st.verifiedChecksum) "Saved & SHA-256 verified in Documents/Still/${st.apkFile.name}"
                        else "Saved to Documents/Still/${st.apkFile.name}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.positive,
                    )
                }
                is DownloadState.Error -> {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(st.message, style = MaterialTheme.typography.labelSmall, color = c.warning)
                }
                else -> Unit
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun WatchComplicationRingPreview(
    valueText: String,
    progress: Float,
    ink: Color,
    ambient: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = ink.copy(alpha = if (ambient) 0.14f else 0.22f),
                style = Stroke(width = 2.5f),
            )
            drawArc(
                color = ink.copy(alpha = if (ambient) 0.45f else 0.85f),
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                style = Stroke(width = 2.5f, cap = StrokeCap.Round),
            )
        }
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
            color = ink.copy(alpha = if (ambient) 0.6f else 0.9f),
        )
    }
}
