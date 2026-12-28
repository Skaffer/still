package com.still.theme.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.still.theme.core.model.HapticEvent
import com.still.theme.core.model.HapticSpec
import com.still.theme.core.model.HapticStyle
import com.still.theme.core.storage.AppHapticRuleEntity
import com.still.theme.engine.haptics.HapticPatternSynthesizer
import com.still.theme.launcher.InstalledAppsRepository
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.HapticTimelineVisualizer
import com.still.theme.ui.components.MinimalPillSelector
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.components.TactileSlider
import com.still.theme.ui.theme.StillThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HapticsStudioScreen(
    viewModel: StillViewModel,
    spec: HapticSpec,
    nlsEnabled: Boolean,
    vibrateOnlyMode: Boolean,
    appRules: List<AppHapticRuleEntity>,
) {
    val c = StillThemeDefaults.colors
    var tapMode by remember { mutableStateOf(false) }
    var showRulesSheet by remember { mutableStateOf(false) }

    // Tap recorder state
    val recorded = remember { mutableStateListOf<HapticEvent>() }
    var lastTapEndMs by remember { mutableLongStateOf(0L) }
    var isPressed by remember { mutableStateOf(false) }

    val previewEvents = remember(spec, recorded.size, tapMode) {
        if (tapMode && recorded.isNotEmpty()) recorded.toList()
        else HapticPatternSynthesizer.synthesize(spec)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Timeline Preview Card
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.surface)
                    .border(1.dp, c.hairline, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(spec.style.displayName, style = MaterialTheme.typography.titleMedium, color = c.ink)
                        val hwLabel = if (viewModel.hapticPlayer.supportsPrimitives()) "PRIMITIVES READY" else "WAVEFORM MODE"
                        Text(
                            "${previewEvents.size} PULSES · $hwLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.inkSubtle,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MinimalToggleChip("GEN", !tapMode) { tapMode = false }
                        MinimalToggleChip("TAP", tapMode) { tapMode = true }
                    }
                }

                HapticTimelineVisualizer(
                    events = previewEvents,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(66.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MonochromeButton(
                        text = "Test Vibration",
                        onClick = { viewModel.testHaptic() },
                        modifier = Modifier.weight(1f),
                    )
                    MonochromeButton(
                        text = "Auto-Match Sound",
                        onClick = {
                            tapMode = false
                            viewModel.autoMatchHapticToActiveSound()
                        },
                        outlined = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (!tapMode) {
            item {
                Text("PATTERN PRESETS", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                Spacer(modifier = Modifier.height(8.dp))
                val genStyles = listOf(
                    HapticStyle.SOFT_PULSE,
                    HapticStyle.HEARTBEAT,
                    HapticStyle.CRISP_TICKS,
                    HapticStyle.GENTLE_SWELL,
                    HapticStyle.MINIMAL_MORSE,
                )
                MinimalPillSelector(
                    items = genStyles,
                    selected = spec.style,
                    label = { it.displayName },
                    onSelect = { st -> viewModel.updateHaptic { it.copy(style = st) } },
                )
            }

            item {
                HairlineDivider()
                Spacer(modifier = Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TactileSlider(
                        label = "Cadence / Tempo",
                        value = spec.cadence,
                        onValueChange = { v -> viewModel.updateHaptic { it.copy(cadence = v) } },
                    )
                    TactileSlider(
                        label = "Intensity",
                        value = spec.intensity,
                        onValueChange = { v -> viewModel.updateHaptic { it.copy(intensity = v) } },
                    )
                    TactileSlider(
                        label = "Crispness",
                        value = spec.crispness,
                        onValueChange = { v -> viewModel.updateHaptic { it.copy(crispness = v) } },
                    )
                    TactileSlider(
                        label = "Pulse Count",
                        value = spec.pulseCount,
                        onValueChange = { v -> viewModel.updateHaptic { it.copy(pulseCount = v) } },
                    )
                }
            }
        } else {
            // Tap-to-Compose Pad
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (isPressed) c.accent else c.surfaceElevated)
                        .border(1.dp, c.hairline, RoundedCornerShape(22.dp))
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    val downAt = System.currentTimeMillis()
                                    isPressed = true
                                    viewModel.hapticPlayer.playTapFeedback(spec.intensity, spec.crispness)
                                    val delayMs = if (recorded.isEmpty() || lastTapEndMs == 0L) 0
                                    else (downAt - lastTapEndMs).toInt().coerceIn(30, 1500)
                                    tryAwaitRelease()
                                    val upAt = System.currentTimeMillis()
                                    isPressed = false
                                    val durMs = (upAt - downAt).toInt().coerceIn(24, 600)
                                    lastTapEndMs = upAt
                                    if (recorded.size < 16) {
                                        recorded += HapticEvent(
                                            delayMs = delayMs,
                                            durationMs = durMs,
                                            amplitude = spec.intensity.coerceIn(0.3f, 1f),
                                            crispness = spec.crispness,
                                        )
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isPressed) "RECORDING…" else "TAP OR HOLD TO COMPOSE",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isPressed) c.onAccent else c.ink,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${recorded.size} / 16 taps captured",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPressed) c.onAccent.copy(alpha = 0.7f) else c.inkSubtle,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MonochromeButton(
                        text = "Clear",
                        onClick = {
                            recorded.clear()
                            lastTapEndMs = 0L
                        },
                        outlined = true,
                        modifier = Modifier.weight(1f),
                    )
                    MonochromeButton(
                        text = "Save Tap Pattern",
                        onClick = { viewModel.saveCustomTapEvents(recorded.toList()) },
                        enabled = recorded.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Native Notification Listener integration
        item {
            HairlineDivider()
            Spacer(modifier = Modifier.height(14.dp))
            Text("NATIVE APPLICATION", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Embedded inside exported ringtones & notifications automatically via ANDROID_HAPTIC. Enable the optional listener below for Vibrate-only mode or per-app patterns.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted,
            )
            Spacer(modifier = Modifier.height(12.dp))
            val granted = viewModel.isNotificationListenerGranted()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Notification Listener", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(
                        if (granted) "Access granted · package name only (no text read)"
                        else "Tap toggle to grant Android Notification Access",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (granted) c.positive else c.inkSubtle,
                    )
                }
                Switch(
                    checked = nlsEnabled && granted,
                    onCheckedChange = { viewModel.setNotificationListenerEnabled(it) },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Vibrate-Only Mode Only", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    Text("Only fire listener haptics when phone is on Vibrate.", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                }
                Switch(
                    checked = vibrateOnlyMode,
                    onCheckedChange = { viewModel.setVibrateOnlyModeOnly(it) },
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            MonochromeButton(
                text = "Per-App Rules (${appRules.size})",
                onClick = { showRulesSheet = true },
                outlined = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item { Spacer(modifier = Modifier.height(28.dp)) }
    }

    if (showRulesSheet) {
        val context = LocalContext.current
        val installedApps by InstalledAppsRepository.apps.collectAsState()
        var searchQuery by remember { mutableStateOf("") }
        var showManual by remember { mutableStateOf(false) }
        var pkgInput by remember { mutableStateOf("") }
        var labelInput by remember { mutableStateOf("") }

        LaunchedEffect(showRulesSheet) {
            if (installedApps.isEmpty()) {
                InstalledAppsRepository.refresh(context)
            }
        }

        val filteredApps = remember(installedApps, searchQuery) {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) installedApps.take(40)
            else installedApps.filter {
                it.sortKey.contains(q) || it.packageName.lowercase().contains(q)
            }.take(40)
        }
        val grayscaleFilter = remember {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        }

        ModalBottomSheet(
            onDismissRequest = { showRulesSheet = false },
            containerColor = c.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Per-App Vibration Rules", style = MaterialTheme.typography.titleMedium, color = c.ink)
                    Text(
                        text = if (showManual) "PICK APP" else "MANUAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.inkSubtle,
                        modifier = Modifier
                            .clickable { showManual = !showManual }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                Text(
                    "Tap any app below to assign the current haptic pattern (${spec.style.displayName}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                )

                if (!showManual) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search installed apps") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(210.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(filteredApps, key = { "${it.packageName}/${it.activityName}" }) { app ->
                            val bmp = remember(app.icon) {
                                runCatching { app.icon?.toBitmap(64, 64)?.asImageBitmap() }.getOrNull()
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        viewModel.upsertAppHapticRule(app.packageName, app.label, spec)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = null,
                                        colorFilter = grayscaleFilter,
                                        alpha = 0.85f,
                                        modifier = Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.label, style = MaterialTheme.typography.bodyMedium, color = c.ink, maxLines = 1)
                                    Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = c.inkSubtle, maxLines = 1)
                                }
                                Text("ASSIGN", style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        label = { Text("Label (e.g. Messages)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pkgInput,
                        onValueChange = { pkgInput = it },
                        label = { Text("Package Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MonochromeButton(
                        text = "Assign Current Pattern",
                        onClick = {
                            if (pkgInput.isNotBlank()) {
                                viewModel.upsertAppHapticRule(
                                    pkgInput.trim(),
                                    labelInput.trim().ifBlank { pkgInput.trim() },
                                    spec,
                                )
                                pkgInput = ""
                                labelInput = ""
                            }
                        },
                        enabled = pkgInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (appRules.isNotEmpty()) {
                    HairlineDivider()
                    Text("SAVED RULES (${appRules.size})", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                    appRules.forEach { rule ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.appLabel, style = MaterialTheme.typography.bodyMedium, color = c.ink)
                                Text(rule.packageName, style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                            }
                            IconButton(onClick = { viewModel.deleteAppHapticRule(rule.packageName) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", tint = c.inkSubtle)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun MinimalToggleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = StillThemeDefaults.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.accent else c.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) c.onAccent else c.inkMuted,
        )
    }
}
