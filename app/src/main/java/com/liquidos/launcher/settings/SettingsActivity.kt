package com.liquidos.launcher.settings

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.liquidos.controlcenter.ControlCenterActivity
import com.liquidos.glass.GlassSlider
import com.liquidos.glass.GlassSwitch
import com.liquidos.glass.Segmented
import com.liquidos.core.*
import com.liquidos.glass.*
import com.liquidos.launcher.notifications.NotificationStore
import com.liquidos.system.Sys
import com.liquidos.launcher.weather.Weather

/** Liquid OS settings: look, wallpaper, icons & dock, motion & gestures, Control Center layout, permissions. All values persist via Prefs. */
class SettingsActivity : GlassActivity() {
    private lateinit var col: LinearLayout

    override fun buildContent(root: FrameLayout) {
        val sv = ScrollView(this); sv.isVerticalScrollBarEnabled = false; sv.clipChildren = false; sv.clipToPadding = false
        col = LinearLayout(this); col.orientation = LinearLayout.VERTICAL; col.clipChildren = false
        sv.addView(col, FrameLayout.LayoutParams(-1, -2))
        root.addView(sv, FrameLayout.LayoutParams(-1, -1))
        build()
    }

    override fun onInsetsChanged() { if (::col.isInitialized) col.setPadding(18.dpi, insets.top + 18.dpi, 18.dpi, insets.bottom + 40.dpi) }
    override fun onPrefChanged(key: String) { if (key == "theme" || key == "accent") build() }
    override fun onResume() { super.onResume(); if (::col.isInitialized) build() }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private val t get() = Themes.current

    // ------------------------------------------------------------ building blocks
    private fun text(s: String, size: Float, color: Int, font: String = "sans-serif"): TextView {
        val v = TextView(this); v.text = s; v.textSize = size; v.setTextColor(color); v.typeface = Typeface.create(font, Typeface.NORMAL); return v
    }

    private fun section(title: String): LinearLayout {
        col.addView(text(title.uppercase(), 12.5f, t.textDim, "sans-serif-medium").apply { letterSpacing = 0.06f; setPadding(8.dpi, 22.dpi, 0, 8.dpi) })
        val card = GlassLinear(this); card.orientation = LinearLayout.VERTICAL; card.glass.radius = 26.dp; card.glass.shadow = false
        card.setPadding(0, 6.dpi, 0, 6.dpi)
        col.addView(card, LinearLayout.LayoutParams(-1, -2)); return card
    }

    private fun rowBox(card: LinearLayout, h: Int = 54): LinearLayout {
        val r = LinearLayout(this); r.orientation = LinearLayout.HORIZONTAL; r.gravity = Gravity.CENTER_VERTICAL; r.setPadding(18.dpi, 0, 18.dpi, 0)
        card.addView(r, LinearLayout.LayoutParams(-1, h.dpi)); return r
    }

    private fun slider(card: LinearLayout, label: String, glyph: Glyph, get: () -> Int, set: (Int) -> Unit, live: Boolean, fmt: (Int) -> String) {
        val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(18.dpi, 10.dpi, 18.dpi, 10.dpi)
        val top = LinearLayout(this); top.orientation = LinearLayout.HORIZONTAL
        top.addView(text(label, 16f, t.text), LinearLayout.LayoutParams(0, -2, 1f))
        val val_ = text(fmt(get()), 14f, t.textDim); top.addView(val_)
        val s = GlassSlider(this, glyph, false); s.value = get() / 100f
        s.onChange = { v -> val_.text = fmt((v * 100).toInt()); if (live) set((v * 100).toInt()) }
        s.onCommit = { v -> set((v * 100).toInt()) }
        box.addView(top); box.addView(s, LinearLayout.LayoutParams(-1, 40.dpi).apply { topMargin = 8.dpi })
        card.addView(box, LinearLayout.LayoutParams(-1, -2))
    }

    private fun rangeSlider(card: LinearLayout, label: String, glyph: Glyph, min: Int, max: Int, get: () -> Int, set: (Int) -> Unit, fmt: (Int) -> String) {
        slider(card, label, glyph, { ((get() - min) * 100f / (max - min)).toInt() }, { p -> set(min + p * (max - min) / 100) }, false) { p -> fmt(min + p * (max - min) / 100) }
    }

    private fun chips(card: LinearLayout, label: String, opts: List<String>, get: () -> Int, set: (Int) -> Unit) {
        val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(18.dpi, 10.dpi, 18.dpi, 10.dpi)
        box.addView(text(label, 16f, t.text))
        val seg = Segmented(this, opts); seg.selected = get(); seg.onSelect = { i -> seg.selected = i; set(i) }
        box.addView(seg, LinearLayout.LayoutParams(-1, 38.dpi).apply { topMargin = 8.dpi })
        card.addView(box, LinearLayout.LayoutParams(-1, -2))
    }

    private fun toggle(card: LinearLayout, label: String, sub: String?, get: () -> Boolean, set: (Boolean) -> Unit) {
        val r = rowBox(card, if (sub == null) 54 else 62)
        val c = LinearLayout(this); c.orientation = LinearLayout.VERTICAL
        c.addView(text(label, 16f, t.text)); if (sub != null) c.addView(text(sub, 12f, t.textDim))
        r.addView(c, LinearLayout.LayoutParams(0, -2, 1f))
        val sw = GlassSwitch(this); sw.checked = get(); sw.onToggle = { val n = !sw.checked; sw.checked = n; set(n) }
        r.addView(sw)
    }

    private fun button(card: LinearLayout, label: String, status: String?, ok: Boolean?, onClick: () -> Unit) {
        val r = rowBox(card, 56)
        val c = LinearLayout(this); c.orientation = LinearLayout.VERTICAL
        c.addView(text(label, 16f, t.text))
        if (status != null) c.addView(text(status, 12.5f, if (ok == true) 0xFF30D158.toInt() else t.textDim))
        r.addView(c, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(GlyphView(this, Glyph.CHEVRON, 16f, t.textDim), LinearLayout.LayoutParams(16.dpi, 16.dpi))
        r.setOnClickListener { onClick() }; r.pressFeedback(0.985f)
    }

    // ------------------------------------------------------------ page
    private fun build() {
        col.removeAllViews()
        col.setPadding(18.dpi, insets.top + 18.dpi, 18.dpi, insets.bottom + 40.dpi)
        col.addView(text("Liquid OS", 36f, t.text, "sans-serif-light").apply { setPadding(8.dpi, 8.dpi, 0, 0) })
        col.addView(text("Customize the glass, wallpaper, dock, gestures and Control Center.", 14f, t.textDim).apply { setPadding(8.dpi, 4.dpi, 8.dpi, 0) })

        var c = section("Appearance")
        slider(c, "Glass transparency", Glyph.DISPLAY, { Prefs.glassTransparency }, { Prefs.glassTransparency = it }, true) { "$it%" }
        slider(c, "Blur intensity", Glyph.SUN, { Prefs.blurIntensity }, { Prefs.blurIntensity = it }, false) { "$it%" }
        toggle(c, "Lite glass", "Fewer effects (no lens, live blur, prism) – faster on older phones", { Prefs.glassLite }, { Prefs.glassLite = it; Backdrop.moved() })
        chips(c, "Theme", listOf("Auto", "Dark", "Light"), { Prefs.theme }, { Prefs.theme = it })
        run {
            val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(18.dpi, 10.dpi, 18.dpi, 12.dpi)
            box.addView(text("Accent colour", 16f, t.text))
            val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
            val cols = listOf(0xFF0A84FF, 0xFF30D158, 0xFFFF9F0A, 0xFFFF375F, 0xFFBF5AF2, 0xFF64D2FF, 0xFFFFD60A).map { it.toInt() }
            for (col_ in cols) {
                val sw = object : View(this) {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG)
                    override fun onDraw(cv: Canvas) {
                        p.style = Paint.Style.FILL; p.color = col_; cv.drawCircle(width / 2f, height / 2f, width * 0.34f, p)
                        if (Prefs.accent == col_) { p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f.dp; p.color = t.text; cv.drawCircle(width / 2f, height / 2f, width * 0.45f, p) }
                    }
                }
                sw.setOnClickListener { Prefs.accent = col_; sw.invalidate() }
                row.addView(sw, LinearLayout.LayoutParams(0, 44.dpi, 1f))
            }
            box.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 6.dpi })
            c.addView(box, LinearLayout.LayoutParams(-1, -2))
        }

        c = section("Wallpaper")
        run {
            val hs = HorizontalScrollView(this); hs.isHorizontalScrollBarEnabled = false
            val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL; row.setPadding(14.dpi, 10.dpi, 14.dpi, 10.dpi)
            for (i in Wallpapers.presets.indices) {
                val bmp = Wallpapers.render(i, 72, 128)
                val v = object : View(this) {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    override fun onDraw(cv: Canvas) {
                        val r = RectF(3.dp, 3.dp, width - 3.dp, height - 3.dp)
                        val path = Path().apply { addRoundRect(r, 16.dp, 16.dp, Path.Direction.CW) }
                        cv.save(); cv.clipPath(path); cv.drawBitmap(bmp, null, r, p); cv.restore()
                        if (Prefs.wallpaperSource == 0 && Prefs.wallpaperPreset == i) { p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f.dp; p.color = t.accent; cv.drawRoundRect(r, 16.dp, 16.dp, p); p.style = Paint.Style.FILL }
                    }
                }
                v.setOnClickListener { Prefs.wallpaperPreset = i; Prefs.wallpaperSource = 0; row.invalidate(); for (k in 0 until row.childCount) row.getChildAt(k).invalidate() }
                row.addView(v, LinearLayout.LayoutParams(76.dpi, 132.dpi).apply { rightMargin = 4.dpi })
            }
            hs.addView(row); c.addView(hs, LinearLayout.LayoutParams(-1, -2))
        }
        button(c, "Choose a photo", if (Prefs.wallpaperSource == 1) "In use" else null, Prefs.wallpaperSource == 1) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 31) }
        button(c, "Use device wallpaper", if (Prefs.wallpaperSource == 2) "In use" else "Needs storage permission on Android 10", Prefs.wallpaperSource == 2) {
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) { Prefs.wallpaperSource = 2; Prefs.wallpaperStamp = System.currentTimeMillis() }
            else requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 32) }
        toggle(c, "Parallax", "Wallpaper drifts as you swipe between pages", { Prefs.parallax }, { Prefs.parallax = it })

        c = section("Icons & dock")
        rangeSlider(c, "Icon size", Glyph.DISPLAY, 44, 72, { Prefs.iconSizeDp }, { Prefs.iconSizeDp = it }) { "$it dp" }
        chips(c, "Icon shape", listOf("Squircle", "Circle", "Rounded"), { Prefs.iconShape }, { Prefs.iconShape = it })
        toggle(c, "Icon labels", null, { Prefs.showLabels }, { Prefs.showLabels = it })
        slider(c, "Dock transparency", Glyph.DISPLAY, { Prefs.dockTransparency }, { Prefs.dockTransparency = it }, true) { "$it%" }
        toggle(c, "Dock labels", null, { Prefs.dockLabels }, { Prefs.dockLabels = it })

        c = section("Motion & gestures")
        chips(c, "Animations", listOf("Off", "Reduced", "Full"), { Prefs.animLevel }, { Prefs.animLevel = it })
        toggle(c, "Motion lighting", "Highlights and layer parallax follow how you tilt the phone", { Prefs.motionLighting }, { Prefs.motionLighting = it; if (it) Light.start(this) else Light.stop() })
        slider(c, "Gesture sensitivity", Glyph.ROTATION, { Prefs.gestureSensitivity }, { Prefs.gestureSensitivity = it }, true) { "$it%" }
        c.addView(text("Swipe up: app drawer · swipe down (top right): Control Center · swipe down (top left): notifications · swipe down (elsewhere): search", 12f, t.textDim).apply { setPadding(18.dpi, 4.dpi, 18.dpi, 8.dpi) })

        c = section("Control Center layout")
        val names = mapOf("connectivity" to "Connectivity", "display" to "Display", "sound" to "Sound", "device" to "Device")
        val order = Prefs.ccOrder
        order.forEachIndexed { i, id ->
            val r = rowBox(c, 54)
            r.addView(text(names[id] ?: id, 16f, t.text), LinearLayout.LayoutParams(0, -2, 1f))
            fun arrow(s: String, enabled: Boolean, move: Int): TextView {
                val a = text(s, 20f, if (enabled) t.text else t.textDim.withAlpha(0.3f)); a.gravity = Gravity.CENTER
                if (enabled) a.setOnClickListener { val l = order.toMutableList(); val x = l.removeAt(i); l.add(i + move, x); Prefs.ccOrder = l; build() }
                return a
            }
            r.addView(arrow("↑", i > 0, -1), LinearLayout.LayoutParams(40.dpi, 40.dpi)); r.addView(arrow("↓", i < order.size - 1, 1), LinearLayout.LayoutParams(40.dpi, 40.dpi))
            val sw = GlassSwitch(this); sw.checked = id !in Prefs.ccHidden
            sw.onToggle = { val n = !sw.checked; sw.checked = n; Prefs.ccHidden = if (n) Prefs.ccHidden - id else Prefs.ccHidden + id }
            r.addView(sw, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = 10.dpi })
        }
        button(c, "Open Control Center", "Also available from Quick Settings → edit → “Liquid Control Center”", null) { startActivity(Intent(this, ControlCenterActivity::class.java)) }

        c = section("Permissions & system")
        val home = try { (getSystemService(Context.ROLE_SERVICE) as RoleManager).isRoleHeld(RoleManager.ROLE_HOME) } catch (_: Throwable) { false }
        button(c, "Default home app", if (home) "Liquid OS is your home app" else "Not set – tap to choose", home) {
            try { startActivityForResult((getSystemService(Context.ROLE_SERVICE) as RoleManager).createRequestRoleIntent(RoleManager.ROLE_HOME), 21) }
            catch (_: Throwable) { try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } catch (_: Throwable) { toast("Open Settings → Apps → Default apps") } } }
        val na = NotificationStore.accessGranted(this)
        button(c, "Notification access", if (na) "Granted – notifications appear in the panel" else "Needed to show and dismiss notifications", na) { startActivity(Sys.listenerSettings()) }
        val ws = Sys.canWrite(this)
        button(c, "Modify system settings", if (ws) "Granted – brightness, rotation, timeout work directly" else "Needed for brightness, rotation and timeout", ws) { startActivity(Sys.writeSettingsIntent(this)) }
        val dnd = Sys.dndAccess(this)
        button(c, "Do Not Disturb access", if (dnd) "Granted" else "Needed to toggle Do Not Disturb", dnd) { startActivity(Sys.dndAccessIntent()) }
        val loc = Weather.hasPermission(this)
        button(c, "Location for weather", if (loc) "Granted (coarse, last known only)" else "Needed for the weather widget", loc) { requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 33) }

        c = section("About")
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Throwable) { "?" }
        c.addView(text("Liquid OS $ver · running on ${Sys.androidVersion()}", 13f, t.textDim).apply { setPadding(18.dpi, 10.dpi, 18.dpi, 4.dpi) })
        c.addView(text("Controls marked ↗ open Android Settings because Android 10 doesn't let apps change them directly. See docs/ANDROID10_LIMITATIONS.md in the repository.", 12f, t.textDim).apply { setPadding(18.dpi, 2.dpi, 18.dpi, 10.dpi) })
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 31 && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            Bg.run { val ok = Wallpapers.store(applicationContext, uri); Bg.ui { if (ok) { Prefs.wallpaperSource = 1; Prefs.wallpaperStamp = System.currentTimeMillis(); build() } else toast("Couldn't read that image") } }
        }
        if (requestCode == 21) build()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val ok = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        if (requestCode == 32) { if (ok) { Prefs.wallpaperSource = 2; Prefs.wallpaperStamp = System.currentTimeMillis() } else toast("Permission denied – device wallpaper unavailable") }
        build()
    }
}
