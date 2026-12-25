package com.still.theme.ui.screens

import android.app.Activity
import android.content.Context
import android.os.BatteryManager
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.still.theme.core.model.WallpaperSpec
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.WallpaperPreviewSurface
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class AmbientMode(val label: String) {
    CLOCK("Clock"),
    FOCUS("Focus"),
    BREATHE("Breathe"),
}

private enum class BreathPhase(val label: String, val seconds: Int, val targetScale: Float) {
    INHALE("INHALE", 4, 1.0f),
    HOLD("HOLD", 4, 1.0f),
    EXHALE("EXHALE", 6, 0.42f),
    REST("REST", 2, 0.42f),
}

@Composable
fun AmbientFocusDialog(
    viewModel: StillViewModel,
    wallpaperSpec: WallpaperSpec,
    dayPhase: Float,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(AmbientMode.CLOCK) }
    var nightAmber by remember { mutableStateOf(false) }
    var autoDim by remember { mutableStateOf(true) }
    var showControls by remember { mutableStateOf(true) }

    // Clock & OLED burn-in drift state
    var nowTime by remember { mutableStateOf("") }
    var nowDate by remember { mutableStateOf("") }
    var batteryPct by remember { mutableIntStateOf(-1) }
    var driftTick by remember { mutableIntStateOf(0) }

    // Focus timer state (15 / 25 / 45 / 60m)
    var focusPresetMin by remember { mutableIntStateOf(25) }
    var focusRemainingSec by remember { mutableIntStateOf(25 * 60) }
    var focusRunning by remember { mutableStateOf(false) }

    // Breathe (4-4-6-2) state
    var breathRunning by remember { mutableStateOf(false) }
    var breathPhaseIdx by remember { mutableIntStateOf(0) }
    var breathSecInPhase by remember { mutableIntStateOf(0) }
    val activeBreathPhase = BreathPhase.entries[breathPhaseIdx]
    val animatedBreathScale by animateFloatAsState(
        targetValue = if (breathRunning) activeBreathPhase.targetScale else 0.58f,
        animationSpec = tween(durationMillis = activeBreathPhase.seconds * 900),
        label = "breath_scale",
    )

    // Keep screen awake + apply subtle night luminance while open
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val attrs = window?.attributes
            if (attrs != null) {
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attrs
            }
        }
    }

    LaunchedEffect(autoDim, nightAmber) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val attrs = window.attributes
        attrs.screenBrightness = when {
            nightAmber -> 0.08f
            autoDim -> 0.28f
            else -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        window.attributes = attrs
    }

    // 1-second heartbeat driving Clock, Focus Timer, Breathe Cycle, and gentle OLED drift
    LaunchedEffect(Unit) {
        val tFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dFmt = SimpleDateFormat("EEE · MMM d", Locale.getDefault())
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        while (true) {
            val d = Date()
            nowTime = tFmt.format(d)
            nowDate = dFmt.format(d).uppercase(Locale.getDefault())
            batteryPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            driftTick++
            delay(1000L)
        }
    }

    LaunchedEffect(focusRunning) {
        while (focusRunning && focusRemainingSec > 0) {
            delay(1000L)
            focusRemainingSec--
            if (focusRemainingSec == 0) {
                focusRunning = false
                viewModel.previewActiveSound()
                viewModel.testHaptic()
            }
        }
    }

    LaunchedEffect(breathRunning) {
        if (breathRunning) {
            breathPhaseIdx = 0
            breathSecInPhase = 0
            viewModel.hapticPlayer.playTapFeedback(intensity = 0.45f, crispness = 0.35f)
        }
        while (breathRunning) {
            delay(1000L)
            breathSecInPhase++
            if (breathSecInPhase >= BreathPhase.entries[breathPhaseIdx].seconds) {
                breathSecInPhase = 0
                breathPhaseIdx = (breathPhaseIdx + 1) % BreathPhase.entries.size
                viewModel.hapticPlayer.playTapFeedback(intensity = 0.42f, crispness = 0.3f)
            }
        }
    }

    val ink = if (nightAmber) Color(0xFFD68D50) else Color(0xFFF2EFE9)
    val inkSub = if (nightAmber) Color(0xFF945B2D) else Color(0xFFA6A198)
    val scrimColor = when {
        nightAmber -> Color(0xDD0B0603)
        autoDim -> Color(0x88080807)
        else -> Color(0x44080807)
    }

    // Gentle OLED burn-in drift (~±10dp over ~2 minutes)
    val driftAngle = (driftTick / 12.0)
    val driftX = (sin(driftAngle) * 10f).roundToInt()
    val driftY = (cos(driftAngle * 0.7) * 14f).roundToInt()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { showControls = !showControls },
        ) {
            // Live active Still shader behind the calm ambient surface
            WallpaperPreviewSurface(
                spec = wallpaperSpec,
                dayPhase = dayPhase,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor),
            )

            // Main center content with subtle OLED drift
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(driftX, driftY) },
                contentAlignment = Alignment.Center,
            ) {
                when (mode) {
                    AmbientMode.CLOCK -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = nowTime.ifBlank { "12:00" },
                                color = ink,
                                fontSize = 86.sp,
                                fontWeight = FontWeight.Thin,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = 1.sp,
                            )
                            val pctText = if (batteryPct in 0..100) "  ·  $batteryPct%" else ""
                            Text(
                                text = "$nowDate$pctText",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.4.sp),
                                color = inkSub,
                            )
                        }
                    }

                    AmbientMode.FOCUS -> {
                        val totalSec = (focusPresetMin * 60).coerceAtLeast(1)
                        val progress = focusRemainingSec.toFloat() / totalSec.toFloat()
                        val mins = focusRemainingSec / 60
                        val secs = focusRemainingSec % 60
                        Box(
                            modifier = Modifier.size(256.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawCircle(color = ink.copy(alpha = 0.14f), style = Stroke(width = 2.5f))
                                drawArc(
                                    color = ink.copy(alpha = 0.85f),
                                    startAngle = -90f,
                                    sweepAngle = 360f * progress,
                                    useCenter = false,
                                    style = Stroke(width = 3f, cap = StrokeCap.Round),
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "%02d:%02d".format(mins, secs),
                                    color = ink,
                                    fontSize = 54.sp,
                                    fontWeight = FontWeight.Thin,
                                    fontFamily = FontFamily.SansSerif,
                                )
                                Text(
                                    text = if (focusRunning) "FOCUSING" else if (focusRemainingSec == 0) "COMPLETE" else "PAUSED",
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
                                    color = inkSub,
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, ink.copy(alpha = 0.35f), CircleShape)
                                            .clickable {
                                                if (focusRemainingSec == 0) focusRemainingSec = focusPresetMin * 60
                                                focusRunning = !focusRunning
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (focusRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                            contentDescription = "Start/Pause",
                                            tint = ink,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, ink.copy(alpha = 0.25f), CircleShape)
                                            .clickable {
                                                focusRunning = false
                                                focusRemainingSec = focusPresetMin * 60
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = "Reset",
                                            tint = inkSub,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AmbientMode.BREATHE -> {
                        Box(
                            modifier = Modifier.size(256.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val rOuter = size.minDimension * 0.46f
                                drawCircle(
                                    color = ink.copy(alpha = 0.14f),
                                    radius = rOuter,
                                    style = Stroke(width = 1.5f),
                                )
                                drawCircle(
                                    color = ink.copy(alpha = 0.72f),
                                    radius = rOuter * animatedBreathScale,
                                    style = Stroke(width = 2.5f),
                                )
                                drawCircle(
                                    color = ink.copy(alpha = 0.08f * animatedBreathScale),
                                    radius = rOuter * animatedBreathScale,
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (breathRunning) activeBreathPhase.label else "4 · 4 · 6 · 2",
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.6.sp),
                                    color = ink,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                if (breathRunning) {
                                    Text(
                                        text = "${activeBreathPhase.seconds - breathSecInPhase}",
                                        color = ink,
                                        fontSize = 42.sp,
                                        fontWeight = FontWeight.Thin,
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .clip(RoundedCornerShape(100.dp))
                                            .border(1.dp, ink.copy(alpha = 0.4f), RoundedCornerShape(100.dp))
                                            .clickable { breathRunning = true }
                                            .padding(horizontal = 18.dp, vertical = 8.dp),
                                    ) {
                                        Text("BEGIN", style = MaterialTheme.typography.labelSmall, color = ink)
                                    }
                                }
                                if (breathRunning) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "STOP",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = inkSub,
                                        modifier = Modifier
                                            .clickable { breathRunning = false }
                                            .padding(6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Minimal fade-in/out controls
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.35f))
                            .border(
                                1.dp,
                                if (nightAmber) ink else ink.copy(alpha = 0.25f),
                                CircleShape,
                            )
                            .clickable { nightAmber = !nightAmber },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NightsStay,
                            contentDescription = "Night Amber",
                            tint = if (nightAmber) ink else inkSub,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.35f))
                            .border(1.dp, ink.copy(alpha = 0.25f), CircleShape)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close Ambient",
                            tint = ink,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 26.dp, start = 20.dp, end = 20.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (mode == AmbientMode.FOCUS && !focusRunning) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15, 25, 45, 60).forEach { mins ->
                                val selected = mins == focusPresetMin
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(100.dp))
                                        .background(if (selected) ink.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.32f))
                                        .border(1.dp, if (selected) ink else ink.copy(alpha = 0.2f), RoundedCornerShape(100.dp))
                                        .clickable {
                                            focusPresetMin = mins
                                            focusRemainingSec = mins * 60
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text("${mins}M", style = MaterialTheme.typography.labelSmall, color = if (selected) ink else inkSub)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .border(1.dp, ink.copy(alpha = 0.2f), RoundedCornerShape(100.dp))
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        AmbientMode.entries.forEach { m ->
                            val active = m == mode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(if (active) ink.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable {
                                        if (m != AmbientMode.BREATHE) breathRunning = false
                                        mode = m
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(m.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (active) ink else inkSub)
                            }
                        }
                    }

                    Text(
                        text = if (autoDim) "AUTO-DIM ON · TAP TO TOGGLE" else "FULL BRIGHTNESS · TAP TO TOGGLE",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = inkSub,
                        modifier = Modifier.clickable { autoDim = !autoDim },
                    )
                }
            }
        }
    }
}
