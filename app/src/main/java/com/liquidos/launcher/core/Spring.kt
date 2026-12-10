package com.liquidos.launcher.core

import android.view.Choreographer
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Damped spring integrator driven by Choreographer (framework has no spring API on Android 10).
 * Honours the user's animation level: 0 = snap, 1 = critically damped (no overshoot), 2 = springy.
 */
class Spring(initial: Float = 0f, private val eps: Float = 0.4f) {
    var value = initial; private set
    var velocity = 0f; private set
    var target = initial; private set
    var stiffness = 300f
    var damping = 26f
    var onUpdate: ((Float) -> Unit)? = null
    var onEnd: (() -> Unit)? = null
    val isRunning: Boolean get() = running
    private var running = false
    private var last = 0L
    private val cb = Choreographer.FrameCallback { t -> step(t) }

    fun snap(v: Float) {
        stop(); value = v; target = v; velocity = 0f; onUpdate?.invoke(v)
    }

    fun animateTo(to: Float, v0: Float = velocity) {
        target = to; velocity = v0
        if (Prefs.animLevel == 0) { snap(to); onEnd?.invoke(); return }
        if (!running) { running = true; last = 0L; Choreographer.getInstance().postFrameCallback(cb) }
    }

    fun stop() { running = false; Choreographer.getInstance().removeFrameCallback(cb) }

    private fun step(t: Long) {
        if (!running) return
        val dt = if (last == 0L) 1f / 60f else ((t - last) / 1e9f).coerceIn(0.001f, 0.032f)
        last = t
        val lvl = Prefs.animLevel
        val k = if (lvl == 1) stiffness * 1.4f else stiffness
        val c = if (lvl == 1) 2f * sqrt(k) else damping
        var rem = dt
        val h = 1f / 240f
        while (rem > 0f) {
            val s = min(h, rem)
            velocity += (-k * (value - target) - c * velocity) * s
            value += velocity * s
            rem -= s
        }
        if (abs(value - target) < eps && abs(velocity) < eps * 8f) {
            value = target; velocity = 0f; running = false
            onUpdate?.invoke(value)
            onEnd?.invoke()
        } else {
            onUpdate?.invoke(value)
            Choreographer.getInstance().postFrameCallback(cb)
        }
    }
}

/** Scales a base duration by the user's animation setting. */
fun animMs(base: Long): Long = when (Prefs.animLevel) { 0 -> 0L; 1 -> (base * 0.7f).toLong(); else -> base }
