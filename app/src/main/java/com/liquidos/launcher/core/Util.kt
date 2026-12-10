package com.liquidos.launcher.core

import android.content.res.Resources
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

val Number.dp: Float get() = toFloat() * Resources.getSystem().displayMetrics.density
val Number.dpi: Int get() = (toFloat() * Resources.getSystem().displayMetrics.density + 0.5f).toInt()
val Number.sp: Float get() = toFloat() * Resources.getSystem().displayMetrics.scaledDensity

fun Int.withAlpha(a: Float): Int = (this and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24)

fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

fun lerpColor(a: Int, b: Int, t: Float): Int = Color.argb(
    lerp(Color.alpha(a).toFloat(), Color.alpha(b).toFloat(), t).toInt(),
    lerp(Color.red(a).toFloat(), Color.red(b).toFloat(), t).toInt(),
    lerp(Color.green(a).toFloat(), Color.green(b).toFloat(), t).toInt(),
    lerp(Color.blue(a).toFloat(), Color.blue(b).toFloat(), t).toInt()
)

/** Main-thread handler + a small background pool (kept at 2 threads for low-RAM devices). */
object Bg {
    val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(2)
    fun run(block: () -> Unit) { pool.execute { try { block() } catch (_: Throwable) { } } }
    fun ui(block: () -> Unit) { if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block) }
}
