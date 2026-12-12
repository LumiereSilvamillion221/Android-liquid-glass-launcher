package com.liquidos.controlcenter

import android.app.Service
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.liquidos.core.GlassActivity
import com.liquidos.core.PullOverlay
import com.liquidos.glass.FrostView
import android.widget.FrameLayout

/** Pull-down Control Center layer (used inside the launcher and by the standalone activity). */
class ControlCenterOverlay(act: GlassActivity, private val host: ControlCenterView.Host, live: Boolean = true) : PullOverlay(act) {
    private val liveFlag = live
    override val usesLive: Boolean get() = liveFlag
    private val frost = FrostView(act, 1f, true)
    val cc = ControlCenterView(act, host)

    init {
        addView(frost, FrameLayout.LayoutParams(-1, -1))
        addView(cc, FrameLayout.LayoutParams(-1, -1))
        frost.setOnClickListener { host.dismiss() }
    }

    fun setInsets(top: Int, bottom: Int) = cc.setInsets(top, bottom)

    override fun applyProgress(p: Float) {
        frost.alpha = p; frost.blend = p
        cc.setEmerge(p)
        cc.translationY = -(1f - p) * height * 0.035f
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
