package com.aliking.jarvis

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Actions {
    private val main = Handler(Looper.getMainLooper())

    private fun start(ctx: Context, i: Intent): Boolean {
        return try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i); true
        } catch (e: Exception) { false }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Plays the first YouTube result for the query (or just opens YouTube). */
    fun youtube(ctx: Context, query: String, like: Boolean = false, sub: Boolean = false) {
        if (like || sub) JarvisAccessibility.armYoutube(like, sub)
        if (query.isBlank()) {
            openApp(ctx, "youtube"); return
        }
        Thread {
            var id: String? = null
            try {
                val con = URL("https://www.youtube.com/results?search_query=" + enc(query)).openConnection() as HttpURLConnection
                con.connectTimeout = 8000; con.readTimeout = 8000
                con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                con.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                val html = con.inputStream.bufferedReader().use { it.readText() }
                id = Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(html)?.groupValues?.get(1)
            } catch (e: Exception) { }
            main.post {
                val link = if (id != null) "https://www.youtube.com/watch?v=$id"
                           else "https://www.youtube.com/results?search_query=" + enc(query)
                val yt = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage("com.google.android.youtube")
                if (!start(ctx, yt)) start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(link)))
            }
        }.start()
    }

    fun search(ctx: Context, q: String) {
        if (aiName(q) != null && openApp(ctx, q)) return   // open the installed app, not Chrome
        start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + enc(q))))
    }

    fun call(ctx: Context, number: String, speaker: Boolean = false) {
        val uri = Uri.parse("tel:+$number")
        val can = ctx.checkSelfPermission(android.Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        start(ctx, Intent(if (can) Intent.ACTION_CALL else Intent.ACTION_DIAL, uri))
        if (speaker) {
            main.postDelayed({ PhoneControl.run(ctx, "speaker_on") }, 4500)
            main.postDelayed({ PhoneControl.run(ctx, "speaker_on") }, 9000)
        }
    }

    fun whatsapp(ctx: Context, number: String, text: String) {
        JarvisAccessibility.arm()
        val uri = Uri.parse("https://wa.me/$number?text=" + enc(text))
        val i = Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp")
        if (!start(ctx, i)) {
            val b = Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp.w4b")
            if (!start(ctx, b)) start(ctx, Intent(Intent.ACTION_VIEW, uri))
        }
    }

    private val KNOWN = mapOf(
        "youtube" to "com.google.android.youtube", "یوٹیوب" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp", "واٹس ایپ" to "com.whatsapp", "واٹس اپ" to "com.whatsapp",
        "chrome" to "com.android.chrome", "کروم" to "com.android.chrome",
        "gmail" to "com.google.android.gm", "maps" to "com.google.android.apps.maps",
        "facebook" to "com.facebook.katana", "instagram" to "com.instagram.android",
        "chatgpt" to "com.openai.chatgpt", "claude" to "com.anthropic.claude", "gemini" to "com.google.android.apps.bard",
        "camera" to "", "settings" to ""
    )

    /** Maps any spoken/typed form (chat gpt, chatgpt.com, claude ai, gemini...) to a known AI app name, or null. */
    fun aiName(text: String): String? {
        val t = text.lowercase().replace(" ", "")
        return when {
            t.contains("chatgpt") || t.contains("openai") || t.contains("چیٹجی") || t.contains("چیٹ جی") || t.contains("चैटजी") -> "chatgpt"
            t.contains("claude") || t.contains("کلاڈ") || t.contains("کلود") || t.contains("क्लाउड") -> "claude"
            t.contains("gemini") || t.contains("جیمینی") || t.contains("جیمنی") || t.contains("जेमिनी") -> "gemini"
            else -> null
        }
    }

    fun openApp(ctx: Context, name: String): Boolean {
        val n = (aiName(name) ?: name.trim().lowercase())
        val pm = ctx.packageManager
        KNOWN[n]?.let { pkg ->
            if (pkg.isNotEmpty()) pm.getLaunchIntentForPackage(pkg)?.let { return start(ctx, it) }
        }
        if (n == "settings") return start(ctx, Intent(android.provider.Settings.ACTION_SETTINGS))
        if (n == "camera") return start(ctx, Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(q, PackageManager.MATCH_ALL)
        for (ri in list) {
            val label = ri.loadLabel(pm).toString().lowercase()
            if (label.contains(n) || n.contains(label)) {
                pm.getLaunchIntentForPackage(ri.activityInfo.packageName)?.let { return start(ctx, it) }
            }
        }
        return false
    }
}
