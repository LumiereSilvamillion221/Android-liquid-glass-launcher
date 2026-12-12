package com.liquidos.glass

import android.content.Context
import android.graphics.*
import android.view.Choreographer
import android.view.View
import com.liquidos.core.Bg
import com.liquidos.core.Prefs
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.max

/**
 * The shared glass backdrop. Android 10 has no RenderEffect/window blur, so instead of blurring per frame we
 * blur the wallpaper ONCE (at ~1/14 scale), cache it, and every glass surface samples the region of that cached
 * bitmap that lies behind it. Cost per frame = one textured rounded-rect per surface.
 */
object Backdrop {
    @Volatile var wall: Bitmap? = null
    @Volatile var blur: Bitmap? = null
    var wallW = 0
    var viewW = 0
    var viewH = 0
    var offsetX = 0f      // parallax translation (<= 0)
    var extra = 0f        // extra wallpaper width available for parallax
    var tiltX = 0f        // tilt-driven parallax (px)
    /** Blurred snapshot of the live screen behind an overlay (real content, not just the wallpaper). */
    @Volatile var liveBlur: Bitmap? = null
    @Volatile var liveLight: Bitmap? = null
    var liveMix = 0f
    fun effX(): Float = (offsetX + tiltX).coerceIn(-extra, 0f)
    fun setLive(light: Bitmap?, heavy: Bitmap?) { liveLight = light; liveBlur = heavy; moved() }
    fun releaseLive() { liveMix = 0f; liveLight = null; liveBlur = null }
    private var key = ""
    private val users = CopyOnWriteArrayList<View>()
    private var pending = false

    fun register(v: View) { users.add(v) }
    fun unregister(v: View) { users.remove(v) }

    /** Coalesced "something moved/changed behind glass" signal: invalidates all glass surfaces once per frame. */
    fun moved() {
        if (pending) return
        pending = true
        Choreographer.getInstance().postFrameCallback { pending = false; for (v in users) v.invalidate() }
    }

    fun setPage(fraction: Float) { offsetX = -extra * fraction.coerceIn(0f, 1f); moved() }

    fun ensure(ctx: Context, w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val par = if (Prefs.parallax) 0.12f else 0f
        val k = "$w,$h,$par,${Prefs.wallpaperSource},${Prefs.wallpaperPreset},${Prefs.wallpaperStamp},${Prefs.blurIntensity}"
        if (k == key) return
        key = k
        val app = ctx.applicationContext
        val ww = (w * (1f + par)).toInt()
        Bg.run {
            val bmp = load(app, ww, h)
            val blurred = makeBlur(bmp)
            Bg.ui {
                if (key == k) {
                    wall = bmp; blur = blurred; wallW = ww; viewW = w; viewH = h; extra = (ww - w).toFloat()
                    offsetX = offsetX.coerceIn(-extra, 0f)
                    moved()
                }
            }
        }
    }

    private fun load(ctx: Context, ww: Int, h: Int): Bitmap {
        val src = when (Prefs.wallpaperSource) {
            1 -> Wallpapers.fromFile(ctx, ww, h)
            2 -> Wallpapers.fromDevice(ctx, ww, h)
            else -> null
        }
        return src ?: Wallpapers.render(Prefs.wallpaperPreset, ww / 2, h / 2)
    }

    private fun makeBlur(bmp: Bitmap): Bitmap {
        val bw = max(16, bmp.width / 14)
        val bh = max(16, bmp.height / 14)
        val small = Bitmap.createScaledBitmap(bmp, bw, bh, true)
        val px = IntArray(bw * bh)
        small.getPixels(px, 0, bw, 0, 0, bw, bh)
        val r = 1 + (Prefs.blurIntensity / 100f * 6f).toInt()
        Blur.boxBlur(px, bw, bh, r)
        val blurred = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888)
        // iOS-style glass boosts saturation of what is behind it
        val out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        p.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.45f) })
        Canvas(out).drawBitmap(blurred, 0f, 0f, p)
        if (small !== bmp) small.recycle()
        blurred.recycle()
        return out
    }
}
