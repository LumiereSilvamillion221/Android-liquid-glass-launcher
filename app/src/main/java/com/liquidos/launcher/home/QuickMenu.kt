package com.liquidos.launcher.home

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.liquidos.launcher.core.*
import com.liquidos.launcher.glass.*

class MenuItem(val label: String, val glyph: Glyph? = null, val icon: Drawable? = null, val danger: Boolean = false, val action: () -> Unit)

/** iOS-style long-press menu: app shortcuts and actions in a floating glass card. */
class QuickMenu(ctx: Context, items: List<MenuItem>, private val onDone: () -> Unit) : GlassLinear(ctx) {
    init {
        orientation = VERTICAL; glass.radius = 22.dp
        setPadding(0, 6.dpi, 0, 6.dpi)
        val t = Themes.current
        items.forEachIndexed { i, it ->
            if (i > 0 && (it.danger || items[i - 1].glyph == null && items[i - 1].icon != null && it.icon == null)) {
                val d = View(ctx); d.setBackgroundColor(t.text.withAlpha(0.12f)); addView(d, LayoutParams(-1, 1.dpi).apply { setMargins(14.dpi, 4.dpi, 14.dpi, 4.dpi) })
            }
            val row = LinearLayout(ctx); row.orientation = HORIZONTAL; row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(16.dpi, 0, 18.dpi, 0)
            val col = if (it.danger) 0xFFFF453A.toInt() else t.text
            if (it.icon != null) { val iv = ImageView(ctx); iv.setImageDrawable(it.icon); row.addView(iv, LayoutParams(24.dpi, 24.dpi).apply { rightMargin = 12.dpi }) }
            else if (it.glyph != null) row.addView(GlyphView(ctx, it.glyph, 22f, col), LayoutParams(22.dpi, 22.dpi).apply { rightMargin = 12.dpi })
            val tv = TextView(ctx); tv.text = it.label; tv.setTextColor(col); tv.textSize = 16f; tv.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            tv.maxLines = 1; tv.ellipsize = android.text.TextUtils.TruncateAt.END
            row.addView(tv, LayoutParams(0, -2, 1f))
            row.setOnTouchListener { v, e -> v.alpha = if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) 0.55f else 1f; false }
            row.setOnClickListener { _ -> onDone(); it.action() }
            addView(row, LayoutParams(-1, 46.dpi))
        }
    }
}
