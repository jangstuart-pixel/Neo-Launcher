package com.asusstyle.zenlauncher

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.ConcurrentHashMap

class BadgeNotificationService : NotificationListenerService() {

    companion object {
        val badgeCounts = ConcurrentHashMap<String, Int>()
        var onBadgeUpdated: (() -> Unit)? = null
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshAllCounts()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshAllCounts()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshAllCounts()
    }

    private fun refreshAllCounts() {
        try {
            val active = activeNotifications ?: return
            val map = HashMap<String, Int>()
            for (sbn in active) {
                val pkg = sbn.packageName ?: continue
                val count = if (sbn.notification.number > 0) sbn.notification.number else 1
                map[pkg] = (map[pkg] ?: 0) + count
            }
            badgeCounts.clear()
            badgeCounts.putAll(map)
            onBadgeUpdated?.invoke()
        } catch (_: Exception) {
        }
    }
}
