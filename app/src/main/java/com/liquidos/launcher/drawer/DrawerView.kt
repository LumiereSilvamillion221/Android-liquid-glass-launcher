package com.liquidos.launcher.drawer

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import com.liquidos.core.*
import com.liquidos.launcher.data.*
import com.liquidos.glass.*
import com.liquidos.launcher.home.AppIconView
import com.liquidos.launcher.notifications.NotificationStore
import kotlin.math.abs
import kotlin.math.max

/** Full-screen app drawer: frosted backdrop, glass search field, alphabetical grid. Pulls closed by dragging down from the top of the list. */
class DrawerView(private val act: GlassActivity, private val host: AppIconView.Host, private val onLaunchFirst: (AppInfo, View?) -> Unit) : PullOverlay(act) {
    private val frost = FrostView(act, 1.15f)
    private val body = FrameLayout(act)
    private val searchBox = GlassFrame(act)
    private val edit = EditText(act)
    private val grid = GridView(act)
    private val empty = android.widget.TextView(act)
    private var all: List<AppInfo> = emptyList()
    private var shown: List<AppInfo> = emptyList()
    private val entries = HashMap<String, Entry>()
    var wantsKeyboard = false
    override val usesLive: Boolean get() = true
    private var lastP = 1f
    var slideSign = 1f
    var onRequestClose: (() -> Unit)? = null
    private var topInset = 0
    private var bottomInset = 0
    private var iconPx = 0
    private var cellH = 0

    private val adapter = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(p: Int) = shown[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, cv: View?, parent: ViewGroup?): View {
            val v = (cv as? AppIconView) ?: AppIconView(act).also { it.host = host; it.draggable = false; it.layoutParams = AbsListView.LayoutParams(-1, cellH) }
            val a = shown[p]
            v.layoutParams = AbsListView.LayoutParams(-1, cellH)
            v.labelColor = Themes.current.text
            v.badge = NotificationStore.countFor(a.component.packageName)
            v.bind(entries.getOrPut(a.key) { Entry(a.key, false) }, iconPx, true)
            stagger(v, p, lastP)
            return v
        }
    }

    init {
        addView(frost, FrameLayout.LayoutParams(-1, -1))
        addView(body, FrameLayout.LayoutParams(-1, -1))
        searchBox.glass.radius = 26.dp; searchBox.glass.shadow = false
        val glyph = GlyphView(act, Glyph.SEARCH, 20f, Themes.current.textDim)
        searchBox.addView(glyph, FrameLayout.LayoutParams(20.dpi, 20.dpi, Gravity.CENTER_VERTICAL or Gravity.START).apply { leftMargin = 16.dpi })
        edit.background = null; edit.hint = "Search apps"; edit.textSize = 17f; edit.isSingleLine = true
        edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; edit.imeOptions = EditorInfo.IME_ACTION_GO
        edit.setPadding(0, 0, 16.dpi, 0)
        searchBox.addView(edit, FrameLayout.LayoutParams(-1, -1).apply { leftMargin = 46.dpi })
        edit.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { filter(s?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        edit.setOnEditorActionListener { _, _, _ -> shown.firstOrNull()?.let { onLaunchFirst(it, null) }; true }
        body.addView(searchBox, FrameLayout.LayoutParams(-1, 52.dpi).apply { leftMargin = 18.dpi; rightMargin = 18.dpi })
        grid.adapter = adapter; grid.verticalSpacing = 0; grid.horizontalSpacing = 0
        grid.isVerticalScrollBarEnabled = false; grid.overScrollMode = OVER_SCROLL_NEVER; grid.selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        grid.clipToPadding = false
        body.addView(grid, FrameLayout.LayoutParams(-1, -1))
        empty.text = "No apps found"; empty.textSize = 16f; empty.gravity = Gravity.CENTER; empty.visibility = GONE
        body.addView(empty, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        applyTheme()
    }

    fun applyTheme() {
        val t = Themes.current
        edit.setTextColor(t.text); edit.setHintTextColor(t.textDim); empty.setTextColor(t.textDim)
        adapter.notifyDataSetChanged()
    }

    fun setInsets(top: Int, bottom: Int) {
        topInset = top; bottomInset = bottom
        (searchBox.layoutParams as FrameLayout.LayoutParams).topMargin = top + 14.dpi
        layoutGrid()
    }

    private fun layoutGrid() {
        iconPx = Prefs.iconSizeDp.dpi
        cellH = iconPx + 20.dpi + 24.dpi
        val wDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
        grid.numColumns = max(4, (wDp / 92f).toInt()).coerceAtMost(8)
        grid.setPadding(10.dpi, topInset + 14.dpi + 52.dpi + 16.dpi, 10.dpi, bottomInset + 16.dpi)
        adapter.notifyDataSetChanged()
    }

    fun setApps(list: List<AppInfo>) { all = list; filter(edit.text?.toString() ?: "") }

    private fun filter(q: String) {
        val s = q.trim().lowercase()
        shown = if (s.isEmpty()) all else all.filter { it.label.lowercase().contains(s) }.sortedBy { if (it.label.lowercase().startsWith(s)) 0 else 1 }
        empty.visibility = if (shown.isEmpty()) VISIBLE else GONE
        adapter.notifyDataSetChanged()
    }

    fun refreshBadges() { adapter.notifyDataSetChanged() }

    private fun back(t: Float): Float { val c1 = 1.70158f; val c3 = c1 + 1f; val u = t - 1f; return 1f + c3 * u * u * u + c1 * u * u }
    /** Icons rise in row by row with a springy overshoot. */
    private fun stagger(v: View, idx: Int, p: Float) {
        val cols = max(1, grid.numColumns)
        val q = ((p - ((idx / cols) * 0.05f + (idx % cols) * 0.012f)) / 0.55f).coerceIn(0f, 1f); val e = back(q)
        v.translationY = (1f - e) * 46.dp * slideSign; val s = 0.78f + 0.22f * e; v.scaleX = s; v.scaleY = s; v.alpha = (q * 1.6f).coerceIn(0f, 1f)
    }

    override fun applyProgress(p: Float) {
        lastP = p
        frost.alpha = p; frost.blend = p
        searchBox.alpha = (p * 1.4f).coerceIn(0f, 1f); searchBox.translationY = (1f - p) * -22.dp * slideSign
        for (i in 0 until grid.childCount) stagger(grid.getChildAt(i), grid.firstVisiblePosition + i, p)
    }
    override fun onWillShow() { layoutGrid(); edit.setText(""); grid.setSelection(0); }
    override fun onShown() {
        if (wantsKeyboard) { edit.requestFocus(); (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT); wantsKeyboard = false }
    }
    override fun onHidden() {
        edit.clearFocus(); (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)
    }

    // pull down to close when the list is scrolled to its top
    private var dy0 = 0f
    private var dragging = false
    private var vt: VelocityTracker? = null
    private val slop = ViewConfiguration.get(act).scaledTouchSlop

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (progress < 0.99f) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { dy0 = e.rawY; dragging = false; vt?.recycle(); vt = VelocityTracker.obtain(); vt!!.addMovement(e) }
            MotionEvent.ACTION_MOVE -> {
                vt?.addMovement(e)
                val dy = e.rawY - dy0
                if (!dragging && dy > slop * 1.5f && !grid.canScrollVertically(-1)) { dragging = true; return true }
            }
        }
        return false
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        vt?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (dragging) dragTo(1f - ((e.rawY - dy0) / (height * 0.55f)).coerceIn(0f, 1f))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    vt?.computeCurrentVelocity(1000); val v = vt?.yVelocity ?: 0f
                    if (progress < 0.72f || v > 1400f) { onRequestClose?.invoke() } else open()
                }
                dragging = false; vt?.recycle(); vt = null
            }
        }
        return true
    }
}
