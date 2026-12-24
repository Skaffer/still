package com.still.theme

import android.app.Application
import com.still.theme.core.model.CohesiveThemeGenerator
import com.still.theme.core.storage.StillDatabase
import com.still.theme.core.storage.ThemePackEntity
import com.still.theme.platform.UpdateCheckWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StillApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        UpdateCheckWorker.schedule(this)
        appScope.launch {
            val dao = StillDatabase.get(this@StillApplication).themePackDao()
            if (dao.count() == 0) {
                CohesiveThemeGenerator.initialPresets().forEach { pack ->
                    dao.upsert(ThemePackEntity.fromModel(pack))
                }
            }
        }
    }
}
