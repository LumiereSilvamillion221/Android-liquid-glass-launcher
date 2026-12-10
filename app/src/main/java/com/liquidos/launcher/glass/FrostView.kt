package com.liquidos.launcher.glass

import android.content.Context
import android.graphics.*
import android.view.View
import com.liquidos.launcher.core.Themes
import com.liquidos.launcher.core.withAlpha

/** Full-screen frosted backdrop (blurred wallpaper + tint) for the drawer / Control Center / notification overlays. */
class FrostView(ctx: Context, private val tintStrength: Float = 1f, private val useBlur: Boolean = true) : View(ctx) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val tint = Paint()
    private val m = Matrix()
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Backdrop.register(this) }
    override fun onDetachedFromWindow() { Backdrop.unregister(this); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) {
        val t = Themes.current
        val b = Backdrop.blur
        if (!useBlur) { tint.color = Color.BLACK.withAlpha(0.52f * tintStrength); c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tint); return }
        if (b != null && Backdrop.viewW > 0) {
            m.setScale(Backdrop.wallW / b.width.toFloat(), Backdrop.viewH / b.height.toFloat())
            m.postTranslate(Backdrop.offsetX, 0f)
            c.drawBitmap(b, m, paint)
        } else c.drawColor(if (t.dark) 0xFF101830.toInt() else 0xFFDDE5F5.toInt())
        tint.color = t.tintColor.withAlpha((if (t.dark) 0.42f else 0.38f) * tintStrength)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tint)
    }
}
