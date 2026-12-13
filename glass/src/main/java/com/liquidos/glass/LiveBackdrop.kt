package com.liquidos.glass

import android.app.Activity
import android.graphics.*
import android.view.PixelCopy
import com.liquidos.core.Bg
import kotlin.math.max

/**
 * Captures what is actually on screen (icons, widgets, wallpaper) with PixelCopy (public since API 26), blurs it at two strengths and
 * publishes it to Backdrop so glass panels refract REAL content and the screen blurs progressively as an overlay is pulled in.
 */
object LiveBackdrop {
    private var seq = 0

    fun capture(act: Activity) {
        if (com.liquidos.core.Prefs.glassLite) return
        val dv = act.window.decorView
        val w = dv.width; val h = dv.height
        if (w <= 0 || h <= 0) return
        val my = ++seq
        val sw = max(32, w / 8); val sh = max(32, h / 8)
        val bmp = try { Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888) } catch (_: Throwable) { return }
        try {
            PixelCopy.request(act.window, null, bmp, PixelCopy.OnPixelCopyFinishedListener { r ->
                if (r == PixelCopy.SUCCESS && my == seq) Bg.run { process(bmp, my) }
            }, Bg.main)
        } catch (_: Throwable) {}
    }

    private fun process(src: Bitmap, my: Int) {
        val sw = src.width; val sh = src.height
        val px = IntArray(sw * sh); src.getPixels(px, 0, sw, 0, 0, sw, sh)
        Blur.boxBlur(px, sw, sh, 2)
        val light = saturate(Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888))
        val hw = max(16, sw / 2); val hh = max(16, sh / 2)
        val small = Bitmap.createScaledBitmap(src, hw, hh, true)
        val hp = IntArray(hw * hh); small.getPixels(hp, 0, hw, 0, 0, hw, hh)
        Blur.boxBlur(hp, hw, hh, 3)
        val heavy = saturate(Bitmap.createBitmap(hp, hw, hh, Bitmap.Config.ARGB_8888))
        small.recycle(); src.recycle()
        Bg.ui { if (my == seq) Backdrop.setLive(light, heavy) }
    }

    private fun saturate(b: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.FILTER_BITMAP_FLAG); p.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.4f) })
        Canvas(out).drawBitmap(b, 0f, 0f, p); b.recycle(); return out
    }

    fun release() { seq++; Backdrop.releaseLive() }
}
