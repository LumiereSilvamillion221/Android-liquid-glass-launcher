package com.liquidos.core

import android.content.Context
import android.content.res.Configuration

/** Resolved colours/opacities for the current glass theme. */
class GlassTheme(val dark: Boolean, val transparency: Int, val accent: Int) {
    val text: Int = if (dark) 0xFFFFFFFF.toInt() else 0xFF0D1626.toInt()
    val textDim: Int = text.withAlpha(0.62f)
    /** Cool-white material tint (glass LIFTS what is behind it instead of burying it in dark navy). */
    val tintColor: Int = if (dark) 0xFFDCE6FF.toInt() else 0xFFFFFFFF.toInt()
    fun fillAlpha(transparency: Int = this.transparency): Float {
        val t = transparency / 100f
        return if (dark) lerp(0.30f, 0.07f, t) else lerp(0.64f, 0.22f, t)
    }
    /** Darkening toward the bottom edge: gives the slab thickness. */
    fun shadeAlpha(transparency: Int = this.transparency): Float {
        val t = transparency / 100f
        return if (dark) lerp(0.28f, 0.09f, t) else lerp(0.09f, 0.02f, t)
    }
    val sheenScale: Float = if (dark) 1f else 1.5f
    val sheenAlpha: Float = if (dark) 0.30f else 0.60f
    val rimAlpha: Float = if (dark) 0.85f else 0.95f
    val shadowAlpha: Float = if (dark) 0.40f else 0.20f
    val track: Int = if (dark) 0x33FFFFFF else 0x33000000
}

object Themes {
    @Volatile var current: GlassTheme = GlassTheme(true, 45, 0xFF0A84FF.toInt())
    /** Incremented whenever the theme changes so cached shaders can be rebuilt. */
    @Volatile var version = 0

    fun refresh(ctx: Context): GlassTheme {
        val night = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = when (Prefs.theme) { 1 -> true; 2 -> false; else -> night }
        current = GlassTheme(dark, Prefs.glassTransparency, Prefs.accent)
        version++
        return current
    }
}
