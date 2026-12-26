package com.personal.minimalistlauncher.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.personal.minimalistlauncher.MinimalistApp
import com.personal.minimalistlauncher.data.FilteredNotification

class FilteredNotificationService : NotificationListenerService() {
    private val urgentKeywords = listOf("call", "otp", "code", "urgent", "emergency", "verification")

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (sbn.isOngoing) return

        val app = MinimalistApp.instance
        val config = app.store.config.value
        if (!config.notificationFilterEnabled) return
        if (pkg !in config.filteredNotificationPackages) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: ""

        if (config.allowUrgentKeywords) {
            val combined = "$title $text".lowercase()
            if (urgentKeywords.any { combined.contains(it) }) return
        }

        val appLabel = app.appRepository.getAppLabel(pkg, config.renamedApps)
        app.store.addFilteredNotification(
            FilteredNotification(
                id = "${sbn.key}_${sbn.postTime}",
                packageName = pkg,
                appLabel = appLabel,
                title = title.ifBlank { appLabel },
                text = text,
                timestampMs = sbn.postTime,
            )
        )

        runCatching { cancelNotification(sbn.key) }
    }
}
