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
    fun fetch(ctx: Context, text: String): ByteArray? {
        val key = Prefs.get(ctx, "key").trim()
        if (key.isEmpty()) return null
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Say clearly and calmly, in a deep confident male voice: $text")))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", "Charon")))))
            .toString()
        return try {
            val con = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent").openConnection() as HttpURLConnection
            con.requestMethod = "POST"; con.connectTimeout = 6000; con.readTimeout = 20000
            con.setRequestProperty("Content-Type", "application/json"); con.setRequestProperty("x-goog-api-key", key)
            con.doOutput = true
            con.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            if (con.responseCode !in 200..299) return null
            val txt = con.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val d = JSONObject(txt).getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
                .getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData").getString("data")
            Base64.decode(d, Base64.DEFAULT)
        } catch (e: Exception) { null }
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
