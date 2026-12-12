package com.liquidos.core

import android.app.Activity
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import com.liquidos.glass.Backdrop
import com.liquidos.glass.WallpaperView

/** Edge-to-edge activity with the shared wallpaper layer and system-bar insets. */
abstract class GlassActivity : Activity() {
    lateinit var root: FrameLayout
    val insets = Rect()
    protected open val showWallpaper = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        Themes.refresh(this)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        try { window.isNavigationBarContrastEnforced = false } catch (_: Throwable) {}
        applySystemUi()
        root = FrameLayout(this)
        root.setOnApplyWindowInsetsListener { _, wi ->
            @Suppress("DEPRECATION")
            insets.set(wi.systemWindowInsetLeft, wi.systemWindowInsetTop, wi.systemWindowInsetRight, wi.systemWindowInsetBottom)
            onInsetsChanged(); wi
        }
        if (showWallpaper) root.addView(WallpaperView(this), FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        buildContent(root)
    }

    fun applySystemUi() {
        var f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        if (!Themes.current.dark) f = f or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.decorView.systemUiVisibility = f
    }

    protected abstract fun buildContent(root: FrameLayout)
    protected open fun onInsetsChanged() {}
    open fun onPrefChanged(key: String) {}

    private val quietKeys = setOf("home_layout", "weather_cache", "onboarding_dismissed")
    private val prefObs: (String) -> Unit = { k ->
        if (k !in quietKeys) Bg.ui {
            Themes.refresh(this); applySystemUi()
            if (::root.isInitialized) Backdrop.ensure(this, root.width, root.height)
            Backdrop.moved(); onPrefChanged(k)
        }
    }
    override fun onStart() { super.onStart(); Prefs.observe(prefObs) }
    override fun onStop() { Prefs.unobserve(prefObs); super.onStop() }

    override fun onResume() {
        super.onResume()
        Themes.refresh(this); applySystemUi()
        com.liquidos.glass.Light.start(this)
        Backdrop.moved()
    }

    override fun onPause() { com.liquidos.glass.Light.stop(); super.onPause() }
}
