package ca.sonnenwind.dawnward.wear

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import kotlinx.coroutines.launch

/**
 * Clean 1-screen OLED companion app for Dawnward Watch Face Push on Wear OS 6+.
 */
class CompanionActivity : ComponentActivity() {
    private var hasSetActivePerm by mutableStateOf(false)
    private var statusMessage by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hasSetActivePerm = WatchFacePushCoordinator.hasSetActivePermission(this)
        setContent {
            MaterialTheme {
                CompanionScreen(
                    hasSetActivePerm = hasSetActivePerm,
                    statusOverride = statusMessage,
                    onRequestPermissionAndActivate = {
                        if (WatchFacePushCoordinator.hasSetActivePermission(this)) {
                            hasSetActivePerm = true
                            activateExisting()
                        } else {
                            requestPermissions(arrayOf(WatchFacePushCoordinator.PERM_SET_ACTIVE), REQ_SET_ACTIVE)
                        }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hasSetActivePerm = WatchFacePushCoordinator.hasSetActivePermission(this)
    }

    @Deprecated("Overrides deprecated Activity callback without adding androidx.fragment")
    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_SET_ACTIVE) {
            hasSetActivePerm = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
            if (hasSetActivePerm) {
                activateExisting()
            } else {
                statusMessage = "Permission needed to auto-set watch face"
            }
        }
    }

    private fun activateExisting() {
        val appCtx = applicationContext
        Thread {
            val ok = kotlinx.coroutines.runBlocking {
                WatchFacePushCoordinator.tryActivateExistingSlot(appCtx)
            }
            runOnUiThread {
                statusMessage = if (ok) "Watch face activated" else "Sync once from your phone"
            }
        }.start()
    }

    companion object {
        private const val REQ_SET_ACTIVE = 701
    }
}

@Composable
private fun CompanionScreen(
    hasSetActivePerm: Boolean,
    statusOverride: String,
    onRequestPermissionAndActivate: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(WatchFacePushCoordinator.PREFS_NAME, Context.MODE_PRIVATE) }
    val lastSummary = remember { prefs.getString(WatchFacePushCoordinator.KEY_LAST_SUMMARY, "").orEmpty() }
    var feedback by remember { mutableStateOf("") }
    var syncing by remember { mutableStateOf(false) }

    val displayStatus = when {
        feedback.isNotBlank() -> feedback
        statusOverride.isNotBlank() -> statusOverride
        lastSummary.isNotBlank() -> "Synced · $lastSummary"
        else -> "Open Dawnward on phone to sync"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 18.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "DAWNWARD",
            color = Color(0xFFF5F3EE),
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 2.4.sp,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = displayStatus,
            color = Color(0xFFB8B2A8),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (!hasSetActivePerm) {
            Chip(
                onClick = onRequestPermissionAndActivate,
                label = {
                    Text("Enable & Set Active", fontSize = 11.sp, color = Color(0xFF0C0A09))
                },
                colors = ChipDefaults.chipColors(backgroundColor = Color(0xFFE8B986)),
                modifier = Modifier.fillMaxWidth().height(38.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        Chip(
            onClick = {
                if (syncing) return@Chip
                syncing = true
                feedback = "Requesting from phone…"
                scope.launch {
                    val sent = WatchFacePushCoordinator.requestSyncFromPhone(context)
                    feedback = if (sent) "Syncing latest theme…" else "Phone not reachable"
                    syncing = false
                }
            },
            label = {
                Text(if (syncing) "Syncing…" else "Sync Now", fontSize = 11.sp, color = Color(0xFFF5F3EE))
            },
            colors = ChipDefaults.chipColors(backgroundColor = Color(0xFF1E1D1B)),
            modifier = Modifier.fillMaxWidth().height(38.dp),
        )
    }
}
