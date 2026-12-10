package com.liquidos.launcher.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import com.liquidos.launcher.core.Bg
import com.liquidos.launcher.core.Prefs
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class WeatherData(val tempC: Int, val code: Int, val fetchedAt: Long) {
    val summary: String get() = when (code) {
        0 -> "Clear"; 1, 2 -> "Partly cloudy"; 3 -> "Overcast"; 45, 48 -> "Fog"
        in 51..57 -> "Drizzle"; in 61..67 -> "Rain"; in 71..77 -> "Snow"; in 80..82 -> "Showers"; in 95..99 -> "Thunderstorm"; else -> "Weather" }
    /** 0 = sun, 1 = cloud, 2 = rain */
    val iconKind: Int get() = when (code) { 0 -> 0; 1, 2, 3, 45, 48 -> 1; else -> 2 }
}

/** Weather architecture: pluggable Provider, 30-minute cache, coarse last-known location only (no continuous location updates). */
object Weather {
    interface Provider { fun fetch(lat: Double, lon: Double): WeatherData? }

    /** Open-Meteo: free, no API key. */
    class OpenMeteo : Provider {
        override fun fetch(lat: Double, lon: Double): WeatherData? = try {
            val u = URL("https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code&timezone=auto".format(java.util.Locale.US, lat, lon))
            val c = u.openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 8000
            val cur = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONObject("current")
            WeatherData(Math.round(cur.getDouble("temperature_2m")).toInt(), cur.getInt("weather_code"), System.currentTimeMillis())
        } catch (_: Throwable) { null }
    }

    var provider: Provider = OpenMeteo()
    enum class Status { OK, NO_PERMISSION, NO_LOCATION, OFFLINE }

    fun hasPermission(c: Context) = c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun cached(): WeatherData? = try {
        val j = JSONObject(Prefs.weatherCache); WeatherData(j.getInt("t"), j.getInt("c"), j.getLong("at"))
    } catch (_: Throwable) { null }

    fun refresh(c: Context, force: Boolean, cb: (WeatherData?, Status) -> Unit) {
        val cur = cached()
        if (!force && cur != null && System.currentTimeMillis() - cur.fetchedAt < 30 * 60 * 1000) { cb(cur, Status.OK); return }
        if (!hasPermission(c)) { cb(cur, Status.NO_PERMISSION); return }
        val app = c.applicationContext
        Bg.run {
            val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = try { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER) } catch (_: Throwable) { null }
            if (loc == null) { Bg.ui { cb(cur, Status.NO_LOCATION) }; return@run }
            val w = provider.fetch(loc.latitude, loc.longitude)
            if (w != null) Prefs.weatherCache = JSONObject().put("t", w.tempC).put("c", w.code).put("at", w.fetchedAt).toString()
            Bg.ui { cb(w ?: cur, if (w != null) Status.OK else Status.OFFLINE) }
        }
    }
}
