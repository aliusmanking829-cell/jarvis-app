package com.aliking.jarvis

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** Presses WhatsApp's Send button ONLY for a short time after Jarvis opened a message the user approved. */
class JarvisAccessibility : AccessibilityService() {
    companion object {
        @Volatile private var armedUntil = 0L
        @Volatile private var inst: JarvisAccessibility? = null
        fun arm() {
            armedUntil = System.currentTimeMillis() + 20000
            inst?.startPolling()
        }
    }

    private val h = android.os.Handler(android.os.Looper.getMainLooper())
    private val poll = object : Runnable {
        override fun run() {
            if (System.currentTimeMillis() > armedUntil) return
            tryClick()
            if (System.currentTimeMillis() <= armedUntil) h.postDelayed(this, 250)
        }
    }

    override fun onServiceConnected() { inst = this; super.onServiceConnected() }
    override fun onUnbind(i: android.content.Intent?): Boolean { inst = null; return super.onUnbind(i) }

    fun startPolling() { h.removeCallbacks(poll); h.postDelayed(poll, 400) }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) { tryClick() }

    /** Presses Send as soon as the WhatsApp chat with the typed message is on screen (usually 1-3 seconds). */
    private fun tryClick() {
        if (System.currentTimeMillis() > armedUntil) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (!pkg.startsWith("com.whatsapp")) return
        val btn = find(root)
        if (btn != null) {
            armedUntil = 0
            btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }

    private fun find(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        for (id in listOf("com.whatsapp:id/send", "com.whatsapp.w4b:id/send")) {
            val l = root.findAccessibilityNodeInfosByViewId(id)
            if (!l.isNullOrEmpty()) return l[0]
        }
        for (d in listOf("Send", "भेजें", "ارسال کریں", "ارسال")) {
            val l = root.findAccessibilityNodeInfosByText(d)
            for (n in l ?: emptyList()) {
                if (n.isClickable || n.contentDescription?.toString() == d) return n
            }
        }
        return null
    }

    override fun onInterrupt() {}
}
