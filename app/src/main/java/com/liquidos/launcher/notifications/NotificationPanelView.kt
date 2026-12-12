package com.liquidos.launcher.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.text.format.DateUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.liquidos.core.*
import com.liquidos.glass.*
import com.liquidos.system.Sys
import kotlin.math.abs

/** One notification card: tap to open, swipe sideways to dismiss. */
class NotifCard(ctx: Context, val sbn: StatusBarNotification, private val icon: Drawable?, private val appName: String,
                private val onOpen: (StatusBarNotification) -> Unit, private val onDismiss: (StatusBarNotification) -> Unit) : GlassLinear(ctx) {
    private var downX = 0f
    private var downY = 0f
    private var swiping = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    init {
        orientation = VERTICAL; glass.radius = 24.dp; glass.shadow = false
        setPadding(16.dpi, 12.dpi, 16.dpi, 14.dpi)
        val t = Themes.current
        val ex = sbn.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        val top = LinearLayout(ctx); top.orientation = HORIZONTAL; top.gravity = Gravity.CENTER_VERTICAL
        if (icon != null) { val iv = ImageView(ctx); iv.setImageDrawable(icon); top.addView(iv, LayoutParams(18.dpi, 18.dpi).apply { rightMargin = 8.dpi }) }
        val an = TextView(ctx); an.text = appName.uppercase(); an.setTextColor(t.textDim); an.textSize = 11.5f; an.maxLines = 1; an.letterSpacing = 0.04f
        top.addView(an, LayoutParams(0, -2, 1f))
        val tm = TextView(ctx); tm.text = if (System.currentTimeMillis() - sbn.postTime < 60_000) "now" else DateUtils.getRelativeTimeSpanString(sbn.postTime, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE); tm.setTextColor(t.textDim); tm.textSize = 11.5f
        top.addView(tm)
        addView(top)
        if (title.isNotEmpty()) { val tv = TextView(ctx); tv.text = title; tv.setTextColor(t.text); tv.textSize = 15.5f; tv.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); tv.maxLines = 1; tv.ellipsize = TextUtils.TruncateAt.END
            addView(tv, LayoutParams(-1, -2).apply { topMargin = 6.dpi }) }
        if (text.isNotEmpty()) { val tv = TextView(ctx); tv.text = text; tv.setTextColor(t.text.withAlpha(0.85f)); tv.textSize = 14.5f; tv.maxLines = 3; tv.ellipsize = TextUtils.TruncateAt.END
            addView(tv, LayoutParams(-1, -2).apply { topMargin = 2.dpi }) }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; swiping = false; return true }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downX
                if (!swiping && abs(dx) > slop && abs(dx) > abs(e.rawY - downY)) { swiping = true; parent?.requestDisallowInterceptTouchEvent(true) }
                if (swiping) { translationX = dx; alpha = (1f - abs(dx) / width * 1.2f).coerceIn(0.1f, 1f) }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (swiping) {
                    if (abs(translationX) > width * 0.33f) {
                        val dir = if (translationX > 0) 1 else -1
                        animate().translationX(dir * width.toFloat()).alpha(0f).setDuration(animMs(180)).withEndAction { onDismiss(sbn) }.start()
                    } else animate().translationX(0f).alpha(1f).setDuration(animMs(220)).setInterpolator(DecelerateInterpolator()).start()
                } else if (abs(e.rawX - downX) < slop && abs(e.rawY - downY) < slop) onOpen(sbn)
                return true
            }
            MotionEvent.ACTION_CANCEL -> { animate().translationX(0f).alpha(1f).setDuration(animMs(200)).start(); return true }
        }
        return true
    }
}

class NotificationPanelView(private val act: GlassActivity, private val host: Host) : PullOverlay(act) {
    interface Host { fun dismiss(); fun openSystemSettings(i: Intent) }

    private val frost = FrostView(act, 1.05f)
    override val usesLive: Boolean get() = true
    private val content = LinearLayout(act)
    private val list = LinearLayout(act)
    private val scroll = ScrollView(act)
    private val title = TextView(act)
    private val count = TextView(act)
    private val clear = GlassFrame(act)
    private val expanded = HashSet<String>()
    private val icons = HashMap<String, Drawable?>()
    private val names = HashMap<String, String>()
    private val listener: () -> Unit = { if (progress > 0f) rebuild() }

    init {
        addView(frost, FrameLayout.LayoutParams(-1, -1))
        content.orientation = LinearLayout.VERTICAL
        val header = LinearLayout(act); header.orientation = LinearLayout.HORIZONTAL; header.gravity = Gravity.CENTER_VERTICAL
        val tcol = LinearLayout(act); tcol.orientation = LinearLayout.VERTICAL
        title.text = "Notifications"; title.textSize = 30f; title.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        count.textSize = 14f
        tcol.addView(title); tcol.addView(count)
        header.addView(tcol, LinearLayout.LayoutParams(0, -2, 1f))
        clear.glass.radius = 20.dp; clear.glass.shadow = false
        val ct = TextView(act); ct.text = "Clear all"; ct.textSize = 14f; ct.gravity = Gravity.CENTER; ct.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        ct.tag = "clear"; clear.addView(ct, FrameLayout.LayoutParams(-1, -1)); clear.setOnClickListener { NotificationStore.clearAll() }; clear.pressFeedback()
        header.addView(clear, LinearLayout.LayoutParams(92.dpi, 40.dpi))
        content.addView(header, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14.dpi })
        list.orientation = LinearLayout.VERTICAL; list.clipChildren = false
        scroll.isVerticalScrollBarEnabled = false; scroll.overScrollMode = OVER_SCROLL_NEVER; scroll.clipChildren = false; scroll.addView(list, FrameLayout.LayoutParams(-1, -2))
        content.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(content, FrameLayout.LayoutParams(-1, -1))
        frost.setOnClickListener { host.dismiss() }
    }

    fun setInsets(top: Int, bottom: Int) { content.setPadding(20.dpi, top + 18.dpi, 20.dpi, bottom + 16.dpi) }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); NotificationStore.addListener(listener) }
    override fun onDetachedFromWindow() { NotificationStore.removeListener(listener); super.onDetachedFromWindow() }
    override fun onWillShow() { rebuild() }

    override fun applyProgress(p: Float) {
        frost.alpha = p; frost.blend = p; content.alpha = (p * 1.2f).coerceIn(0f, 1f); content.translationY = -(1f - p) * height * 0.06f
    }

    private fun appInfo(pkg: String) {
        if (pkg in names) return
        try { val pm = act.packageManager; names[pkg] = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); icons[pkg] = pm.getApplicationIcon(pkg) }
        catch (_: Throwable) { names[pkg] = pkg; icons[pkg] = null }
    }

    private fun open(s: StatusBarNotification) {
        val pi: PendingIntent? = s.notification.contentIntent
        try { pi?.send() } catch (_: Throwable) {}
        if ((s.notification.flags and Notification.FLAG_AUTO_CANCEL) != 0) NotificationStore.dismiss(s)
        host.dismiss()
    }

    fun rebuild() {
        val t = Themes.current
        title.setTextColor(t.text); count.setTextColor(t.textDim)
        (clear.getChildAt(0) as TextView).setTextColor(t.text)
        list.removeAllViews()
        val granted = NotificationStore.accessGranted(act)
        if (!granted) {
            count.text = "Access needed"; clear.visibility = GONE
            val card = GlassLinear(act); card.orientation = LinearLayout.VERTICAL; card.glass.radius = 26.dp; card.setPadding(20.dpi, 18.dpi, 20.dpi, 18.dpi)
            val h = TextView(act); h.text = "Show your notifications here"; h.setTextColor(t.text); h.textSize = 18f; h.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            val b = TextView(act); b.setTextColor(t.textDim); b.textSize = 14.5f
            b.text = "Android requires you to grant “Notification access” before an app can read notifications. Liquid OS uses it only to display, group and dismiss them on this screen; nothing leaves your device."
            val btn = GlassFrame(act); btn.glass.radius = 22.dp; btn.glass.accentFill = t.accent; btn.glass.shadow = false
            val bt = TextView(act); bt.text = "Open Notification access"; bt.setTextColor(0xFFFFFFFF.toInt()); bt.gravity = Gravity.CENTER; bt.textSize = 15f; bt.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            btn.addView(bt, FrameLayout.LayoutParams(-1, -1)); btn.setOnClickListener { host.openSystemSettings(Sys.listenerSettings()) }; btn.pressFeedback()
            card.addView(h); card.addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 6.dpi }); card.addView(btn, LinearLayout.LayoutParams(-1, 46.dpi).apply { topMargin = 14.dpi })
            list.addView(card); return
        }
        val items = NotificationStore.items
        count.text = if (items.isEmpty()) "No notifications" else "${items.size} new"
        clear.visibility = if (items.isEmpty()) GONE else VISIBLE
        if (items.isEmpty()) {
            val e = TextView(act); e.text = "You're all caught up"; e.setTextColor(t.textDim); e.textSize = 16f; e.gravity = Gravity.CENTER
            list.addView(e, LinearLayout.LayoutParams(-1, 220.dpi)); return
        }
        val groups = LinkedHashMap<String, MutableList<StatusBarNotification>>()
        for (n in items) groups.getOrPut(n.packageName) { ArrayList() }.add(n)
        for ((pkg, ns) in groups) {
            appInfo(pkg)
            val open = pkg in expanded || ns.size == 1
            val shown = if (open) ns else ns.take(1)
            for (n in shown) list.addView(NotifCard(act, n, icons[pkg], names[pkg] ?: pkg, { s -> open(s) }, { s -> NotificationStore.dismiss(s) }),
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10.dpi })
            if (ns.size > 1) {
                val pill = TextView(act); pill.setTextColor(t.textDim); pill.textSize = 12.5f; pill.gravity = Gravity.CENTER
                pill.text = if (open) "Show less" else "${ns.size - 1} more from ${names[pkg]}"
                pill.setOnClickListener { if (pkg in expanded) expanded.remove(pkg) else expanded.add(pkg); rebuild() }
                list.addView(pill, LinearLayout.LayoutParams(-1, 30.dpi).apply { bottomMargin = 10.dpi })
            }
        }
    }
}
