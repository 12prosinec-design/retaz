package sk.retaz.studio.player

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.data.Prefs

/** Flashes the light when a call or message arrives on the phone. */
class NotifyService : NotificationListenerService() {
    private var lastKey = ""
    private var lastAt = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!Prefs.notifyEnabled.value || !FairyManager.connected) return
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        val isCall = n.category == Notification.CATEGORY_CALL
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0 && !isCall) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val apps = Prefs.notifyApps.value
        if (apps.isNotEmpty() && sbn.packageName !in apps) return
        val key = sbn.packageName + (n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "")
        val now = System.currentTimeMillis()
        if (key == lastKey && now - lastAt < 30_000) return
        lastKey = key; lastAt = now
        Player.flash(if (isCall) 0x00FF20 else Prefs.notifyColor.value, if (isCall) 6 else 3)
    }

    companion object {
        val COMMON_APPS = listOf(
            "com.whatsapp" to "WhatsApp",
            "com.facebook.orca" to "Messenger",
            "com.google.android.apps.messaging" to "Správy (Google)",
            "com.samsung.android.messaging" to "Správy (Samsung)",
            "com.google.android.dialer" to "Telefón (Google)",
            "com.samsung.android.incallui" to "Telefón (Samsung)",
            "com.viber.voip" to "Viber",
            "org.telegram.messenger" to "Telegram",
            "com.instagram.android" to "Instagram",
            "com.google.android.gm" to "Gmail",
        )
    }
}
