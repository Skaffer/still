package com.still.theme

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableIntStateOf
import com.still.theme.platform.UpdateCheckWorker
import com.still.theme.ui.StillApp
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.theme.StillTheme

class MainActivity : ComponentActivity() {
    private val viewModel: StillViewModel by viewModels()
    private val ambientSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            StillTheme {
                StillApp(
                    viewModel = viewModel,
                    openAmbientSignal = ambientSignal.intValue,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshLiveWallpaperActiveStatus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(UpdateCheckWorker.EXTRA_OPEN_UPDATES, false) == true) {
            viewModel.setShowSettingsSheet(true)
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_AMBIENT, false) == true) {
            ambientSignal.intValue += 1
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_PACKS, false) == true) {
            viewModel.selectTab(com.still.theme.ui.StudioTab.PACKS)
        }
    }

    companion object {
        const val EXTRA_OPEN_AMBIENT = "com.sonnenwind.dawnward.EXTRA_OPEN_AMBIENT"
        const val EXTRA_OPEN_PACKS = "com.sonnenwind.dawnward.EXTRA_OPEN_PACKS"
    }
}
