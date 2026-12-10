package com.liquidos.launcher.home

import android.content.Context
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import com.liquidos.launcher.core.*
import com.liquidos.launcher.data.Entry
import kotlin.math.abs
import kotlin.math.min

/**
 * Sequential icon grid used for home pages, the dock and folders. Items are an ordered list (no empty cells);
 * `gapIndex` opens a hole while an icon is being dragged over the grid, and reflow is animated with FLIP translations.
 */
class IconGridView(ctx: Context) : ViewGroup(ctx) {
    var cols = 4
    var rows = 5
    var centered = false
    var topPad = 0f
    var iconPx = 0
    var showLabels = true
    var host: AppIconView.Host? = null
    var draggable = true
    var fixedCellW = 0f           // dock/folder: explicit cell width
    var fixedCellH = 0f
    var cellW = 0f; private set
    var cellH = 0f; private set
    var gapIndex = -1
    var pinned: AppIconView? = null
    var labelColorProvider: (() -> Int) = { 0xFFFFFFFF.toInt() }
    private val views = LinkedHashMap<String, AppIconView>()
    var entries: List<Entry> = emptyList(); private set

    init { clipChildren = false; clipToPadding = false }

    fun viewFor(id: String): AppIconView? = views[id]
    fun badges(counter: (String) -> Int) { views.values.forEach { v -> val e = v.entry; if (e != null && !e.folder) { val n = counter(e.id); if (n != v.badge) { v.badge = n; v.invalidate() } } } }

    fun setEntries(list: List<Entry>, animate: Boolean) {
        entries = list
        val keep = HashSet<String>(); list.forEach { keep.add(it.id) }
        val stale = views.keys.filter { it !in keep }
        for (k in stale) { val v = views.remove(k)!!; if (v !== pinned) removeView(v) }
        for (e in list) {
            var v = views[e.id]
            if (v == null) {
                v = AppIconView(context); v.host = host; views[e.id] = v
                addView(v, LayoutParams(1, 1))
            }
            v.host = host; v.draggable = draggable; v.labelColor = labelColorProvider()
            // always rebind: folder contents / names may have changed
            v.bind(e, iconPx, showLabels)
        }
        layoutChildrenNow(animate && isLaidOut)
    }

    fun refreshLabelColors() { views.values.forEach { it.labelColor = labelColorProvider(); it.invalidate() } }

    private fun computeCells() {
        cellW = if (fixedCellW > 0) fixedCellW else width / cols.toFloat()
        cellH = if (fixedCellH > 0) fixedCellH else (height - topPad) / rows.toFloat()
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        computeCells()
        val cw = MeasureSpec.makeMeasureSpec(cellW.toInt().coerceAtLeast(1), MeasureSpec.EXACTLY)
        val ch = MeasureSpec.makeMeasureSpec(cellH.toInt().coerceAtLeast(1), MeasureSpec.EXACTLY)
        for (i in 0 until childCount) getChildAt(i).measure(cw, ch)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { computeCells(); layoutChildrenNow(false) }

    private fun slotLeft(slot: Int, count: Int): Float {
        val col = slot % cols
        val off = if (centered) (width - min(count, cols) * cellW) / 2f else 0f
        return off + col * cellW
    }
    private fun slotTop(slot: Int) = topPad + (slot / cols) * cellH

    fun slotRect(slot: Int): RectF {
        val n = entries.size + if (gapIndex >= 0) 1 else 0
        val l = slotLeft(slot, n); val t = slotTop(slot)
        return RectF(l, t, l + cellW, t + cellH)
    }

    private fun layoutChildrenNow(animate: Boolean) {
        if (width == 0) return
        computeCells()
        val n = entries.size + if (gapIndex >= 0) 1 else 0
        entries.forEachIndexed { i, e ->
            val v = views[e.id] ?: return@forEachIndexed
            val slot = if (gapIndex in 0..i) i + 1 else i
            val l = slotLeft(slot, n).toInt(); val t = slotTop(slot).toInt()
            val r = l + cellW.toInt(); val b = t + cellH.toInt()
            val moved = v.width > 0 && (v.left != l || v.top != t)
            val dx = (v.left - l).toFloat(); val dy = (v.top - t).toFloat()
            if (v.measuredWidth != cellW.toInt() || v.measuredHeight != cellH.toInt()) {
                v.measure(MeasureSpec.makeMeasureSpec(cellW.toInt(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(cellH.toInt(), MeasureSpec.EXACTLY))
            }
            v.layout(l, t, r, b)
            if (animate && moved && animMs(300) > 0) {
                v.translationX += dx; v.translationY += dy
                v.animate().translationX(0f).translationY(0f).setDuration(animMs(340)).setInterpolator(OvershootInterpolator(0.9f)).start()
            }
        }
        pinned?.let { it.layout(0, 0, 1, 1) }
    }

    fun setGap(index: Int) {
        if (gapIndex == index) return
        gapIndex = index
        layoutChildrenNow(true)
    }

    /** Insertion index for a point in this view's coordinates. */
    fun indexAt(x: Float, y: Float): Int {
        computeCells()
        val n = entries.size
        val col = (if (centered) ((x - (width - min(n + 1, cols) * cellW) / 2f) / cellW) else x / cellW).toInt().coerceIn(0, cols - 1)
        val row = ((y - topPad) / cellH).toInt().coerceIn(0, rows - 1)
        return (row * cols + col).coerceIn(0, n)
    }

    /** The entry whose icon centre is close to (x, y) - used for "drop onto icon to make a folder". */
    fun entryNear(x: Float, y: Float, radius: Float): Entry? {
        val n = entries.size + if (gapIndex >= 0) 1 else 0
        entries.forEachIndexed { i, e ->
            val slot = if (gapIndex in 0..i) i + 1 else i
            val cx = slotLeft(slot, n) + cellW / 2f
            val cy = slotTop(slot) + (cellH - (if (showLabels) 20.dp else 0f)) / 2f
            if (abs(x - cx) < radius && abs(y - cy) < radius) return e
        }
        return null
    }

    fun setHover(id: String?) { views.forEach { (k, v) -> v.setHover(k == id) } }
}
