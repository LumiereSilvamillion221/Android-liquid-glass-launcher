package com.liquidos.controlcenter

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.liquidos.core.*
import com.liquidos.glass.*
import kotlin.math.max
import kotlin.math.min

/** How a control behaves on Android 10 - shown to the user as a badge so nothing pretends to work when it cannot. */
enum class Support { DIRECT, SETTINGS, PERMISSION }

/** Square or round glass control. Badge (top-right): arrow = opens Android Settings, lock = needs a permission first. */
class ControlTile(ctx: Context, val glyph: Glyph, val title: String, val support: Support, val round: Boolean = false) : View(ctx) {
    val glass = GlassPainter(this).apply { shadow = false }
    var active = false
    var needsPermission = false
    var unavailable = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.1f.dp }

    init { contentDescription = title }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); glass.sizeChanged(w, h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Backdrop.register(this) }
    override fun onDetachedFromWindow() { Backdrop.unregister(this); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val t = Themes.current
        val w = width.toFloat(); val h = height.toFloat()
        alpha = if (unavailable) 0.4f else 1f
        val gc = if (active) Color.WHITE else t.text
        if (!round) {
            glass.radius = min(w, h) * 0.30f
            glass.accentFill = if (active) t.accent else 0
            glass.draw(c)
            p.style = Paint.Style.FILL; p.color = gc
            Glyphs.draw(c, glyph, w / 2f, h * 0.42f, min(w, h) * 0.40f, p)
            p.textSize = 10.sp; p.textAlign = Paint.Align.CENTER; p.color = gc.withAlpha(0.85f); p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            c.drawText(title, w / 2f, h - 11.dp, p)
        } else {
            val d = min(w, h - 16.dp) * 0.86f
            val cx = w / 2f; val cy = 4.dp + d / 2f
            p.style = Paint.Style.FILL
            p.color = if (active) t.accent else (if (t.dark) 0x2EFFFFFF else 0x1F000000)
            c.drawCircle(cx, cy, d / 2f, p)
            p.shader = LinearGradient(0f, cy - d / 2f, 0f, cy + d / 2f, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, d / 2f, p); p.shader = null
            rim.color = Color.WHITE.withAlpha(if (active) 0.55f else 0.28f); c.drawCircle(cx, cy, d / 2f - 0.6f.dp, rim)
            p.color = gc; Glyphs.draw(c, glyph, cx, cy, d * 0.46f, p)
            p.textSize = 10.sp; p.textAlign = Paint.Align.CENTER; p.color = t.textDim; p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            c.drawText(title, cx, h - 2.dp, p)
        }
        p.textAlign = Paint.Align.LEFT
        val badge = if (needsPermission) Glyph.LOCK else if (support == Support.SETTINGS) Glyph.EXTERNAL else null
        if (badge != null) { p.color = gc.withAlpha(0.6f); p.style = Paint.Style.FILL; Glyphs.draw(c, badge, w - 13.dp, 13.dp, 11.dp, p) }
    }
}

/** Fixed-column grid with spanning cells. */
class CCGrid(ctx: Context, private val cols: Int, private val gap: Float) : ViewGroup(ctx) {
    private class Spec(val v: View, val c: Int, val r: Int, val cs: Int, val rs: Int)
    private val specs = ArrayList<Spec>()
    init { clipChildren = false; clipToPadding = false }
    fun add(v: View, c: Int, r: Int, cs: Int = 1, rs: Int = 1) { specs.add(Spec(v, c, r, cs, rs)); addView(v) }
    private fun unit(w: Float) = (w - gap * (cols - 1)) / cols
    private fun rowsTotal() = specs.maxOfOrNull { it.r + it.rs } ?: 0
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec) - paddingLeft - paddingRight
        val u = unit(w.toFloat())
        val rows = rowsTotal()
        val h = (rows * u + (rows - 1).coerceAtLeast(0) * gap).toInt() + paddingTop + paddingBottom
        val mh = if (MeasureSpec.getMode(hSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(hSpec) else h
        setMeasuredDimension(MeasureSpec.getSize(wSpec), mh)
        val uh = if (rows > 0) (mh - paddingTop - paddingBottom - (rows - 1) * gap) / rows else u
        for (s in specs) s.v.measure(
            MeasureSpec.makeMeasureSpec((s.cs * u + (s.cs - 1) * gap).toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((s.rs * uh + (s.rs - 1) * gap).toInt(), MeasureSpec.EXACTLY))
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val u = unit((r - l - paddingLeft - paddingRight).toFloat())
        val rows = rowsTotal()
        val uh = if (rows > 0) ((b - t - paddingTop - paddingBottom) - (rows - 1) * gap) / rows else u
        for (s in specs) {
            val x = paddingLeft + s.c * (u + gap); val y = paddingTop + s.r * (uh + gap)
            s.v.layout(x.toInt(), y.toInt(), x.toInt() + s.v.measuredWidth, y.toInt() + s.v.measuredHeight)
        }
    }
}

/** Two-line battery card for the main grid. */
class BatteryCard(ctx: Context) : GlassFrame(ctx) {
    var level = 100; var status = ""; var charging = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init { glass.radius = 24.dp; glass.shadow = false; contentDescription = "Battery" }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val t = Themes.current; val h = height.toFloat()
        p.style = Paint.Style.FILL; p.color = if (level <= 15 && !charging) 0xFFFF453A.toInt() else t.text
        Glyphs.draw(c, Glyph.BATTERY, 36.dp, h / 2f, 34.dp, p, level / 100f)
        p.color = t.text; p.textSize = 22.sp; p.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        c.drawText("$level%", 64.dp, h / 2f + 2.dp, p)
        p.color = t.textDim; p.textSize = 11.sp; p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        c.drawText(status, 64.dp, h / 2f + 17.dp, p)
        p.color = t.text.withAlpha(0.6f); Glyphs.draw(c, Glyph.EXTERNAL, width - 13.dp, 13.dp, 11.dp, p)
    }
}

class Legend(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(MeasureSpec.getSize(w), 30.dpi) }
    override fun onDraw(c: Canvas) {
        val t = Themes.current
        p.color = t.textDim; p.textSize = 11.sp; p.typeface = Typeface.create("sans-serif", Typeface.NORMAL); p.style = Paint.Style.FILL
        val cy = height / 2f
        val a = "opens Android Settings"; val b = "needs a permission"
        val total = 14.dp + p.measureText(a) + 26.dp + 14.dp + p.measureText(b)
        var x = (width - total) / 2f
        Glyphs.draw(c, Glyph.EXTERNAL, x + 5.dp, cy, 11.dp, p); x += 14.dp
        c.drawText(a, x, cy + 4.dp, p); x += p.measureText(a) + 26.dp
        Glyphs.draw(c, Glyph.LOCK, x + 5.dp, cy, 11.dp, p); x += 14.dp
        c.drawText(b, x, cy + 4.dp, p)
    }
}
