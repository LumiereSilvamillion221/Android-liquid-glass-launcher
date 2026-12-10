package com.liquidos.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.liquidos.launcher.core.Bg
import com.liquidos.launcher.core.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A home-screen slot: either an app (id = flattened component) or a folder (id = "folder:<uuid>"). */
class Entry(val id: String, val folder: Boolean) {
    var name = ""
    val children = ArrayList<String>()
}

/**
 * Persistent home layout. Pages are sequential lists (iOS springboard style: no gaps); overflow cascades to the next
 * page and empty pages disappear. Dock holds up to DOCK_MAX entries.
 */
object HomeModel {
    const val DOCK_MAX = 5
    val pages = ArrayList<ArrayList<Entry>>()
    val dock = ArrayList<Entry>()
    var capacity = 20
    private val saveRun = Runnable { Prefs.homeLayout = toJson().toString() }

    fun newFolder(name: String = "Folder") = Entry("folder:" + UUID.randomUUID(), true).also { it.name = name }

    fun load() {
        pages.clear(); dock.clear()
        val s = Prefs.homeLayout
        if (s.isEmpty()) return
        try {
            val o = JSONObject(s)
            val pa = o.getJSONArray("pages")
            for (i in 0 until pa.length()) pages.add(readList(pa.getJSONArray(i)))
            dock.addAll(readList(o.getJSONArray("dock")))
        } catch (_: Throwable) { pages.clear(); dock.clear() }
    }

    private fun readList(a: JSONArray): ArrayList<Entry> {
        val l = ArrayList<Entry>()
        for (i in 0 until a.length()) {
            val j = a.getJSONObject(i)
            val e = Entry(j.getString("id"), j.optBoolean("f"))
            e.name = j.optString("n")
            j.optJSONArray("c")?.let { c -> for (k in 0 until c.length()) e.children.add(c.getString(k)) }
            l.add(e)
        }
        return l
    }

    private fun writeList(l: List<Entry>): JSONArray {
        val a = JSONArray()
        for (e in l) a.put(JSONObject().put("id", e.id).put("f", e.folder).put("n", e.name).put("c", JSONArray(e.children)))
        return a
    }

    private fun toJson(): JSONObject {
        val pa = JSONArray(); pages.forEach { pa.put(writeList(it)) }
        return JSONObject().put("pages", pa).put("dock", writeList(dock))
    }

    fun save() { Bg.main.removeCallbacks(saveRun); Bg.main.postDelayed(saveRun, 350) }

    /** First run: dock + a sensible first page from well-known intents. Everything else lives in the app drawer. */
    fun ensureDefaults(ctx: Context, apps: List<AppInfo>) {
        if (pages.isNotEmpty() || dock.isNotEmpty() || apps.isEmpty()) return
        val pm = ctx.packageManager
        val keys = apps.map { it.key }.toSet()
        fun resolve(i: Intent): String? {
            val l = pm.queryIntentActivities(i, 0)
            for (ri in l) {
                val k = ComponentName(ri.activityInfo.packageName, ri.activityInfo.name).flattenToString()
                if (k in keys) return k
                apps.firstOrNull { it.component.packageName == ri.activityInfo.packageName }?.let { return it.key }
            }
            return null
        }
        fun cat(c: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, c)
        val used = HashSet<String>()
        fun take(k: String?, into: MutableList<Entry>) { if (k != null && used.add(k)) into.add(Entry(k, false)) }
        val d = ArrayList<Entry>()
        take(resolve(Intent(Intent.ACTION_DIAL)), d)
        take(resolve(cat(Intent.CATEGORY_APP_MESSAGING)), d)
        take(resolve(cat(Intent.CATEGORY_APP_BROWSER)), d)
        take(resolve(Intent(MediaStore.ACTION_IMAGE_CAPTURE)), d)
        val p = ArrayList<Entry>()
        for (c in listOf(Intent.CATEGORY_APP_CONTACTS, Intent.CATEGORY_APP_GALLERY, Intent.CATEGORY_APP_CALENDAR, Intent.CATEGORY_APP_MAPS,
            Intent.CATEGORY_APP_EMAIL, Intent.CATEGORY_APP_MUSIC, Intent.CATEGORY_APP_MARKET, Intent.CATEGORY_APP_CALCULATOR)) take(resolve(cat(c)), p)
        take(resolve(Intent(AlarmClock.ACTION_SHOW_ALARMS)), p)
        take(resolve(Intent(Settings.ACTION_SETTINGS)), p)
        apps.firstOrNull { it.component.className.endsWith("SettingsActivity") }?.let { take(it.key, p) }
        dock.addAll(d)
        if (p.isNotEmpty()) pages.add(p)
        normalize(); save()
    }

    /** Drops apps that were uninstalled and repairs folders/overflow. */
    fun prune(valid: Set<String>) {
        for (pg in pages) pg.removeAll { !it.folder && it.id !in valid }
        dock.removeAll { !it.folder && it.id !in valid }
        for (e in allEntries()) if (e.folder) e.children.removeAll { it !in valid }
        normalize()
    }

    fun allEntries(): List<Entry> = pages.flatten() + dock

    fun appsOnHome(): Set<String> {
        val s = HashSet<String>()
        for (e in allEntries()) if (e.folder) s.addAll(e.children) else s.add(e.id)
        return s
    }

    fun normalize() {
        fun fix(l: ArrayList<Entry>) {
            val it = l.listIterator()
            while (it.hasNext()) {
                val e = it.next()
                if (e.folder) { if (e.children.isEmpty()) it.remove() else if (e.children.size == 1) it.set(Entry(e.children[0], false)) }
            }
        }
        pages.forEach { fix(it) }; fix(dock)
        while (dock.size > DOCK_MAX) { val x = dock.removeAt(dock.size - 1); if (pages.isEmpty()) pages.add(ArrayList()); pages[0].add(0, x) }
        var i = 0
        while (i < pages.size) {
            val pg = pages[i]
            while (pg.size > capacity) {
                val x = pg.removeAt(pg.size - 1)
                if (i + 1 >= pages.size) pages.add(ArrayList())
                pages[i + 1].add(0, x)
            }
            i++
        }
        while (pages.size > 1 && pages.last().isEmpty()) pages.removeAt(pages.size - 1)
        if (pages.isEmpty()) pages.add(ArrayList())
    }

    /** Removes an app/folder (top-level id) or an app inside a folder; returns it as a loose Entry. */
    fun detach(id: String): Entry? {
        for (pg in pages) { val i = pg.indexOfFirst { it.id == id }; if (i >= 0) return pg.removeAt(i) }
        val di = dock.indexOfFirst { it.id == id }
        if (di >= 0) return dock.removeAt(di)
        for (e in allEntries()) if (e.folder && e.children.remove(id)) return Entry(id, false)
        return null
    }

    fun pageOf(id: String): Int = pages.indexOfFirst { p -> p.any { it.id == id } }
    fun isOnHome(appId: String) = appId in appsOnHome()

    fun insertPage(page: Int, index: Int, e: Entry) {
        while (pages.size <= page) pages.add(ArrayList())
        val pg = pages[page]; pg.add(index.coerceIn(0, pg.size), e)
    }
    fun insertDock(index: Int, e: Entry) { dock.add(index.coerceIn(0, dock.size), e) }

    fun addApp(appId: String) {
        if (isOnHome(appId)) return
        val last = pages.last()
        if (last.size >= capacity) pages.add(ArrayList())
        pages.last().add(Entry(appId, false)); normalize(); save()
    }

    /** Drop [dragged] onto [target]: creates a folder from two apps, or adds to an existing folder. */
    fun merge(target: Entry, dragged: Entry) {
        if (dragged.folder && !target.folder) return
        if (target.folder) { if (dragged.folder) dragged.children.forEach { target.children.add(it) } else target.children.add(dragged.id) }
        else {
            val f = newFolder("Folder"); f.children.add(target.id); f.children.add(dragged.id)
            for (pg in pages) { val i = pg.indexOf(target); if (i >= 0) { pg[i] = f; return } }
            val di = dock.indexOf(target); if (di >= 0) dock[di] = f
        }
    }
}
