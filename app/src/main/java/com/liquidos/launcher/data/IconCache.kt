package com.liquidos.launcher.data

import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import com.liquidos.launcher.core.Bg
import com.liquidos.launcher.core.Prefs
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Renders every app icon into the user's chosen shape with a glass sheen, cached in a memory-bounded LRU. */
object IconCache {
    private val cache = object : LruCache<String, Bitmap>(
        max(4 * 1024 * 1024, min((Runtime.getRuntime().maxMemory() / 10).toInt(), 16 * 1024 * 1024))
    ) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }

    private fun key(app: AppInfo, size: Int) = "${app.key}|$size|${Prefs.iconShape}"
    fun peek(app: AppInfo, size: Int): Bitmap? = cache.get(key(app, size))

    fun load(app: AppInfo, size: Int, cb: (Bitmap) -> Unit) {
        peek(app, size)?.let { cb(it); return }
        Bg.run {
            val k = key(app, size)
            val bmp = cache.get(k) ?: render(app.info.getIcon(0), size).also { cache.put(k, it) }
            Bg.ui { cb(bmp) }
        }
    }

    fun clear() = cache.evictAll()

    fun shapePath(shape: Int, size: Float): Path {
        val p = Path()
        when (shape) {
            1 -> p.addOval(RectF(0f, 0f, size, size), Path.Direction.CW)
            2 -> p.addRoundRect(RectF(0f, 0f, size, size), size * 0.24f, size * 0.24f, Path.Direction.CW)
            else -> { // iOS-style continuous-curvature "squircle" (superellipse, n = 5)
                val r = size / 2.0
                val n = 5.0
                for (i in 0..160) {
                    val t = i * 2.0 * Math.PI / 160.0
                    val ct = cos(t); val st = sin(t)
                    val x = (r + r * sign(ct) * abs(ct).pow(2.0 / n)).toFloat()
                    val y = (r + r * sign(st) * abs(st).pow(2.0 / n)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
            }
        }
        return p
    }

    fun render(d: Drawable, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = size.toFloat()
        val path = shapePath(Prefs.iconShape, s)
        c.save(); c.clipPath(path)
        if (d is AdaptiveIconDrawable) {
            val ext = (size * 0.25f).toInt()   // 108dp layer canvas, 72dp visible
            c.drawColor(Color.parseColor("#FFF2F4F8"))
            d.background?.let { it.setBounds(-ext, -ext, size + ext, size + ext); it.draw(c) }
            d.foreground?.let { it.setBounds(-ext, -ext, size + ext, size + ext); it.draw(c) }
        } else {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG)
            bg.shader = LinearGradient(0f, 0f, 0f, s, 0xFFFBFCFF.toInt(), 0xFFD9E0EE.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, s, s, bg)
            val inset = (size * 0.17f).toInt()
            d.setBounds(inset, inset, size - inset, size - inset); d.draw(c)
        }
        // glass sheen + inner rim so third-party icons feel part of the same material
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
        sheen.shader = LinearGradient(0f, 0f, 0f, s * 0.6f, intArrayOf(0x40FFFFFF, 0x10FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, sheen)
        c.restore()
        val rim = Paint(Paint.ANTI_ALIAS_FLAG)
        rim.style = Paint.Style.STROKE; rim.strokeWidth = max(1f, s * 0.018f)
        rim.shader = LinearGradient(0f, 0f, s, s, intArrayOf(0xAAFFFFFF.toInt(), 0x22FFFFFF, 0x55FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.save(); c.translate(rim.strokeWidth / 2, rim.strokeWidth / 2); c.scale((s - rim.strokeWidth) / s, (s - rim.strokeWidth) / s)
        c.drawPath(path, rim); c.restore()
        return bmp
    }
}
