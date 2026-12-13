package com.liquidos.glass

import android.content.Context
import android.graphics.*
import android.view.View
import com.liquidos.core.Themes
import com.liquidos.core.withAlpha

/**
 * Full-screen frosted backdrop for overlays. With a live snapshot it cross-fades from a lightly blurred copy of the real screen to a
 * heavily blurred one as `blend` goes 0 -> 1 (a true progressive blur); otherwise it falls back to the blurred wallpaper.
 */
class FrostView(ctx: Context, private val tintStrength: Float = 1f, private val useBlur: Boolean = true) : View(ctx) {
    var blend = 1f
        set(v) { field = v; invalidate() }
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val tint = Paint()
    private val m = Matrix()
    private val dst = RectF()
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Backdrop.register(this) }
    override fun onDetachedFromWindow() { Backdrop.unregister(this); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val t = Themes.current
        val w = width.toFloat(); val h = height.toFloat()
        val ll = Backdrop.liveLight; val lh = Backdrop.liveBlur
        if (useBlur && !com.liquidos.core.Prefs.glassLite && ll != null && lh != null) {
            dst.set(0f, 0f, w, h)
            paint.alpha = 255; c.drawBitmap(ll, null, dst, paint)
            paint.alpha = (blend.coerceIn(0f, 1f) * 255).toInt(); c.drawBitmap(lh, null, dst, paint); paint.alpha = 255
        } else {
            val b = Backdrop.blur
            if (useBlur && b != null && Backdrop.viewW > 0) {
                m.setScale(Backdrop.wallW / b.width.toFloat(), Backdrop.viewH / b.height.toFloat()); m.postTranslate(Backdrop.effX(), 0f)
                c.drawBitmap(b, m, paint)
            } else c.drawColor(if (t.dark) 0xFF101830.toInt() else 0xFFDDE5F5.toInt())
        }
        tint.color = (if (t.dark) 0xFF0A1226.toInt() else 0xFFFFFFFF.toInt()).withAlpha((if (t.dark) 0.30f else 0.34f) * tintStrength)
        c.drawRect(0f, 0f, w, h, tint)
    }
}
