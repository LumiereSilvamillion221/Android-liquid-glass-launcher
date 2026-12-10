package com.liquidos.launcher.home

import android.content.Context
import android.graphics.*
import android.view.View
import android.view.ViewGroup
import com.liquidos.launcher.core.*
import com.liquidos.launcher.glass.*
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Spring-driven horizontal pager: pages are stacked and moved with translationX (no layout pass per frame). */
class HomePager(ctx: Context) : ViewGroup(ctx) {
    var pos = 1f; private set
    var onPos: ((Float) -> Unit)? = null
    private val spring = Spring(1f, 0.002f).apply { stiffness = 210f; damping = 25f }
    val count: Int get() = childCount
    val page: Int get() = pos.roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))

    init { clipChildren = false; spring.onUpdate = { setPos(it) } }

    override fun onMeasure(w: Int, h: Int) {
        val ww = MeasureSpec.getSize(w); val hh = MeasureSpec.getSize(h)
        setMeasuredDimension(ww, hh)
        for (i in 0 until childCount) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(ww, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(hh, MeasureSpec.EXACTLY))
    }
    override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) { for (i in 0 until childCount) getChildAt(i).layout(0, 0, r - l, b - t); setPos(pos) }

    fun setPos(p: Float) {
        pos = p
        val w = width.toFloat()
        for (i in 0 until childCount) {
            val c = getChildAt(i); val d = abs(i - p)
            c.translationX = (i - p) * w
            c.alpha = 1f - 0.55f * min(d, 1f)
            val s = 1f - 0.05f * min(d, 1f); c.scaleX = s; c.scaleY = s
            c.visibility = if (d > 1.02f) INVISIBLE else VISIBLE
        }
        Backdrop.setPage(if (count > 1) (p / (count - 1)) else 0f)
        onPos?.invoke(p)
    }
    fun dragBy(dx: Float) { if (width == 0) return; spring.snap((pos - dx / width).coerceIn(-0.18f, (count - 1) + 0.18f)) }
    fun release(vx: Float) {
        if (width == 0) return
        val fling = -vx / width
        val t = (pos + fling * 0.22f).roundToInt().coerceIn(0, count - 1)
        spring.animateTo(t.toFloat(), fling)
    }
    fun goTo(i: Int, animate: Boolean = true) { val t = i.coerceIn(0, (count - 1).coerceAtLeast(0)).toFloat(); if (animate) spring.animateTo(t, 0f) else spring.snap(t) }
    fun resync() { spring.snap(pos.coerceIn(0f, (count - 1).coerceAtLeast(0).toFloat())) }
}

/** Glass pill with page dots; the first page (Today) is drawn as a ring. */
class PageDots(ctx: Context) : GlassFrame(ctx) {
    var count = 2; var pos = 1f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init { glass.radius = 12.dp; glass.shadow = false; glass.refraction = false; glass.transparencyOverride = 70 }
    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension((count * 14.dp + 22.dp).toInt(), 24.dpi) }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val t = Themes.current
        val sx = (width - count * 14.dp) / 2f + 7.dp
        for (i in 0 until count) {
            val d = (1f - abs(i - pos)).coerceIn(0f, 1f)
            p.color = t.text.withAlpha(0.35f + 0.65f * d)
            val r = (3.0f + 1.4f * d).dp
            if (i == 0) { p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f.dp; c.drawCircle(sx + i * 14.dp, height / 2f, r - 0.5f.dp, p) }
            else { p.style = Paint.Style.FILL; c.drawCircle(sx + i * 14.dp, height / 2f, r, p) }
        }
    }
}
