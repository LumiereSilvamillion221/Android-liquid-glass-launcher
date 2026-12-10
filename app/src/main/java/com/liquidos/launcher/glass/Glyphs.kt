package com.liquidos.launcher.glass

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

enum class Glyph {
    WIFI, BLUETOOTH, CELLULAR, AIRPLANE, HOTSPOT, FLASHLIGHT, ROTATION, MOON, BATTERY, SAVER, LOCATION, SUN,
    VOLUME, BELL, CLOCK, INFO, GEAR, SEARCH, STORAGE, CHIP, DISPLAY, CHEVRON, EXTERNAL, LOCK, CLOSE, CLOUD, RAIN, PLUS, TIMER
}

/** Procedurally drawn icon set: no bitmap assets, resolution independent, tinted with the caller's paint colour. */
object Glyphs {
    private val q = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rf = RectF()

    private fun stroke(w: Float) { q.style = Paint.Style.STROKE; q.strokeWidth = w }
    private fun fill() { q.style = Paint.Style.FILL }

    fun draw(c: Canvas, g: Glyph, cx: Float, cy: Float, size: Float, p: Paint, level: Float = 1f) {
        val u = size / 2f
        val sw = size * 0.09f
        q.set(p); q.isAntiAlias = true; q.strokeCap = Paint.Cap.ROUND; q.strokeJoin = Paint.Join.ROUND; q.shader = null
        c.save(); c.translate(cx, cy)
        when (g) {
            Glyph.WIFI -> {
                stroke(sw); val oy = 0.55f * u
                for (r in floatArrayOf(0.95f, 0.62f, 0.3f)) { rf.set(-r * u, oy - r * u, r * u, oy + r * u); c.drawArc(rf, -135f, 90f, false, q) }
                fill(); c.drawCircle(0f, oy, sw * 0.95f, q)
            }
            Glyph.BLUETOOTH -> {
                path.reset(); path.moveTo(-.38f * u, -.4f * u); path.lineTo(.4f * u, .38f * u); path.lineTo(0f, .78f * u)
                path.lineTo(0f, -.78f * u); path.lineTo(.4f * u, -.38f * u); path.lineTo(-.38f * u, .4f * u)
                stroke(sw); c.drawPath(path, q)
            }
            Glyph.CELLULAR -> {
                fill()
                val hs = floatArrayOf(.4f, .75f, 1.1f, 1.45f)
                for (i in 0..3) { val x0 = (-.67f + i * .38f) * u; rf.set(x0, .75f * u - hs[i] * u, x0 + .2f * u, .75f * u); c.drawRoundRect(rf, .06f * u, .06f * u, q) }
            }
            Glyph.AIRPLANE -> {
                c.rotate(45f); c.scale(u * .88f, u * .88f)
                path.reset()
                val pts = floatArrayOf(0f, -1f, .12f, -.6f, .12f, -.25f, .95f, .25f, .95f, .45f, .12f, .2f, .12f, .65f, .4f, .82f, .4f, .95f,
                    0f, .85f, -.4f, .95f, -.4f, .82f, -.12f, .65f, -.12f, .2f, -.95f, .45f, -.95f, .25f, -.12f, -.25f, -.12f, -.6f)
                path.moveTo(pts[0], pts[1]); var i = 2; while (i < pts.size) { path.lineTo(pts[i], pts[i + 1]); i += 2 }; path.close()
                fill(); c.drawPath(path, q)
            }
            Glyph.HOTSPOT -> {
                fill(); c.drawCircle(0f, 0f, .17f * u, q); stroke(sw)
                for (r in floatArrayOf(.5f, .88f)) { rf.set(-r * u, -r * u, r * u, r * u); c.drawArc(rf, -40f, 80f, false, q); c.drawArc(rf, 140f, 80f, false, q) }
            }
            Glyph.FLASHLIGHT -> {
                stroke(sw)
                path.reset(); path.moveTo(-.52f * u, -.92f * u); path.lineTo(.52f * u, -.92f * u); path.lineTo(.32f * u, -.38f * u); path.lineTo(-.32f * u, -.38f * u); path.close()
                c.drawPath(path, q)
                rf.set(-.32f * u, -.38f * u, .32f * u, .95f * u); c.drawRoundRect(rf, .14f * u, .14f * u, q)
                c.drawLine(0f, -.12f * u, 0f, .22f * u, q)
            }
            Glyph.ROTATION -> {
                stroke(sw); val r = .82f * u; rf.set(-r, -r, r, r)
                c.drawArc(rf, 30f, 270f, false, q)
                val th = Math.toRadians(300.0); val ex = (r * cos(th)).toFloat(); val ey = (r * sin(th)).toFloat()
                val tx = (-sin(th)).toFloat(); val ty = cos(th).toFloat(); val nx = cos(th).toFloat(); val ny = sin(th).toFloat()
                c.drawLine(ex, ey, ex - tx * .38f * u + nx * .28f * u, ey - ty * .38f * u + ny * .28f * u, q)
                c.drawLine(ex, ey, ex - tx * .38f * u - nx * .28f * u, ey - ty * .38f * u - ny * .28f * u, q)
                fill(); rf.set(-.26f * u, -.02f * u, .26f * u, .4f * u); c.drawRoundRect(rf, .06f * u, .06f * u, q)
                stroke(sw * .8f); rf.set(-.16f * u, -.38f * u, .16f * u, .0f); c.drawArc(rf, 180f, 180f, false, q)
            }
            Glyph.MOON -> {
                val a = Path(); a.addCircle(0f, 0f, .85f * u, Path.Direction.CW)
                val b = Path(); b.addCircle(.5f * u, -.38f * u, .72f * u, Path.Direction.CW)
                a.op(b, Path.Op.DIFFERENCE); fill(); c.drawPath(a, q)
            }
            Glyph.BATTERY, Glyph.SAVER -> {
                stroke(sw); rf.set(-.92f * u, -.46f * u, .74f * u, .46f * u); c.drawRoundRect(rf, .16f * u, .16f * u, q)
                fill(); rf.set(.8f * u, -.17f * u, .97f * u, .17f * u); c.drawRoundRect(rf, .05f * u, .05f * u, q)
                if (g == Glyph.BATTERY) {
                    val lv = level.coerceIn(0.04f, 1f)
                    rf.set(-.8f * u, -.34f * u, -.8f * u + 1.4f * u * lv, .34f * u); c.drawRoundRect(rf, .09f * u, .09f * u, q)
                } else {
                    stroke(sw * .9f); c.drawLine(-.09f * u, -.24f * u, -.09f * u, .24f * u, q); c.drawLine(-.33f * u, 0f, .15f * u, 0f, q)
                }
            }
            Glyph.LOCATION -> {
                stroke(sw)
                path.reset(); path.moveTo(0f, .95f * u); path.lineTo(-.5f * u, .22f * u)
                rf.set(-.58f * u, -.88f * u, .58f * u, .28f * u); path.arcTo(rf, 150f, 240f, false); path.close()
                c.drawPath(path, q); fill(); c.drawCircle(0f, -.3f * u, .2f * u, q)
            }
            Glyph.SUN -> {
                stroke(sw); c.drawCircle(0f, 0f, .36f * u, q)
                for (i in 0..7) { val a = Math.toRadians(i * 45.0); c.drawLine((cos(a) * .6f * u).toFloat(), (sin(a) * .6f * u).toFloat(), (cos(a) * .92f * u).toFloat(), (sin(a) * .92f * u).toFloat(), q) }
            }
            Glyph.VOLUME -> {
                path.reset(); path.moveTo(-.85f * u, -.25f * u); path.lineTo(-.45f * u, -.25f * u); path.lineTo(.05f * u, -.7f * u)
                path.lineTo(.05f * u, .7f * u); path.lineTo(-.45f * u, .25f * u); path.lineTo(-.85f * u, .25f * u); path.close()
                fill(); c.drawPath(path, q); stroke(sw)
                for (r in floatArrayOf(.45f, .85f)) { rf.set(.05f * u - r * u * .35f, -r * u, .05f * u + r * u * 1.0f, r * u); c.drawArc(rf, -45f, 90f, false, q) }
            }
            Glyph.BELL -> {
                stroke(sw); path.reset(); rf.set(-.6f * u, -.82f * u, .6f * u, .38f * u)
                path.arcTo(rf, 180f, 180f, false); path.lineTo(.8f * u, .56f * u); path.lineTo(-.8f * u, .56f * u); path.close(); c.drawPath(path, q)
                rf.set(-.22f * u, .5f * u, .22f * u, .95f * u); c.drawArc(rf, 0f, 180f, false, q)
            }
            Glyph.CLOCK, Glyph.TIMER -> {
                stroke(sw); c.drawCircle(0f, 0f, .85f * u, q); c.drawLine(0f, 0f, 0f, -.5f * u, q); c.drawLine(0f, 0f, .36f * u, .22f * u, q)
            }
            Glyph.INFO -> {
                stroke(sw); c.drawCircle(0f, 0f, .85f * u, q); c.drawLine(0f, -.02f * u, 0f, .5f * u, q); fill(); c.drawCircle(0f, -.36f * u, sw * .75f, q)
            }
            Glyph.GEAR -> {
                stroke(sw); c.drawCircle(0f, 0f, .44f * u, q); stroke(sw * 1.9f)
                for (i in 0..7) { val a = Math.toRadians(i * 45.0); c.drawLine((cos(a) * .66f * u).toFloat(), (sin(a) * .66f * u).toFloat(), (cos(a) * .92f * u).toFloat(), (sin(a) * .92f * u).toFloat(), q) }
                stroke(sw); c.drawCircle(0f, 0f, .7f * u, q)
            }
            Glyph.SEARCH -> { stroke(sw); c.drawCircle(-.15f * u, -.15f * u, .55f * u, q); c.drawLine(.25f * u, .25f * u, .85f * u, .85f * u, q) }
            Glyph.STORAGE -> {
                stroke(sw); rf.set(-.9f * u, -.78f * u, .9f * u, -.06f * u); c.drawRoundRect(rf, .2f * u, .2f * u, q)
                rf.set(-.9f * u, .08f * u, .9f * u, .8f * u); c.drawRoundRect(rf, .2f * u, .2f * u, q)
                fill(); c.drawCircle(.55f * u, -.42f * u, sw * .6f, q); c.drawCircle(.55f * u, .44f * u, sw * .6f, q)
            }
            Glyph.CHIP -> {
                stroke(sw); rf.set(-.5f * u, -.5f * u, .5f * u, .5f * u); c.drawRoundRect(rf, .12f * u, .12f * u, q)
                for (i in -1..1) { val o = i * .3f * u
                    c.drawLine(o, -.5f * u, o, -.85f * u, q); c.drawLine(o, .5f * u, o, .85f * u, q)
                    c.drawLine(-.5f * u, o, -.85f * u, o, q); c.drawLine(.5f * u, o, .85f * u, o, q) }
                fill(); rf.set(-.18f * u, -.18f * u, .18f * u, .18f * u); c.drawRoundRect(rf, .05f * u, .05f * u, q)
            }
            Glyph.DISPLAY -> {
                stroke(sw); rf.set(-.92f * u, -.66f * u, .92f * u, .36f * u); c.drawRoundRect(rf, .14f * u, .14f * u, q)
                c.drawLine(0f, .36f * u, 0f, .72f * u, q); c.drawLine(-.4f * u, .78f * u, .4f * u, .78f * u, q)
            }
            Glyph.CHEVRON -> { stroke(sw * 1.1f); c.drawLine(-.3f * u, -.55f * u, .3f * u, 0f, q); c.drawLine(.3f * u, 0f, -.3f * u, .55f * u, q) }
            Glyph.EXTERNAL -> {
                stroke(sw * 1.1f); c.drawLine(-.5f * u, .5f * u, .5f * u, -.5f * u, q)
                c.drawLine(.5f * u, -.5f * u, .5f * u, .05f * u, q); c.drawLine(.5f * u, -.5f * u, -.05f * u, -.5f * u, q)
            }
            Glyph.LOCK -> {
                fill(); rf.set(-.55f * u, -.05f * u, .55f * u, .8f * u); c.drawRoundRect(rf, .14f * u, .14f * u, q)
                stroke(sw); rf.set(-.34f * u, -.82f * u, .34f * u, .0f); c.drawArc(rf, 180f, 180f, false, q)
                c.drawLine(-.34f * u, -.42f * u, -.34f * u, -.02f * u, q); c.drawLine(.34f * u, -.42f * u, .34f * u, -.02f * u, q)
            }
            Glyph.CLOSE -> { stroke(sw * 1.1f); c.drawLine(-.5f * u, -.5f * u, .5f * u, .5f * u, q); c.drawLine(.5f * u, -.5f * u, -.5f * u, .5f * u, q) }
            Glyph.PLUS -> { stroke(sw * 1.1f); c.drawLine(-.55f * u, 0f, .55f * u, 0f, q); c.drawLine(0f, -.55f * u, 0f, .55f * u, q) }
            Glyph.CLOUD -> cloud(c, u)
            Glyph.RAIN -> {
                c.translate(0f, -.22f * u); cloud(c, u * .9f); c.translate(0f, .22f * u)
                stroke(sw); for (i in -1..1) c.drawLine(i * .42f * u - .05f * u, .62f * u, i * .42f * u - .2f * u, .95f * u, q)
            }
        }
        c.restore()
    }

    private fun cloud(c: Canvas, u: Float) {
        fill()
        c.drawCircle(-.42f * u, .12f * u, .38f * u, q); c.drawCircle(.05f * u, -.18f * u, .5f * u, q); c.drawCircle(.52f * u, .14f * u, .36f * u, q)
        rf.set(-.42f * u, .1f * u, .52f * u, .5f * u); c.drawRect(rf, q)
    }
}

/** Small static glyph view. */
class GlyphView(ctx: Context, var glyph: Glyph, private val sizeDp: Float, var color: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var level = 1f
    override fun onMeasure(w: Int, h: Int) { val s = (sizeDp * resources.displayMetrics.density).toInt(); setMeasuredDimension(s, s) }
    override fun onDraw(c: Canvas) { p.color = color; Glyphs.draw(c, glyph, width / 2f, height / 2f, width * .8f, p, level) }
}
