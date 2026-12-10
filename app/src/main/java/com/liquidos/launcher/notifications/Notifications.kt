package com.liquidos.launcher.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

/** In-memory mirror of the user's active notifications, fed by the NotificationListenerService (needs user-granted "Notification access"). */
object NotificationStore {
    val items = ArrayList<StatusBarNotification>()
    var service: LiquidNotificationService? = null
    var connected = false
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    private fun changed() { listeners.forEach { it() } }

    fun accessGranted(c: Context): Boolean = try {
        (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .isNotificationListenerAccessGranted(ComponentName(c, LiquidNotificationService::class.java))
    } catch (_: Throwable) { false }

    fun visible(s: StatusBarNotification): Boolean =
        (s.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 && s.isClearable && s.packageName != "com.liquidos.launcher"

    fun count() = items.size
    fun countFor(pkg: String) = items.count { it.packageName == pkg }

    fun set(list: Array<StatusBarNotification>?) { items.clear(); list?.filter { visible(it) }?.sortedByDescending { it.postTime }?.let { items.addAll(it) }; changed() }
    fun post(s: StatusBarNotification) { items.removeAll { it.key == s.key }; if (visible(s)) { items.add(0, s); items.sortByDescending { it.postTime } }; changed() }
    fun remove(key: String) { if (items.removeAll { it.key == key }) changed() }

    fun dismiss(s: StatusBarNotification) { try { service?.cancelNotification(s.key) } catch (_: Throwable) {}; remove(s.key) }
    fun clearAll() { try { service?.cancelAllNotifications() } catch (_: Throwable) {}; items.clear(); changed() }
    fun reset() { connected = false; service = null; items.clear(); changed() }
}

class LiquidNotificationService : NotificationListenerService() {
    override fun onListenerConnected() {
        NotificationStore.service = this; NotificationStore.connected = true
        NotificationStore.set(try { activeNotifications } catch (_: Throwable) { null })
    }
    override fun onListenerDisconnected() { NotificationStore.reset() }
    override fun onNotificationPosted(sbn: StatusBarNotification) { NotificationStore.post(sbn) }
    override fun onNotificationRemoved(sbn: StatusBarNotification) { NotificationStore.remove(sbn.key) }
}
