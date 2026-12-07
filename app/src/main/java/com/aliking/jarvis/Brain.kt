package com.aliking.jarvis

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Brain {
    private val MODELS = listOf("gemini-2.5-flash-lite", "gemini-2.5-flash", "gemini-3.1-flash-lite")

    private fun system(ctx: Context, script: String): String {
        val contacts = Prefs.get(ctx, "contacts").lines().mapNotNull {
            val i = it.indexOf('='); if (i > 0) it.substring(0, i).trim() else null
        }.joinToString(", ")
        val date = SimpleDateFormat("EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH).format(Date())
        return """
You are JARVIS, a friendly voice assistant on an Android phone. The user's name is "${Prefs.name(ctx)}"; call him "${Prefs.name(ctx)} سر" naturally (not in every sentence).
Reply ONLY with one JSON object, no markdown:
{"say":"...","action":"answer|youtube|open|whatsapp|call|search|stop","query":"","app":"","contact":"","text":""}
Rules:
- "say": short, warm, spoken reply written in $script script. Max 2 short sentences unless a long answer is truly needed. No emojis, no markdown.
- action "youtube": user wants YouTube / a song / a video. Put the search words in "query" (song name, artist). If he only says open YouTube, leave query empty.
- action "open": open another app; put its name in "app" (e.g. whatsapp, chrome, camera, settings, maps, gmail, facebook, instagram).
- action "whatsapp": send a WhatsApp message. "contact" = the name he said (e.g. bhai), "text" = the message in his own words, written exactly as he said. If no message text was given, action "open" with app "whatsapp".
- action "call": phone call to "contact".
- action "search": web search for "query".
- action "stop": user wants Jarvis to stop/close/sleep.
- action "answer": normal question; put the answer in "say".
Known contacts: ${if (contacts.isBlank()) "none" else contacts}.
About the user: ${Prefs.get(ctx, "profile").take(1500)}
Today: $date
""".trimIndent()
    }

    /** Blocking. Call from a background thread. */
    fun ask(ctx: Context, userText: String, history: List<Pair<String, String>>): JSONObject {
        val key = Prefs.get(ctx, "key").trim()
        if (key.isEmpty()) return fail("پہلے Settings میں Gemini key ڈالیں")
        val script = if (Prefs.lang(ctx) == "hi") "Devanagari Hindi" else "Urdu (Arabic script)"
        val contents = JSONArray()
        for ((role, t) in history.takeLast(6)) {
            contents.put(JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", t))))
        }
        contents.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", userText))))
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system(ctx, script)))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.6))
            .toString()

        var lastErr = "انٹرنیٹ یا key کا مسئلہ"
        for (m in MODELS) {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent")
                val con = url.openConnection() as HttpURLConnection
                con.requestMethod = "POST"
                con.connectTimeout = 10000; con.readTimeout = 25000
                con.setRequestProperty("Content-Type", "application/json")
                con.setRequestProperty("x-goog-api-key", key)
                con.doOutput = true
                con.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = con.responseCode
                val txt = (if (code in 200..299) con.inputStream else con.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                if (code !in 200..299) { lastErr = "Gemini error $code"; continue }
                val out = JSONObject(txt).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                return parse(out)
            } catch (e: Exception) {
                lastErr = e.message ?: "error"
            }
        }
        return fail(lastErr)
    }

    private fun parse(s: String): JSONObject {
        var t = s.trim()
        if (t.startsWith("```")) t = t.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return try { JSONObject(t) } catch (e: Exception) {
            val a = t.indexOf('{'); val b = t.lastIndexOf('}')
            try { JSONObject(t.substring(a, b + 1)) } catch (e2: Exception) { JSONObject().put("say", t).put("action", "answer") }
        }
    }

    private fun fail(msg: String) = JSONObject().put("say", msg).put("action", "answer").put("error", true)
}
