package com.liquidos.controlcenter

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.liquidos.core.*
import com.liquidos.glass.*
import com.liquidos.system.Sys
import com.liquidos.system.SystemWatcher
import com.liquidos.system.Torch

/**
 * The Liquid Control Center. Every control states how it works on Android 10:
 *  - no badge: changes the setting directly through a public API
 *  - arrow badge: Android blocks apps from toggling it, so it opens the system Settings screen / panel
 *  - lock badge: works directly once the user grants a special permission (Modify system settings / DND access)
 */
class ControlCenterView(private val act: GlassActivity, private val host: Host) : FrameLayout(act) {
    interface Host { fun dismiss() }

    private val sv = ScrollView(act)
    private val col = LinearLayout(act)
    private val refreshers = ArrayList<() -> Unit>()
    private val panels = LinkedHashMap<String, PanelCard>()
    private val watcher = SystemWatcher(act) { refreshAll() }
    private val ui = Handler(Looper.getMainLooper())
    private var builtVersion = -1
    private var lastBrightWrite = 0L
    private var battery: BatteryCard? = null
    private val emerge = ArrayList<View>()
    private var lastEmerge = 1f
    private val timeouts = intArrayOf(15000, 30000, 60000, 120000, 300000, 600000)   // must stay above init{} (build() runs there)

    init {
        sv.isVerticalScrollBarEnabled = false; sv.overScrollMode = OVER_SCROLL_NEVER; sv.clipChildren = false; sv.clipToPadding = false
        col.orientation = LinearLayout.VERTICAL; col.clipChildren = false
        col.setOnClickListener { host.dismiss() }
        sv.addView(col, LayoutParams(-1, -2))
        addView(sv, LayoutParams(-1, -1))
        Torch.init(act)
        build()
    }

    private fun back(t: Float): Float { val c1 = 1.70158f; val c3 = c1 + 1f; val u = t - 1f; return 1f + c3 * u * u * u + c1 * u * u }

    /** Tiles rise out of the glass one after another (p = overlay progress 0..1) with a slight overshoot. */
    fun setEmerge(p: Float) {
        lastEmerge = p
        for ((i, v) in emerge.withIndex()) {
            val q = ((p - i * 0.02f) / 0.64f).coerceIn(0f, 1f); val e = back(q)
            v.translationY = (1f - e) * (30 + i * 2).dp; val s = 0.84f + 0.16f * e; v.scaleX = s; v.scaleY = s; v.alpha = (q * 1.7f).coerceIn(0f, 1f)
        }
    }

    fun setInsets(top: Int, bottom: Int) { col.setPadding(18.dpi, top + 14.dpi, 18.dpi, bottom + 30.dpi) }

    fun onVisible(v: Boolean) { if (v) { watcher.start(); refreshAll() } else watcher.stop() }

    fun refreshAll() {
        if (builtVersion != Themes.version) build()
        refreshers.forEach { it() }
        panels.values.forEach { it.refresh() }
    }

    // ---------------------------------------------------------------- helpers
    private fun toast(s: String) = Toast.makeText(act, s, Toast.LENGTH_SHORT).show()

    private fun go(i: Intent, fallback: Intent? = null) {
        try { act.startActivity(i) } catch (_: Throwable) {
            try { if (fallback != null) act.startActivity(fallback) else toast("This screen isn't available on your device") }
            catch (_: Throwable) { toast("This screen isn't available on your device") }
        }
    }

    private fun needWriteSettings(): Boolean {
        if (Sys.canWrite(act)) return false
        toast("Allow “Modify system settings” for Liquid OS to use this control")
        go(Sys.writeSettingsIntent(act)); return true
    }

    private fun tile(g: Glyph, title: String, s: Support, round: Boolean = false, state: () -> Boolean = { false }, perm: (() -> Boolean)? = null,
                     long: (() -> Unit)? = null, tap: () -> Unit): ControlTile {
        val t = ControlTile(act, g, title, s, round)
        t.setOnClickListener { tap() }
        if (long != null) t.setOnLongClickListener { long(); true }
        t.pressFeedback(0.93f)
        refreshers.add { t.active = state(); t.needsPermission = perm?.invoke() ?: false; t.invalidate() }
        return t
    }

    private fun fmtTimeout(ms: Int) = when { ms < 60000 -> "${ms / 1000}s"; ms % 60000 == 0 -> "${ms / 60000} min"; else -> "${ms / 1000}s" }

    // ---------------------------------------------------------------- build
    private fun build() {
        builtVersion = Themes.version
        col.removeAllViews(); refreshers.clear(); panels.clear()
        val t = Themes.current

        // grabber
        val grab = View(act); grab.background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 4.dp; setColor(t.text.withAlpha(0.45f)) }
        col.addView(grab, LinearLayout.LayoutParams(40.dpi, 5.dpi).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = 16.dpi })

        // ---- main grid: 4 columns
        val grid = CCGrid(act, 4, 12.dp)

        // connectivity cluster (2x2)
        val cluster = GlassFrame(act); cluster.glass.radius = 30.dp; cluster.glass.elevation = 0.8f
        val inner = CCGrid(act, 2, 0f); inner.setPadding(8.dpi, 8.dpi, 8.dpi, 8.dpi)
        inner.add(tile(Glyph.AIRPLANE, "Airplane", Support.SETTINGS, true, { Sys.airplaneOn(act) }, null,
            { go(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }) { go(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS)) }, 0, 0)
        inner.add(tile(Glyph.CELLULAR, "Mobile data", Support.SETTINGS, true, { Sys.mobileDataActive(act) }, null,
            { go(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS)) }) { go(Sys.internetPanel(), Intent(Settings.ACTION_WIRELESS_SETTINGS)) }, 1, 0)
        inner.add(tile(Glyph.WIFI, "Wi‑Fi", Support.SETTINGS, true, { Sys.wifiEnabled(act) }, null,
            { go(Intent(Settings.ACTION_WIFI_SETTINGS)) }) { go(Sys.wifiPanel(), Intent(Settings.ACTION_WIFI_SETTINGS)) }, 0, 1)
        inner.add(tile(Glyph.BLUETOOTH, "Bluetooth", Support.DIRECT, true, { Sys.btEnabled() }, null,
            { go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) { toggleBluetooth() }, 1, 1)
        cluster.addView(inner, LayoutParams(-1, -1))
        grid.add(cluster, 0, 0, 2, 2)

        grid.add(tile(Glyph.ROTATION, "Rotation", Support.PERMISSION, false, { Sys.rotationLocked(act) }, { !Sys.canWrite(act) }) {
            if (!needWriteSettings()) { Sys.setRotationLocked(act, !Sys.rotationLocked(act)); refreshAll() } }, 2, 0)
        grid.add(tile(Glyph.MOON, "Do Not Disturb", Support.PERMISSION, false, { Sys.dndOn(act) }, { !Sys.dndAccess(act) }, { go(Sys.dndAccessIntent()) }) {
            if (!Sys.dndAccess(act)) { toast("Allow Do Not Disturb access for Liquid OS"); go(Sys.dndAccessIntent()) } else { Sys.setDnd(act, !Sys.dndOn(act)); refreshAll() } }, 3, 0)
        grid.add(tile(Glyph.HOTSPOT, "Hotspot", Support.SETTINGS, false, { false }, null) { go(Sys.hotspotSettings(), Sys.fallbackWireless()) }, 2, 1)
        grid.add(tile(Glyph.LOCATION, "Location", Support.SETTINGS, false, { Sys.locationOn(act) }, null) { go(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }, 3, 1)

        // brightness + volume (vertical)
        val bright = GlassSlider(act, Glyph.SUN, true)
        bright.onChange = { v ->
            val now = System.currentTimeMillis()
            if (now - lastBrightWrite > 40) { lastBrightWrite = now; Sys.setBrightness(act, (v * 255).toInt()) }
        }
        bright.onCommit = { v -> Sys.setBrightness(act, (v * 255).toInt()) }
        bright.onBlocked = { needWriteSettings() }
        refreshers.add { bright.value = Sys.brightness(act) / 255f; bright.locked = !Sys.canWrite(act); bright.invalidate() }
        grid.add(bright, 0, 2, 1, 2)

        val vol = GlassSlider(act, Glyph.VOLUME, true)
        vol.onChange = { v -> val (_, mx) = Sys.volume(act, AudioManager.STREAM_MUSIC); Sys.setVolume(act, AudioManager.STREAM_MUSIC, Math.round(v * mx)) }
        refreshers.add { val (c, m) = Sys.volume(act, AudioManager.STREAM_MUSIC); vol.value = c / m.coerceAtLeast(1).toFloat(); vol.invalidate() }
        grid.add(vol, 1, 2, 1, 2)

        val bc = BatteryCard(act); battery = bc
        bc.setOnClickListener { go(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }; bc.pressFeedback(0.96f)
        refreshers.add { val b = Sys.battery(act); bc.level = b.level; bc.charging = b.charging; bc.status = b.status + if (Sys.powerSave(act)) " · Saver on" else ""; bc.invalidate() }
        grid.add(bc, 2, 2, 2, 1)

        val torch = tile(Glyph.FLASHLIGHT, "Flashlight", Support.DIRECT, false, { Torch.on }) {
            if (!Torch.available) toast("No flashlight on this device") else if (!Torch.toggle()) toast("Couldn't change the flashlight (camera in use?)") }
        refreshers.add { torch.unavailable = !Torch.available }
        grid.add(torch, 2, 3)
        grid.add(tile(Glyph.SAVER, "Battery saver", Support.SETTINGS, false, { Sys.powerSave(act) }) { go(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }, 3, 3)

        col.addView(grid, LinearLayout.LayoutParams(-1, -2))
        val legendView = Legend(act)
        col.addView(legendView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 2.dpi })

        // ---- panels
        val hidden = Prefs.ccHidden
        for (id in Prefs.ccOrder) {
            if (id in hidden) continue
            val p = when (id) { "connectivity" -> connectivityPanel(); "display" -> displayPanel(); "sound" -> soundPanel(); "device" -> devicePanel(); else -> null } ?: continue
            panels[id] = p
            col.addView(p, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 12.dpi })
        }
        emerge.clear()
        for (i in 0 until grid.childCount) emerge.add(grid.getChildAt(i))
        emerge.add(legendView)
        emerge.addAll(panels.values)
        setEmerge(lastEmerge)
    }

    private fun toggleBluetooth() {
        if (!Sys.hasBluetooth()) { toast("This device has no Bluetooth"); return }
        if (!Sys.setBluetooth(!Sys.btEnabled())) { toast("Android didn't allow that – opening Bluetooth settings"); go(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
    }

    // ---------------------------------------------------------------- panels
    private fun connectivityPanel(): PanelCard {
        val p = PanelCard(act, Glyph.WIFI, "Connectivity") { (if (Sys.wifiEnabled(act)) "Wi‑Fi on" else "Wi‑Fi off") }
        p.addAction("Wi‑Fi", { if (Sys.wifiEnabled(act)) "On" else "Off" }, Support.SETTINGS) { go(Sys.wifiPanel(), Intent(Settings.ACTION_WIFI_SETTINGS)) }
        p.addSwitch("Bluetooth", "Toggles directly", { Sys.btEnabled() }, { false }) { toggleBluetooth() }
        p.addAction("Mobile data", { if (Sys.mobileDataActive(act)) "Active" else "Not in use" }, Support.SETTINGS) { go(Sys.internetPanel(), Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        p.addAction("Airplane mode", { if (Sys.airplaneOn(act)) "On" else "Off" }, Support.SETTINGS) { go(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        p.addAction("Hotspot & tethering", { "" }, Support.SETTINGS) { go(Sys.hotspotSettings(), Sys.fallbackWireless()) }
        p.addAction("Mobile network", { "" }, Support.SETTINGS) { go(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        p.addNote("Android 10 doesn't let apps switch Wi‑Fi, mobile data, airplane mode or the hotspot directly, so those open the system panel. Bluetooth can be toggled directly.")
        return p
    }

    private fun displayPanel(): PanelCard {
        val p = PanelCard(act, Glyph.DISPLAY, "Display") { "${Math.round(Sys.brightness(act) / 2.55f)}%" }
        p.addSlider(Glyph.SUN, "Brightness", { Sys.brightness(act) / 255f }, { !Sys.canWrite(act) }, { v -> Sys.setBrightness(act, (v * 255).toInt()) }) { needWriteSettings() }
        p.addSwitch("Auto‑brightness", "Needs “Modify system settings”", { Sys.autoBrightness(act) }, { !Sys.canWrite(act) }) {
            if (!needWriteSettings()) { Sys.setAutoBrightness(act, !Sys.autoBrightness(act)); refreshAll() } }
        p.addSwitch("Auto‑rotate", null, { !Sys.rotationLocked(act) }, { !Sys.canWrite(act) }) {
            if (!needWriteSettings()) { Sys.setRotationLocked(act, !Sys.rotationLocked(act)); refreshAll() } }
        p.addChips(timeouts.map { fmtTimeout(it) }, { timeouts.indexOfFirst { it >= Sys.timeoutMs(act) }.let { if (it < 0) timeouts.size - 1 else it } },
            { !Sys.canWrite(act) }, { i -> if (!needWriteSettings()) { Sys.setTimeout(act, timeouts[i]); refreshAll() } }) { needWriteSettings() }
        p.addNote("Screen timeout")
        p.addChips(listOf("Auto", "Dark", "Light"), { Prefs.theme }, { false }, { i -> Prefs.theme = i; Themes.refresh(act); refreshAll() }) {}
        p.addNote("Liquid OS theme. System‑wide dark mode can't be switched by apps on Android 10.")
        p.addAction("System dark mode & display", { "" }, Support.SETTINGS) { go(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
        return p
    }

    private fun soundPanel(): PanelCard {
        val p = PanelCard(act, Glyph.VOLUME, "Sound") { val (c, m) = Sys.volume(act, AudioManager.STREAM_MUSIC); "Media ${c * 100 / m.coerceAtLeast(1)}%" }
        fun stream(g: Glyph, label: String, s: Int) = p.addSlider(g, label, { val (c, m) = Sys.volume(act, s); c / m.coerceAtLeast(1).toFloat() }, { false },
            { v -> val (_, m) = Sys.volume(act, s); if (!Sys.setVolume(act, s, Math.round(v * m))) toast("Do Not Disturb is limiting this volume") }, {})
        stream(Glyph.VOLUME, "Media", AudioManager.STREAM_MUSIC)
        stream(Glyph.BELL, "Ring", AudioManager.STREAM_RING)
        stream(Glyph.BELL, "Notifications", AudioManager.STREAM_NOTIFICATION)
        stream(Glyph.CLOCK, "Alarm", AudioManager.STREAM_ALARM)
        p.addSwitch("Do Not Disturb", "Needs Do Not Disturb access", { Sys.dndOn(act) }, { !Sys.dndAccess(act) }) {
            if (!Sys.dndAccess(act)) { toast("Allow Do Not Disturb access for Liquid OS"); go(Sys.dndAccessIntent()) } else { Sys.setDnd(act, !Sys.dndOn(act)); refreshAll() } }
        p.addAction("Volume panel", { "" }, Support.SETTINGS) { go(Sys.volumePanel(), Intent(Settings.ACTION_SOUND_SETTINGS)) }
        p.addAction("Sound settings", { "" }, Support.SETTINGS) { go(Intent(Settings.ACTION_SOUND_SETTINGS)) }
        return p
    }

    private fun devicePanel(): PanelCard {
        val p = PanelCard(act, Glyph.INFO, "Device") { "${Sys.battery(act).level}% battery" }
        p.addInfo("Battery") { val b = Sys.battery(act); "${b.level}% · ${b.status}" }
        p.addInfo("Battery health") { val b = Sys.battery(act); "${b.health} · ${"%.1f".format(b.tempC)}°C" }
        p.addBar("Memory", { Sys.memory(act) }) { Sys.fmtBytes(it) }
        p.addBar("Storage", { Sys.storage() }) { Sys.fmtBytes(it) }
        p.addInfo("Device") { Sys.deviceName() }
        p.addInfo("Android") { Sys.androidVersion() }
        p.addInfo("Security patch") { Sys.securityPatch() }
        p.addInfo("Kernel") { Sys.kernel().take(22) }
        p.addAction("Battery saver", { if (Sys.powerSave(act)) "On" else "Off" }, Support.SETTINGS) { go(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
        p.addAction("Location", { if (Sys.locationOn(act)) "On" else "Off" }, Support.SETTINGS) { go(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        p.addAction("About phone", { "" }, Support.SETTINGS) { go(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS), Intent(Settings.ACTION_SETTINGS)) }
        return p
    }
}
