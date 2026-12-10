package com.liquidos.launcher.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.*
import android.text.format.DateFormat
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.liquidos.launcher.core.*
import com.liquidos.launcher.glass.*
import com.liquidos.launcher.system.Sys
import com.liquidos.launcher.weather.Weather
import com.liquidos.launcher.weather.WeatherData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

interface TodayHost { fun openSearch(); fun requestLocation() }

class ClockWidget(ctx: Context) : GlassLinear(ctx) {
    private val time = TextView(ctx)
    private val date = TextView(ctx)
    private val rx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = refresh() }

    init {
        orientation = VERTICAL; glass.radius = 30.dp
        setPadding(24.dpi, 16.dpi, 24.dpi, 18.dpi)
        time.textSize = 66f; time.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL); time.includeFontPadding = false
        date.textSize = 17f; date.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        addView(time); addView(date)
        applyTheme(); refresh()
    }
    fun applyTheme() { time.setTextColor(Themes.current.text); date.setTextColor(Themes.current.textDim) }
    fun refresh() {
        val loc = Locale.getDefault(); val now = Date()
        val pat = DateFormat.getBestDateTimePattern(loc, if (DateFormat.is24HourFormat(context)) "Hm" else "hm").replace("a", "").replace("\u202f", "").trim()
        time.text = SimpleDateFormat(pat, loc).format(now)
        date.text = SimpleDateFormat(DateFormat.getBestDateTimePattern(loc, "EEEEMMMMd"), loc).format(now)
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); refresh()
        context.registerReceiver(rx, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
    }
    override fun onDetachedFromWindow() { try { context.unregisterReceiver(rx) } catch (_: Throwable) {}; super.onDetachedFromWindow() }
}

class WeatherWidget(ctx: Context, private val host: TodayHost) : GlassFrame(ctx) {
    private var data: WeatherData? = null
    private var status: Weather.Status? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        glass.radius = 26.dp; setOnClickListener { if (!Weather.hasPermission(context)) host.requestLocation() else refresh(true) }; pressFeedback(0.97f)
        data = Weather.cached()
    }
    fun refresh(force: Boolean) { Weather.refresh(context, force) { d, s -> data = d; status = s; invalidate() } }
    override fun onMeasure(w: Int, h: Int) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(92.dpi, MeasureSpec.EXACTLY)) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); refresh(false) }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val t = Themes.current; val d = data
        val g = when (d?.iconKind) { 0 -> Glyph.SUN; 2 -> Glyph.RAIN; else -> Glyph.CLOUD }
        p.color = if (d?.iconKind == 0) 0xFFFFD60A.toInt() else t.text; p.style = Paint.Style.FILL
        Glyphs.draw(c, if (d == null) Glyph.CLOUD else g, 48.dp, height / 2f, 46.dp, p)
        p.color = t.text
        if (d != null) {
            p.textSize = 42.sp; p.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            c.drawText("${d.tempC}°", 86.dp, height / 2f + 12.dp, p)
            p.textSize = 15.sp; p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); p.color = t.textDim
            p.textAlign = Paint.Align.RIGHT
            c.drawText(d.summary, width - 22.dp, height / 2f + 5.dp, p); p.textAlign = Paint.Align.LEFT
        } else {
            p.textSize = 15.sp; p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            val msg = when (status) { Weather.Status.NO_PERMISSION -> "Tap to allow location for local weather"; Weather.Status.NO_LOCATION -> "Waiting for a location fix…"
                Weather.Status.OFFLINE -> "Weather unavailable"; else -> if (!Weather.hasPermission(context)) "Tap to allow location for local weather" else "Loading weather…" }
            c.drawText(msg, 84.dp, height / 2f + 5.dp, p)
        }
    }
}

class DeviceWidget(ctx: Context) : GlassFrame(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var batt = Sys.battery(ctx)
    private var ram = Sys.memory(ctx)
    private var disk = Sys.storage()
    private val rx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { batt = Sys.battery(context); ram = Sys.memory(context); invalidate() } }
    init { glass.radius = 26.dp }
    override fun onMeasure(w: Int, h: Int) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(118.dpi, MeasureSpec.EXACTLY)) }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); batt = Sys.battery(context); ram = Sys.memory(context); disk = Sys.storage()
        context.registerReceiver(rx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }
    override fun onDetachedFromWindow() { try { context.unregisterReceiver(rx) } catch (_: Throwable) {}; super.onDetachedFromWindow() }

    private fun bar(c: Canvas, label: String, used: Long, total: Long, x: Float, y: Float, w: Float) {
        val t = Themes.current; val f = (used.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
        p.style = Paint.Style.FILL; p.color = t.textDim; p.textSize = 12.sp; p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        c.drawText(label, x, y, p)
        p.textAlign = Paint.Align.RIGHT; c.drawText("${Sys.fmtBytes(used)} / ${Sys.fmtBytes(total)}", x + w, y, p); p.textAlign = Paint.Align.LEFT
        val r = RectF(x, y + 7.dp, x + w, y + 14.dp)
        p.color = t.track; c.drawRoundRect(r, 4.dp, 4.dp, p)
        p.color = t.accent; r.right = x + w * f.coerceAtLeast(0.03f); c.drawRoundRect(r, 4.dp, 4.dp, p)
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val t = Themes.current
        p.style = Paint.Style.FILL; p.color = if (batt.level <= 15 && !batt.charging) 0xFFFF453A.toInt() else t.text
        Glyphs.draw(c, Glyph.BATTERY, 44.dp, 40.dp, 38.dp, p, batt.level / 100f)
        p.color = t.text; p.textSize = 28.sp; p.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL); p.textAlign = Paint.Align.CENTER
        c.drawText("${batt.level}%", 44.dp, 88.dp, p)
        p.textSize = 11.sp; p.color = t.textDim; p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        c.drawText(batt.status, 44.dp, 105.dp, p); p.textAlign = Paint.Align.LEFT
        val x = 96.dp; val w = width - x - 22.dp
        bar(c, "Storage", disk.second - disk.first, disk.second, x, 38.dp, w)
        bar(c, "Memory", ram.second - ram.first, ram.second, x, 82.dp, w)
    }
}

class SearchPill(ctx: Context, private val host: TodayHost) : GlassFrame(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init { glass.radius = 26.dp; glass.shadow = false; setOnClickListener { host.openSearch() }; pressFeedback(0.97f) }
    override fun onMeasure(w: Int, h: Int) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(52.dpi, MeasureSpec.EXACTLY)) }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val t = Themes.current
        p.color = t.textDim; Glyphs.draw(c, Glyph.SEARCH, 34.dp, height / 2f, 20.dp, p)
        p.style = Paint.Style.FILL; p.textSize = 16.sp; p.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        c.drawText("Search apps", 56.dp, height / 2f + 5.5f.dp, p)
    }
}

/** Swipe-right-of-first-page "Today" view: clock, weather, device status, search. */
class TodayPage(ctx: Context, host: TodayHost) : ScrollView(ctx) {
    val clock = ClockWidget(ctx)
    val weather = WeatherWidget(ctx, host)
    val device = DeviceWidget(ctx)
    val search = SearchPill(ctx, host)
    private val col = LinearLayout(ctx)

    init {
        isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; clipChildren = false; clipToPadding = false
        col.orientation = LinearLayout.VERTICAL; col.clipChildren = false
        val lp = { LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14.dpi } }
        col.addView(search, lp()); col.addView(clock, lp()); col.addView(weather, lp()); col.addView(device, lp())
        addView(col, LayoutParams(-1, -2))
    }
    fun setInsets(top: Int, bottom: Int) { col.setPadding(18.dpi, top + 16.dpi, 18.dpi, bottom + 24.dpi) }
    fun applyTheme() { clock.applyTheme(); weather.invalidate(); device.invalidate(); search.invalidate() }
}
