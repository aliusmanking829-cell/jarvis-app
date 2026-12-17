package com.aliking.jarvis

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Reads WhatsApp message notifications and incoming-call notifications so Jarvis can tell you about them. */
class JarvisNotifications : NotificationListenerService() {
    class Item(val who: String, val text: String, val voice: Boolean, val time: Long)

    companion object {
        val items = mutableListOf<Item>()
        @Volatile var connected = false
        private var lastKey = ""
        private var lastAt = 0L
        private var lastCall = ""
        private var lastCallAt = 0L

        fun summary(max: Int = 8): List<Item> = synchronized(items) { items.takeLast(max) }
        fun clear() = synchronized(items) { items.clear() }
    }

    override fun onListenerConnected() { connected = true }
    override fun onListenerDisconnected() { connected = false }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val s = sbn ?: return
        val n = s.notification ?: return
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: return
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""
        val now = System.currentTimeMillis()

        if (n.category == Notification.CATEGORY_CALL && n.fullScreenIntent != null) {
            if (title == lastCall && now - lastCallAt < 30000) return
            lastCall = title; lastCallAt = now
            JarvisService.onIncomingCall(title)
            return
        }

        if (s.packageName != "com.whatsapp" && s.packageName != "com.whatsapp.w4b") return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (title.isEmpty() || text.isEmpty()) return
        val low = text.lowercase()
        if (title.equals("whatsapp", true) || title.equals("whatsapp business", true)) return
        if (Regex("^\\d+ new messages?").containsMatchIn(low) || low.contains("checking for new messages") || low.contains("backup in progress")) return
        val key = "$title|$text"
        if (key == lastKey && now - lastAt < 4000) return
        lastKey = key; lastAt = now
        val voice = low.contains("voice message") || text.contains("🎤") || text.contains("🎙") || text.contains("وائس") || text.contains("आवाज़ संदेश")
        val it = Item(title, text, voice, now)
        synchronized(items) { items.add(it); while (items.size > 40) items.removeAt(0) }
        JarvisService.onWhatsApp(it)
    }
}
