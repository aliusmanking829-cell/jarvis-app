package com.aliking.jarvis

import android.content.Context

object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
    fun get(c: Context, k: String, d: String = ""): String = p(c).getString(k, d) ?: d
    fun put(c: Context, k: String, v: String) { p(c).edit().putString(k, v).apply() }

    fun name(c: Context) = get(c, "name", "علی عثمان کنگ").ifBlank { "علی عثمان کنگ" }
    fun lang(c: Context) = get(c, "lang", "ur")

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
            val num = line.substring(i + 1).filter { it.isDigit() }
            if (num.length >= 7 && names.any { it.isNotEmpty() && (it == w || w.contains(it) || it.contains(w)) }) return num
        }
        return null
    }
}
