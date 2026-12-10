package com.liquidos.launcher.system

import android.app.ActivityManager
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.*
import android.database.ContentObserver
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import android.location.LocationManager
import android.content.pm.PackageManager

/**
 * Thin, defensive wrappers over the public Android 10 APIs used by the Control Center.
 * Every setter returns false instead of throwing, so the UI can fall back to a system Settings screen.
 */
object Sys {
    // ---------- connectivity (read) ----------
    fun wifiEnabled(c: Context): Boolean = try { (c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled } catch (_: Throwable) { false }
    private val bt: BluetoothAdapter? get() = try { BluetoothAdapter.getDefaultAdapter() } catch (_: Throwable) { null }
    fun hasBluetooth() = bt != null
    fun btEnabled(): Boolean = try { bt?.isEnabled == true } catch (_: Throwable) { false }
    /** Works for third-party apps on Android 10 (BLUETOOTH_ADMIN). Deprecated/no-op from Android 13 on target 33+, so callers must fall back. */
    fun setBluetooth(on: Boolean): Boolean = try { val a = bt; if (a == null) false else if (on) a.enable() else a.disable() } catch (_: Throwable) { false }
    fun hasTelephony(c: Context) = c.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    fun mobileDataActive(c: Context): Boolean = try {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    } catch (_: Throwable) { false }
    fun airplaneOn(c: Context) = try { Settings.Global.getInt(c.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 } catch (_: Throwable) { false }
    fun locationOn(c: Context): Boolean = try { (c.getSystemService(Context.LOCATION_SERVICE) as LocationManager).isLocationEnabled } catch (_: Throwable) { false }
    fun powerSave(c: Context): Boolean = try { (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode } catch (_: Throwable) { false }

    // ---------- WRITE_SETTINGS-gated ----------
    fun canWrite(c: Context) = try { Settings.System.canWrite(c) } catch (_: Throwable) { false }
    fun writeSettingsIntent(c: Context) = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.packageName))
    fun brightness(c: Context) = try { Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) } catch (_: Throwable) { 128 }
    fun setBrightness(c: Context, v: Int): Boolean = try {
        if (!canWrite(c)) false else {
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v.coerceIn(1, 255)); true }
    } catch (_: Throwable) { false }
    fun autoBrightness(c: Context) = try { Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC } catch (_: Throwable) { false }
    fun setAutoBrightness(c: Context, on: Boolean): Boolean = try {
        if (!canWrite(c)) false else { Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL); true }
    } catch (_: Throwable) { false }
    fun rotationLocked(c: Context) = try { Settings.System.getInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0 } catch (_: Throwable) { false }
    fun setRotationLocked(c: Context, locked: Boolean): Boolean = try {
        if (!canWrite(c)) false else { Settings.System.putInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (locked) 0 else 1); true }
    } catch (_: Throwable) { false }
    fun timeoutMs(c: Context) = try { Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 30000) } catch (_: Throwable) { 30000 }
    fun setTimeout(c: Context, ms: Int): Boolean = try {
        if (!canWrite(c)) false else { Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms); true }
    } catch (_: Throwable) { false }

    // ---------- audio ----------
    private fun am(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    fun volume(c: Context, stream: Int): Pair<Int, Int> = try { val a = am(c); Pair(a.getStreamVolume(stream), a.getStreamMaxVolume(stream)) } catch (_: Throwable) { Pair(0, 1) }
    /** Ring/notification streams can throw SecurityException while Do Not Disturb policy blocks them; media/alarm are always allowed. */
    fun setVolume(c: Context, stream: Int, v: Int): Boolean = try { am(c).setStreamVolume(stream, v, 0); true } catch (_: Throwable) { false }

    // ---------- Do Not Disturb ----------
    private fun nm(c: Context) = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    fun dndAccess(c: Context) = try { nm(c).isNotificationPolicyAccessGranted } catch (_: Throwable) { false }
    fun dndOn(c: Context) = try { nm(c).currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN } } catch (_: Throwable) { false }
    fun setDnd(c: Context, on: Boolean): Boolean = try {
        if (!dndAccess(c)) false else { nm(c).setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL); true }
    } catch (_: Throwable) { false }

    // ---------- device ----------
    class BatteryInfo(val level: Int, val charging: Boolean, val plugged: Boolean, val tempC: Float, val health: String, val status: String)
    fun battery(c: Context): BatteryInfo {
        val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val st = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        val plug = (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val health = when (i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"; BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheated"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"; BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"; else -> "Unknown" }
        val status = when (st) { BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"; BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "On battery"; else -> if (plug) "Plugged in" else "On battery" }
        return BatteryInfo(if (lvl < 0) 0 else lvl * 100 / scale, charging, plug, temp, health, status)
    }
    /** (available, total) bytes of RAM. */
    fun memory(c: Context): Pair<Long, Long> = try {
        val mi = ActivityManager.MemoryInfo(); (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi); Pair(mi.availMem, mi.totalMem)
    } catch (_: Throwable) { Pair(0L, 1L) }
    /** (free, total) bytes of internal storage. */
    fun storage(): Pair<Long, Long> = try { val s = StatFs(Environment.getDataDirectory().path); Pair(s.availableBytes, s.totalBytes) } catch (_: Throwable) { Pair(0L, 1L) }
    fun deviceName() = (Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL)
    fun androidVersion() = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
    fun securityPatch() = Build.VERSION.SECURITY_PATCH ?: "-"
    fun kernel(): String = System.getProperty("os.version") ?: "-"
    fun fmtBytes(b: Long): String = if (b >= 1L shl 30) String.format("%.1f GB", b / 1073741824.0) else String.format("%d MB", b shr 20)

    // ---------- Settings intents (the honest path for restricted controls) ----------
    /** Android 10 slide-up panels (Settings.Panel, new in API 29) keep the user in context. */
    fun wifiPanel() = Intent(Settings.Panel.ACTION_WIFI)
    fun internetPanel() = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
    fun volumePanel() = Intent(Settings.Panel.ACTION_VOLUME)
    fun hotspotSettings() = Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")
    fun fallbackWireless() = Intent(Settings.ACTION_WIRELESS_SETTINGS)
    fun dndAccessIntent() = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    fun listenerSettings() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
}

/** Flashlight via CameraManager.setTorchMode: public API, needs no camera permission. */
object Torch {
    private var cm: CameraManager? = null
    private var id: String? = null
    var on = false; private set
    val available: Boolean get() = id != null
    private var listener: (() -> Unit)? = null
    private var registered = false
    private val cb = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == id) { on = enabled; listener?.invoke() } }
    }

    fun init(c: Context) {
        if (cm != null) return
        try {
            val m = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm = m
            id = m.cameraIdList.firstOrNull {
                val ch = m.getCameraCharacteristics(it)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true && ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
        } catch (_: Throwable) { id = null }
    }
    fun start(l: () -> Unit) { listener = l; if (!registered && cm != null) { try { cm!!.registerTorchCallback(cb, Handler(Looper.getMainLooper())); registered = true } catch (_: Throwable) {} } }
    fun stop() { listener = null; if (registered) { try { cm?.unregisterTorchCallback(cb) } catch (_: Throwable) {}; registered = false } }
    fun toggle(): Boolean { val cam = id ?: return false; return try { cm?.setTorchMode(cam, !on); true } catch (_: Throwable) { false } }
}

/** Listens to system state changes ONLY while the Control Center is visible (battery friendly). */
class SystemWatcher(private val c: Context, private val onChange: () -> Unit) {
    private val h = Handler(Looper.getMainLooper())
    private val fire = Runnable { onChange() }
    private fun poke() { h.removeCallbacks(fire); h.postDelayed(fire, 60) }
    private val receiver = object : BroadcastReceiver() { override fun onReceive(ctx: Context?, i: Intent?) = poke() }
    private val obs = object : ContentObserver(h) { override fun onChange(selfChange: Boolean) = poke() }
    private val netCb = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) = poke(); override fun onLost(n: Network) = poke()
        override fun onCapabilitiesChanged(n: Network, nc: NetworkCapabilities) = poke()
    }
    private var running = false

    fun start() {
        if (running) return; running = true
        val f = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION); addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED); addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED); addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
        }
        try { c.registerReceiver(receiver, f) } catch (_: Throwable) {}
        try { c.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, obs) } catch (_: Throwable) {}
        try { c.contentResolver.registerContentObserver(Settings.Global.CONTENT_URI, true, obs) } catch (_: Throwable) {}
        try { (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).registerDefaultNetworkCallback(netCb) } catch (_: Throwable) {}
        Torch.start { poke() }
    }
    fun stop() {
        if (!running) return; running = false
        try { c.unregisterReceiver(receiver) } catch (_: Throwable) {}
        try { c.contentResolver.unregisterContentObserver(obs) } catch (_: Throwable) {}
        try { (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(netCb) } catch (_: Throwable) {}
        Torch.stop(); h.removeCallbacks(fire)
    }
}
