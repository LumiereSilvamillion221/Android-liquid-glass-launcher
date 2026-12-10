package com.liquidos.launcher.controlcenter

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import com.liquidos.launcher.core.*
import com.liquidos.launcher.glass.*

/** Expandable glass card: Connectivity / Display / Sound / Device panels. Rows refresh themselves from live system state. */
class PanelCard(ctx: Context, glyph: Glyph, title: String, private val summary: () -> String) : GlassLinear(ctx) {
    private val body = LinearLayout(ctx)
    private val sum = TextView(ctx)
    private val chev: GlyphView
    private val refreshers = ArrayList<() -> Unit>()
    var expanded = false; private set
    private val t = Themes.current

    init {
        orientation = VERTICAL; glass.radius = 26.dp; glass.shadow = false
        val header = LinearLayout(ctx); header.orientation = HORIZONTAL; header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(18.dpi, 0, 16.dpi, 0)
        header.addView(GlyphView(ctx, glyph, 24f, t.text), LayoutParams(24.dpi, 24.dpi).apply { rightMargin = 14.dpi })
        val tt = TextView(ctx); tt.text = title; tt.setTextColor(t.text); tt.textSize = 17f; tt.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        header.addView(tt, LayoutParams(0, -2, 1f))
        sum.setTextColor(t.textDim); sum.textSize = 13f; sum.maxLines = 1; sum.maxWidth = 150.dpi; sum.ellipsize = android.text.TextUtils.TruncateAt.END
        header.addView(sum, LayoutParams(-2, -2).apply { rightMargin = 8.dpi })
        chev = GlyphView(ctx, Glyph.CHEVRON, 18f, t.textDim)
        header.addView(chev, LayoutParams(18.dpi, 18.dpi))
        header.setOnClickListener { toggle() }
        addView(header, LayoutParams(-1, 58.dpi))
        body.orientation = VERTICAL; body.visibility = GONE; body.setPadding(0, 0, 0, 8.dpi)
        addView(body, LayoutParams(-1, -2))
    }

    fun toggle() {
        expanded = !expanded
        chev.animate().rotation(if (expanded) 90f else 0f).setDuration(animMs(220)).start()
        body.measure(MeasureSpec.makeMeasureSpec(if (width > 0) width else resources.displayMetrics.widthPixels - 36.dpi, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
        val full = body.measuredHeight
        val from = if (expanded) 0 else body.height; val to = if (expanded) full else 0
        if (expanded) { body.visibility = VISIBLE; refresh() }
        val lp = body.layoutParams
        if (animMs(240) == 0L) { lp.height = if (expanded) -2 else 0; body.layoutParams = lp; if (!expanded) body.visibility = GONE; return }
        ValueAnimator.ofInt(from, to).apply {
            duration = animMs(300); interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { lp.height = it.animatedValue as Int; body.layoutParams = lp; Backdrop.moved() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { if (expanded) { lp.height = -2; body.layoutParams = lp } else body.visibility = GONE }
            })
            start()
        }
    }

    fun refresh() { sum.text = summary(); if (expanded || body.visibility == VISIBLE) refreshers.forEach { it() } }

    private fun rowBase(): LinearLayout {
        val r = LinearLayout(context); r.orientation = HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(18.dpi, 0, 18.dpi, 0); return r
    }
    private fun label(text: String, sub: String? = null): LinearLayout {
        val col = LinearLayout(context); col.orientation = VERTICAL
        val a = TextView(context); a.text = text; a.setTextColor(t.text); a.textSize = 16f; col.addView(a)
        if (sub != null) { val b = TextView(context); b.text = sub; b.setTextColor(t.textDim); b.textSize = 12f; col.addView(b) }
        return col
    }
    private fun divider() { val d = View(context); d.setBackgroundColor(t.text.withAlpha(0.10f)); body.addView(d, LayoutParams(-1, 1.dpi).apply { setMargins(18.dpi, 0, 18.dpi, 0) }) }

    fun addInfo(label: String, value: () -> String) {
        val r = rowBase(); r.addView(label(label), LayoutParams(0, -2, 1f))
        val v = TextView(context); v.setTextColor(t.textDim); v.textSize = 14f; v.gravity = Gravity.END; r.addView(v, LayoutParams(-2, -2))
        refreshers.add { v.text = value() }
        body.addView(r, LayoutParams(-1, 46.dpi)); divider()
    }

    fun addAction(label: String, value: () -> String, support: Support, onClick: () -> Unit) {
        val r = rowBase(); r.addView(label(label), LayoutParams(0, -2, 1f))
        val v = TextView(context); v.setTextColor(t.textDim); v.textSize = 14f; r.addView(v, LayoutParams(-2, -2).apply { rightMargin = 8.dpi })
        r.addView(GlyphView(context, if (support == Support.SETTINGS) Glyph.EXTERNAL else Glyph.CHEVRON, 16f, t.textDim), LayoutParams(16.dpi, 16.dpi))
        refreshers.add { v.text = value() }
        r.setOnClickListener { onClick() }; r.pressFeedback(0.985f)
        body.addView(r, LayoutParams(-1, 50.dpi)); divider()
    }

    fun addSwitch(label: String, sub: String?, state: () -> Boolean, locked: () -> Boolean, onToggle: () -> Unit) {
        val r = rowBase(); r.addView(label(label, sub), LayoutParams(0, -2, 1f))
        val sw = GlassSwitch(context); r.addView(sw, LayoutParams(-2, -2))
        sw.onToggle = { onToggle() }
        refreshers.add { sw.checked = state(); sw.locked = locked(); sw.invalidate() }
        body.addView(r, LayoutParams(-1, 54.dpi)); divider()
    }

    fun addSlider(glyph: Glyph, label: String, get: () -> Float, locked: () -> Boolean, onSet: (Float) -> Unit, onBlocked: () -> Unit) {
        val r = rowBase()
        val s = GlassSlider(context, glyph, false)
        s.onChange = { onSet(it) }; s.onBlocked = onBlocked
        r.addView(s, LayoutParams(0, 40.dpi, 1f))
        val tv = TextView(context); tv.text = label; tv.setTextColor(t.textDim); tv.textSize = 12f; tv.gravity = Gravity.END; tv.minWidth = 70.dpi
        r.addView(tv, LayoutParams(-2, -2).apply { leftMargin = 10.dpi })
        refreshers.add { s.value = get(); s.locked = locked(); s.invalidate() }
        body.addView(r, LayoutParams(-1, 54.dpi))
    }

    fun addChips(labels: List<String>, selected: () -> Int, locked: () -> Boolean, onSelect: (Int) -> Unit, onBlocked: () -> Unit) {
        val r = rowBase(); val seg = Segmented(context, labels)
        seg.onSelect = onSelect; seg.onBlocked = onBlocked
        r.addView(seg, LayoutParams(-1, 38.dpi))
        refreshers.add { seg.selected = selected(); seg.locked = locked() }
        body.addView(r, LayoutParams(-1, 54.dpi))
    }

    fun addBar(label: String, v: () -> Pair<Long, Long>, fmt: (Long) -> String) {
        val col = LinearLayout(context); col.orientation = VERTICAL; col.setPadding(18.dpi, 10.dpi, 18.dpi, 10.dpi)
        val top = LinearLayout(context); top.orientation = HORIZONTAL
        val a = TextView(context); a.text = label; a.setTextColor(t.text); a.textSize = 16f; top.addView(a, LayoutParams(0, -2, 1f))
        val b = TextView(context); b.setTextColor(t.textDim); b.textSize = 13f; top.addView(b)
        col.addView(top); val bar = BarView(context); col.addView(bar, LayoutParams(-1, 10.dpi).apply { topMargin = 8.dpi })
        refreshers.add { val (free, total) = v(); bar.used = total - free; bar.total = total; b.text = "${fmt(total - free)} used of ${fmt(total)}"; bar.invalidate() }
        body.addView(col, LayoutParams(-1, -2))
    }

    fun addNote(text: String) {
        val n = TextView(context); n.text = text; n.setTextColor(t.textDim); n.textSize = 12f; n.setPadding(18.dpi, 8.dpi, 18.dpi, 4.dpi)
        body.addView(n, LayoutParams(-1, -2))
    }
}
