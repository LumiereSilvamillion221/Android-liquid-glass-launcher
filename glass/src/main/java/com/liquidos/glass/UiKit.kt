package com.liquidos.glass

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import com.liquidos.core.*
import kotlin.math.max

/** Tall (or wide) glass slider. The fill has a liquid meniscus that bulges while you drag and wobbles back, and the body stretches elastically past its ends. */
class GlassSlider(ctx: Context, var glyph: Glyph, private val vertical: Boolean) : View(ctx), HasGlass {
    override val glass = GlassPainter(this).apply { elevation = 0.45f }
    override fun hasOverlappingRendering(): Boolean = false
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
    private val shape = Path()
    private val region = Path()
    private val amp = Spring(0f, 0.05f).apply { stiffness = 300f; damping = 8.5f; onUpdate = { invalidate() } }
    private val stretch = Spring(0f, 0.0008f).apply { stiffness = 240f; damping = 13f; onUpdate = { applyStretch(it) } }

    private fun applyStretch(s: Float) {
        val a = Math.abs(s)
        if (vertical) { pivotX = width / 2f; pivotY = if (s >= 0f) height.toFloat() else 0f; scaleY = 1f + a; scaleX = 1f - a * 0.4f }
        else { pivotY = height / 2f; pivotX = if (s >= 0f) 0f else width.toFloat(); scaleX = 1f + a; scaleY = 1f - a * 0.4f }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); glass.sizeChanged(w, h) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Backdrop.register(this) }
    override fun onDetachedFromWindow() { Backdrop.unregister(this); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val t = Themes.current
        val w = width.toFloat(); val h = height.toFloat()
        val r = if (vertical) w * 0.34f else h * 0.5f
        glass.radius = r; glass.draw(c)
        full.set(0f, 0f, w, h); shape.reset(); shape.addRoundRect(full, r, r, Path.Direction.CW)
        region.reset(); val a = amp.value
        if (vertical) { val top = h * (1f - value); region.moveTo(0f, h); region.lineTo(0f, top); region.quadTo(w / 2f, top - a * 2f, w, top); region.lineTo(w, h); region.close() }
        else { val right = w * value; region.moveTo(0f, 0f); region.lineTo(right, 0f); region.quadTo(right + a * 2f, h / 2f, right, h); region.lineTo(0f, h); region.close() }
        region.op(shape, Path.Op.INTERSECT)
        fill.shader = if (vertical) LinearGradient(0f, 0f, 0f, h, if (t.dark) intArrayOf(0xFFFFFFFF.toInt(), 0xFFE4E8F4.toInt()) else intArrayOf(t.accent, lerpColor(t.accent, 0xFF000000.toInt(), 0.2f)), null, Shader.TileMode.CLAMP)
                    else LinearGradient(0f, 0f, 0f, h, if (t.dark) intArrayOf(0xFFFFFFFF.toInt(), 0xFFE4E8F4.toInt()) else intArrayOf(t.accent, lerpColor(t.accent, 0xFF000000.toInt(), 0.2f)), null, Shader.TileMode.CLAMP)
        c.drawPath(region, fill)
        val gx = if (vertical) w / 2f else h * 0.55f
        val gy = if (vertical) h - w * 0.55f else h / 2f
        val gs = (if (vertical) w else h) * 0.42f
        p.style = Paint.Style.FILL
        c.save(); c.clipPath(region); p.color = if (t.dark) 0xFF1C1C21.toInt() else Color.WHITE; Glyphs.draw(c, glyph, gx, gy, gs, p); c.restore()
        c.save(); c.clipOutPath(region); p.color = t.text; Glyphs.draw(c, glyph, gx, gy, gs, p); c.restore()
        if (locked) { p.color = t.text.withAlpha(0.7f); Glyphs.draw(c, Glyph.LOCK, w - 13.dp, 13.dp, 11.dp, p) }
    }

    private fun setFrom(e: MotionEvent) {
        val raw = if (vertical) 1f - e.y / height else e.x / width
        value = raw
        val over = if (raw > 1f) raw - 1f else if (raw < 0f) raw else 0f
        stretch.snap((over * 0.18f).coerceIn(-0.06f, 0.06f))
        onChange?.invoke(value)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                blocked = locked; if (blocked) { onBlocked?.invoke(); return true }
                amp.animateTo(5.dp); setFrom(e)
            }
            MotionEvent.ACTION_MOVE -> if (!blocked) setFrom(e)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (!blocked) { onCommit?.invoke(value); amp.animateTo(0f); stretch.animateTo(0f) }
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

