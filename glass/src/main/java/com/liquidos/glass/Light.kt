package com.liquidos.glass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.liquidos.core.Prefs
import com.liquidos.core.dp

/**
 * Tilt-driven light. Gravity relative to a slowly adapting "rest pose" moves the specular highlights and a little parallax,
 * so the glass appears to catch light as you move the phone. The sensor is only registered while a Liquid screen is resumed.
 */
object Light : SensorEventListener {
    var dx = 0f; private set
    var dy = 0f; private set
    private var bx = 0f; private var by = 0f
    private var calibrated = false
    private var q = 0
    private var sm: SensorManager? = null
    var running = false; private set
    /** Single UI listener (the home screen uses it for layer parallax). */
    var onChange: (() -> Unit)? = null

    fun start(ctx: Context) {
        if (running || !Prefs.motionLighting || Prefs.animLevel == 0) return
        val m = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val s = m.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sm = m; running = m.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() { if (running) { sm?.unregisterListener(this); running = false; calibrated = false } }

    override fun onSensorChanged(e: SensorEvent) {
        val gx = (e.values[0] / 9.81f).coerceIn(-1f, 1f); val gy = (e.values[1] / 9.81f).coerceIn(-1f, 1f)
        if (!calibrated) { bx = gx; by = gy; calibrated = true }
        bx += (gx - bx) * 0.02f; by += (gy - by) * 0.02f
        val ux = ((gx - bx) * 2.6f).coerceIn(-1f, 1f); val uy = ((gy - by) * 2.6f).coerceIn(-1f, 1f)
        dx += (ux - dx) * 0.2f; dy += (uy - dy) * 0.2f
        val nq = Math.round(dx * 10f) * 100 + Math.round(dy * 10f)
        if (nq != q) { q = nq; Backdrop.tiltX = -dx * 10.dp; Backdrop.moved(); onChange?.invoke() }
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
}
