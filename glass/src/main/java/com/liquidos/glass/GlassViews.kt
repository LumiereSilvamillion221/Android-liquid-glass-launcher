package com.liquidos.glass

import android.content.Context
import android.graphics.*
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.liquidos.core.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

interface HasGlass { val glass: GlassPainter }

/** Baked, shareable material layers (identical-size surfaces - e.g. all Control Center tiles - share one bitmap). */
private object Cache {
    val bmp = object : LruCache<String, Bitmap>(22 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
}

/**
 * Liquid Glass v2. One surface is composed of:
 *  - baked soft shadow: wide ambient + tight contact, outside the shape only (scales with `elevation`)
 *  - the backdrop behind it: live blurred screen content when an overlay provides it, else the blurred wallpaper (lifted + saturated)
 *  - a 3-ring LENS: the backdrop magnified progressively toward the rim, so content visibly bends at the edge
 *  - baked material: luminous tint, lit-top/shaded-bottom body gradient, specular patch, grain, inner shadow, bounce light, outer hairline
 *  - accent fill (active controls) with a bloom reveal
 *  - tilt-reactive light: specular rim, inner glow and a faint prismatic edge that slide as the phone moves
 */
class GlassPainter(private val v: View) {
    var radius = 24.dp
    var elevation = 1f
    var shadow: Boolean
        get() = elevation > 0f
        set(b) { elevation = if (b) 1f else 0f }
    var accentFill = 0
    var accentReveal = 1f
    var accentOx = 0.5f
    var accentOy = 0.5f
    var transparencyOverride = -1
    var refraction = true
    var pressGlow = 0f

    private val base = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val livePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val ringW = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { style = Paint.Style.STROKE }
    private val ringL = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { style = Paint.Style.STROKE }
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val accentP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val prismP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var wallBmp: Bitmap? = null; private var wallSh: BitmapShader? = null; private var wallRingSh: BitmapShader? = null
    private var liveBmp: Bitmap? = null; private var liveSh: BitmapShader? = null; private var liveRingSh: BitmapShader? = null
    private val m = Matrix(); private val m2 = Matrix(); private val loc = IntArray(2); private val rect = RectF()
    private var w = 0; private var h = 0
    private var liftVer = -1; private var lift: ColorMatrixColorFilter? = null
    private var rimW = -1; private var rimH = -1; private var rimVer = -1; private var rimQ = -999; private var rimR = -1f
    private var ovW = -1; private var ovH = -1; private var ovR = -1; private var ovVer = -1; private var ovTr = -1; private var ovBmp: Bitmap? = null
    private var shW = -1; private var shH = -1; private var shR = -1; private var shVer = -1; private var shE = -1; private var shBmp: Bitmap? = null; private var shPad = 0f

    fun sizeChanged(nw: Int, nh: Int) { w = nw; h = nh }

    // ------------------------------------------------------------------ cached material
    private fun shadowBitmap(t: GlassTheme): Bitmap? {
        val e = (elevation * 10).toInt()
        if (w == shW && h == shH && radius.toInt() == shR && Themes.version == shVer && e == shE) return shBmp
        shW = w; shH = h; shR = radius.toInt(); shVer = Themes.version; shE = e
        val evp = elevation.coerceIn(0.2f, 2f)
        val pad = ((9 + 8 * evp) * 1.9f + (4 + 5 * evp) + 4).dp; shPad = pad
        val bw = (w + 2 * pad).toInt(); val bh = (h + 2 * pad).toInt()
        if (bw <= 0 || bh <= 0 || bw * bh > 3_500_000) { shBmp = null; return null }
        val key = "s$w,$h,${radius.toInt()},${Themes.version},$e"
        Cache.bmp.get(key)?.let { shBmp = it; return it }
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val ev = elevation.coerceIn(0.2f, 2f)
        p.color = Color.BLACK.withAlpha(t.shadowAlpha * 0.62f * min(ev, 1.4f)); p.maskFilter = BlurMaskFilter((9 + 8 * ev).dp, BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(RectF(pad, pad + (4 + 5 * ev).dp, pad + w, pad + h + (4 + 5 * ev).dp), radius, radius, p)
        p.color = Color.BLACK.withAlpha(t.shadowAlpha * 0.8f); p.maskFilter = BlurMaskFilter(3.dp, BlurMaskFilter.Blur.NORMAL)
        c.drawRoundRect(RectF(pad, pad + 1.5f.dp, pad + w, pad + h + 1.5f.dp), radius, radius, p)
        p.maskFilter = null; p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT); p.color = Color.BLACK
        c.drawRoundRect(RectF(pad, pad, pad + w, pad + h), radius, radius, p)
        Cache.bmp.put(key, b); shBmp = b; return b
    }

    private fun overlayBitmap(t: GlassTheme, tr: Int): Bitmap? {
        if (w <= 0 || h <= 0 || w * h > 4_200_000) return null
        if (w == ovW && h == ovH && radius.toInt() == ovR && Themes.version == ovVer && tr == ovTr) return ovBmp
        ovW = w; ovH = h; ovR = radius.toInt(); ovVer = Themes.version; ovTr = tr
        val key = "o$w,$h,${radius.toInt()},${Themes.version},$tr"
        Cache.bmp.get(key)?.let { ovBmp = it; return it }
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val r = radius; val wf = w.toFloat(); val hf = h.toFloat(); val rf = RectF(0f, 0f, wf, hf)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val sh = t.sheenScale
        p.color = t.tintColor.withAlpha(t.fillAlpha(tr)); c.drawRoundRect(rf, r, r, p)                                  // luminous tint
        p.shader = LinearGradient(0f, 0f, 0f, hf, intArrayOf(Color.WHITE.withAlpha(0.11f * sh), 0, Color.BLACK.withAlpha(t.shadeAlpha(tr))), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(rf, r, r, p)                                                                                   // lit top, shaded bottom
        p.shader = RadialGradient(wf * 0.16f, -hf * 0.08f, max(wf, hf) * 0.9f, intArrayOf(Color.WHITE.withAlpha(0.24f * sh), Color.WHITE.withAlpha(0.07f * sh), 0), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(rf, r, r, p)                                                                                   // specular patch
        p.shader = BitmapShader(Noise.tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); p.alpha = if (t.dark) 64 else 40
        c.drawRoundRect(rf, r, r, p)                                                                                   // frosted grain
        p.style = Paint.Style.STROKE
        // inner shadow as three stacked strokes -> smooth falloff (a single wide stroke reads as a hard bevel)
        for ((wd, al) in listOf(14f to 0.025f, 11f to 0.035f, 8f to 0.05f, 5f to 0.07f, 2.4f to 0.10f)) {
            val sw = wd.dp; p.strokeWidth = sw; p.alpha = 255
            p.shader = LinearGradient(0f, hf * 0.45f, 0f, hf, intArrayOf(0, Color.BLACK.withAlpha(al)), null, Shader.TileMode.CLAMP)
            c.drawRoundRect(sw / 2, sw / 2, wf - sw / 2, hf - sw / 2, r - sw / 2, r - sw / 2, p)
        }
        p.strokeWidth = 1.2f.dp
        p.shader = LinearGradient(0f, hf * 0.8f, 0f, hf, intArrayOf(0, Color.WHITE.withAlpha(0.17f)), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(2.2f.dp, 2.2f.dp, wf - 2.2f.dp, hf - 2.2f.dp, r - 2.2f.dp, r - 2.2f.dp, p)
        p.shader = null; p.strokeWidth = 1f.dp; p.color = Color.BLACK.withAlpha(0.17f)
        c.drawRoundRect(0.5f.dp, 0.5f.dp, wf - 0.5f.dp, hf - 0.5f.dp, r - 0.5f.dp, r - 0.5f.dp, p)
        Cache.bmp.put(key, b); ovBmp = b; return b
    }

    private fun updateRims(t: GlassTheme) {
        val q = Math.round(Light.dx * 10f) * 100 + Math.round(Light.dy * 10f)
        if (w == rimW && h == rimH && Themes.version == rimVer && q == rimQ && radius == rimR) return
        rimW = w; rimH = h; rimVer = Themes.version; rimQ = q; rimR = radius
        val lx = -0.45f + 0.7f * Light.dx; val ly = -0.9f + 0.35f * Light.dy
        val len = sqrt(lx * lx + ly * ly); val ux = lx / len; val uy = ly / len
        val cx = w / 2f; val cy = h / 2f; val R = (abs(ux) * w + abs(uy) * h) / 2f
        val x0 = cx + ux * R; val y0 = cy + uy * R; val x1 = cx - ux * R; val y1 = cy - uy * R
        val ra = t.rimAlpha; val sh = t.sheenScale
        rimP.strokeWidth = 1.4f.dp
        rimP.shader = LinearGradient(x0, y0, x1, y1, intArrayOf(Color.WHITE.withAlpha(ra), Color.WHITE.withAlpha(0.15f), Color.WHITE.withAlpha(0.08f), Color.WHITE.withAlpha(ra * 0.55f)), floatArrayOf(0f, 0.34f, 0.66f, 1f), Shader.TileMode.CLAMP)
        innerP.shader = LinearGradient(x0, y0, x1, y1, intArrayOf(Color.WHITE.withAlpha(0.30f * sh), Color.WHITE.withAlpha(0.06f), 0), floatArrayOf(0f, 0.38f, 0.75f), Shader.TileMode.CLAMP)
        prismP.strokeWidth = 1.1f.dp
        prismP.shader = LinearGradient(x0, y0, x1, y1, intArrayOf(0x6638D4FF, 0x00000000, 0x66FF5CC8), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }

    private val glowLite = listOf(8f to 60, 2.4f to 120)
    private val glowSteps = listOf(15f to 16, 12f to 24, 9f to 36, 6f to 56, 2.4f to 100)

    // ------------------------------------------------------------------ draw
    fun draw(c: Canvas) {
        if (w <= 0 || h <= 0) return
        val t = Themes.current
        rect.set(0f, 0f, w.toFloat(), h.toFloat())
        if (elevation > 0f) shadowBitmap(t)?.let { c.drawBitmap(it, -shPad, -shPad, bmpPaint) }
        v.getLocationInWindow(loc)
        drawBackdrop(c, t)
        val tr = if (transparencyOverride >= 0) transparencyOverride else t.transparency
        overlayBitmap(t, tr)?.let { c.drawBitmap(it, 0f, 0f, bmpPaint) }
        val lite = Prefs.glassLite
        if (accentFill != 0 && accentReveal > 0.001f) drawAccent(c)
        if (pressGlow > 0.01f) { glowP.color = Color.WHITE.withAlpha(0.22f * pressGlow); c.drawRoundRect(rect, radius, radius, glowP) }
        updateRims(t)
        for ((wd, al) in (if (lite) glowLite else glowSteps)) { innerP.strokeWidth = wd.dp; innerP.alpha = al; val r2 = innerP.strokeWidth / 2f; c.drawRoundRect(r2, r2, w - r2, h - r2, radius - r2, radius - r2, innerP) }
        val r3 = 1.6f.dp
        if (!lite) c.drawRoundRect(r3, r3, w - r3, h - r3, radius - r3, radius - r3, prismP)
        val r1 = rimP.strokeWidth / 2f + 0.3f.dp
        c.drawRoundRect(r1, r1, w - r1, h - r1, radius - r1, radius - r1, rimP)
    }

    private fun drawBackdrop(c: Canvas, t: GlassTheme) {
        if (liftVer != Themes.version) {
            liftVer = Themes.version
            val k = if (t.dark) 1.03f else 1.0f; val a = if (t.dark) 3f else 0f
            lift = ColorMatrixColorFilter(floatArrayOf(k, 0f, 0f, 0f, a, 0f, k, 0f, 0f, a, 0f, 0f, k, 0f, a, 0f, 0f, 0f, 1f, 0f))
        }
        val bl = Backdrop.blur
        if (bl != null && Backdrop.viewW > 0) {
            if (bl !== wallBmp) { wallBmp = bl; wallSh = BitmapShader(bl, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); wallRingSh = BitmapShader(bl, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            m.setScale(Backdrop.wallW / bl.width.toFloat(), Backdrop.viewH / bl.height.toFloat()); m.postTranslate(Backdrop.effX() - loc[0], -loc[1].toFloat())
            wallSh!!.setLocalMatrix(m); base.shader = wallSh; base.colorFilter = lift
            c.drawRoundRect(rect, radius, radius, base)
        } else { base.shader = null; base.colorFilter = null; base.color = if (t.dark) 0xFF26335C.toInt() else 0xFFDCE4F5.toInt(); c.drawRoundRect(rect, radius, radius, base) }
        var lensSh: BitmapShader? = wallRingSh; var lensM = m
        val lm = Backdrop.liveMix; val lb = Backdrop.liveBlur
        if (lm > 0.01f && lb != null && Backdrop.viewW > 0 && !Prefs.glassLite) {
            if (lb !== liveBmp) { liveBmp = lb; liveSh = BitmapShader(lb, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); liveRingSh = BitmapShader(lb, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            m2.setScale(Backdrop.viewW / lb.width.toFloat(), Backdrop.viewH / lb.height.toFloat()); m2.postTranslate(-loc[0].toFloat(), -loc[1].toFloat())
            liveSh!!.setLocalMatrix(m2); livePaint.shader = liveSh; livePaint.colorFilter = lift; livePaint.alpha = (lm.coerceIn(0f, 1f) * 255).toInt()
            c.drawRoundRect(rect, radius, radius, livePaint)
            if (lm > 0.5f) { lensSh = liveRingSh; lensM = m2 }
        }
        if (refraction && !Prefs.glassLite && lensSh != null) drawLens(c, lensSh, lensM, if (lensSh === liveRingSh) ringL else ringW)
    }

    /** Three concentric rings, each magnifying the backdrop a bit more toward the rim: content bends along the edge like thick glass. */
    private val lm = Matrix()
    private fun drawLens(c: Canvas, sh: BitmapShader, mb: Matrix, p: Paint) {
        val bw = min(radius * 0.62f, 15.dp); val rw = bw / 3f
        p.strokeWidth = rw + 0.6f; p.shader = sh; p.colorFilter = lift
        for (k in 0..2) {
            lm.set(mb); val s = 1.22f - 0.075f * k; lm.postScale(s, s, w / 2f, h / 2f); sh.setLocalMatrix(lm)
            val inset = rw * (k + 0.5f)
            c.drawRoundRect(inset, inset, w - inset, h - inset, (radius - inset).coerceAtLeast(1f), (radius - inset).coerceAtLeast(1f), p)
        }
    }

    private fun drawAccent(c: Canvas) {
        val a = accentFill
        if (accentReveal >= 0.999f) { accentP.shader = null; accentP.color = a.withAlpha(0.93f); c.drawRoundRect(rect, radius, radius, accentP) }
        else {
            val rr = max(8f, accentReveal * hypot(w.toFloat(), h.toFloat()) * 1.1f)
            accentP.shader = RadialGradient(accentOx * w, accentOy * h, rr, intArrayOf(a.withAlpha(0.93f), a.withAlpha(0.93f), 0), floatArrayOf(0f, 0.88f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, radius, radius, accentP); accentP.shader = null
        }
    }
}

open class GlassFrame(ctx: Context) : FrameLayout(ctx), HasGlass {
    override val glass = GlassPainter(this)
    override fun hasOverlappingRendering(): Boolean = false
    init { setWillNotDraw(false); clipChildren = false; clipToPadding = false }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); glass.sizeChanged(w, h) }
    override fun onDraw(c: Canvas) { glass.draw(c); super.onDraw(c) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Backdrop.register(this) }
    override fun onDetachedFromWindow() { Backdrop.unregister(this); super.onDetachedFromWindow() }
}

open class GlassLinear(ctx: Context) : LinearLayout(ctx), HasGlass {
    override val glass = GlassPainter(this)
    override fun hasOverlappingRendering(): Boolean = false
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
        m.postTranslate(Backdrop.effX(), 0f)
        c.drawBitmap(b, m, paint)
        dim.color = if (Themes.current.dark) Color.BLACK.withAlpha(0.10f) else Color.WHITE.withAlpha(0.06f)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dim)
    }
}

// ---------------------------------------------------------------------------------- liquid press
private class PressState(val v: View) {
    val s = Spring(1f, 0.002f); val g = Spring(0f, 0.01f)
    init {
        s.onUpdate = { x -> v.scaleX = x; v.scaleY = x }
        g.onUpdate = { x -> (v as? HasGlass)?.glass?.pressGlow = x; v.invalidate() }
    }
    fun press(scale: Float) { s.stiffness = 700f; s.damping = 30f; s.animateTo(scale); g.stiffness = 500f; g.damping = 34f; g.animateTo(1f) }
    fun release() { s.stiffness = 240f; s.damping = 9.5f; s.animateTo(1f); g.stiffness = 180f; g.damping = 22f; g.animateTo(0f) }
}
private val presses = java.util.WeakHashMap<View, PressState>()

/** Spring press: the surface squishes in with a specular flash and rebounds with overshoot. Does not consume the touch. */
fun View.pressFeedback(scale: Float = 0.95f) {
    val st = presses.getOrPut(this) { PressState(this) }
    setOnTouchListener { _, e ->
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> st.press(scale); MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> st.release() }
        false
    }
}
