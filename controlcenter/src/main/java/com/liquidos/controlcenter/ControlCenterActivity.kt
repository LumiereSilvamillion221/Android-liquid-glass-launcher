package com.liquidos.controlcenter

import android.os.Bundle
import android.util.DisplayMetrics
import android.widget.FrameLayout
import com.liquidos.core.GlassActivity
import com.liquidos.glass.Backdrop

/** Standalone translucent Control Center: opened from the Quick Settings tile, an app shortcut, or `am start`. Works over any app. */
class ControlCenterActivity : GlassActivity(), ControlCenterView.Host {
    override val showWallpaper = false
    private lateinit var overlay: ControlCenterOverlay
    private var closing = false

    override fun buildContent(root: FrameLayout) {
        val dm = DisplayMetrics(); windowManager.defaultDisplay.getRealMetrics(dm)
        Backdrop.ensure(this, dm.widthPixels, dm.heightPixels)
        overlay = ControlCenterOverlay(this, this, blurBackground = false)
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        overlay.setInsets(insets.top, insets.bottom)
        // debug hook for visual testing: `--ef hold 0.5` freezes the Control Center at 50% of its opening transition
        val hold = intent?.getFloatExtra("hold", -1f) ?: -1f
        root.post { if (hold >= 0f) overlay.dragTo(hold) else overlay.open() }
    }

    override fun onInsetsChanged() { if (::overlay.isInitialized) overlay.setInsets(insets.top, insets.bottom) }

    override fun dismiss() {
        if (closing) return
        closing = true
        overlay.onProgress = { if (it <= 0.002f) { finish(); overridePendingTransition(0, 0) } }
        overlay.close()
    }

    override fun onBackPressed() = dismiss()
    override fun onResume() { super.onResume(); if (::overlay.isInitialized) overlay.cc.refreshAll() }
    override fun onStop() { super.onStop(); if (!isFinishing && closing.not()) { /* keep state; Android closes translucent tasks when user leaves */ } }
}
