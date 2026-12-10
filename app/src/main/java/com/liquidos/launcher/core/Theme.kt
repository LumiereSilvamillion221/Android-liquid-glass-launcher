package com.liquidos.launcher.core

import android.content.Context
import android.content.res.Configuration

/** Resolved colours/opacities for the current glass theme. */
class GlassTheme(val dark: Boolean, val transparency: Int, val accent: Int) {
    val text: Int = if (dark) 0xFFFFFFFF.toInt() else 0xFF0D1626.toInt()
    val textDim: Int = text.withAlpha(0.62f)
    val tintColor: Int = if (dark) 0xFF0A1020.toInt() else 0xFFFFFFFF.toInt()
    /** Strength of the tint laid over the blurred backdrop. */
    fun tintAlpha(transparency: Int = this.transparency): Float {
        val t = transparency / 100f
        return if (dark) lerp(0.62f, 0.06f, t) else lerp(0.70f, 0.14f, t)
    }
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
