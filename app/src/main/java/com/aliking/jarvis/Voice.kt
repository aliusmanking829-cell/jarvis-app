package com.aliking.jarvis

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Optional clear "AI voice" from Gemini (falls back to the phone's own voice if it fails). */
object Voice {
    @Volatile private var track: AudioTrack? = null
    @Volatile var cancelled = false

    /** Returns raw 16-bit 24 kHz mono PCM, or null. Blocking. */
    private fun voiceName(style: String) = when (style) { "boy" -> "Puck"; "girl" -> "Kore"; "normal" -> "Orus"; else -> "Charon" }
    private fun styleText(style: String) = when (style) {
        "boy" -> "in a clear, friendly young male voice"
        "girl" -> "in a clear, warm female voice"
        "normal" -> "in a clear, natural male voice"
        else -> "in a clear, steady, slightly mechanical voice"
    }

    /** Robot effect: a gentle ring modulation on top of the clear voice. */
    fun robot(pcm: ByteArray): ByteArray {
        val out = ByteArray(pcm.size)
        var i = 0; var n = 0
        while (i + 1 < pcm.size) {
            val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 255)).toShort().toInt()
            val m = 0.58 + 0.42 * Math.sin(2.0 * Math.PI * 55.0 * n / 24000.0)
            val v = (s * m).toInt().coerceIn(-32768, 32767)
            out[i] = (v and 255).toByte(); out[i + 1] = ((v shr 8) and 255).toByte()
            i += 2; n++
        }
        return out
    }

    fun fetch(ctx: Context, text: String, style: String = "robot"): ByteArray? {
        // try up to 3 times so the clear AI voice is used every time (not only sometimes)
        for (attempt in 1..3) {
            val r = fetchOnce(ctx, text, style)
            if (r != null && r.size > 2000) return r
            if (cancelled) return null
            try { Thread.sleep(350L * attempt) } catch (e: Exception) { }
        }
        return null
    }

    private fun fetchOnce(ctx: Context, text: String, style: String): ByteArray? {
        val key = Prefs.get(ctx, "key").trim()
        if (key.isEmpty()) return null
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Say ${styleText(style)}: $text")))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voiceName(style))))))
            .toString()
        var con: HttpURLConnection? = null
        return try {
            con = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent").openConnection() as HttpURLConnection
            con.requestMethod = "POST"; con.connectTimeout = 8000; con.readTimeout = 25000
            con.setRequestProperty("Content-Type", "application/json"); con.setRequestProperty("x-goog-api-key", key)
            con.doOutput = true
            con.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (con.responseCode !in 200..299) return null
            val txt = con.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val d = JSONObject(txt).getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
                .getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData").getString("data")
            Base64.decode(d, Base64.DEFAULT)
        } catch (e: Exception) { null } finally { try { con?.disconnect() } catch (e: Exception) { } }
    }

    /** Plays the PCM and blocks until it ends. [started] is called right when the sound begins. */
    fun play(ctx: Context, pcm: ByteArray, volume: Float, started: () -> Unit) {
        cancelled = false
        val min = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(min, 8192))
            .setTransferMode(AudioTrack.MODE_STREAM).build()
        track = t
        t.setVolume(volume)
        t.play()
        started()
        var off = 0
        while (off < pcm.size && !cancelled) {
            val n = t.write(pcm, off, minOf(4096, pcm.size - off))
            if (n <= 0) break
            off += n
        }
        if (!cancelled) {
            // let the tail finish
            val frames = pcm.size / 2
            val end = System.currentTimeMillis() + 3000
            while (!cancelled && t.playbackHeadPosition < frames && System.currentTimeMillis() < end) Thread.sleep(40)
        }
        try { t.stop() } catch (e: Exception) { }
        t.release()
        track = null
    }

    fun stop() { cancelled = true; try { track?.stop() } catch (e: Exception) { } }
}
