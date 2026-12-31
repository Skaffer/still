package com.still.theme.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.content.Intent
import com.still.theme.BuildConfig
import com.still.theme.core.storage.StillSettingsSnapshot
import com.still.theme.launcher.InstalledAppsRepository
import com.still.theme.launcher.LauncherActivity
import com.still.theme.platform.DownloadState
import com.still.theme.platform.UpdateCheckResult
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.components.HairlineDivider
import com.still.theme.ui.components.MonochromeButton
import com.still.theme.ui.theme.StillThemeDefaults

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    viewModel: StillViewModel,
    settings: StillSettingsSnapshot,
    onDismiss: () -> Unit,
) {
    val c = StillThemeDefaults.colors
    val context = LocalContext.current
    val isDefaultHome = remember { InstalledAppsRepository.isDefaultHome(context) }
    val updateState by viewModel.updateCheckState.collectAsState()
    val downloadState by viewModel.downloadState.collectAsState()
    val isChecking by viewModel.isCheckingUpdate.collectAsState()

    var owner by remember(settings.githubOwner) { mutableStateOf(settings.githubOwner) }
    var repo by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }
    var editingRepo by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Dawnward Settings & Updates", style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text(
                "BY SONNENWIND · V${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = c.inkSubtle,
            )

            HairlineDivider()
            Text("REMOTE AUTO-UPDATES (GITHUB RELEASES)", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MonochromeButton(
                    text = if (editingRepo) "Save Repo" else "Edit Repo",
                    onClick = {
                        if (editingRepo) {
                            viewModel.updateGithubTarget(owner, repo)
                            editingRepo = false
                        } else {
                            editingRepo = true
                        }
                    },
                    outlined = true,
                    modifier = Modifier.weight(1f),
                )
                MonochromeButton(
                    text = "Check Updates",
                    onClick = {
                        if (editingRepo) {
                            viewModel.updateGithubTarget(owner, repo)
                            editingRepo = false
                        }
                        viewModel.checkForUpdates(silent = false)
                    },
                    loading = isChecking,
                    modifier = Modifier.weight(1f),
                )
            }

            if (editingRepo) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = owner,
                        onValueChange = { owner = it },
                        label = { Text("Owner") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = repo,
                        onValueChange = { repo = it },
                        label = { Text("Repo") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Text(
                    text = "SOURCE: ${settings.githubOwner}/${settings.githubRepo}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.inkMuted,
                )
            }

            when (val st = updateState) {
                is UpdateCheckResult.Available -> {
                    val cleanNotes = st.info.releaseNotes
                        .replace("**", "")
                        .replace("## ", "")
                        .trim()
                    Text(
                        "New release: ${st.info.versionTag}",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.positive,
                    )
                    Text(cleanNotes, style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
                    MonochromeButton(
                        text = "Download & Install ${st.info.versionTag}",
                        onClick = { viewModel.downloadAndInstallUpdate(st.info) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    Text("You are on the latest version (${st.currentVersion}).", style = MaterialTheme.typography.bodyMedium, color = c.inkMuted)
                }
                is UpdateCheckResult.NotConfigured -> {
                    Text(
                        "Enter your GitHub username and repository name above to enable 1-tap signed updates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted,
                    )
                }
                is UpdateCheckResult.Error -> {
                    Text(st.message, style = MaterialTheme.typography.bodyMedium, color = c.warning)
                }
                null -> Unit
            }

            when (val dl = downloadState) {
                is DownloadState.Downloading -> {
                    LinearProgressIndicator(progress = { dl.progress }, modifier = Modifier.fillMaxWidth())
                    Text("Downloading ${(dl.progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                }
                is DownloadState.Verifying -> {
                    Text("Verifying SHA-256 checksum…", style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
                }
                is DownloadState.ReadyToInstall -> {
                    val vText = if (dl.verifiedChecksum) "SHA-256 verified" else "Ready"
                    Text("$vText — launching Android installer.", style = MaterialTheme.typography.labelSmall, color = c.positive)
                }
                is DownloadState.NeedsInstallPermission -> {
                    Text("Grant 'Install unknown apps' for Dawnward, then tap Download & Install again.", style = MaterialTheme.typography.bodyMedium, color = c.warning)
                }
                is DownloadState.Error -> {
                    Text(dl.message, style = MaterialTheme.typography.bodyMedium, color = c.warning)
                }
                null -> Unit
            }

            HairlineDivider()
            Text("DAWNWARD HOME (LAUNCHER)", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Text(
                if (isDefaultHome) "Dawnward Home is currently your default launcher. Use Switch Launcher anytime to return to Pixel Launcher."
                else "Use Dawnward as a minimalist, wallpaper-first Home Screen with a typography favorites list, swipe-up drawer, and private RSS Briefing.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MonochromeButton(
                    text = "Preview Home",
                    onClick = {
                        onDismiss()
                        context.startActivity(
                            Intent(context, LauncherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    outlined = true,
                    modifier = Modifier.weight(1f),
                )
                MonochromeButton(
                    text = if (isDefaultHome) "Switch Launcher" else "Set Default",
                    onClick = { InstalledAppsRepository.openDefaultHomeSettings(context) },
                    modifier = Modifier.weight(1f),
                )
            }

            HairlineDivider()
            Text("AMBIENT SCREEN SAVER", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Text(
                "Use your active Dawnward wallpaper and drifting OLED clock as Android's charging screen saver.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted,
            )
            Text(
                "Tip: On Pixel, turn off Screen saver → Low-light mode if dark rooms override Dawnward with the basic dim clock.",
                style = MaterialTheme.typography.labelSmall,
                color = c.inkSubtle,
            )
            MonochromeButton(
                text = "Open Screen Saver Settings",
                onClick = { viewModel.openDreamSettings() },
                outlined = true,
                modifier = Modifier.fillMaxWidth(),
            )

            HairlineDivider()
            Text("VIBRATE-ONLY HAPTICS (OPTIONAL)", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            val nlsGranted = viewModel.isNotificationListenerGranted()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Notification Listener", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    Text(
                        if (nlsGranted) "Granted · fires synced haptics even on Vibrate"
                        else "Optional · needed only if you want synced haptics in Vibrate mode",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (nlsGranted) c.positive else c.inkSubtle,
                    )
                }
                Switch(
                    checked = settings.notificationListenerEnabled && nlsGranted,
                    onCheckedChange = { viewModel.setNotificationListenerEnabled(it) },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Vibrate-Only Mode Only", style = MaterialTheme.typography.bodyMedium, color = c.ink)
                    Text("Only fire listener haptics when ringer is set to Vibrate.", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
                }
                Switch(
                    checked = settings.vibrateOnlyModeOnly,
                    onCheckedChange = { viewModel.setVibrateOnlyModeOnly(it) },
                )
            }

            HairlineDivider()
            Text("PRIVACY", style = MaterialTheme.typography.labelSmall, color = c.inkSubtle)
            Text(
                "All wallpapers, sounds, and vibrations are generated locally on-device with zero analytics or cloud accounts. The optional Notification Listener reads only the source app package name.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted,
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
