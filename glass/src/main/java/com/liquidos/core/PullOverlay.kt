package com.liquidos.core

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import com.liquidos.glass.Backdrop

/**
 * Base for full-screen panels (app drawer, Control Center, notifications) that are driven either by a finger
 * (dragTo) or by a spring (open/close). progress: 0 = hidden, 1 = fully open.
 */
abstract class PullOverlay(ctx: Context) : FrameLayout(ctx) {
    var progress = 0f; private set
    var onProgress: ((Float) -> Unit)? = null
    private val spring = Spring(0f, 0.002f).apply { stiffness = 230f; damping = 25f }
    val wantsOpen: Boolean get() = spring.target > 0.5f

    init {
        visibility = View.GONE
        isClickable = true            // swallow touches so they never fall through to the home screen
        spring.onUpdate = { setProgress(it) }
        spring.onEnd = { if (progress >= 0.999f) onShown() else if (progress <= 0.001f) onHidden() }
    }

    protected abstract fun applyProgress(p: Float)
    open fun onShown() {}
    open fun onHidden() {}
    open fun onWillShow() {}
    /** Overlays that sit over the home screen refract a live snapshot of it. */
    open val usesLive: Boolean get() = false

    private fun setProgress(p: Float) {
        val was = progress
        progress = p.coerceIn(0f, 1f)
        if (was <= 0.0005f && progress > 0.0005f) { visibility = View.VISIBLE; onWillShow() }
        if (progress <= 0.0005f) { if (visibility != View.GONE) visibility = View.GONE }
        if (usesLive) { Backdrop.liveMix = progress; if (progress <= 0.0005f) com.liquidos.glass.LiveBackdrop.release() }
        applyProgress(progress)
        onProgress?.invoke(progress)
        Backdrop.moved()
    }

    fun dragTo(p: Float) { spring.snap(p.coerceIn(0f, 1f)) }
    fun open(velocity: Float = 0f) { spring.animateTo(1f, velocity) }
    fun close(velocity: Float = 0f) { spring.animateTo(0f, velocity) }
    fun snapClosed() { spring.snap(0f); onHidden() }
}
