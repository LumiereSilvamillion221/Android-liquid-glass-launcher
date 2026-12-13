package com.liquidos.core

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.CopyOnWriteArrayList

/** All user customisation, persisted in SharedPreferences. Observers are notified on every change. */
object Prefs {
    private lateinit var sp: SharedPreferences
    private val observers = CopyOnWriteArrayList<(String) -> Unit>()

    private var lowRam = false
    fun init(ctx: Context) {
        if (!::sp.isInitialized) {
            sp = ctx.applicationContext.getSharedPreferences("liquid_prefs", Context.MODE_PRIVATE)
            lowRam = try { (ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice } catch (_: Throwable) { false }
        }
    }
    fun observe(cb: (String) -> Unit) { observers.add(cb) }
    fun unobserve(cb: (String) -> Unit) { observers.remove(cb) }
    private fun fire(k: String) { observers.forEach { it(k) } }

    private fun getI(k: String, d: Int) = sp.getInt(k, d)
    private fun setI(k: String, v: Int) { if (sp.getInt(k, Int.MIN_VALUE) != v) { sp.edit().putInt(k, v).apply(); fire(k) } }
    private fun getB(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun setB(k: String, v: Boolean) { sp.edit().putBoolean(k, v).apply(); fire(k) }
    private fun getS(k: String, d: String) = sp.getString(k, d) ?: d
    private fun setS(k: String, v: String) { sp.edit().putString(k, v).apply(); fire(k) }
    private fun getL(k: String, d: Long) = sp.getLong(k, d)
    private fun setL(k: String, v: Long) { sp.edit().putLong(k, v).apply(); fire(k) }

    // --- Glass look ---
    /** 0 = frosted/opaque ... 100 = almost clear */
    var glassTransparency: Int get() = getI("glass_transparency", 45); set(v) = setI("glass_transparency", v.coerceIn(0, 100))
    /** 0..100, maps to blur radius of the cached backdrop */
    /** Fewer effects (no lens, live blur, prism) for older phones. Defaults ON for Android's low-RAM devices. */
    var glassLite: Boolean get() = getB("glass_lite", lowRam); set(v) = setB("glass_lite", v)
    var blurIntensity: Int get() = getI("blur_intensity", 60); set(v) = setI("blur_intensity", v.coerceIn(0, 100))
    var accent: Int get() = getI("accent", 0xFF0A84FF.toInt()); set(v) = setI("accent", v)
    /** 0 = auto (follow system), 1 = dark, 2 = light */
    var theme: Int get() = getI("theme", 1); set(v) = setI("theme", v)

    // --- Icons / dock ---
    var iconSizeDp: Int get() = getI("icon_size", 58); set(v) = setI("icon_size", v.coerceIn(44, 72))
    /** 0 = squircle, 1 = circle, 2 = rounded square */
    var iconShape: Int get() = getI("icon_shape", 0); set(v) = setI("icon_shape", v)
    var showLabels: Boolean get() = getB("show_labels", true); set(v) = setB("show_labels", v)
    var dockTransparency: Int get() = getI("dock_transparency", 40); set(v) = setI("dock_transparency", v.coerceIn(0, 100))
    var dockLabels: Boolean get() = getB("dock_labels", false); set(v) = setB("dock_labels", v)

    // --- Wallpaper ---
    /** 0 = built-in gradient preset, 1 = picked image, 2 = device wallpaper */
    var wallpaperSource: Int get() = getI("wp_source", 0); set(v) = setI("wp_source", v)
    var wallpaperPreset: Int get() = getI("wp_preset", 0); set(v) = setI("wp_preset", v)
    var wallpaperStamp: Long get() = getL("wp_stamp", 0L); set(v) = setL("wp_stamp", v)
    var parallax: Boolean get() = getB("parallax", true); set(v) = setB("parallax", v)
    /** Highlights + parallax react to device tilt (accelerometer is read only while a Liquid screen is visible). */
    var motionLighting: Boolean get() = getB("motion_lighting", true); set(v) = setB("motion_lighting", v)

    // --- Motion / gestures ---
    /** 0 = off, 1 = reduced, 2 = full */
    var animLevel: Int get() = getI("anim_level", 2); set(v) = setI("anim_level", v)
    /** 0..100, higher = gestures trigger sooner */
    var gestureSensitivity: Int get() = getI("gesture_sens", 50); set(v) = setI("gesture_sens", v.coerceIn(0, 100))

    // --- Control Center layout ---
    private const val DEFAULT_ORDER = "connectivity,display,sound,device"
    var ccOrder: List<String>
        get() { val l = getS("cc_order", DEFAULT_ORDER).split(',').filter { it.isNotBlank() }
            return (l + DEFAULT_ORDER.split(',').filter { it !in l }) }
        set(v) = setS("cc_order", v.joinToString(","))
    var ccHidden: Set<String>
        get() = getS("cc_hidden", "").split(',').filter { it.isNotBlank() }.toSet()
        set(v) = setS("cc_hidden", v.joinToString(","))

    // --- Home layout, onboarding, weather cache ---
    var homeLayout: String get() = getS("home_layout", ""); set(v) = setS("home_layout", v)
    var onboardingDismissed: Boolean get() = getB("onboarding_dismissed", false); set(v) = setB("onboarding_dismissed", v)
    var weatherCache: String get() = getS("weather_cache", ""); set(v) = setS("weather_cache", v)
}
