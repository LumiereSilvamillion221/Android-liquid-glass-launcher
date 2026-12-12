package com.liquidos.launcher.home

import android.content.Context
import android.graphics.*
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.HapticFeedbackConstants
import android.view.animation.OvershootInterpolator
import com.liquidos.core.*
import com.liquidos.launcher.data.*
import kotlin.math.hypot

/** Soft two-layer contact shadow under each icon: lifts icons off the wallpaper (cached per size/shape, shared by all icons). */
object IconShadow {
    private val cache = HashMap<String, Bitmap>()
    fun pad(size: Int) = size * 0.24f
    fun get(size: Int, shape: Int): Bitmap = cache.getOrPut("$size,$shape") {
        val pad = pad(size); val bw = (size + 2 * pad).toInt()
        val b = Bitmap.createBitmap(bw, bw, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val path = IconCache.shapePath(shape, size.toFloat())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0x59000000; p.maskFilter = BlurMaskFilter(size * 0.09f, BlurMaskFilter.Blur.NORMAL)
        c.save(); c.translate(pad, pad + size * 0.075f); c.drawPath(path, p); c.restore()
        p.color = 0x66000000; p.maskFilter = BlurMaskFilter(size * 0.025f, BlurMaskFilter.Blur.NORMAL)
        c.save(); c.translate(pad, pad + size * 0.02f); c.drawPath(path, p); c.restore()
        b
    }
}

/** One home/drawer cell: squircle icon (or glass folder with mini-icons), notification badge, label. Also drives long-press + drag. */
class AppIconView(ctx: Context) : View(ctx) {
    interface Host {
        fun onTap(v: AppIconView)
        fun onMenu(v: AppIconView)
        fun onDragStart(v: AppIconView, rawX: Float, rawY: Float)
        fun onDragMove(v: AppIconView, rawX: Float, rawY: Float)
        fun onDragEnd(v: AppIconView, rawX: Float, rawY: Float, cancelled: Boolean)
    }

    var host: Host? = null
    var entry: Entry? = null; private set
    var app: AppInfo? = null; private set
    var label = ""; private set
    var showLabel = true
    var iconPx = 0; private set
    var draggable = true
    var badge = 0
    var labelColor = 0xFFFFFFFF.toInt()
    private var bmp: Bitmap? = null
    private val minis = arrayOfNulls<Bitmap>(9)
    private var miniCount = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f.sp; textAlign = Paint.Align.CENTER }
    private val badgeP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val folderP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val folderRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f.dp }
    private var shownLabel: CharSequence = ""
    private var labelW = -1
    private var scalePulse = 1f
    private var hover = false

    private var downX = 0f
    private var downY = 0f
    private var longFired = false
    private var dragging = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private val longRun = Runnable {
        longFired = true
        parent?.requestDisallowInterceptTouchEvent(true)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        host?.onMenu(this)
    }

    fun setHover(on: Boolean) {
        if (hover == on) return
        hover = on
        animate().scaleX(if (on) 1.18f else 1f).scaleY(if (on) 1.18f else 1f).setDuration(animMs(160)).setInterpolator(OvershootInterpolator(2f)).start()
        invalidate()
    }

    fun bind(e: Entry, iconPx: Int, showLabel: Boolean) {
        entry = e; this.iconPx = iconPx; this.showLabel = showLabel
        bmp = null; miniCount = 0; labelW = -1
        if (e.folder) {
            app = null; label = e.name
            val mini = (iconPx * 0.25f).toInt().coerceAtLeast(8)
            val kids = e.children.take(9)
            miniCount = kids.size
            kids.forEachIndexed { i, k ->
                minis[i] = null
                Apps.get(k)?.let { a -> IconCache.load(a, mini) { b -> if (entry === e) { minis[i] = b; invalidate() } } }
            }
        } else {
            app = Apps.get(e.id); label = app?.label ?: ""
            app?.let { a -> IconCache.load(a, iconPx) { b -> if (entry === e) { bmp = b; invalidate() } } }
        }
        contentDescription = label
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val total = iconPx + if (showLabel) 20.dp else 0f
        val top = ((height - total) / 2f).coerceAtLeast(0f)
        val left = cx - iconPx / 2f
        val e = entry ?: return
        if (iconPx > 0) { val pd = IconShadow.pad(iconPx); c.drawBitmap(IconShadow.get(iconPx, Prefs.iconShape), left - pd, top - pd, paint) }
        if (e.folder) drawFolder(c, left, top) else bmp?.let { c.drawBitmap(it, left, top, paint) }
        if (badge > 0) {
            val r = 9.dp; val bx = left + iconPx - r * 0.4f; val by = top + r * 0.4f
            badgeP.color = 0xFFFF3B30.toInt(); c.drawCircle(bx, by, r, badgeP)
            badgeP.color = Color.WHITE; badgeP.textAlign = Paint.Align.CENTER; badgeP.textSize = 11.sp
            c.drawText(if (badge > 99) "99+" else badge.toString(), bx, by + 4.dp, badgeP)
        }
        if (showLabel && label.isNotEmpty()) {
            val avail = (width - 6.dp).toInt()
            if (labelW != avail) { shownLabel = TextUtils.ellipsize(label, TextPaint(text), avail.toFloat(), TextUtils.TruncateAt.END); labelW = avail }
            text.color = labelColor
            text.setShadowLayer(3.dp, 0f, 1.dp, if (Themes.current.dark) 0x99000000.toInt() else 0x00000000)
            c.drawText(shownLabel, 0, shownLabel.length, cx, top + iconPx + 15.dp, text)
        }
    }

    private fun TextPaint(p: Paint) = android.text.TextPaint(p)

    private fun drawFolder(c: Canvas, left: Float, top: Float) {
        val s = iconPx.toFloat()
        val path = IconCache.shapePath(Prefs.iconShape, s)
        c.save(); c.translate(left, top)
        folderP.shader = LinearGradient(0f, 0f, 0f, s, 0x59FFFFFF, 0x2EFFFFFF, Shader.TileMode.CLAMP)
        c.drawPath(path, folderP)
        folderRim.shader = LinearGradient(0f, 0f, s, s, intArrayOf(0xCCFFFFFF.toInt(), 0x33FFFFFF, 0x66FFFFFF), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, folderRim)
        val pad = s * 0.13f; val mini = s * 0.245f; val gap = (s - 2 * pad - 3 * mini) / 2f
        for (i in 0 until miniCount) {
            val b = minis[i] ?: continue
            val col = i % 3; val row = i / 3
            val x = pad + col * (mini + gap); val y = pad + row * (mini + gap)
            c.drawBitmap(b, null, RectF(x, y, x + mini, y + mini), paint)
        }
        c.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; longFired = false; dragging = false
                animate().scaleX(0.92f).scaleY(0.92f).setDuration(animMs(90)).start()
                if (draggable || host != null) postDelayed(longRun, 380)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val d = hypot(e.x - downX, e.y - downY)
                if (!longFired && d > slop) { removeCallbacks(longRun) }
                if (longFired && !dragging && draggable && d > 10.dp) { dragging = true; host?.onDragStart(this, e.rawX, e.rawY) }
                if (dragging) host?.onDragMove(this, e.rawX, e.rawY)
                return true
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longRun); release()
                if (dragging) host?.onDragEnd(this, e.rawX, e.rawY, false)
                else if (!longFired && hypot(e.x - downX, e.y - downY) <= slop * 2) { performClick(); host?.onTap(this) }
                dragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longRun); release()
                if (dragging) host?.onDragEnd(this, e.rawX, e.rawY, true)
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    private fun release() {
        val s = if (hover) 1.18f else 1f
        animate().scaleX(s).scaleY(s).setDuration(animMs(240)).setInterpolator(OvershootInterpolator(2.6f)).start()
    }
    override fun performClick(): Boolean { return super.performClick() }
    override fun onDetachedFromWindow() { removeCallbacks(longRun); super.onDetachedFromWindow() }
}
