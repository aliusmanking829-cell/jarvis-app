package com.aliking.jarvis

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object Prefs {
    const val DEFAULT_LINKS = "King Pro 7=https://ais-dev-5idss52nwyjeoarqxohbda-948829133809.asia-southeast1.run.app"

    private fun p(c: Context) = c.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
    private const val ALIAS = "jarvis_secret"

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null)
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return g.generateKey()
    }

    private fun enc(s: String): String = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, secretKey())
        "enc:" + Base64.encodeToString(c.iv + c.doFinal(s.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    } catch (e: Exception) { s }

    private fun dec(s: String): String = try {
        if (!s.startsWith("enc:")) s else {
            val raw = Base64.decode(s.removePrefix("enc:"), Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
            String(c.doFinal(raw.copyOfRange(12, raw.size)), Charsets.UTF_8)
        }
    } catch (e: Exception) { "" }

    // the Gemini key is stored encrypted (Android Keystore) so other apps cannot read it
    fun get(c: Context, k: String, d: String = ""): String {
        val v = p(c).getString(k, d) ?: d
        return if (k == "key" || k == "pin") dec(v) else v
    }
    fun put(c: Context, k: String, v: String) { p(c).edit().putString(k, if ((k == "key" || k == "pin") && v.isNotEmpty()) enc(v) else v).apply() }

    const val OWNER_NAME = "Ali Usman King"   // fixed, cannot be changed
    const val LEFT_NAME = "Ali King"        // fixed
    const val RIGHT_NAME = "Brand 67"       // fixed
    fun name(c: Context) = OWNER_NAME
    /** language of Jarvis' voice (listening + speaking + answers). Can differ from the app screen language. */
    fun vlang(c: Context): String { val l = get(c, "vlang"); return if (l == "hi" || l == "en" || l == "ur") l else lang(c) }
    fun lang(c: Context): String { val l = get(c, "lang", "ur"); return if (l == "hi" || l == "en") l else "ur" }

    fun addHistory(c: Context, line: String) {
        val l = get(c, "history").split("\n").filter { it.isNotBlank() }.toMutableList()
        l.add(line)
        while (l.size > 80) l.removeAt(0)
        put(c, "history", l.joinToString("\n"))
    }

    /** contacts text: one per line  name=number  (several names with commas: bhai,بھائی=92300...) */
    fun findNumber(c: Context, who: String): String? {
        val w = who.trim().lowercase()
        if (w.isEmpty()) return null
        for (line in get(c, "contacts").split("\n")) {
            val i = line.indexOf('=')
            if (i < 0) continue
            val names = line.substring(0, i).split(",").map { it.trim().lowercase() }
            val num = Contacts.toIntl(line.substring(i + 1))
            if (num.length >= 7 && names.any { it.isNotEmpty() && (it == w || w.contains(it) || it.contains(w)) }) return num
        }
        return Contacts.find(c, who)
    }
}
