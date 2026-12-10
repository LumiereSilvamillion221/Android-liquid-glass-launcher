package com.liquidos.launcher.home

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import com.liquidos.launcher.core.*
import com.liquidos.launcher.data.*
import com.liquidos.launcher.glass.*

/** Opened-folder card: scales out of the folder icon, editable name, launchable icons. */
class FolderPopup(private val act: GlassActivity, host: AppIconView.Host, private val onChanged: () -> Unit) : FrameLayout(act) {
    private val scrim = View(act)
    private val panel = GlassFrame(act)
    private val title = EditText(act)
    val grid = IconGridView(act)
    var folder: Entry? = null; private set
    var progress = 0f; private set
    private val spring = Spring(0f, 0.002f).apply { stiffness = 260f; damping = 24f }
    private var fromDx = 0f
    private var fromDy = 0f

    init {
        visibility = GONE; isClickable = true
        scrim.setBackgroundColor(Color.BLACK)
        addView(scrim, LayoutParams(-1, -1)); scrim.setOnClickListener { hide() }
        panel.glass.radius = 34.dp; panel.glass.transparencyOverride = 30
        title.background = null; title.gravity = Gravity.CENTER; title.textSize = 20f; title.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        title.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS; title.imeOptions = EditorInfo.IME_ACTION_DONE; title.isSingleLine = true
        title.setOnEditorActionListener { _, _, _ -> commitName(); title.clearFocus(); hideKeyboard(); true }
        panel.addView(title, LayoutParams(-1, 52.dpi))
        grid.host = host; grid.draggable = false; grid.cols = 3; grid.showLabels = true
        panel.addView(grid, LayoutParams(-1, -1).apply { topMargin = 52.dpi })
        addView(panel)
        spring.onUpdate = { p ->
            progress = p
            scrim.alpha = 0.40f * p
            panel.alpha = (p * 1.4f).coerceIn(0f, 1f)
            val s = 0.22f + 0.78f * p; panel.scaleX = s; panel.scaleY = s
            panel.translationX = fromDx * (1f - p); panel.translationY = fromDy * (1f - p)
            Backdrop.moved()
        }
        spring.onEnd = { if (progress <= 0.001f) { visibility = GONE; folder = null } }
    }

    fun show(f: Entry, anchorCx: Float, anchorCy: Float) {
        folder = f
        title.setTextColor(Themes.current.text); title.setText(f.name.ifEmpty { "Folder" })
        val n = f.children.size
        val panelW = minOf(width - 40.dpi, 360.dpi)
        val pad = 12.dpi
        val cellW = panelW / 3f
        val iconPx = (Prefs.iconSizeDp * 0.95f).dpi
        val cellH = (iconPx + 20.dpi + 14.dpi).toFloat()
        val rows = ((n + 2) / 3).coerceIn(1, 4)
        grid.iconPx = iconPx; grid.rows = rows; grid.fixedCellW = cellW; grid.fixedCellH = cellH; grid.topPad = 0f
        grid.labelColorProvider = { Themes.current.text }
        val panelH = 52.dpi + (rows * cellH).toInt() + 18.dpi
        val lp = LayoutParams(panelW, panelH, Gravity.CENTER_HORIZONTAL)
        lp.topMargin = ((height - panelH) * 0.38f).toInt()
        panel.layoutParams = lp
        grid.setEntries(f.children.map { Entry(it, false) }, false)
        val cx = width / 2f; val cy = lp.topMargin + panelH / 2f
        fromDx = anchorCx - cx; fromDy = anchorCy - cy
        panel.pivotX = panelW / 2f; panel.pivotY = panelH / 2f
        visibility = VISIBLE; spring.animateTo(1f, 0f)
    }

    fun refresh() { folder?.let { f -> if (f.children.isEmpty()) hide() else grid.setEntries(f.children.map { Entry(it, false) }, true) } }

    private fun commitName() {
        val f = folder ?: return
        val nm = title.text.toString().trim().ifEmpty { "Folder" }
        if (nm != f.name) { f.name = nm; HomeModel.save(); onChanged() }
    }
    private fun hideKeyboard() { (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0) }

    fun focusName() { title.requestFocus(); title.selectAll(); (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(title, InputMethodManager.SHOW_IMPLICIT) }

    fun hide() { if (folder == null) return; commitName(); hideKeyboard(); spring.animateTo(0f, 0f) }
    val isOpen: Boolean get() = visibility == VISIBLE && folder != null
}
