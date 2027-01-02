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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.still.theme.core.model.MinimalPalettes
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.core.model.WallpaperStyle
import com.still.theme.core.model.WatchClockStyle
import com.still.theme.engine.wallpaper.CachedWallpaperThumbnail
import com.still.theme.platform.DownloadState
import com.still.theme.platform.WatchConnectionState
import com.still.theme.platform.WatchPushState
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MinimalPillSelector
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.components.TactileSlider
import com.still.theme.ui.theme.StillThemeDefaults
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full Watch Studio with live Wear OS 6+ Watch Face Push syncing:
 * Renders the exact active Dawnward shader, palette accent, clock style, seconds toggle, and
 * background dim right on-device, signs/validates a WFF v2 APK, and pushes it to the watch.
 */
@Composable
fun WatchStudioScreen(
    viewModel: StillViewModel,
    wallpaperSpec: WallpaperSpec,
    dayPhase: Float,
    editingSlotLabel: String? = null,
    isBusy: Boolean,
) {
    val c = StillThemeDefaults.colors
    val isEditingSlot = editingSlotLabel != null
    val settings by viewModel.settings.collectAsState()
    val connState by viewModel.watchConnectionState.collectAsState()
    val pushState by viewModel.watchPushState.collectAsState()
    val watchDl by viewModel.watchDownloadState.collectAsState()
    var previewAmbient by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshWatchConnection()
    }

    val palette = MinimalPalettes.byId(wallpaperSpec.paletteId)
    val inkColor = if (previewAmbient) Color(0xFFB5B2AA) else if (palette.isDark) Color(0xFFF5F3EE) else Color(0xFF181816)
    val accentColor = if (previewAmbient) Color(0xFF7A7770) else Color(0xFF000000L or palette.accentHex)
    val clockStyle = settings.watchClockStyle
    val showSeconds = settings.watchShowSeconds
    val bgDim = settings.watchBgDim
    val pushing = pushState is WatchPushState.Progress

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Live Watch Connection Status Pill
        item {
            Spacer(modifier = Modifier.height(4.dp))
            val (badgeLabel, badgeColor) = when (val st = connState) {
                WatchConnectionState.Checking -> "CHECKING WATCH…" to c.inkSubtle
                is WatchConnectionState.Connected -> "CONNECTED · ${st.displayName.uppercase()}" to c.positive
                WatchConnectionState.CompanionMissing -> "INSTALL DAWNWARD ON WATCH" to c.warning
                WatchConnectionState.Disconnected -> "NO WATCH CONNECTED" to c.inkMuted
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(100.dp))
                    .background(c.surfaceElevated)
                    .border(1.dp, c.hairline, RoundedCornerShape(100.dp))
                    .clickable { viewModel.refreshWatchConnection() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                        color = c.ink,
                        maxLines = 1,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Refresh watch connection",
                    tint = c.inkSubtle,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Architectural Circular Watch Preview (bezel wraps OUTSIDE the 224.dp dial so rim gauges never occlude!)
        item {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(240.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF232321))
                        .border(1.dp, c.hairline, CircleShape)
                        .padding(8.dp)
                        .clickable { previewAmbient = !previewAmbient },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!previewAmbient) {
                            // Static rendered thumbnail matches what actually syncs to the watch 1:1
                            CachedWallpaperThumbnail(
                                spec = wallpaperSpec,
                                dayPhase = dayPhase,
                                widthPx = 450,
                                heightPx = 450,
                                modifier = Modifier.fillMaxSize(),
                                contentDescription = "Static watch face preview",
                            )
                            if (bgDim > 0.005f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = bgDim))
                                )
                            }
                            // Soft radial legibility scrim (matches WatchFaceApkBuilder.renderCircularBackground 1:1)
                            val scrimColor = if (palette.isDark) Color.Black else Color(0xFFF5F1E8)
                            val centerScrimAlpha = if (palette.isDark) 0.18f else 0.14f
                            val rimScrimAlpha = if (palette.isDark) 0.50f else 0.38f
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            0.00f to scrimColor.copy(alpha = centerScrimAlpha),
                                            0.44f to Color.Transparent,
                                            0.68f to Color.Transparent,
                                            1.00f to scrimColor.copy(alpha = rimScrimAlpha),
                                        )
                                    )
                            )
                        }

                        // Mirrored inline rim gauges (Slots 101 & 102) + curved bottom complication (Slot 103)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val scale = size.width / 450f
                            val rimInset = 21f * scale
                            val rimSize = Size(size.width - rimInset * 2f, size.height - rimInset * 2f)
                            val trackCol = inkColor.copy(alpha = if (previewAmbient) 0.14f else 0.28f)
                            val fillCol = accentColor.copy(alpha = if (previewAmbient) 0.45f else 0.96f)
                            val stroke = Stroke(width = 5.5f * scale, cap = StrokeCap.Round)

                            // Left bar (WFF 265..309 -> Android 175..219, fills upward clockwise)
                            drawArc(trackCol, 175f, 44f, false, Offset(rimInset, rimInset), rimSize, style = stroke)
                            drawArc(fillCol, 175f, 40f, false, Offset(rimInset, rimInset), rimSize, style = stroke)
                            // Right bar (WFF 95..51 -> Android 5..-39, fills upward counter-clockwise)
                            drawArc(trackCol, 5f, -44f, false, Offset(rimInset, rimInset), rimSize, style = stroke)
                            drawArc(fillCol, 5f, -28f, false, Offset(rimInset, rimInset), rimSize, style = stroke)

                            val rimRect = android.graphics.RectF(
                                rimInset,
                                rimInset,
                                size.width - rimInset,
                                size.height - rimInset,
                            )
                            val textArgb = inkColor.copy(alpha = if (previewAmbient) 0.56f else 0.92f).toArgb()
                            val leftTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                color = textArgb
                                textSize = 22f * scale
                                textAlign = android.graphics.Paint.Align.RIGHT
                                typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
                            }
                            val rightTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                color = textArgb
                                textSize = 22f * scale
                                textAlign = android.graphics.Paint.Align.LEFT
                                typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
                            }
                            val bottomTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                color = textArgb
                                textSize = 23f * scale
                                textAlign = android.graphics.Paint.Align.CENTER
                                typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
                            }
                            val leftPath = android.graphics.Path().apply { addArc(rimRect, 134f, 34f) }
                            val rightPath = android.graphics.Path().apply { addArc(rimRect, 12f, 34f) }
                            val bottomPath = android.graphics.Path().apply { addArc(rimRect, 124f, -68f) }
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawTextOnPath("98%", leftPath, 0f, 7f * scale, leftTextPaint)
                                canvas.nativeCanvas.drawTextOnPath("5.8k", rightPath, 0f, 7f * scale, rightTextPaint)
                                canvas.nativeCanvas.drawTextOnPath("4°", bottomPath, 0f, -6f * scale, bottomTextPaint)
                            }
                        }

                        // Flat architectural top Date header (Slot 100)
                        Text(
                            text = "Dec 31",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp, fontSize = 12.sp),
                            color = inkColor.copy(alpha = if (previewAmbient) 0.56f else 0.90f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 20.dp),
                        )

                    // Sculptural larger Digital (SYNC_TO_DEVICE) vs Ultra-Thin Analog
                    if (clockStyle == WatchClockStyle.DIGITAL) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(bottom = 34.dp),
                        ) {
                            Text(
                                text = "10:09",
                                color = inkColor,
                                fontSize = 54.sp,
                                fontWeight = FontWeight.Light,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = 0.4.sp,
                            )
                            if (showSeconds && !previewAmbient) {
                                Text(
                                    text = "32",
                                    color = accentColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Light,
                                    fontFamily = FontFamily.Monospace,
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
                                val inner = r * if (card) 0.80f else 0.84f
                                val outer = r * 0.87f
                                drawLine(
                                    color = inkColor.copy(alpha = if (previewAmbient) (if (card) 0.42f else 0.18f) else (if (card) 0.65f else 0.30f)),
                                    start = Offset(cx + (cos(a) * inner).toFloat(), cy + (sin(a) * inner).toFloat()),
                                    end = Offset(cx + (cos(a) * outer).toFloat(), cy + (sin(a) * outer).toFloat()),
                                    strokeWidth = if (card) 2.0f else 1.1f,
                                    cap = StrokeCap.Round,
                                )
                            }

                            val hrA = Math.toRadians((10.15 * 30.0) - 90.0)
                            val minA = Math.toRadians((9.0 * 6.0) - 90.0)
                            drawLine(
                                color = inkColor,
                                start = Offset(cx, cy),
                                end = Offset(cx + (cos(hrA) * r * 0.45f).toFloat(), cy + (sin(hrA) * r * 0.45f).toFloat()),
                                strokeWidth = r * 0.028f,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = inkColor,
                                start = Offset(cx, cy),
                                end = Offset(cx + (cos(minA) * r * 0.66f).toFloat(), cy + (sin(minA) * r * 0.66f).toFloat()),
                                strokeWidth = r * 0.017f,
                                cap = StrokeCap.Round,
                            )
                            if (showSeconds && !previewAmbient) {
                                val secA = Math.toRadians((32.0 * 6.0) - 90.0)
                                drawLine(
                                    color = accentColor,
                                    start = Offset(cx - (cos(secA) * r * 0.12f).toFloat(), cy - (sin(secA) * r * 0.12f).toFloat()),
                                    end = Offset(cx + (cos(secA) * r * 0.74f).toFloat(), cy + (sin(secA) * r * 0.74f).toFloat()),
                                    strokeWidth = r * 0.01f,
                                    cap = StrokeCap.Round,
                                )
                            }
                            drawCircle(
                                color = if (previewAmbient) Color.Black else inkColor,
                                radius = r * 0.03f,
                                center = Offset(cx, cy),
                            )
                            if (previewAmbient) {
                                drawCircle(
                                    color = inkColor,
                                    radius = r * 0.03f,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 2f),
                                )
                            }
                        }
                    }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (previewAmbient) "ALWAYS-ON PREVIEW · TAP TO TOGGLE" else "STATIC WATCH PREVIEW · TAP FOR AOD",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkSubtle,
                )
            }
        }

        // Primary 1-tap Watch Face Push button (hidden while editing a Today slot)
        if (!isEditingSlot) {
            item {
                MonochromeButton(
                    text = when (val st = pushState) {
                        is WatchPushState.Progress -> st.label
                        else -> "Sync to Watch"
                    },
                    onClick = { viewModel.syncWatchFaceNow() },
                    loading = pushing,
                    modifier = Modifier.fillMaxWidth(),
                )
                when (val st = pushState) {
                    is WatchPushState.Synced -> {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Synced · ${st.summary}", style = MaterialTheme.typography.labelSmall, color = c.positive)
                    }
                    is WatchPushState.Error -> {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(st.message, style = MaterialTheme.typography.labelSmall, color = c.warning)
                    }
                    else -> {
                        if (settings.watchLastSyncedSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Last synced: ${settings.watchLastSyncedSummary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.inkSubtle,
                            )
                        }
                    }
                }
            }
        } else {
            item {
                Text(
                    text = "Watch preview for $editingSlotLabel. When Auto-Sync is on, your watch updates automatically on schedule shift.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )
            }
        }

        // Full Watch Studio Controls (synced directly inside WFF v2!)
        item {
            MinimalPillSelector(
                items = WatchClockStyle.entries,
                selected = clockStyle,
                label = { it.displayName },
                onSelect = { viewModel.setWatchClockStyle(it) },
            )
            Spacer(modifier = Modifier.height(8.dp))
            MinimalPillSelector(
                items = WallpaperStyle.entries,
                selected = wallpaperSpec.style,
                label = { it.displayName },
                onSelect = { st -> viewModel.updateWallpaper { it.copy(style = st) } },
            )
            Spacer(modifier = Modifier.height(14.dp))
            TactileSlider(
                label = "Background Dim",
                value = bgDim,
                valueRange = 0f..0.45f,
                readoutText = "${(bgDim * 100).toInt()}%",
                onValueChange = { viewModel.setWatchBgDim(it) },
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Seconds Display", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(
                        "Sweep hand (Analog) or live seconds readout (Digital).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted,
                    )
                }
                Switch(
                    checked = showSeconds,
                    onCheckedChange = { viewModel.setWatchShowSeconds(it) },
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Sync on Save & Circadian", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(
                        "Updates your watch automatically when saving a wallpaper or shifting time-of-day mood.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted,
                    )
                }
                Switch(
                    checked = settings.watchAutoSync,
                    onCheckedChange = { viewModel.setWatchAutoSync(it) },
                )
            }
        }

        // Secondary Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MonochromeButton(
                    text = "Open Watch App",
                    onClick = { viewModel.openPixelWatchApp() },
                    outlined = true,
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

        // Standalone Dawnward Minimal section (for Wear OS 5 or standalone users)
        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(10.dp))
            Text("DAWNWARD MINIMAL · STANDALONE WFF", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Standalone zero-dependency watch face on Google Play (Wear OS 5+) with inline curved Battery & Steps rim gauges, flat top Date, curved bottom complication, and Analog/Digital clocks. Synced complications stay editable right on your watch.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted,
            )
            Spacer(modifier = Modifier.height(12.dp))
            val downloading = watchDl is DownloadState.Downloading || watchDl is DownloadState.Verifying
            MonochromeButton(
                text = "Download Standalone APK",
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
                        if (st.verifiedChecksum) "Saved & SHA-256 verified in Documents/Dawnward/${st.apkFile.name}"
                        else "Saved to Documents/Dawnward/${st.apkFile.name}",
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
