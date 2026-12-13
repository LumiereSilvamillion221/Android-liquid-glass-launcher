package com.liquidos.ccapp

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.provider.Settings
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.liquidos.controlcenter.ControlCenterActivity
import com.liquidos.core.*
import com.liquidos.glass.*
import com.liquidos.system.Sys

/** Entry screen of the standalone Liquid Control Center app: open it, add the Quick Settings tile, grant the optional permissions, tune the glass. */
class CcMainActivity : GlassActivity() {
    private lateinit var col: LinearLayout
    private val t get() = Themes.current

    override fun buildContent(root: FrameLayout) {
        val sv = ScrollView(this); sv.isVerticalScrollBarEnabled = false; sv.clipChildren = false; sv.clipToPadding = false
        col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL; col.clipChildren = false
        sv.addView(col, FrameLayout.LayoutParams(-1, -2)); root.addView(sv, FrameLayout.LayoutParams(-1, -1))
        build()
    }
    override fun onInsetsChanged() { if (::col.isInitialized) col.setPadding(18.dpi, insets.top + 18.dpi, 18.dpi, insets.bottom + 40.dpi) }
    override fun onPrefChanged(key: String) { if (key == "theme" || key == "accent") build() }
    override fun onResume() { super.onResume(); if (::col.isInitialized) build() }

    private fun text(s: String, size: Float, color: Int, font: String = "sans-serif") = TextView(this).apply { text = s; textSize = size; setTextColor(color); typeface = Typeface.create(font, Typeface.NORMAL) }
    private fun card(title: String): LinearLayout {
        col.addView(text(title.uppercase(), 12.5f, t.textDim, "sans-serif-medium").apply { letterSpacing = 0.06f; setPadding(8.dpi, 22.dpi, 0, 8.dpi) })
        val c = GlassLinear(this); c.orientation = LinearLayout.VERTICAL; c.glass.radius = 26.dp; c.glass.shadow = false; c.setPadding(0, 6.dpi, 0, 6.dpi)
        col.addView(c, LinearLayout.LayoutParams(-1, -2)); return c
    }
    private fun button(c: LinearLayout, label: String, status: String?, ok: Boolean?, go: () -> Unit) {
        val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL; r.setPadding(18.dpi, 0, 18.dpi, 0)
        val l = LinearLayout(this); l.orientation = LinearLayout.VERTICAL
        l.addView(text(label, 16f, t.text)); if (status != null) l.addView(text(status, 12.5f, if (ok == true) 0xFF30D158.toInt() else t.textDim))
        r.addView(l, LinearLayout.LayoutParams(0, -2, 1f)); r.addView(GlyphView(this, Glyph.CHEVRON, 16f, t.textDim), LinearLayout.LayoutParams(16.dpi, 16.dpi))
        r.setOnClickListener { go() }; r.pressFeedback(0.985f); c.addView(r, LinearLayout.LayoutParams(-1, 58.dpi))
    }
    private fun slider(c: LinearLayout, label: String, glyph: Glyph, get: () -> Int, set: (Int) -> Unit, live: Boolean) {
        val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(18.dpi, 10.dpi, 18.dpi, 10.dpi)
        val top = LinearLayout(this); top.addView(text(label, 16f, t.text), LinearLayout.LayoutParams(0, -2, 1f)); val v = text("${get()}%", 14f, t.textDim); top.addView(v)
        val s = GlassSlider(this, glyph, false); s.value = get() / 100f
        s.onChange = { f -> v.text = "${(f * 100).toInt()}%"; if (live) set((f * 100).toInt()) }; s.onCommit = { f -> set((f * 100).toInt()) }
        box.addView(top); box.addView(s, LinearLayout.LayoutParams(-1, 40.dpi).apply { topMargin = 8.dpi }); c.addView(box)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) { Prefs.wallpaperSource = 2; Prefs.wallpaperStamp = System.currentTimeMillis() }
        if (::col.isInitialized) build()
    }

    private fun build() {
        col.removeAllViews(); col.setPadding(18.dpi, insets.top + 18.dpi, 18.dpi, insets.bottom + 40.dpi)
        col.addView(text("Control Center", 36f, t.text, "sans-serif-light").apply { setPadding(8.dpi, 8.dpi, 0, 0) })
        col.addView(text("A Liquid Glass control panel for Android 10 that works over any launcher and any app.", 14f, t.textDim).apply { setPadding(8.dpi, 4.dpi, 8.dpi, 0) })
        var c = card("Open it")
        button(c, "Open Control Center", "Tap here, or use the shortcut / Quick Settings tile", null) { startActivity(Intent(this, ControlCenterActivity::class.java)) }
        c.addView(text("Add it to Quick Settings: swipe down twice, tap the pencil, drag “Liquid Control Center” into your tiles. Long‑press this app's icon for a shortcut.", 12.5f, t.textDim).apply { setPadding(18.dpi, 2.dpi, 18.dpi, 10.dpi) })
        c = card("Look")
        slider(c, "Glass transparency", Glyph.DISPLAY, { Prefs.glassTransparency }, { Prefs.glassTransparency = it }, true)
        slider(c, "Blur intensity", Glyph.SUN, { Prefs.blurIntensity }, { Prefs.blurIntensity = it }, false)
        val lt = Segmented(this, listOf("Full glass", "Lite (faster)")); lt.selected = if (Prefs.glassLite) 1 else 0; lt.onSelect = { i -> lt.selected = i; Prefs.glassLite = i == 1; Backdrop.moved() }
        val lb = LinearLayout(this); lb.orientation = LinearLayout.VERTICAL; lb.setPadding(18.dpi, 10.dpi, 18.dpi, 10.dpi); lb.addView(text("Glass quality", 16f, t.text)); lb.addView(lt, LinearLayout.LayoutParams(-1, 38.dpi).apply { topMargin = 8.dpi }); c.addView(lb)
        val seg = Segmented(this, listOf("Auto", "Dark", "Light")); seg.selected = Prefs.theme; seg.onSelect = { i -> seg.selected = i; Prefs.theme = i }
        val b = LinearLayout(this); b.orientation = LinearLayout.VERTICAL; b.setPadding(18.dpi, 10.dpi, 18.dpi, 10.dpi); b.addView(text("Theme", 16f, t.text)); b.addView(seg, LinearLayout.LayoutParams(-1, 38.dpi).apply { topMargin = 8.dpi }); c.addView(b)
        val dw = Prefs.wallpaperSource == 2
        button(c, "Use my wallpaper", if (dw) "In use – the panel frosts your real wallpaper" else "Needs storage permission on Android 10", dw) {
            if (checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED) { Prefs.wallpaperSource = 2; Prefs.wallpaperStamp = System.currentTimeMillis(); build() }
            else requestPermissions(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE), 41) }
        c = card("Permissions (optional)")
        val ws = Sys.canWrite(this); button(c, "Modify system settings", if (ws) "Granted" else "Needed for brightness, rotation, timeout", ws) { startActivity(Sys.writeSettingsIntent(this)) }
        val dnd = Sys.dndAccess(this); button(c, "Do Not Disturb access", if (dnd) "Granted" else "Needed to toggle Do Not Disturb", dnd) { startActivity(Sys.dndAccessIntent()) }
        c.addView(text("Controls marked ↗ open Android's own settings screen because Android 10 does not let apps change them directly.", 12f, t.textDim).apply { setPadding(18.dpi, 6.dpi, 18.dpi, 10.dpi) })
    }
}
