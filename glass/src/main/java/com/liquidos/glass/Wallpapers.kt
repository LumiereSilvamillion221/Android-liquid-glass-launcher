package com.liquidos.glass

import android.app.WallpaperManager
import android.content.Context
import android.graphics.*
import android.net.Uri
import java.io.File
import kotlin.math.max

/** Wallpaper sources: procedural gradient presets, a user-picked image (no storage permission needed), or the device wallpaper. */
object Wallpapers {
    class Blob(val x: Float, val y: Float, val r: Float, val color: Int)
    class Preset(val name: String, val top: Int, val bottom: Int, val blobs: List<Blob>)

    private fun c(v: Long) = v.toInt()

    val presets = listOf(
        Preset("Aurora", c(0xFF06122E), c(0xFF1B0B40), listOf(
            Blob(.15f, .12f, .75f, c(0xFF1FD6C1)), Blob(.9f, .3f, .65f, c(0xFF7C3AED)),
            Blob(.25f, .78f, .8f, c(0xFF2563EB)), Blob(.95f, .95f, .6f, c(0xFFE879F9)))),
        Preset("Lagoon", c(0xFF021B2B), c(0xFF063B52), listOf(
            Blob(.8f, .1f, .7f, c(0xFF22D3EE)), Blob(.1f, .45f, .6f, c(0xFF0EA5A5)),
            Blob(.7f, .85f, .75f, c(0xFF1D4ED8)), Blob(.2f, .95f, .5f, c(0xFF34D399)))),
        Preset("Sunset", c(0xFF2A0F3D), c(0xFF4A1230), listOf(
            Blob(.2f, .1f, .8f, c(0xFFFF7A59)), Blob(.9f, .4f, .7f, c(0xFFFF3D81)),
            Blob(.3f, .85f, .75f, c(0xFF8B5CF6)), Blob(.85f, .95f, .55f, c(0xFFFFB347)))),
        Preset("Orchid", c(0xFF150A33), c(0xFF2D0B4A), listOf(
            Blob(.8f, .1f, .7f, c(0xFFD946EF)), Blob(.1f, .4f, .65f, c(0xFF6366F1)),
            Blob(.6f, .75f, .8f, c(0xFFEC4899)), Blob(.1f, .95f, .5f, c(0xFF22D3EE)))),
        Preset("Graphite", c(0xFF0B0E14), c(0xFF1A202C), listOf(
            Blob(.2f, .15f, .7f, c(0xFF3B4A66)), Blob(.9f, .55f, .6f, c(0xFF2B3A55)),
            Blob(.35f, .9f, .7f, c(0xFF4C5C7A)))),
        Preset("Mint", c(0xFF0B3B3A), c(0xFF0F5E4F), listOf(
            Blob(.15f, .15f, .75f, c(0xFFA7F3D0)), Blob(.9f, .4f, .6f, c(0xFF5EEAD4)),
            Blob(.4f, .9f, .8f, c(0xFF38BDF8)), Blob(.95f, .95f, .5f, c(0xFFFDE68A))))
    )

    /** Renders a gradient "mesh" preset at the requested size (callers pass half resolution; it is smooth). */
    fun render(id: Int, w: Int, h: Int): Bitmap {
        val p = presets[id.coerceIn(0, presets.size - 1)]
        val b = Bitmap.createBitmap(max(w, 8), max(h, 8), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, b.height.toFloat(), p.top, p.bottom, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), paint)
        val m = max(b.width, b.height).toFloat()
        for (blob in p.blobs) {
            val rgb = blob.color and 0x00FFFFFF
            paint.shader = RadialGradient(blob.x * b.width, blob.y * b.height, blob.r * m,
                intArrayOf((0xE4 shl 24) or rgb, (0x70 shl 24) or rgb, rgb), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            cv.drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), paint)
        }
        // soft bokeh orbs + film grain: detail for the glass to bend and frost
        val rnd = java.util.Random(11L + id)
        for (i in 0 until 10) {
            val cx = rnd.nextFloat() * b.width; val cy = rnd.nextFloat() * b.height; val r = (0.05f + rnd.nextFloat() * 0.17f) * m
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(cx, cy, r, intArrayOf(0x38FFFFFF, 0x14FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP)
            cv.drawCircle(cx, cy, r, paint)
            paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = max(1f, r * 0.018f); paint.color = 0x22FFFFFF
            cv.drawCircle(cx, cy, r * 0.97f, paint)
        }
        paint.style = Paint.Style.FILL
        paint.shader = BitmapShader(Noise.tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); paint.alpha = 34
        cv.drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), paint)
        return b
    }

    private fun imageFile(ctx: Context) = File(ctx.filesDir, "wallpaper.jpg")

    fun fromFile(ctx: Context, w: Int, h: Int): Bitmap? {
        val f = imageFile(ctx)
        if (!f.exists()) return null
        return try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, o)
            val o2 = BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight, w, h) }
            val src = BitmapFactory.decodeFile(f.path, o2) ?: return null
            centerCrop(src, w, h)
        } catch (_: Throwable) { null }
    }

    /** Needs READ_EXTERNAL_STORAGE on Android 10; returns null if the system refuses. */
    fun fromDevice(ctx: Context, w: Int, h: Int): Bitmap? {
        return try {
            val d = WallpaperManager.getInstance(ctx).drawable ?: return null
            val bmp = Bitmap.createBitmap(d.intrinsicWidth.coerceAtLeast(1), d.intrinsicHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, bmp.width, bmp.height); d.draw(Canvas(bmp))
            centerCrop(bmp, w, h)
        } catch (_: Throwable) { null }
    }

    /** Copies a user-picked image into app storage, downscaled. */
    fun store(ctx: Context, uri: Uri): Boolean = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        val o2 = BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight, 2200, 2200) }
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
        if (bmp == null) false else {
            imageFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        }
    } catch (_: Throwable) { false }

    private fun sample(sw: Int, sh: Int, tw: Int, th: Int): Int {
        var s = 1
        while (sw / (s * 2) >= tw && sh / (s * 2) >= th) s *= 2
        return s
    }

    private fun centerCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val scale = max(w / src.width.toFloat(), h / src.height.toFloat())
        val m = Matrix()
        m.setScale(scale, scale)
        m.postTranslate((w - src.width * scale) / 2f, (h - src.height * scale) / 2f)
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        if (src !== out) src.recycle()
        return out
    }
}
