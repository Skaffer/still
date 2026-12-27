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
import com.still.theme.core.model.WallpaperStyle
import com.still.theme.core.model.WatchClockStyle
import com.still.theme.core.model.WatchFaceSpec
import com.still.theme.platform.DownloadState
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MinimalPillSelector
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.components.WallpaperPreviewSurface
import com.still.theme.ui.theme.StillThemeDefaults
import kotlin.math.cos
import kotlin.math.sin

/**
 * Clean, honest Pixel Watch 2 (Wear OS 7 WFF) Companion Screen:
 * Previews all 4 flagship Still Minimal watch faces (Active & AOD), opens the Pixel Watch editor,
 * downloads the signed Wear OS WFF APK to Documents/Still, or exports a custom circular PNG.
 */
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
    var previewClock by remember { mutableStateOf(WatchClockStyle.ANALOG) }
    val watchDl by viewModel.watchDownloadState.collectAsState()

    val palette = MinimalPalettes.byId(wallpaperSpec.paletteId)
    val inkColor = if (previewAmbient) Color(0xFFB5B2AA) else if (palette.isDark) Color(0xFFF5F3EE) else Color(0xFF181816)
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
                Box(
                    modifier = Modifier
                        .size(240.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(8.dp, Color(0xFF232321), CircleShape)
                        .border(1.dp, c.hairline, CircleShape)
                        .clickable { previewAmbient = !previewAmbient },
                    contentAlignment = Alignment.Center,
                ) {
                    if (!previewAmbient) {
                        WallpaperPreviewSurface(
                            spec = wallpaperSpec,
                            dayPhase = dayPhase,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.24f))
                        )
                    }

                    Text(
                        text = "SUN 27",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp, fontSize = 9.sp),
                        color = inkColor.copy(alpha = if (previewAmbient) 0.55f else 0.82f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 34.dp),
                    )
                    WatchComplicationRingPreview(
                        valueText = "92",
                        progress = 0.92f,
                        ink = inkColor,
                        ambient = previewAmbient,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 24.dp),
                    )
                    WatchComplicationRingPreview(
                        valueText = "5.8k",
                        progress = 0.58f,
                        ink = inkColor,
                        ambient = previewAmbient,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 24.dp),
                    )

                    if (previewClock == WatchClockStyle.DIGITAL) {
                        Text(
                            text = "10:09",
                            color = inkColor,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Thin,
                            fontFamily = FontFamily.SansSerif,
                            letterSpacing = 1.sp,
                        )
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
                            if (!previewAmbient) {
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
            Spacer(modifier = Modifier.height(8.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (previewAmbient) "ALWAYS-ON PREVIEW · TAP WATCH TO TOGGLE" else "ACTIVE PREVIEW · TAP WATCH FOR AOD",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkSubtle,
                )
            }
        }

        // Quick preview toggles (preview only — actual WFF customization is edited inside Pixel Watch app)
        item {
            MinimalPillSelector(
                items = WatchClockStyle.entries,
                selected = previewClock,
                label = { "${it.displayName} Preview" },
                onSelect = { previewClock = it },
            )
            Spacer(modifier = Modifier.height(8.dp))
            MinimalPillSelector(
                items = WallpaperStyle.entries,
                selected = wallpaperSpec.style,
                label = { it.displayName },
                onSelect = { st -> viewModel.updateWallpaper { it.copy(style = st) } },
            )
        }

        // Actions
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

        // Included WFF Faces & Download
        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(10.dp))
            Text("STILL MINIMAL · WEAR OS WFF", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Includes all 4 flagship Still faces (Phoenix Amber, Phoenix Cobalt, Luminous Ribbons, Solar Corona, Crest Horizon & Pure Black), Analog/Digital styles, 4 accents, and 3 complication slots — editable directly in the Pixel Watch app.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted,
            )
            Spacer(modifier = Modifier.height(12.dp))
            val downloading = watchDl is DownloadState.Downloading || watchDl is DownloadState.Verifying
            MonochromeButton(
                text = "Download Watch APK to Documents/Still",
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
