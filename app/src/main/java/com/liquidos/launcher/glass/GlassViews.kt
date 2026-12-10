package com.liquidos.launcher.glass

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.liquidos.launcher.core.*

/**
 * Paints one Liquid Glass surface. Layers, bottom to top:
 *  1. baked soft shadow (outside the shape only)
 *  2. cached blurred wallpaper region directly behind the view (true "frosted" backdrop)
 *  3. theme tint (controls transparency) or an opaque accent fill when the control is "on"
 *  4. top sheen gradient (soft light falling on the glass)
 *  5. refraction band: the backdrop magnified around the centre, visible only along the rim (lens bend)
 *  6. specular rim: bright top-left, dim sides, bright bottom-right edge
 */
class GlassPainter(private val v: View) {
    var radius = 24.dp
    var shadow = true
    var accentFill = 0           // non-zero: draw as an "active" accent tile
    var transparencyOverride = -1 // -1 = use theme value
    var refraction = true

    private val base = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f.dp }
    private val band = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { style = Paint.Style.STROKE }
    private val shadowPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var shader: BitmapShader? = null
    private var bandShader: BitmapShader? = null
    private var shaderBmp: Bitmap? = null
    private val m = Matrix()
    private val m2 = Matrix()
    private val loc = IntArray(2)
    private val rect = RectF()
    private var shadowBmp: Bitmap? = null
    private var shadowW = -1; private var shadowH = -1; private var shadowVer = -1; private var shadowR = -1f
    private var gradW = -1; private var gradH = -1; private var gradVer = -1; private var gradR = -1f
    private var w = 0
    private var h = 0

    fun sizeChanged(nw: Int, nh: Int) { w = nw; h = nh }

    private fun rebuildGradients(t: GlassTheme) {
        if (w == gradW && h == gradH && Themes.version == gradVer && radius == gradR) return
        gradW = w; gradH = h; gradVer = Themes.version; gradR = radius
        val sh = t.sheenAlpha
        sheen.shader = LinearGradient(0f, 0f, 0f, h * 0.62f,
            intArrayOf(Color.WHITE.withAlpha(sh), Color.WHITE.withAlpha(sh * 0.22f), Color.TRANSPARENT), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        val ra = t.rimAlpha
        rim.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(Color.WHITE.withAlpha(ra), Color.WHITE.withAlpha(0.14f), Color.WHITE.withAlpha(0.10f), Color.WHITE.withAlpha(ra * 0.62f)),
            floatArrayOf(0f, 0.34f, 0.66f, 1f), Shader.TileMode.CLAMP)
        band.strokeWidth = minOf(radius * 0.5f, 11.dp)
    }

    private fun buildShadow(t: GlassTheme) {
        if (w == shadowW && h == shadowH && Themes.version == shadowVer && radius == shadowR) return
        shadowW = w; shadowH = h; shadowVer = Themes.version; shadowR = radius
        val pad = 16.dp
        val bw = (w + 2 * pad).toInt(); val bh = (h + 2 * pad).toInt()
        if (w <= 0 || h <= 0 || bw * bh > 2_500_000) { shadowBmp = null; return }
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.BLACK.withAlpha(t.shadowAlpha)
        p.maskFilter = BlurMaskFilter(11.dp, BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(RectF(pad, pad + 6.dp, pad + w, pad + h + 6.dp), radius, radius, p)
        p.maskFilter = null; p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT); p.color = Color.BLACK
        c.drawRoundRect(RectF(pad, pad, pad + w, pad + h), radius, radius, p)
        shadowBmp = b
    }

    fun draw(c: Canvas) {
        if (w <= 0 || h <= 0) return
        val t = Themes.current
        rebuildGradients(t)
        rect.set(0f, 0f, w.toFloat(), h.toFloat())
        if (shadow) { buildShadow(t); shadowBmp?.let { c.drawBitmap(it, -16.dp, -16.dp, shadowPaint) } }

        val bl = Backdrop.blur
        if (bl != null && Backdrop.viewW > 0) {
            if (bl !== shaderBmp) {
                shaderBmp = bl
                shader = BitmapShader(bl, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                bandShader = BitmapShader(bl, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            v.getLocationInWindow(loc)
            m.setScale(Backdrop.wallW / bl.width.toFloat(), Backdrop.viewH / bl.height.toFloat())
            m.postTranslate(Backdrop.offsetX - loc[0], -loc[1].toFloat())
            shader!!.setLocalMatrix(m)
            base.shader = shader
            c.drawRoundRect(rect, radius, radius, base)
        } else {
            base.shader = null
            base.color = if (t.dark) 0xFF1B2540.toInt() else 0xFFDCE4F5.toInt()
            c.drawRoundRect(rect, radius, radius, base)
        }

        if (refraction && bl != null && Backdrop.viewW > 0) {
            m2.set(m); m2.postScale(1.16f, 1.16f, w / 2f, h / 2f)
            bandShader!!.setLocalMatrix(m2)
            band.shader = bandShader; band.alpha = 255
            val bw = band.strokeWidth / 2f + 0.6f.dp
            c.drawRoundRect(bw, bw, w - bw, h - bw, (radius - bw).coerceAtLeast(1f), (radius - bw).coerceAtLeast(1f), band)
        }
        val ta = t.tintAlpha(if (transparencyOverride >= 0) transparencyOverride else t.transparency)
        tint.color = t.tintColor.withAlpha(ta)
        c.drawRoundRect(rect, radius, radius, tint)
        if (accentFill != 0) { tint.color = accentFill.withAlpha(0.92f); c.drawRoundRect(rect, radius, radius, tint) }

        c.drawRoundRect(rect, radius, radius, sheen)

        val r2 = rim.strokeWidth / 2f
        c.drawRoundRect(r2, r2, w - r2, h - r2, radius - r2, radius - r2, rim)
    }
}

open class GlassFrame(ctx: Context) : FrameLayout(ctx) {
    val glass = GlassPainter(this)
    init { setWillNotDraw(false); clipChildren = false; clipToPadding = false }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); glass.sizeChanged(w, h) }
    override fun onDraw(c: Canvas) { glass.draw(c); super.onDraw(c) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Backdrop.register(this) }
    override fun onDetachedFromWindow() { Backdrop.unregister(this); super.onDetachedFromWindow() }
}

open class GlassLinear(ctx: Context) : LinearLayout(ctx) {
    val glass = GlassPainter(this)
    init { setWillNotDraw(false); clipChildren = false; clipToPadding = false }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); glass.sizeChanged(w, h) }
    override fun onDraw(c: Canvas) { glass.draw(c); super.onDraw(c) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Backdrop.register(this) }
    override fun onDetachedFromWindow() { Backdrop.unregister(this); super.onDetachedFromWindow() }
}

/** Draws the (parallax) wallpaper behind everything. */
class WallpaperView(ctx: Context) : View(ctx) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val m = Matrix()
    private val dim = Paint()
    private val fallback = Paint()
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        fallback.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF0B1630.toInt(), 0xFF22104A.toInt(), Shader.TileMode.CLAMP)
        Backdrop.ensure(context, w, h)
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Backdrop.register(this) }
    override fun onDetachedFromWindow() { Backdrop.unregister(this); super.onDetachedFromWindow() }
    override fun onDraw(c: Canvas) {
        val b = Backdrop.wall
        if (b == null || Backdrop.viewW == 0) { c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fallback); return }
        m.setScale(Backdrop.wallW / b.width.toFloat(), Backdrop.viewH / b.height.toFloat())
        m.postTranslate(Backdrop.offsetX, 0f)
        c.drawBitmap(b, m, paint)
        dim.color = if (Themes.current.dark) Color.BLACK.withAlpha(0.14f) else Color.WHITE.withAlpha(0.06f)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dim)
    }
}

/** Subtle press feedback (scale) that does not consume the touch. */
fun View.pressFeedback(scale: Float = 0.95f) {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(scale).scaleY(scale).setDuration(animMs(90)).setInterpolator(null).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(animMs(220)).setInterpolator(OvershootInterpolator(2.4f)).start()
        }
        false
    }
}
