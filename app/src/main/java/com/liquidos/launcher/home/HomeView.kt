package com.liquidos.launcher.home

import android.Manifest
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.liquidos.launcher.LauncherActivity
import com.liquidos.controlcenter.ControlCenterOverlay
import com.liquidos.controlcenter.ControlCenterView
import com.liquidos.core.*
import com.liquidos.launcher.data.*
import com.liquidos.launcher.drawer.DrawerView
import com.liquidos.glass.*
import com.liquidos.launcher.notifications.NotificationPanelView
import com.liquidos.launcher.notifications.NotificationStore
import com.liquidos.launcher.settings.SettingsActivity
import com.liquidos.launcher.weather.Weather
import kotlin.math.abs
import kotlin.math.max

/**
 * The home screen coordinator: Today page + icon pages + dock, pull-down Control Center / notifications, pull-up drawer,
 * long-press menus, drag & drop with live reflow, folders. All gestures are interactive (finger-tracked, then spring-settled).
 */
class HomeView(private val act: LauncherActivity) : FrameLayout(act), AppIconView.Host, TodayHost {
    private val ins: Rect get() = act.insets
    private var iconPx = 0
    private var cols = 4
    private var rows = 5
    private var gridTop = 0
    private var pagerBottom = 0
    private val dockR = Rect()

    private val content = HomeContent()
    val pager = HomePager(act)
    val today = TodayPage(act, this)
    private val grids = ArrayList<IconGridView>()
    private val dockFrame = GlassFrame(act)
    private val dockGrid = IconGridView(act)
    private val dots = PageDots(act)
    private val pill = GlassFrame(act)
    private val pillText = TextView(act)

    val drawer = DrawerView(act, this) { app, v -> launchApp(app, v) }
    private val ccHost: ControlCenterView.Host = object : ControlCenterView.Host { override fun dismiss() { cc.close() } }
    val cc: ControlCenterOverlay = ControlCenterOverlay(act, ccHost)
    private val notifHost: NotificationPanelView.Host = object : NotificationPanelView.Host {
        override fun dismiss() { notif.close() }
        override fun openSystemSettings(i: Intent) { try { act.startActivity(i) } catch (_: Throwable) { toast("Couldn't open settings") } }
    }
    val notif: NotificationPanelView = NotificationPanelView(act, notifHost)
    private val menuLayer = FrameLayout(act)
    private val folderPopup = FolderPopup(act, this) { rebuildPages(false) }
    private val dragLayer = FrameLayout(act)
    private var onboarding: View? = null
    private var initialPageSet = false

    private val appsListener: () -> Unit = { reloadModel(); drawer.setApps(Apps.list) }
    private val notifListener: () -> Unit = { updatePill(); refreshBadges(); drawer.refreshBadges() }

    // ------------------------------------------------------------------ construction
    private inner class HomeContent : ViewGroup(act) {
        init { clipChildren = false }
        override fun onMeasure(w: Int, h: Int) {
            val ww = MeasureSpec.getSize(w); val hh = MeasureSpec.getSize(h); setMeasuredDimension(ww, hh)
            pager.measure(MeasureSpec.makeMeasureSpec(ww, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(max(1, pagerBottom), MeasureSpec.EXACTLY))
            dockFrame.measure(MeasureSpec.makeMeasureSpec(max(1, dockR.width()), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(max(1, dockR.height()), MeasureSpec.EXACTLY))
            dots.measure(0, 0); pill.measure(MeasureSpec.makeMeasureSpec(ww / 2, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(40.dpi, MeasureSpec.AT_MOST))
        }
        override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val w = r - l
            pager.layout(0, 0, w, pagerBottom)
            dockFrame.layout(dockR.left, dockR.top, dockR.right, dockR.bottom)
            val dy = pagerBottom + (dockR.top - pagerBottom - dots.measuredHeight) / 2
            dots.layout((w - dots.measuredWidth) / 2, dy, (w + dots.measuredWidth) / 2, dy + dots.measuredHeight)
            pill.layout(16.dpi, ins.top + 6.dpi, 16.dpi + pill.measuredWidth, ins.top + 6.dpi + pill.measuredHeight)
        }
    }

    init {
        content.addView(pager); content.addView(dockFrame); content.addView(dots); content.addView(pill)
        pager.addView(today)
        pager.onPos = { p -> dots.pos = p; dots.invalidate() }
        dockFrame.glass.refraction = true; dockFrame.glass.elevation = 2f
        dockFrame.addView(dockGrid, LayoutParams(-1, -1))
        pillText.textSize = 12.5f; pillText.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        pill.glass.radius = 15.dp; pill.glass.shadow = false; pill.glass.transparencyOverride = 55
        pill.addView(pillText, LayoutParams(-2, -2).apply { setMargins(12.dpi, 6.dpi, 12.dpi, 6.dpi) })
        pill.setOnClickListener { prepareLive(); notif.open() }; pill.visibility = GONE
        addView(content, LayoutParams(-1, -1))
        addView(drawer, LayoutParams(-1, -1)); addView(cc, LayoutParams(-1, -1)); addView(notif, LayoutParams(-1, -1))
        menuLayer.visibility = GONE; addView(menuLayer, LayoutParams(-1, -1))
        addView(folderPopup, LayoutParams(-1, -1)); addView(dragLayer, LayoutParams(-1, -1))
        dragLayer.isClickable = false
        drawer.onProgress = { applyContentTransform() }; cc.onProgress = { applyContentTransform() }; notif.onProgress = { applyContentTransform() }
        drawer.onRequestClose = { drawer.close() }
        pager.goTo(1, false)
        clipChildren = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Apps.addListener(appsListener); NotificationStore.addListener(notifListener)
        Light.onChange = { applyTilt() }
        if (Apps.list.isNotEmpty()) appsListener()
        updatePill()
    }
    /** Layered parallax: wallpaper (far) drifts the most, dock next, icons least - a depth cue between the layers. */
    private fun applyTilt() { pager.translationX = Light.dx * 5.dp; dockFrame.translationX = Light.dx * 9.dp }

    private fun prepareLive() { LiveBackdrop.capture(act) }

    override fun onDetachedFromWindow() { Light.onChange = null; Apps.removeListener(appsListener); NotificationStore.removeListener(notifListener); super.onDetachedFromWindow() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); post { applyGeometry() } }

    private fun toast(s: String) = Toast.makeText(act, s, Toast.LENGTH_SHORT).show()

    // ------------------------------------------------------------------ geometry & model sync
    fun onInsets() { applyGeometry() }

    private fun applyGeometry() {
        val w = width; val h = height
        if (w == 0 || h == 0) return
        iconPx = Prefs.iconSizeDp.dpi
        val dockH = iconPx + 30.dpi
        val dockBottom = h - ins.bottom - 12.dpi
        val dockTop = dockBottom - dockH
        dockR.set(16.dpi, dockTop, w - 16.dpi, dockBottom)
        pagerBottom = dockTop - 30.dpi
        gridTop = ins.top + 46.dpi
        val avail = pagerBottom - gridTop
        cols = max(4, (w / resources.displayMetrics.density / 90f).toInt()).coerceAtMost(8)
        val cellH = iconPx + 20.dpi + 18.dpi
        rows = max(3, avail / cellH).coerceAtMost(8)
        HomeModel.capacity = cols * rows
        today.setInsets(ins.top + 40.dpi, 16.dpi)
        drawer.setInsets(ins.top, ins.bottom); cc.setInsets(ins.top, ins.bottom); notif.setInsets(ins.top, ins.bottom)
        dockFrame.glass.radius = dockH * 0.34f; dockFrame.glass.transparencyOverride = Prefs.dockTransparency
        HomeModel.normalize()
        rebuildPages(false)
        content.requestLayout()
    }

    private fun configure(g: IconGridView, dock: Boolean) {
        g.iconPx = iconPx; g.host = this; g.draggable = true
        g.labelColorProvider = { Themes.current.text }
        if (dock) {
            g.cols = HomeModel.DOCK_MAX; g.rows = 1; g.centered = true; g.showLabels = Prefs.dockLabels
            g.fixedCellW = minOf(dockR.width() / HomeModel.DOCK_MAX.toFloat(), iconPx * 1.55f); g.fixedCellH = dockR.height().toFloat(); g.topPad = 0f
        } else {
            g.cols = cols; g.rows = rows; g.centered = false; g.showLabels = Prefs.showLabels; g.fixedCellW = 0f; g.fixedCellH = 0f; g.topPad = gridTop.toFloat()
        }
    }

    fun reloadModel() {
        val apps = Apps.list
        if (apps.isNotEmpty()) { HomeModel.ensureDefaults(act, apps); HomeModel.prune(apps.map { it.key }.toSet()) }
        HomeModel.normalize()
        rebuildPages(false)
    }

    private fun rebuildPages(animate: Boolean) {
        if (width == 0) return
        val pages = HomeModel.pages
        while (grids.size < pages.size) { val g = IconGridView(act); grids.add(g); pager.addView(g) }
        while (grids.size > pages.size) { val g = grids.removeAt(grids.size - 1); pager.removeView(g) }
        grids.forEachIndexed { i, g -> configure(g, false); g.setEntries(pages[i], animate) }
        configure(dockGrid, true); dockGrid.setEntries(HomeModel.dock, animate)
        dots.count = pager.count; dots.requestLayout()
        if (!initialPageSet && pager.count > 1) { initialPageSet = true; pager.goTo(1, false) }
        if (pager.pos > pager.count - 1) pager.goTo(pager.count - 1, false) else pager.resync()
        refreshBadges()
    }

    private fun refreshBadges() {
        val f: (String) -> Int = { id -> NotificationStore.countFor(ComponentName.unflattenFromString(id)?.packageName ?: "") }
        grids.forEach { it.badges(f) }; dockGrid.badges(f)
    }

    private fun updatePill() {
        val n = NotificationStore.count()
        val show = n > 0 && NotificationStore.accessGranted(act)
        pill.visibility = if (show) VISIBLE else GONE
        pillText.setTextColor(Themes.current.text); pillText.text = if (n == 1) "1 notification" else "$n notifications"
        content.requestLayout()
    }

    fun onPrefChanged(key: String) {
        when (key) {
            "icon_size", "icon_shape", "show_labels", "dock_labels", "dock_transparency", "wp_source" -> { if (key == "icon_shape") IconCache.clear(); applyGeometry(); drawer.applyTheme() }
            "theme", "accent", "glass_transparency" -> { grids.forEach { it.refreshLabelColors() }; dockGrid.refreshLabelColors(); today.applyTheme(); drawer.applyTheme(); updatePill(); pillText.setTextColor(Themes.current.text)
                dockFrame.glass.transparencyOverride = Prefs.dockTransparency; dots.invalidate() }
            "gesture_sens", "anim_level" -> {}
            "cc_order", "cc_hidden" -> cc.cc.refreshAll()
        }
    }

    fun onResume() {
        refreshBadges(); updatePill(); today.weather.refresh(false); maybeShowOnboarding()
        if (cc.progress > 0f) cc.cc.refreshAll()
    }

    // ------------------------------------------------------------------ overlays & back
    private fun overlayBusy() = drawer.progress > 0.01f || cc.progress > 0.01f || notif.progress > 0.01f || folderPopup.isOpen || menuLayer.visibility == VISIBLE

    private fun applyContentTransform() {
        val p = max(max(drawer.progress, cc.progress), notif.progress)
        content.alpha = 1f - (if (Backdrop.liveBlur != null) 1f else 0.95f) * p
        val s = 1f - 0.08f * p; content.scaleX = s; content.scaleY = s
        content.visibility = if (p > 0.995f) INVISIBLE else VISIBLE
        Backdrop.moved()
    }

    fun onBack(): Boolean {
        if (menuLayer.visibility == VISIBLE) { dismissMenu(); return true }
        if (folderPopup.isOpen) { folderPopup.hide(); return true }
        if (drawer.wantsOpen && drawer.progress > 0f) { drawer.close(); return true }
        if (cc.wantsOpen && cc.progress > 0f) { cc.close(); return true }
        if (notif.wantsOpen && notif.progress > 0f) { notif.close(); return true }
        if (pager.page != 1) { pager.goTo(1); return true }
        return false
    }

    fun onHomePressed() {
        dismissMenu(); if (folderPopup.isOpen) folderPopup.hide()
        if (drawer.progress > 0f) drawer.close(); if (cc.progress > 0f) cc.close(); if (notif.progress > 0f) notif.close()
        pager.goTo(1)
    }

    // ------------------------------------------------------------------ gestures
    private val touchSlop = ViewConfiguration.get(act).scaledTouchSlop
    private var gx = 0f
    private var gy = 0f
    private var lastRx = 0f
    private var gmode = 0   // 0 undecided, -1 ignored, 1 pager, 2 drawer(up), 3 control center, 4 notifications, 5 search(down)
    private var vt: VelocityTracker? = null
    private val longEmpty = Runnable { if (gmode == 0) { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); showHomeMenu(gx, gy) } }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (dragEntry != null || overlayBusy()) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { gx = e.rawX; gy = e.rawY; lastRx = e.rawX; gmode = 0; vt?.recycle(); vt = VelocityTracker.obtain(); vt!!.addMovement(e); return false }
            MotionEvent.ACTION_MOVE -> { vt?.addMovement(e); if (gmode == 0) decide(e); return gmode > 0 }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { removeCallbacks(longEmpty); if (gmode <= 0) { vt?.recycle(); vt = null } }
        }
        return false
    }

    private fun decide(e: MotionEvent) {
        val dx = e.rawX - gx; val dy = e.rawY - gy
        val sens = Prefs.gestureSensitivity / 100f
        val slop = touchSlop * (1.7f - 1.1f * sens)
        if (abs(dx) < slop && abs(dy) < slop) return
        removeCallbacks(longEmpty)
        val onToday = pager.page == 0 && pager.pos < 0.5f
        val topZone = gy < ins.top + height * 0.2f
        gmode = when {
            abs(dx) > abs(dy) * 1.15f -> 1
            dy > 0 -> if (onToday && today.canScrollVertically(-1)) -1 else if (topZone) { if (gx > width * 0.5f) 3 else 4 } else 5
            else -> if (onToday && today.canScrollVertically(1)) -1 else if (gy > height * 0.3f) 2 else -1
        }
        if (gmode <= 0) return
        when (gmode) {
            2 -> { prepareLive(); drawer.slideSign = 1f; drawer.wantsKeyboard = false; drawer.setApps(Apps.list); drawer.dragTo(0.002f) }
            5 -> { prepareLive(); drawer.slideSign = -1f; drawer.wantsKeyboard = true; drawer.setApps(Apps.list); drawer.dragTo(0.002f) }
            3 -> { prepareLive(); cc.dragTo(0.002f) }
            4 -> { prepareLive(); notif.dragTo(0.002f) }
        }
        lastRx = e.rawX
        parent?.requestDisallowInterceptTouchEvent(true)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (overlayBusy() && gmode <= 0) return super.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (vt == null) vt = VelocityTracker.obtain()
                gx = e.rawX; gy = e.rawY; lastRx = e.rawX; gmode = 0; vt!!.addMovement(e)
                postDelayed(longEmpty, 520); return true
            }
            MotionEvent.ACTION_MOVE -> {
                vt?.addMovement(e); if (gmode == 0) decide(e)
                if (gmode > 0) {
                    val sens = Prefs.gestureSensitivity / 100f
                    val travel = height * lerp(0.62f, 0.30f, sens); val dy = e.rawY - gy
                    when (gmode) {
                        1 -> { pager.dragBy(e.rawX - lastRx); lastRx = e.rawX }
                        2 -> drawer.dragTo(-dy / travel)
                        5 -> drawer.dragTo(dy / travel)
                        3 -> cc.dragTo(dy / (travel * 0.85f))
                        4 -> notif.dragTo(dy / (travel * 0.85f))
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longEmpty)
                if (gmode > 0) {
                    val sens = Prefs.gestureSensitivity / 100f
                    val travel = height * lerp(0.62f, 0.30f, sens)
                    vt?.computeCurrentVelocity(1000, 9000f)
                    val vx = vt?.xVelocity ?: 0f; val vy = vt?.yVelocity ?: 0f
                    val fast = 1100.dp
                    when (gmode) {
                        1 -> pager.release(vx)
                        2 -> if (drawer.progress > 0.35f || -vy > fast) drawer.open(-vy / travel) else drawer.close(-vy / travel)
                        5 -> if (drawer.progress > 0.35f || vy > fast) drawer.open(vy / travel) else drawer.close(vy / travel)
                        3 -> if (cc.progress > 0.35f || vy > fast) cc.open(vy / travel) else cc.close(vy / travel)
                        4 -> if (notif.progress > 0.35f || vy > fast) notif.open(vy / travel) else notif.close(vy / travel)
                    }
                }
                gmode = 0; vt?.recycle(); vt = null
                return true
            }
        }
        return true
    }

    // ------------------------------------------------------------------ TodayHost
    override fun openSearch() { prepareLive(); drawer.slideSign = 1f; drawer.wantsKeyboard = true; drawer.setApps(Apps.list); drawer.open() }
    override fun requestLocation() { act.requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 11) }
    fun onLocationResult() { today.weather.refresh(true) }

    // ------------------------------------------------------------------ AppIconView.Host
    private fun launchApp(app: AppInfo, v: View?) {
        if (!Apps.launch(app, v)) toast("Couldn't open ${app.label}")
        postDelayed({
            if (drawer.progress > 0f) { drawer.snapClosed(); applyContentTransform() }
            if (folderPopup.isOpen) folderPopup.hide()
        }, 450)
    }

    override fun onTap(v: AppIconView) {
        val e = v.entry ?: return
        if (e.folder) { val c = centerOf(v); folderPopup.show(e, c.first, c.second); return }
        Apps.get(e.id)?.let { launchApp(it, v) }
    }

    private fun centerOf(v: View): Pair<Float, Float> {
        val a = IntArray(2); val b = IntArray(2); v.getLocationOnScreen(a); getLocationOnScreen(b)
        return Pair(a[0] - b[0] + v.width / 2f, a[1] - b[1] + v.height / 2f)
    }

    override fun onMenu(v: AppIconView) {
        val e = v.entry ?: return
        val inDrawer = v.parent is GridView
        val inFolder = v.parent === folderPopup.grid
        val items = ArrayList<MenuItem>()
        if (e.folder) {
            items.add(MenuItem("Rename", Glyph.GEAR) { val c = centerOf(v); folderPopup.show(e, c.first, c.second); post { folderPopup.focusName() } })
            items.add(MenuItem("Remove folder", Glyph.CLOSE, danger = true) {
                HomeModel.detach(e.id); e.children.forEach { HomeModel.addApp(it) }; HomeModel.normalize(); HomeModel.save(); rebuildPages(true) })
        } else {
            val app = Apps.get(e.id)
            if (app != null) {
                Apps.shortcuts(app).forEach { s -> items.add(MenuItem(s.shortLabel?.toString() ?: "Shortcut", icon = Apps.shortcutIcon(s)) { Apps.startShortcut(s) }) }
                if (inDrawer && !HomeModel.isOnHome(e.id)) items.add(MenuItem("Add to Home", Glyph.PLUS) { HomeModel.addApp(e.id); rebuildPages(true); toast("Added to Home") })
                if (inFolder) items.add(MenuItem("Remove from Folder", Glyph.CLOSE) {
                    HomeModel.detach(e.id); HomeModel.addApp(e.id); HomeModel.normalize(); HomeModel.save(); folderPopup.refresh(); rebuildPages(true) })
                else if (!inDrawer) items.add(MenuItem("Remove from Home", Glyph.CLOSE) { HomeModel.detach(e.id); HomeModel.normalize(); HomeModel.save(); rebuildPages(true) })
                items.add(MenuItem("App info", Glyph.INFO) { Apps.openDetails(app) })
                if ((app.info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && app.component.packageName != act.packageName)
                    items.add(MenuItem("Uninstall", Glyph.CLOSE, danger = true) {
                        try { act.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.component.packageName))) } catch (_: Throwable) { toast("Can't uninstall this app") } })
            }
        }
        if (items.isNotEmpty()) showMenuFor(v, items)
    }

    private fun showMenuFor(anchor: View, items: List<MenuItem>) {
        val a = IntArray(2); val b = IntArray(2); anchor.getLocationOnScreen(a); getLocationOnScreen(b)
        showMenuRect(a[0] - b[0], a[1] - b[1], anchor.width, anchor.height, items)
    }

    private fun showMenuRect(ax: Int, ay: Int, aw: Int, ah: Int, items: List<MenuItem>) {
        dismissMenu()
        val m = QuickMenu(act, items) { dismissMenu() }
        val mw = 236.dpi
        m.measure(MeasureSpec.makeMeasureSpec(mw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST))
        val mh = m.measuredHeight
        val x = (ax + aw / 2 - mw / 2).coerceIn(12.dpi, max(12.dpi, width - mw - 12.dpi))
        var y = ay + ah + 4.dpi
        val below = y + mh <= height - ins.bottom - 8.dpi
        if (!below) y = max(ins.top + 8.dpi, ay - mh - 6.dpi)
        menuLayer.removeAllViews(); menuLayer.visibility = VISIBLE
        menuLayer.setOnClickListener { dismissMenu() }
        menuLayer.addView(m, LayoutParams(mw, mh).apply { leftMargin = x; topMargin = y })
        m.pivotX = (ax + aw / 2 - x).toFloat(); m.pivotY = if (below) 0f else mh.toFloat()
        m.scaleX = 0.6f; m.scaleY = 0.6f; m.alpha = 0f
        m.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(animMs(260)).setInterpolator(OvershootInterpolator(1.5f)).start()
    }

    private fun dismissMenu() { if (menuLayer.visibility == VISIBLE) { menuLayer.removeAllViews(); menuLayer.visibility = GONE; menuLayer.setOnClickListener(null); menuLayer.isClickable = false } }

    private fun showHomeMenu(x: Float, y: Float) {
        val items = listOf(
            MenuItem("Wallpaper & Style", Glyph.SUN) { act.startActivity(Intent(act, SettingsActivity::class.java)) },
            MenuItem("Control Center", Glyph.GEAR) { prepareLive(); cc.open() },
            MenuItem("Notifications", Glyph.BELL) { prepareLive(); notif.open() },
            MenuItem("Liquid Settings", Glyph.INFO) { act.startActivity(Intent(act, SettingsActivity::class.java)) })
        showMenuRect(x.toInt() - width / 2 + width / 2, y.toInt() - 10.dpi, 1, 1, items)
    }

    // ------------------------------------------------------------------ drag & drop
    private var dragEntry: Entry? = null
    private var dragSrc: IconGridView? = null
    private var dragHeld: AppIconView? = null
    private var proxy: AppIconView? = null
    private var hoverGrid: IconGridView? = null
    private var hoverFolderId: String? = null
    private var folderArmed = false
    private var edgeDir = 0
    private val folderRun = Runnable { hoverGrid?.let { g -> hoverFolderId?.let { id -> folderArmed = true; g.setHover(id); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } } }
    private val edgeRun = Runnable { flipPage(edgeDir) }

    override fun onDragStart(v: AppIconView, rawX: Float, rawY: Float) {
        val src = v.parent as? IconGridView ?: return
        if (!src.draggable) return
        val e = v.entry ?: return
        dismissMenu()
        dragEntry = e; dragSrc = src; dragHeld = v
        val p = AppIconView(act); p.draggable = false; p.labelColor = v.labelColor; p.bind(e, iconPx, v.showLabel)
        val a = IntArray(2); val b = IntArray(2); v.getLocationOnScreen(a); getLocationOnScreen(b)
        dragLayer.addView(p, LayoutParams(v.width, v.height))
        p.x = (a[0] - b[0]).toFloat(); p.y = (a[1] - b[1]).toFloat()
        p.animate().scaleX(1.16f).scaleY(1.16f).alpha(0.96f).setDuration(animMs(160)).setInterpolator(OvershootInterpolator(2f)).start()
        proxy = p
        src.pinned = v; v.visibility = INVISIBLE
        HomeModel.detach(e.id)
        rebuildPages(true)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        updateDrag(rawX, rawY)
    }

    override fun onDragMove(v: AppIconView, rawX: Float, rawY: Float) { updateDrag(rawX, rawY) }

    private fun updateDrag(rx: Float, ry: Float) {
        val p = proxy ?: return
        val me = dragEntry ?: return
        val my = IntArray(2); getLocationOnScreen(my)
        val x = rx - my[0]; val y = ry - my[1]
        p.x = x - p.width / 2f; p.y = y - p.height / 2f - 10.dp
        val dockHit = y > dockR.top - 16.dpi && y < dockR.bottom + 16.dpi
        val target: IconGridView? = if (dockHit) dockGrid else if (pager.page >= 1 && abs(pager.pos - pager.page) < 0.05f) grids.getOrNull(pager.page - 1) else null
        handleEdge(x, dockHit)
        if (hoverGrid !== target) {
            removeCallbacks(folderRun); hoverGrid?.setGap(-1); hoverGrid?.setHover(null); hoverGrid = target; hoverFolderId = null; folderArmed = false
        }
        val g = target ?: return
        val loc = IntArray(2); g.getLocationOnScreen(loc)
        val lx = rx - loc[0]; val ly = ry - loc[1] - 10.dp
        val near = g.entryNear(lx, ly, g.cellW * 0.28f)
        if (near != null && near.id != me.id && !(me.folder && near.folder) && (!near.folder || near.children.size < 12)) {
            if (hoverFolderId != near.id) { removeCallbacks(folderRun); folderArmed = false; g.setHover(null); hoverFolderId = near.id; postDelayed(folderRun, 420) }
        } else {
            removeCallbacks(folderRun); folderArmed = false; hoverFolderId = null; g.setHover(null)
            g.setGap(g.indexAt(lx, ly))
        }
    }

    private fun handleEdge(x: Float, dockHit: Boolean) {
        val edge = 34.dp
        val dir = if (dockHit) 0 else if (x < edge) -1 else if (x > width - edge) 1 else 0
        if (dir == 0) { removeCallbacks(edgeRun); edgeDir = 0; return }
        if (dir != edgeDir) { edgeDir = dir; removeCallbacks(edgeRun); postDelayed(edgeRun, 550) }
    }

    private fun flipPage(dir: Int) {
        if (dir == 0) return
        val next = pager.page + dir
        if (next < 1) return
        if (next > grids.size) { if (HomeModel.pages.last().isEmpty() && dragSrc != null && grids.size > 0) return; HomeModel.pages.add(ArrayList()); rebuildPages(false) }
        hoverGrid?.setGap(-1); hoverGrid?.setHover(null); hoverGrid = null; hoverFolderId = null; folderArmed = false
        pager.goTo(next); edgeDir = 0
    }

    override fun onDragEnd(v: AppIconView, rawX: Float, rawY: Float, cancelled: Boolean) {
        removeCallbacks(folderRun); removeCallbacks(edgeRun); edgeDir = 0
        val e = dragEntry ?: return
        val g = hoverGrid
        var placed = false; var merged = false
        if (!cancelled && g != null) {
            val loc = IntArray(2); g.getLocationOnScreen(loc)
            val lx = rawX - loc[0]; val ly = rawY - loc[1] - 10.dp
            if (folderArmed && hoverFolderId != null) {
                val tgt = g.entries.firstOrNull { it.id == hoverFolderId }
                if (tgt != null) { HomeModel.merge(tgt, e); placed = true; merged = true }
            }
            if (!placed) {
                val idx = g.indexAt(lx, ly).coerceAtMost(g.entries.size)
                if (g === dockGrid) HomeModel.insertDock(idx, e) else HomeModel.insertPage(grids.indexOf(g), idx, e)
                placed = true
            }
        }
        if (!placed) { if (dragSrc === dockGrid) HomeModel.insertDock(HomeModel.dock.size, e) else HomeModel.insertPage(max(0, grids.indexOf(dragSrc)), Int.MAX_VALUE, e) }
        hoverGrid?.setGap(-1); hoverGrid?.setHover(null); hoverGrid = null; hoverFolderId = null; folderArmed = false
        HomeModel.normalize(); HomeModel.save()
        val src = dragSrc; val held = dragHeld; val pr = proxy
        src?.pinned = null
        rebuildPages(true)
        post { try { if (held != null) (held.parent as? ViewGroup)?.removeView(held) } catch (_: Throwable) {} }
        val tv = findHomeView(e.id)
        if (pr != null) {
            if (tv != null && !merged) {
                tv.alpha = 0f
                val a = IntArray(2); val b = IntArray(2); tv.getLocationOnScreen(a); getLocationOnScreen(b)
                pr.animate().x((a[0] - b[0]).toFloat()).y((a[1] - b[1]).toFloat()).scaleX(1f).scaleY(1f).alpha(1f).setDuration(animMs(220)).setInterpolator(OvershootInterpolator(1.1f))
                    .withEndAction { dragLayer.removeView(pr); tv.alpha = 1f }.start()
            } else pr.animate().scaleX(0.3f).scaleY(0.3f).alpha(0f).setDuration(animMs(160)).withEndAction { dragLayer.removeView(pr) }.start()
        }
        dragEntry = null; dragSrc = null; dragHeld = null; proxy = null
    }

    private fun findHomeView(id: String): AppIconView? { for (g in grids) g.viewFor(id)?.let { return it }; return dockGrid.viewFor(id) }

    // ------------------------------------------------------------------ onboarding (set as default home)
    fun isDefaultHome(): Boolean = try { (act.getSystemService(Context_ROLE) as RoleManager).isRoleHeld(RoleManager.ROLE_HOME) } catch (_: Throwable) { false }

    fun requestDefaultHome() {
        try { act.startActivityForResult((act.getSystemService(Context_ROLE) as RoleManager).createRequestRoleIntent(RoleManager.ROLE_HOME), 21) }
        catch (_: Throwable) { try { act.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } catch (_: Throwable) { toast("Open Settings → Apps → Default apps → Home app") } }
    }

    fun maybeShowOnboarding() {
        if (onboarding != null || Prefs.onboardingDismissed || isDefaultHome() || width == 0) { if (isDefaultHome()) hideOnboarding(); return }
        val t = Themes.current
        val card = GlassLinear(act); card.orientation = LinearLayout.VERTICAL; card.glass.radius = 30.dp; card.setPadding(22.dpi, 20.dpi, 22.dpi, 18.dpi)
        val h = TextView(act); h.text = "Make Liquid OS your home"; h.setTextColor(t.text); h.textSize = 20f; h.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val b = TextView(act); b.text = "Set Liquid OS as your default home app so the Home button, gestures and app shortcuts all open this screen."; b.setTextColor(t.textDim); b.textSize = 14.5f
        val row = LinearLayout(act); row.orientation = LinearLayout.HORIZONTAL; row.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        val later = TextView(act); later.text = "Not now"; later.setTextColor(t.textDim); later.textSize = 15f; later.setPadding(16.dpi, 12.dpi, 16.dpi, 12.dpi)
        later.setOnClickListener { Prefs.onboardingDismissed = true; hideOnboarding() }
        val set = GlassFrame(act); set.glass.radius = 22.dp; set.glass.accentFill = t.accent; set.glass.shadow = false
        val st = TextView(act); st.text = "Set as default"; st.setTextColor(0xFFFFFFFF.toInt()); st.textSize = 15f; st.gravity = Gravity.CENTER; st.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        set.addView(st, LayoutParams(-1, -1)); set.setOnClickListener { requestDefaultHome() }; set.pressFeedback()
        row.addView(later); row.addView(set, LinearLayout.LayoutParams(150.dpi, 44.dpi))
        card.addView(h); card.addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8.dpi; bottomMargin = 14.dpi }); card.addView(row)
        val lp = LayoutParams(minOf(width - 40.dpi, 400.dpi), -2, Gravity.CENTER_HORIZONTAL or Gravity.TOP); lp.topMargin = ins.top + 96.dpi
        addView(card, indexOfChild(content) + 1, lp); onboarding = card
        card.alpha = 0f; card.translationY = -20.dp; card.animate().alpha(1f).translationY(0f).setDuration(animMs(380)).start()
    }

    fun hideOnboarding() { val c = onboarding ?: return; onboarding = null; c.animate().alpha(0f).setDuration(animMs(200)).withEndAction { removeView(c) }.start() }

    private companion object { const val Context_ROLE = android.content.Context.ROLE_SERVICE }
}
