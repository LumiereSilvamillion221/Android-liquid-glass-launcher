package com.liquidos.launcher

import android.content.Intent
import android.content.res.Configuration
import android.widget.FrameLayout
import com.liquidos.launcher.core.GlassActivity
import com.liquidos.launcher.core.Themes
import com.liquidos.launcher.home.HomeView

/** The home screen. Registered for CATEGORY_HOME so it can be chosen as the default launcher. */
class LauncherActivity : GlassActivity() {
    lateinit var home: HomeView

    override fun buildContent(root: FrameLayout) {
        home = HomeView(this)
        root.addView(home, FrameLayout.LayoutParams(-1, -1))
    }

    override fun onInsetsChanged() { if (::home.isInitialized) home.onInsets() }
    override fun onPrefChanged(key: String) { if (::home.isInitialized) home.onPrefChanged(key) }

    override fun onResume() { super.onResume(); home.onResume() }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) home.onHomePressed()
    }

    override fun onBackPressed() { home.onBack() /* a launcher never finishes */ }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Themes.refresh(this); applySystemUi(); home.onInsets(); home.onPrefChanged("theme")
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 21) { if (home.isDefaultHome()) home.hideOnboarding() }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 11) home.onLocationResult()
    }
}
