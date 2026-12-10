package com.liquidos.launcher.controlcenter

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.liquidos.launcher.core.*
import com.liquidos.launcher.glass.*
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

/** Tall (or wide) glass slider: fill + glyph that flips colour as the fill passes it, like iOS. */
class GlassSlider(ctx: Context, var glyph: Glyph, private val vertical: Boolean) : View(ctx) {
    val glass = GlassPainter(this).apply { shadow = false }
    var value = 0.5f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    var locked = false
    var onChange: ((Float) -> Unit)? = null
    var onCommit: ((Float) -> Unit)? = null
    var onBlocked: (() -> Unit)? = null
    private var blocked = false
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val full = RectF()

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); glass.sizeChanged(w, h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Backdrop.register(this) }
    override fun onDetachedFromWindow() { Backdrop.unregister(this); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val t = Themes.current
        val w = width.toFloat(); val h = height.toFloat()
        val r = if (vertical) w * 0.34f else h * 0.5f
        glass.radius = r; glass.draw(c)
        fill.color = if (t.dark) Color.WHITE.withAlpha(0.93f) else t.accent
        full.set(0f, 0f, w, h)
        val fr = if (vertical) RectF(0f, h * (1f - value), w, h) else RectF(0f, 0f, w * value, h)
        c.save(); c.clipRect(fr); c.drawRoundRect(full, r, r, fill); c.restore()
        val gx = if (vertical) w / 2f else h * 0.55f
        val gy = if (vertical) h - w * 0.55f else h / 2f
        val gs = (if (vertical) w else h) * 0.42f
        p.style = Paint.Style.FILL
        c.save(); c.clipRect(fr); p.color = if (t.dark) 0xFF1C1C21.toInt() else Color.WHITE; Glyphs.draw(c, glyph, gx, gy, gs, p); c.restore()
        c.save()
        if (vertical) c.clipRect(0f, 0f, w, h * (1f - value)) else c.clipRect(w * value, 0f, w, h)
        p.color = t.text; Glyphs.draw(c, glyph, gx, gy, gs, p); c.restore()
        if (locked) { p.color = t.text.withAlpha(0.7f); Glyphs.draw(c, Glyph.LOCK, w - 13.dp, 13.dp, 11.dp, p) }
    }

    private fun setFrom(e: MotionEvent) {
        val v = if (vertical) 1f - e.y / height else e.x / width
        value = v; onChange?.invoke(value)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                blocked = locked; if (blocked) { onBlocked?.invoke(); return true }
                setFrom(e)
            }
            MotionEvent.ACTION_MOVE -> if (!blocked) setFrom(e)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (!blocked) onCommit?.invoke(value)
        }
        return true
    }
}

class GlassSwitch(ctx: Context) : View(ctx) {
    var checked = false
        set(v) { if (field != v) { field = v; animateTo(if (v) 1f else 0f) } }
    var locked = false
    var onToggle: (() -> Unit)? = null
    private var f = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var anim: ValueAnimator? = null

    init { setOnClickListener { onToggle?.invoke() } }
    private fun animateTo(t: Float) {
        anim?.cancel()
        if (animMs(200) == 0L) { f = t; invalidate(); return }
        anim = ValueAnimator.ofFloat(f, t).apply { duration = animMs(200); addUpdateListener { f = it.animatedValue as Float; invalidate() }; start() }
    }
    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(51.dpi, 31.dpi) }
    override fun onDraw(c: Canvas) {
        val t = Themes.current
        val w = width.toFloat(); val h = height.toFloat()
        p.style = Paint.Style.FILL
        p.color = lerpColor(if (t.dark) 0x4DFFFFFF else 0x33000000, t.accent, f)
        c.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, p)
        val r = h / 2f - 2.5f.dp
        val x = lerp(h / 2f, w - h / 2f, f)
        p.color = 0x33000000; c.drawCircle(x, h / 2f + 1.2f.dp, r, p)
        p.color = Color.WHITE; c.drawCircle(x, h / 2f, r, p)
        if (locked) { p.color = 0x99000000.toInt(); Glyphs.draw(c, Glyph.LOCK, x, h / 2f, 11.dp, p) }
    }
}

/** Segmented control (timeout choices, theme choices...). */
class Segmented(ctx: Context, private val labels: List<String>) : View(ctx) {
    var selected = 0
        set(v) { field = v; invalidate() }
    var locked = false
    var onSelect: ((Int) -> Unit)? = null
    var onBlocked: (() -> Unit)? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(MeasureSpec.getSize(w), 38.dpi) }
    override fun onDraw(c: Canvas) {
        val t = Themes.current
        val w = width.toFloat(); val h = height.toFloat(); val n = labels.size
        p.style = Paint.Style.FILL; p.color = t.track; c.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, p)
        val cw = w / n
        if (selected in 0 until n) { p.color = t.accent; c.drawRoundRect(selected * cw + 2.dp, 2.dp, (selected + 1) * cw - 2.dp, h - 2.dp, h / 2f, h / 2f, p) }
        p.textSize = 13.sp; p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        labels.forEachIndexed { i, s -> p.color = if (i == selected) Color.WHITE else t.text.withAlpha(0.85f); c.drawText(s, i * cw + cw / 2f, h / 2f + 4.5f.dp, p) }
        if (locked) { p.color = t.text.withAlpha(0.6f); Glyphs.draw(c, Glyph.LOCK, w - 12.dp, 10.dp, 10.dp, p) }
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            if (locked) { onBlocked?.invoke(); return true }
            val i = (e.x / (width / labels.size.toFloat())).toInt().coerceIn(0, labels.size - 1); onSelect?.invoke(i)
        }
        return true
    }
}

/** Used/total bar (storage, memory). */
class BarView(ctx: Context) : View(ctx) {
    var used = 0L; var total = 1L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension(MeasureSpec.getSize(w), 10.dpi) }
    override fun onDraw(c: Canvas) {
        val t = Themes.current
        p.color = t.track; c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), height / 2f, height / 2f, p)
        p.color = t.accent; c.drawRoundRect(0f, 0f, max(height.toFloat(), width * (used.toFloat() / total.coerceAtLeast(1))), height.toFloat(), height / 2f, height / 2f, p)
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
