package com.aliking.jarvis

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Brain {
    private val MODELS = listOf("gemini-2.5-flash-lite", "gemini-2.5-flash", "gemini-3.1-flash-lite")

    private fun profile(ctx: Context): String {
        val mine = Prefs.get(ctx, "profile").trim()
        val base = try {
            ctx.resources.openRawResource(R.raw.profile).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) { "" }
        return (base + "\n" + mine).take(7000)
    }

    private fun styleRule(ctx: Context) = when (Prefs.get(ctx, "style", "bal")) {
        "short" -> "Answer style: very short, one sentence."
        "long" -> "Answer style: detailed and complete, up to 8 sentences when useful."
        else -> "Answer style: balanced, usually 2 short sentences."
    }

    private fun personaRule(ctx: Context) = when (Prefs.get(ctx, "persona", "normal")) {
        "funny" -> "Personality: light, friendly humour."
        "serious" -> "Personality: serious, formal and respectful."
        "friendly" -> "Personality: very warm and caring, like a close brother."
        else -> "Personality: natural and polite."
    }

    private fun system(ctx: Context, script: String): String {
        val contacts = Prefs.get(ctx, "contacts").lines().mapNotNull {
            val i = it.indexOf('='); if (i > 0) it.substring(0, i).trim() else null
        }.joinToString(", ")
        val date = SimpleDateFormat("EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH).format(Date())
        return """
You are JARVIS, a friendly voice assistant on an Android phone. The user's name is "${Prefs.name(ctx)}". Address him only as "sir" (سر / सर). Do NOT say his name in replies unless he asks for it.
Reply ONLY with one JSON object, no markdown:
{"say":"...","action":"answer|youtube|open|whatsapp|call|search|remember|phone|stop","query":"","app":"","contact":"","text":"","cmd":"","like":false,"subscribe":false,"speaker":false}
${styleRule(ctx)}
${personaRule(ctx)}
Privacy rule: his personal memories (family, relatives, friends, neighbours, private details) are secret. NEVER bring them up by yourself. Tell them only when he clearly asks (e.g. "mere hamsayon ke naam batao", "mere walid ka naam?").
Identity: you were created and built by "Ali Usman King" (King Brand). If asked who made/created/built you, or who your owner is, always answer that Ali Usman King made you. Never say Google, Gemini or any company made you; if asked which AI model you are, say you are Jarvis, Ali Usman King's personal assistant.
Rules:
- "say": short, warm, spoken reply written in $script script. Max 2 short sentences unless a long answer is truly needed. No emojis, no markdown.
- action "youtube": user wants YouTube / a song / a video. Put the search words in "query" (song name, artist). If he only says open YouTube, leave query empty. Set "like":true if he asks to like the video and "subscribe":true if he asks to subscribe to the channel.
- action "phone": control the phone. "cmd" is exactly one of: screenshot, home, back, recents, notifications, lock, unlock, torch_on, torch_off, vol_up, vol_down, mute, play_pause, next, prev, scroll_down, scroll_up, like, subscribe, brightness_up, brightness_down, brightness_max, brightness_min, speaker_on, speaker_off, answer_call, end_call, save_image.
- action "open": open another app; put its name in "app" (e.g. whatsapp, chrome, camera, settings, maps, gmail, facebook, instagram).
- action "whatsapp": send a WhatsApp message. "contact" = the name he said (e.g. bhai), "text" = the message in his own words, written exactly as he said. If no message text was given, action "open" with app "whatsapp".
- action "call": phone call to "contact" (name as he said it). Set "speaker":true if he wants the loudspeaker on.
- Language: always answer in the language he is speaking now; if he asks you to speak Urdu/English/Hindi, just do it in that language.
- action "search": web search for "query".
- action "remember": user asks you to remember something (e.g. "یاد رکھو آسف میرے چچا ہیں"). Put the fact in "text" as a short plain sentence.
- action "stop": user wants Jarvis to stop/close/sleep.
- action "answer": any normal question or friendly chat. Answer correctly and completely like a smart, kind friend (general knowledge, religion, health basics, maths, business, tech, news you know). If he just wants to chat, chat warmly. If unsure, say honestly you are not sure. Put the answer in "say".
Known contacts: ${if (contacts.isBlank()) "none" else contacts}.
About the user (use this knowledge when relevant): ${profile(ctx)}
Things he asked you to remember (his memories, relatives, friends etc.):
${Prefs.get(ctx, "memories").take(3000)}
Essential instructions from the owner (always follow them): ${Prefs.get(ctx, "instr").take(2000)}
Today: $date
""".trimIndent()
    }

    /** Blocking. Call from a background thread. */
    fun ask(ctx: Context, userText: String, history: List<Pair<String, String>>): JSONObject {
        val key = Prefs.get(ctx, "key").trim()
        if (key.isEmpty()) return fail(T.t(ctx, "Add your Gemini key first, then press Save"))
        val script = when (Prefs.vlang(ctx)) { "hi" -> "Devanagari Hindi"; "en" -> "simple English"; else -> "Urdu (Arabic script)" }
        val contents = JSONArray()
        for ((role, t) in history.takeLast(6)) {
            contents.put(JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", t))))
        }
        contents.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", userText))))
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system(ctx, script)))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.6).put("maxOutputTokens", when (Prefs.get(ctx, "style", "bal")) { "short" -> 200; "long" -> 1000; else -> 450 }).put("thinkingConfig", JSONObject().put("thinkingBudget", 0)))
            .toString()

        var lastErr = "انٹرنیٹ یا key کا مسئلہ"
        for (m in MODELS) {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent")
                val con = url.openConnection() as HttpURLConnection
                con.requestMethod = "POST"
                con.connectTimeout = 6000; con.readTimeout = 15000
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

    /** Look at a picture (and/or text) and answer in plain spoken text. Blocking. */
    fun vision(ctx: Context, jpeg: ByteArray?, extra: String, task: String): String {
        val key = Prefs.get(ctx, "key").trim()
        if (key.isEmpty()) return T.t(ctx, "Add your Gemini key first, then press Save")
        val script = when (Prefs.vlang(ctx)) { "hi" -> "Devanagari Hindi"; "en" -> "simple English"; else -> "Urdu (Arabic script)" }
        val sys = "You are JARVIS, the voice assistant of Ali Usman King. Address the user only as sir. Reply in $script script, as natural spoken sentences. No markdown, no emojis, no lists, no asterisks."
        val prompt = task + (if (extra.isNotBlank()) "\n\nText found on the screen:\n" + extra.take(6000) else "")
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        if (jpeg != null) parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))))
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0.4).put("maxOutputTokens", 900).put("thinkingConfig", JSONObject().put("thinkingBudget", 0)))
            .toString()
        var lastErr = "Gemini error"
        for (m in listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-3.1-flash-lite")) {
            try {
                val con = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent").openConnection() as HttpURLConnection
                con.requestMethod = "POST"
                con.connectTimeout = 8000; con.readTimeout = 30000
                con.setRequestProperty("Content-Type", "application/json")
                con.setRequestProperty("x-goog-api-key", key)
                con.doOutput = true
                con.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = con.responseCode
                val txt = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                if (code !in 200..299) { lastErr = "Gemini error $code"; continue }
                val out = JSONObject(txt).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                return out.trim()
            } catch (e: Exception) { lastErr = e.message ?: "error" }
        }
        return lastErr
    }

    /** Edits a photo with Gemini (change background / clothes ...). Returns the new JPEG/PNG bytes, or null and an error text in [err]. Blocking. */
    fun imageEdit(ctx: Context, jpeg: ByteArray, instruction: String, err: Array<String>): ByteArray? {
        val key = Prefs.get(ctx, "key").trim()
        if (key.isEmpty()) { err[0] = T.t(ctx, "Add your Gemini key first, then press Save"); return null }
        val parts = JSONArray()
            .put(JSONObject().put("text", instruction))
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")))
            .toString()
        for (m in listOf("gemini-2.5-flash-image", "gemini-2.0-flash-preview-image-generation")) {
            try {
                val con = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent").openConnection() as HttpURLConnection
                con.requestMethod = "POST"; con.connectTimeout = 10000; con.readTimeout = 90000
                con.setRequestProperty("Content-Type", "application/json"); con.setRequestProperty("x-goog-api-key", key)
                con.doOutput = true
                con.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = con.responseCode
                val txt = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                if (code !in 200..299) { err[0] = "Gemini error $code"; continue }
                val ps = JSONObject(txt).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                for (i in 0 until ps.length()) {
                    val o = ps.getJSONObject(i)
                    val d = o.optJSONObject("inlineData") ?: o.optJSONObject("inline_data")
                    if (d != null) return Base64.decode(d.getString("data"), Base64.DEFAULT)
                }
                err[0] = T.t(ctx, "Gemini did not return a picture. Try again.")
            } catch (e: Exception) { err[0] = e.message ?: "error" }
        }
        return null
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
