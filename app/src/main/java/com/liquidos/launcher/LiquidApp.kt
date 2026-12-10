package com.liquidos.launcher

import android.app.Application
import com.liquidos.launcher.core.Prefs
import com.liquidos.launcher.core.Themes
import com.liquidos.launcher.data.Apps
import com.liquidos.launcher.data.HomeModel
import com.liquidos.launcher.system.Torch

class LiquidApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Themes.refresh(this)
        HomeModel.load()
        Apps.init(this)
        Torch.init(this)
    }
}
