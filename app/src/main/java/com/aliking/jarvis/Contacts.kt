package com.aliking.jarvis

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract

/** Finds a phone number from the phone's own contact list by name (Urdu / Hindi / English). */
object Contacts {
    private fun norm(s: String) = s.lowercase().replace("ي", "ی").replace("ك", "ک").replace("ۃ", "ہ").replace("ە", "ہ")
        .replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()

    private val SKIP = setOf("کے", "کی", "کا", "کو", "ke", "ki", "ka", "ko", "के", "की", "का", "को", "the", "to")

    fun toIntl(raw: String): String {
        val d = raw.filter { it.isDigit() }
        return when {
            d.startsWith("00") -> d.substring(2)
            d.startsWith("0") -> "92" + d.substring(1)
            else -> d
        }
    }

    fun find(ctx: Context, who: String): String? {
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val w = norm(who)
        if (w.isEmpty()) return null
        val toks = w.split(" ").filter { it.isNotEmpty() && it !in SKIP }
        if (toks.isEmpty()) return null
        var best: String? = null
        var bestScore = 0
        try {
            ctx.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = norm(c.getString(0) ?: continue)
                    val num = c.getString(1) ?: continue
                    val nt = name.split(" ").filter { it.isNotEmpty() && it !in SKIP }
                    val score = when {
                        name == w -> 100
                        toks.all { t -> name.contains(t) } -> 60 + toks.size - (nt.size - toks.size).coerceAtLeast(0)
                        else -> 0
                    }
                    if (score > bestScore) { bestScore = score; best = num }
                }
            }
        } catch (e: Exception) { }
        return best?.let { toIntl(it) }
    }
}
