package com.aliking.jarvis

/** Understands common commands on the phone itself (no internet wait) so Jarvis acts the moment you stop speaking. */
object Quick {
    class Cmd(val kind: String, val arg: String = "", val like: Boolean = false, val sub: Boolean = false, val app: String = "")

    private val YT = listOf("یوٹیوب", "یوٹوب", "یوٹیوپ", "youtube", "यूट्यूब", "यूटयूब")
    private val OPEN = listOf("کھول", "اوپن", "open", "खोल", "اوپین")
    private val SONG = listOf("سونگ", "song", "گانا", "گانے", "گانہ", "غزل", "نعت", "ویڈیو", "video", "गाना", "सॉन्ग", "play", "پلے", "چلا", "لگا", "लगा", "चला", "सुना", "سنا")
    private val LIKE = listOf("لائک", "لائیک", "like", "लाइक", "پسند")
    private val SUB = listOf("سبسکرائب", "سبسکراب", "سبسکرایب", "subscribe", "सब्सक्राइब", "سبسکراٸب")
    private val SHOT = listOf("اسکرینشاٹ", "سکرینشاٹ", "سکریںشاٹ", "اسکریںشاٹ", "اسکرینشارٹ", "screenshot", "स्क्रीनशॉट", "स्क्रीनशाट")
    private val LOCKW = listOf("لاک", "lock", "लॉक", "लाक")
    private val UNL = listOf("کھول", "unlock", "انلاک", "ان لاک", "अनलॉक", "खोल", "اوپن", "open")
    private val TORCH = listOf("ٹارچ", "torch", "flashlight", "टॉर्च", "ٹورچ", "فلیش")
    private val OFFW = listOf("بند", "off", "بجھا", "बंद", "بجھاؤ")
    private val VOL = listOf("والیوم", "volume", "वॉल्यूम", "ولیوم")
    private val UPW = listOf("بڑھ", "زیادہ", "اوپر", "up", "बढ़", "बढ", "اونچی")
    private val DOWNW = listOf("کم", "نیچے", "down", "घटा", "कम")
    private val BRI = listOf("برائٹ", "bright", "روشنی", "بیکلائٹ", "backlight", "ब्राइट", "रोशनी", "چمک")
    private val CALLW = listOf("کال", "call", "कॉल", "काल", "فونکر", "فونلگا", "ملاؤ", "ملادو", "मिला", "फोन")
    private val CALLV = listOf("کرو", "کردو", "کریں", "لگا", "ملا", "karo", "call", "करो", "लगा", "मिला", "کر")
    private val ANSW = listOf("اٹھا", "اٹینڈ", "یسکر", "attend", "answer", "pickup", "उठा", "रिसीव", "receive", "ریسیو", "اٹھالو")
    private val REJ = listOf("کاٹ", "reject", "decline", "کالبند", "کالختم", "endcall", "hangup", "कट", "बंद कर")
    private val SPK = listOf("سپیکر", "اسپیکر", "speaker", "स्पीकर", "لاؤڈ", "لاوڈ", "loudspeaker")
    private val CALL_STOP = setOf("کال", "کرو", "کر", "دو", "کریں", "کیجیے", "کو", "اور", "فون", "لگاؤ", "لگا", "ملاؤ", "ملا", "سپیکر", "اسپیکر", "لاؤڈ", "لاوڈ", "آن", "on", "call", "to", "ko", "karo", "kar", "do", "speaker", "loudspeaker", "and", "please", "jarvis", "جارویس", "جاروس", "پر", "پہ", "سے", "ذرا", "कॉल", "करो", "कर", "दो", "को", "और", "स्पीकर", "ऑन", "फोन", "लगाओ", "जार्विस", "میں", "پھر", "بھی", "اب", "نمبر", "لگادو", "ملادو")
    private val AIAPPS = mapOf("chatgpt" to "chatgpt", "چیٹجیپیٹی" to "chatgpt", "چیٹجیپی" to "chatgpt", "چیٹجی" to "chatgpt", "चैटजीपीटी" to "chatgpt", "चैटजीपी" to "chatgpt",
        "claude" to "claude", "کلاڈ" to "claude", "کلود" to "claude", "کلاؤڈ" to "claude", "क्लाउड" to "claude",
        "gemini" to "gemini", "جیمینی" to "gemini", "جیمنی" to "gemini", "جیمینائی" to "gemini", "जेमिनी" to "gemini")
    private val TASKW = listOf("بنا", "بنو", "لکھ", "پوچھ", "سرچ", "ask", "make", "create", "generate", "write", "تصویر", "فوٹو", "photo", "image", "picture", "کہو", "کہہ", "بتا", "बना", "लिख", "पूछ", "फोटो")
    private val MSG = listOf("میسج", "پیغام", "بھیج", "message", "msg", "کال", "call", "मैसेज", "भेज", "कॉल")
    private val STOPQ = setOf("یوٹیوب", "یوٹوب", "youtube", "یو", "ٹیوب", "پر", "میں", "کھولو", "کھول", "اوپن", "open", "کرو", "کر", "دو", "دیں", "کریں", "کیجیے", "چلاؤ", "چلا", "لگاؤ", "لگا", "لگادو", "سونگ", "song", "گانا", "گانے", "سرچ", "search", "پلے", "play", "لائک", "like", "سبسکرائب", "subscribe", "چینل", "کو", "ویڈیو", "video", "اور", "پھر", "ذرا", "جارویس", "جاروس", "jarvis", "سنو", "تو", "اس", "اسے", "کا", "کی", "کے", "ایک", "ہے", "سنا", "سناؤ", "लगाओ", "चलाओ", "गाना", "सॉन्ग", "पर", "में", "खोलो", "करो", "यूट्यूब", "जार्विस", "और", "फिर", "को", "चैनल", "लाइक", "सब्सक्राइब", "सुनाओ", "एक")

    private fun flat(t: String) = t.lowercase().replace(" ", "").replace("ي", "ی").replace("ك", "ک").replace("ۃ", "ہ")
    private fun any(f: String, l: List<String>) = l.any { f.contains(it.replace(" ", "")) }

    fun parse(text: String): List<Cmd>? {
        val f = flat(text)
        if (f.isEmpty()) return null

        if (any(f, SHOT)) return listOf(Cmd("phone", "screenshot"))

        // brightness (backlight)
        if (any(f, BRI) && !any(f, TORCH)) {
            return listOf(Cmd("phone", when {
                any(f, listOf("فل", "full", "max", "پوری", "مکمل", "زیادہسےزیادہ", "सबसे ज्यादा")) -> "brightness_max"
                any(f, listOf("بالکلکم", "min", "lowest", "سبسےکم", "बिल्कुल कम")) || any(f, OFFW) -> "brightness_min"
                any(f, DOWNW) || f.contains("low") -> "brightness_down"
                else -> "brightness_up"
            }))
        }

        // change the speaking language
        val talk = any(f, listOf("بات", "بول", "speak", "talk", "baat", "bol", "बात", "बोल", "جواب", "reply"))
        if (talk) {
            val ur = any(f, listOf("اردو", "urdu", "उर्दू"))
            val en = any(f, listOf("انگلش", "انگریزی", "انگریز", "english", "इंग्लिश", "अंग्रेज"))
            val hi = any(f, listOf("ہندی", "hindi", "हिंदी", "हिन्दी"))
            if (ur && !en && !hi) return listOf(Cmd("lang", "ur"))
            if (en && !ur && !hi) return listOf(Cmd("lang", "en"))
            if (hi && !ur && !en) return listOf(Cmd("lang", "hi"))
        }

        // phone calls
        val callw = any(f, CALLW)
        val spk = any(f, SPK)
        if (callw && any(f, ANSW)) return if (spk) listOf(Cmd("phone", "answer_call"), Cmd("phone", "speaker_on")) else listOf(Cmd("phone", "answer_call"))
        if (callw && any(f, REJ)) return listOf(Cmd("phone", "end_call"))
        if (spk && !callw) return listOf(Cmd("phone", if (any(f, OFFW)) "speaker_off" else "speaker_on"))
        if (callw && any(f, CALLV) && f.length < 70) {
            val toks = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() && !CALL_STOP.contains(it.lowercase()) }.toMutableList()
            while (toks.isNotEmpty() && (toks.first() in setOf("کے", "کی", "ke", "ki", "के", "की"))) toks.removeAt(0)
            while (toks.isNotEmpty() && (toks.last() in setOf("کے", "کی", "ke", "ki", "के", "की"))) toks.removeAt(toks.size - 1)
            if (toks.isNotEmpty() && toks.size <= 4) return listOf(Cmd("call", toks.joinToString(" "), like = spk))
        }

        // WhatsApp: who messaged me
        if (any(f, listOf("واٹس", "whatsapp", "व्हाट्स", "वाट्स")) && any(f, listOf("میسج", "message", "مسیج", "मैसेज", "پیغام", "وائس", "voice")) &&
            any(f, listOf("کسکس", "کسنے", "کون", "kisne", "kiskis", "kaun", "who", "آئے", "آیا", "آئی", "نئے", "new", "unread", "कौन", "किसने", "किसकिस", "आए")))
            return listOf(Cmd("notif", "list"))

        // other AI apps: ChatGPT / Claude / Gemini
        var aiApp = ""
        for ((k, v) in AIAPPS) if (f.contains(k)) { aiApp = v; break }
        if (aiApp.isNotEmpty() && (!any(f, OPEN) || any(f, TASKW))) return listOf(Cmd("ai", text.trim(), app = aiApp))
        if (any(f, listOf("سیو", "محفوظ", "save", "सेव")) && any(f, listOf("فوٹو", "تصویر", "پکچر", "photo", "image", "picture", "फोटो", "तस्वीर")))
            return listOf(Cmd("phone", "save_image"))

        val screenWord = any(f, listOf("اسکرین", "سکرین", "screen", "स्क्रीन"))
        val seeWord = any(f, listOf("پڑھ", "دیکھ", "read", "padh", "dekh", "पढ़", "पढ", "देख"))
        if (screenWord && seeWord && !any(f, listOf("scroll", "سکرول"))) return listOf(Cmd("vision", "screen"))
        if (any(f, listOf("کیمر", "camera", "कैमर")) && (seeWord || any(f, listOf("look", "scan", "پہچان", "بتا", "बता")))) return listOf(Cmd("vision", "camera"))

        val hasLock = any(f, LOCKW)
        if (f.contains("unlock") || f.contains("انلاک") || f.contains("अनलॉक") || (hasLock && any(f, UNL))) return listOf(Cmd("phone", "unlock"))
        if (hasLock && (f.contains("کرو") || f.contains("کر") || f.contains("कर") || f.contains("now"))) return listOf(Cmd("phone", "lock"))

        if (any(f, TORCH)) return listOf(Cmd("phone", if (any(f, OFFW)) "torch_off" else "torch_on"))
        if (any(f, VOL) || ((f.contains("آواز") || f.contains("आवाज़") || f.contains("आवाज")) && (any(f, UPW) || any(f, DOWNW)) && !f.contains("اپنی") )) {
            if (any(f, UPW)) return listOf(Cmd("phone", "vol_up"))
            if (any(f, DOWNW)) return listOf(Cmd("phone", "vol_down"))
        }

        val yt = any(f, YT)
        val like = any(f, LIKE)
        val sub = any(f, SUB)
        val song = any(f, SONG)
        val open = any(f, OPEN)
        val msg = any(f, MSG)

        if (msg) return null
        val songStrong = any(f, listOf("سونگ", "song", "گانا", "گانے", "گانہ", "غزل", "نعت", "गाना", "सॉन्ग", "پلے", "play"))
        val act = open || song || any(f, listOf("سرچ", "search", "دیکھ", "देख", "खोज"))
        if (yt && !act && !like && !sub) return null
        if (yt || (songStrong && !open)) {
            val q = query(text)
            val wantsPlay = song || q.isNotBlank()
            if (!yt && q.isBlank()) return null
            return listOf(Cmd("youtube", if (wantsPlay) q else "", like, sub))
        }
        if (like && !sub && f.length < 25) return listOf(Cmd("phone", "like"))
        if (sub && f.length < 30) return listOf(Cmd("phone", "subscribe"))

        if (open) {
            val apps = mapOf("واٹسایپ" to "whatsapp", "واٹساپ" to "whatsapp", "whatsapp" to "whatsapp", "व्हाट्सऐप" to "whatsapp", "वाट्सऐप" to "whatsapp",
                "کروم" to "chrome", "chrome" to "chrome", "क्रोम" to "chrome", "کیمرہ" to "camera", "camera" to "camera", "कैमरा" to "camera",
                "سیٹنگ" to "settings", "settings" to "settings", "सेटिंग" to "settings", "جیمیل" to "gmail", "gmail" to "gmail",
                "چیٹجیپیٹی" to "chatgpt", "chatgpt" to "chatgpt", "کلاڈ" to "claude", "claude" to "claude", "جیمینی" to "gemini", "gemini" to "gemini",
                "میپس" to "maps", "maps" to "maps", "فیسبک" to "facebook", "facebook" to "facebook", "انسٹاگرام" to "instagram", "instagram" to "instagram")
            for ((k, v) in apps) if (f.contains(k)) return listOf(Cmd("open", v, app = v))
        }
        return null
    }

    /** Song / video words left after removing command words. */
    private fun query(text: String): String {
        val toks = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
        fun stop(w: String) = STOPQ.contains(w.lowercase())
        while (toks.isNotEmpty() && stop(toks.first())) toks.removeAt(0)
        while (toks.isNotEmpty() && stop(toks.last())) toks.removeAt(toks.size - 1)
        return toks.joinToString(" ")
    }
}
