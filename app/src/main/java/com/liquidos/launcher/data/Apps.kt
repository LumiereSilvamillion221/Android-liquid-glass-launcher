package com.liquidos.launcher.data

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.view.View
import com.liquidos.launcher.core.Bg
import java.text.Collator
import java.util.concurrent.CopyOnWriteArrayList

class AppInfo(val key: String, val component: ComponentName, val label: String, val user: UserHandle, val info: LauncherActivityInfo)

/** Installed-app catalogue backed by LauncherApps (public API; no QUERY_ALL_PACKAGES needed, also future-proof for Android 11+). */
object Apps {
    private lateinit var app: Context
    lateinit var launcherApps: LauncherApps
    @Volatile var list: List<AppInfo> = emptyList(); private set
    private val byKey = HashMap<String, AppInfo>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        launcherApps = app.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        launcherApps.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) = reload()
            override fun onPackageAdded(packageName: String?, user: UserHandle?) = reload()
            override fun onPackageChanged(packageName: String?, user: UserHandle?) = reload()
            override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = reload()
            override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = reload()
        }, Handler(Looper.getMainLooper()))
        reload()
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    fun get(key: String): AppInfo? = synchronized(byKey) { byKey[key] }

    fun reload() {
        Bg.run {
            val me = Process.myUserHandle()
            val col = Collator.getInstance()
            val items = launcherApps.getActivityList(null, me)
                .filter { it.componentName.packageName != app.packageName || it.componentName.className.endsWith("SettingsActivity") }
                .map { AppInfo(it.componentName.flattenToString(), it.componentName, it.label?.toString() ?: it.componentName.packageName, me, it) }
                .sortedWith { a, b -> col.compare(a.label, b.label) }
            synchronized(byKey) { byKey.clear(); items.forEach { byKey[it.key] = it } }
            list = items
            Bg.ui { listeners.forEach { it() } }
        }
    }

    fun launch(app: AppInfo, source: View?): Boolean = try {
        val bounds = Rect()
        var opts: android.os.Bundle? = null
        if (source != null) {
            val loc = IntArray(2); source.getLocationOnScreen(loc)
            bounds.set(loc[0], loc[1], loc[0] + source.width, loc[1] + source.height)
            opts = ActivityOptions.makeScaleUpAnimation(source, 0, 0, source.width, source.height).toBundle()
        }
        launcherApps.startMainActivity(app.component, app.user, bounds, opts); true
    } catch (_: Throwable) { false }

    fun openDetails(app: AppInfo): Boolean = try { launcherApps.startAppDetailsActivity(app.component, app.user, null, null); true } catch (_: Throwable) { false }

    /** App shortcuts (iOS "quick actions"). Only available once we are the default home app; otherwise empty. */
    fun shortcuts(app: AppInfo): List<ShortcutInfo> = try {
        val q = LauncherApps.ShortcutQuery()
            .setPackage(app.component.packageName)
            .setActivity(app.component)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        launcherApps.getShortcuts(q, app.user)?.filter { it.isEnabled }?.take(4) ?: emptyList()
    } catch (_: Throwable) { emptyList() }

    fun shortcutIcon(s: ShortcutInfo): Drawable? = try { launcherApps.getShortcutIconDrawable(s, 0) } catch (_: Throwable) { null }
    fun startShortcut(s: ShortcutInfo): Boolean = try { launcherApps.startShortcut(s, null, null); true } catch (_: Throwable) { false }
}
