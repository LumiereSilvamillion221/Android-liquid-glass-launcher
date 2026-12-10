package com.liquidos.launcher.controlcenter

import android.app.Service
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.liquidos.launcher.core.GlassActivity
import com.liquidos.launcher.core.PullOverlay
import com.liquidos.launcher.glass.FrostView
import android.widget.FrameLayout

/** Pull-down Control Center layer (used inside the launcher and by the standalone activity). */
class ControlCenterOverlay(act: GlassActivity, private val host: ControlCenterView.Host, blurBackground: Boolean = true) : PullOverlay(act) {
    private val frost = FrostView(act, 1f, blurBackground)
    val cc = ControlCenterView(act, host)

    init {
        addView(frost, FrameLayout.LayoutParams(-1, -1))
        addView(cc, FrameLayout.LayoutParams(-1, -1))
        frost.setOnClickListener { host.dismiss() }
    }

    fun setInsets(top: Int, bottom: Int) = cc.setInsets(top, bottom)

    override fun applyProgress(p: Float) {
        frost.alpha = p
        cc.alpha = (p * 1.2f).coerceIn(0f, 1f)
        cc.translationY = -(1f - p) * height * 0.16f
        cc.pivotX = width / 2f; cc.pivotY = 0f
        val s = 0.93f + 0.07f * p; cc.scaleX = s; cc.scaleY = s
    }
    override fun onWillShow() { cc.onVisible(true) }
    override fun onHidden() { cc.onVisible(false) }
}

/** Adds a "Liquid Control Center" tile to Android's own Quick Settings so it opens from anywhere. */
class LiquidTileService : TileService() {
    override fun onStartListening() { qsTile?.let { it.state = Tile.STATE_INACTIVE; it.updateTile() } }
    override fun onClick() {
        val i = Intent(this, ControlCenterActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivityAndCollapse(i)
    }
}
