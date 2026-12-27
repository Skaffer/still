package com.still.theme

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.still.theme.platform.UpdateCheckWorker
import com.still.theme.ui.StillApp
import com.still.theme.ui.StillViewModel
import com.still.theme.ui.theme.StillTheme

class MainActivity : ComponentActivity() {
    private val viewModel: StillViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.getBooleanExtra(UpdateCheckWorker.EXTRA_OPEN_UPDATES, false) == true) {
            viewModel.setShowSettingsSheet(true)
        }
        setContent {
            StillTheme {
                StillApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshLiveWallpaperActiveStatus()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(UpdateCheckWorker.EXTRA_OPEN_UPDATES, false)) {
            viewModel.setShowSettingsSheet(true)
        }
    }
}
