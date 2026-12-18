package com.aliking.jarvis

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.graphics.Bitmap
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Phone control: WhatsApp Send, YouTube like/subscribe, screenshot, back/home, unlock with PIN, scroll.
 * It only acts when Jarvis commands it (armed for a short time or a direct voice command).
 */
class JarvisAccessibility : AccessibilityService() {
    companion object {
        @Volatile private var armedUntil = 0L
        @Volatile var inst: JarvisAccessibility? = null
        fun arm() {
            armedUntil = System.currentTimeMillis() + 20000
            inst?.startPolling()
        }
        fun armYoutube(like: Boolean, sub: Boolean) { inst?.startYoutube(like, sub) }
    }

    private val h = Handler(Looper.getMainLooper())
    private val poll = object : Runnable {
        override fun run() {
            if (System.currentTimeMillis() > armedUntil) return
            tryClick()
            if (System.currentTimeMillis() <= armedUntil) h.postDelayed(this, 250)
        }
    }

    override fun onServiceConnected() { inst = this; super.onServiceConnected() }
    override fun onUnbind(i: android.content.Intent?): Boolean { inst = null; return super.onUnbind(i) }
    override fun onInterrupt() {}
    override fun onAccessibilityEvent(e: AccessibilityEvent?) { tryClick() }

    fun startPolling() { h.removeCallbacks(poll); h.postDelayed(poll, 400) }

    // ---------- helpers ----------
    fun global(a: Int): Boolean = try { performGlobalAction(a) } catch (e: Exception) { false }

    private fun walk(n: AccessibilityNodeInfo?, depth: Int, f: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (n == null || depth > 45) return null
        if (f(n)) return n
        for (i in 0 until n.childCount) {
            val r = walk(n.getChild(i), depth + 1, f)
            if (r != null) return r
        }
        return null
    }

    private fun clickNode(n: AccessibilityNodeInfo): Boolean {
        var x: AccessibilityNodeInfo? = n
        var guard = 0
        while (x != null && guard < 8) {
            if (x.isClickable && x.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            x = x.parent; guard++
        }
        return false
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, dur: Long) {
        if (Build.VERSION.SDK_INT < 24) return
        val p = Path(); p.moveTo(x1, y1); p.lineTo(x2, y2)
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, dur)).build()
        try { dispatchGesture(g, null, null) } catch (e: Exception) { }
    }

    fun scroll(down: Boolean) {
        val m = resources.displayMetrics
        val x = m.widthPixels / 2f
        if (down) swipe(x, m.heightPixels * 0.72f, x, m.heightPixels * 0.28f, 300)
        else swipe(x, m.heightPixels * 0.28f, x, m.heightPixels * 0.72f, 300)
    }

    // ---------- see the screen ----------
    fun screenshot(cb: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) { cb(null); return }
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(r: AccessibilityService.ScreenshotResult) {
                    var b: Bitmap? = null
                    try {
                        val hb = r.hardwareBuffer
                        b = Bitmap.wrapHardwareBuffer(hb, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                        hb.close()
                    } catch (e: Exception) { }
                    cb(b)
                }
                override fun onFailure(code: Int) { cb(null) }
            })
        } catch (e: Exception) { cb(null) }
    }

    fun screenText(): String {
        val sb = StringBuilder()
        val root = try { rootInActiveWindow } catch (e: Exception) { null } ?: return ""
        fun go(n: AccessibilityNodeInfo?, d: Int) {
            if (n == null || d > 40 || sb.length > 6000) return
            val t = n.text?.toString()
            if (!t.isNullOrBlank()) sb.append(t).append('\n')
            else {
                val cd = n.contentDescription?.toString()
                if (!cd.isNullOrBlank()) sb.append(cd).append('\n')
            }
            for (i in 0 until n.childCount) go(n.getChild(i), d + 1)
        }
        go(root, 0)
        return sb.toString()
    }

    // ---------- WhatsApp send ----------
    private fun allRoots(): List<AccessibilityNodeInfo> {
        val l = mutableListOf<AccessibilityNodeInfo>()
        try { windows?.forEach { w -> w.root?.let { l.add(it) } } } catch (e: Exception) { }
        rootInActiveWindow?.let { l.add(it) }
        return l
    }

    /** Clicks the first button whose text or description contains one of the words. */
    fun clickLabel(labels: List<String>, skipIfChecked: Boolean = false): Boolean {
        val ls = labels.map { it.lowercase() }
        for (r in allRoots()) {
            val n = walk(r, 0) {
                val s = ((it.text?.toString() ?: "") + " " + (it.contentDescription?.toString() ?: "")).lowercase()
                s.isNotBlank() && ls.any { l -> s.contains(l) }
            }
            if (n != null) {
                if (skipIfChecked && (n.isChecked || n.isSelected)) return true
                if (clickNode(n)) return true
            }
        }
        return false
    }

    /** Types the text into the chat box of the open AI app and presses send. */
    fun typeAndSend(text: String, tries: Int = 0, done: (Boolean) -> Unit) {
        var edit: AccessibilityNodeInfo? = null
        for (r in allRoots()) {
            edit = walk(r, 0) { it.isEditable }
            if (edit != null) break
        }
        if (edit == null) {
            if (tries < 10) h.postDelayed({ typeAndSend(text, tries + 1, done) }, 1500) else done(false)
            return
        }
        try { edit.performAction(AccessibilityNodeInfo.ACTION_FOCUS) } catch (e: Exception) { }
        val b = android.os.Bundle()
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
        h.postDelayed({
            val ok = clickLabel(listOf("send message", "send prompt", "send", "submit", "بھیج", "भेज"))
            done(ok)
        }, 900)
    }

    private fun tryClick() {
        if (System.currentTimeMillis() > armedUntil) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (!pkg.startsWith("com.whatsapp")) return
        val btn = findSend(root)
        if (btn != null) {
            armedUntil = 0
            btn.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }

    private fun findSend(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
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

    // ---------- YouTube like / subscribe ----------
    private var ytLike = false
    private var ytSub = false
    private var ytUntil = 0L
    private val ytPoll = object : Runnable {
        override fun run() {
            if (System.currentTimeMillis() > ytUntil || (!ytLike && !ytSub)) return
            ytTry()
            h.postDelayed(this, 900)
        }
    }

    fun startYoutube(like: Boolean, sub: Boolean) {
        ytLike = like; ytSub = sub
        ytUntil = System.currentTimeMillis() + 40000
        h.removeCallbacks(ytPoll); h.postDelayed(ytPoll, 3000)
    }

    private fun ytTry() {
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != "com.google.android.youtube") return
        if (ytLike) {
            val n = walk(root, 0) { x ->
                val d = (x.contentDescription?.toString() ?: "").lowercase()
                (d.startsWith("like this video") || d == "like") && !d.contains("dislike")
            }
            if (n != null && clickNode(n)) ytLike = false
        }
        if (ytSub) {
            val n = walk(root, 0) { x ->
                val d = (x.contentDescription?.toString() ?: "").lowercase()
                val t = (x.text?.toString() ?: "").lowercase()
                (d.startsWith("subscribe to") || d == "subscribe" || t == "subscribe") && !d.contains("unsubscribe")
            }
            if (n != null && clickNode(n)) ytSub = false
        }
    }

    // ---------- unlock with PIN ----------
    fun unlock(pin: String) {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        try {
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE, "jarvis:wake")
            wl.acquire(10000)
        } catch (e: Exception) { }
        h.postDelayed({
            if (km.isKeyguardLocked) {
                val m = resources.displayMetrics
                swipe(m.widthPixels / 2f, m.heightPixels * 0.85f, m.widthPixels / 2f, m.heightPixels * 0.25f, 350)
            }
        }, 900)
        h.postDelayed({
            if (km.isKeyguardLocked) {
                val m = resources.displayMetrics
                swipe(m.widthPixels / 2f, m.heightPixels * 0.9f, m.widthPixels / 2f, m.heightPixels * 0.2f, 300)
            }
        }, 2300)
        h.postDelayed({ if (km.isKeyguardLocked && pin.isNotEmpty()) typePin(km, pin, 0, 0) }, 3200)
    }

    private fun typePin(km: KeyguardManager, pin: String, i: Int, tries: Int) {
        if (!km.isKeyguardLocked) return
        if (i >= pin.length) { h.postDelayed({ pressEnter() }, 350); return }
        val n = findKey(pin[i])
        if (n != null) {
            clickNode(n)
            h.postDelayed({ typePin(km, pin, i + 1, 0) }, 230)
        } else if (tries < 14) {
            h.postDelayed({ typePin(km, pin, i, tries + 1) }, 500)
        }
    }

    private fun lockRoots(): List<AccessibilityNodeInfo> {
        val l = mutableListOf<AccessibilityNodeInfo>()
        try { rootInActiveWindow?.let { l.add(it) } } catch (e: Exception) { }
        try { windows?.forEach { w -> w.root?.let { l.add(it) } } } catch (e: Exception) { }
        return l
    }

    private fun isLockPkg(n: AccessibilityNodeInfo): Boolean {
        val p = (n.packageName?.toString() ?: "").lowercase()
        return p.contains("systemui") || p.contains("keyguard") || p.contains("lock")
    }

    private fun findKey(c: Char): AccessibilityNodeInfo? {
        val s = c.toString()
        val word = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")[c - '0']
        fun matches(n: AccessibilityNodeInfo): Boolean {
            val t = n.text?.toString()?.trim() ?: ""
            val d = n.contentDescription?.toString()?.trim() ?: ""
            val id = n.viewIdResourceName ?: ""
            return t == s || d == s || t.lines().firstOrNull()?.trim() == s || d.lowercase() == word ||
                id.endsWith("key$s") || id.endsWith("_$s") || id.endsWith("digit$s")
        }
        var fallback: AccessibilityNodeInfo? = null
        for (r in lockRoots()) {
            val n = walk(r, 0) { x -> matches(x) && isLockPkg(x) }
            if (n != null) return n
            if (fallback == null) fallback = walk(r, 0) { x -> matches(x) && (x.packageName?.toString() ?: "") != packageName }
        }
        return fallback
    }

    private fun pressEnter() {
        for (r in lockRoots()) {
            val byId = r.findAccessibilityNodeInfosByViewId("com.android.systemui:id/key_enter")
            if (!byId.isNullOrEmpty()) { clickNode(byId[0]); return }
            val n = walk(r, 0) { x ->
                val d = (x.contentDescription?.toString() ?: "").lowercase()
                isLockPkg(x) && (d == "enter" || d == "ok" || d == "done")
            }
            if (n != null) { clickNode(n); return }
        }
    }
}
