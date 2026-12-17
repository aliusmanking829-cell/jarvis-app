package com.aliking.jarvis

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

/** Tiny translator: English text -> Urdu / Hindi. English is the default. */
object T {
    fun t(c: Context, en: String): String {
        val l = Prefs.lang(c)
        if (l == "en") return en
        return (if (l == "hi") HI else UR)[en] ?: en
    }

    fun apply(c: Context, v: View) {
        if (Prefs.lang(c) == "en") return
        if (v is TextView) {
            val s = v.text?.toString() ?: ""
            if (s.isNotEmpty()) { val x = t(c, s); if (x != s) v.text = x }
            val h = v.hint?.toString() ?: ""
            if (h.isNotEmpty()) { val x = t(c, h); if (x != h) v.hint = x }
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) apply(c, v.getChildAt(i))
    }

    private const val CMDS_EN = "• Open YouTube, play a song, like, subscribe\n• Take a screenshot\n• Unlock phone / lock phone\n• Torch on / off\n• Volume up / down\n• Open WhatsApp, message brother\n• Read the screen / look with the camera\n• Call someone, answer call, speaker on\n• Brightness up / down\n• Which WhatsApp messages came\n• Ask ChatGPT / Claude / Gemini\n• Speak English / Urdu / Hindi\n• Ask any question"
    private const val ABOUT_EN = "Hello Jarvis  v2.0\n\nMade by: Ali Usman King (King Brand)\n\nThis app runs in the background, listens to your voice and does phone tasks for you.\n\nYour Gemini key and PIN stay encrypted on your phone only."
    fun cmds(c: Context) = if (Prefs.lang(c) == "en") CMDS_EN else t(c, "CMDS")
    fun about(c: Context) = if (Prefs.lang(c) == "en") ABOUT_EN else t(c, "ABOUT_BODY")

    fun sample(c: Context, l: String) = when (l) {
        "hi" -> "जी सर, मैं जार्विस हूँ।"
        "en" -> "Yes sir, I am Jarvis."
        else -> "جی سر، میں جارویس ہوں۔"
    }

    private val UR: Map<String, String> = mapOf(
        "Tell me about new WhatsApp messages and calls" to "نئے واٹس ایپ میسج اور کال کے بارے میں بتائیں", "Clear AI voice (Gemini, needs internet)" to "صاف AI آواز (Gemini، انٹرنیٹ چاہیے)",
        "Contacts and phone calls" to "رابطے اور فون کالز", "Modify system settings (brightness)" to "سسٹم سیٹنگ بدلنا (برائٹنس)", "Notification access (read WhatsApp)" to "نوٹیفکیشن تک رسائی (واٹس ایپ پڑھنا)",
        "Show neon edge light on screen" to "اسکرین کے کناروں پر نیون لائٹ دکھائیں", "📷  Look with camera" to "📷  کیمرے سے دیکھیں",
        "Start Jarvis first (tap the mic)" to "پہلے جارویس چلائیں (مائیک دبائیں)",
        "Choose a picture first, then edit it below" to "پہلے تصویر چنیں، پھر نیچے سے تبدیلی کریں",
        "Choose a picture first" to "پہلے تصویر چنیں", "📂  Choose picture" to "📂  تصویر چنیں", "Picture" to "تصویر",
        "Could not open the picture" to "تصویر نہیں کھلی", "What to write on the picture?" to "تصویر پر کیا لکھیں؟",
        "Saved to Gallery ✔ (Pictures/Jarvis)" to "Gallery میں Save ہو گئی ✔ (Pictures/Jarvis)", "Could not save" to "Save نہیں ہو سکی",
        "Gemini Key (free, from Google AI Studio)" to "Gemini Key (مفت، Google AI Studio سے)",
        "Voice style" to "آواز کا انداز", "🤖 Robot" to "🤖 روبوٹ", "Girl" to "لڑکی", "Normal" to "عام", "Boy" to "لڑکا", "Robot" to "روبوٹ",
        "Speaking speed" to "بولنے کی رفتار", "Slow" to "آہستہ", "Fast" to "تیز",
        "Voice volume" to "آواز کی بلندی", "Response style" to "جواب کا انداز",
        "Short" to "مختصر", "Balanced" to "درمیانہ", "Detailed" to "تفصیلی",
        "Personality" to "شخصیت", "Friendly (like a brother)" to "دوستانہ (بھائی جیسا)", "Funny" to "ہنس مکھ", "Serious" to "سنجیدہ",
        "Start listening when the app opens" to "ایپ کھلتے ہی جارویس سننا شروع کرے",
        "App language" to "ایپ کی زبان",
        "🔊  Choose from voice list" to "🔊  Voice list میں سے چنیں", "▶  Test voice" to "▶  آواز سنیں (Test)",
        "Memories — Jarvis remembers these, one per line" to "یادیں — جارویس انہیں یاد رکھے گا، ہر لائن ایک بات",
        "More about you (Profile)" to "آپ کے بارے میں اضافی (Profile)",
        "🗑  Clear chat history" to "🗑  Chat History صاف کریں",
        "Contacts — one per line:  bhai,بھائی=923001234567" to "Contacts — ہر لائن:  bhai,بھائی=923001234567",
        "Links — one per line:  Name=link" to "Links — ہر لائن:  نام=لنک",
        "Display" to "ڈسپلے", "⚫ Black" to "⚫ کالا", "⚪ White" to "⚪ سفید",
        "Talk to Jarvis…" to "جارویس سے بات کریں…", "Customize your AI experience" to "اپنا AI اپنے مطابق بنائیں",
        "Ask me anything..." to "کچھ بھی پوچھیں...", "💬  Chat" to "💬  چیٹ", "🖼  Create Image" to "🖼  تصویر بنائیں",
        "Here to help" to "مدد کے لیے حاضر", "Tap to Talk" to "بات کرنے کے لیے دبائیں",
        "Home" to "ہوم", "Chat" to "چیٹ", "History" to "ہسٹری", "Settings" to "سیٹنگز",
        "Essential instructions — Jarvis always follows these" to "ضروری ہدایات — جارویس ہمیشہ ان پر عمل کرے گا",
        "Phone lock PIN (numbers only, used by the unlock command)" to "فون لاک کا PIN (صرف نمبر، لاک کھولنے کے لیے)",
        "Show floating Jarvis icon on screen" to "اسکرین پر تیرتا ہوا جارویس آئیکن دکھائیں",
        "Voice commands you can say" to "یہ احکام بول سکتے ہیں",
        "Allow next missing permission" to "اگلی باقی اجازت دیں",
        "✔  Save" to "✔  محفوظ کریں",
        "AI SETTINGS" to "AI سیٹنگز", "Configure your AI assistant" to "اپنا AI اسسٹنٹ سیٹ کریں",
        "APP SETTINGS" to "ایپ سیٹنگز", "Appearance and behavior" to "شکل اور کام کرنے کا انداز",
        "ABOUT" to "ایپ کے بارے میں", "App information" to "ایپ کی معلومات",
        "Connections" to "کنکشنز", "Voice & language" to "آواز اور زبان", "Chats & memory" to "چیٹ اور یادیں",
        "Contacts" to "رابطے", "Links" to "لنکس", "Look & feel" to "ظاہری شکل", "Permissions" to "اجازتیں",
        "Auto control" to "آٹو کنٹرول", "About Hello Jarvis" to "ہیلو جارویس کے بارے میں",
        "Gemini key" to "Gemini key", "Ready" to "تیار", "Not set" to "نہیں ڈالی",
        "saved chats" to "محفوظ چیٹس", "numbers" to "نمبر", "links" to "لنکس", "Black" to "کالا", "White" to "سفید",
        "Quick actions and control" to "فوری کنٹرول", "Everything in one place" to "سب کچھ ایک جگہ",
        "Listening…" to "سن رہا ہوں…", "Thinking…" to "سوچ رہا ہوں…", "Speaking…" to "بول رہا ہوں…",
        "No chat yet.\nType above or tap the mic to talk." to "ابھی کوئی بات چیت نہیں۔\nاوپر لکھ کر یا مائیک دبا کر بات کریں۔",
        "History cleared" to "History صاف ہو گئی",
        "Saved ✔ (restart Jarvis if you changed the voice)" to "محفوظ ہو گیا ✔ (آواز بدلی ہو تو جارویس بند کر کے دوبارہ چلائیں)",
        "Add your Gemini key first, then press Save" to "پہلے Gemini key ڈالیں اور Save دبائیں",
        "Jarvis is running — now press Home and speak" to "جارویس چل پڑا — اب Home دبا کر بول سکتے ہیں",
        "Microphone permission is needed" to "مائیک کی اجازت کے بغیر جارویس نہیں چلے گا",
        "Voice service not found" to "Voice سروس نہیں ملی", "No voice found" to "کوئی voice نہیں ملی",
        "Choose voice" to "Voice چنیں", "Voice selected. Press Save" to "Voice چن لی۔ Save دبائیں", "Can't open" to "نہیں کھل سکا",
        "Microphone" to "مائیک", "Notifications" to "نوٹیفکیشن", "Display over other apps" to "دوسری ایپس کے اوپر دکھانا",
        "Battery: don't optimize" to "بیٹری: بچت بند", "Accessibility (phone control)" to "Accessibility (فون کنٹرول)",
        "Allowed ✅" to "اجازت ہے ✅", "Not allowed ❌ — tap to allow" to "اجازت نہیں ❌ — دبا کر دیں",
        "All permissions are allowed ✅" to "ساری اجازتیں مل چکی ہیں ✅",
        "Add links in Settings" to "Settings میں لنک ڈالیں",
        "Default voice" to "Default voice",
        "Saved. Say: \"Jarvis, ...\"" to "محفوظ ہو گیا",
        "Turn on Accessibility for Jarvis first (Settings → Permissions)" to "پہلے Accessibility آن کریں (Settings → Permissions)",
        "Sir, anything else?" to "سر، کچھ اور؟",
        "CMDS" to "• یوٹیوب کھولو، گانا لگاؤ، لائک کرو، سبسکرائب کرو\n• سکرین شاٹ لو\n• موبائل کا لاک کھولو / لاک کرو\n• ٹارچ آن / بند\n• آواز بڑھاؤ / کم کرو\n• واٹس ایپ کھولو، بھائی کو میسج کرو\n• اسکرین پڑھو / کیمرے سے دیکھو\n• کسی کو کال کرو، کال اٹھاؤ، سپیکر آن\n• برائٹنس کم / زیادہ\n• واٹس ایپ پر کس کا میسج آیا\n• ChatGPT / Claude / Gemini سے پوچھو\n• اردو / انگلش / ہندی میں بات کرو\n• کوئی بھی سوال پوچھیں",
        "ABOUT_BODY" to "Hello Jarvis  v2.0\n\nبنانے والے: Ali Usman King (King Brand)\n\nیہ ایپ بیک گراؤنڈ میں چل کر آپ کی آواز سنتی ہے اور فون کے کام خود کرتی ہے۔\n\nGemini key اور PIN صرف آپ کے فون میں انکرپٹڈ رہتے ہیں۔"
    )

    private val HI: Map<String, String> = mapOf(
        "Tell me about new WhatsApp messages and calls" to "नए व्हाट्सऐप मैसेज और कॉल के बारे में बताएँ", "Clear AI voice (Gemini, needs internet)" to "साफ़ AI आवाज़ (Gemini, इंटरनेट चाहिए)",
        "Contacts and phone calls" to "कॉन्टैक्ट्स और फ़ोन कॉल", "Modify system settings (brightness)" to "सिस्टम सेटिंग बदलना (ब्राइटनेस)", "Notification access (read WhatsApp)" to "नोटिफ़िकेशन एक्सेस (व्हाट्सऐप पढ़ना)",
        "Show neon edge light on screen" to "स्क्रीन के किनारों पर नीयॉन लाइट दिखाएँ", "📷  Look with camera" to "📷  कैमरे से देखें",
        "Start Jarvis first (tap the mic)" to "पहले जार्विस चलाएँ (माइक दबाएँ)",
        "Choose a picture first, then edit it below" to "पहले तस्वीर चुनें, फिर नीचे से बदलाव करें",
        "Choose a picture first" to "पहले तस्वीर चुनें", "📂  Choose picture" to "📂  तस्वीर चुनें", "Picture" to "तस्वीर",
        "Could not open the picture" to "तस्वीर नहीं खुली", "What to write on the picture?" to "तस्वीर पर क्या लिखें?",
        "Saved to Gallery ✔ (Pictures/Jarvis)" to "Gallery में Save हो गई ✔ (Pictures/Jarvis)", "Could not save" to "Save नहीं हो सकी",
        "Gemini Key (free, from Google AI Studio)" to "Gemini Key (मुफ़्त, Google AI Studio से)",
        "Voice style" to "आवाज़ का अंदाज़", "🤖 Robot" to "🤖 रोबोट", "Girl" to "लड़की", "Normal" to "सामान्य", "Boy" to "लड़का", "Robot" to "रोबोट",
        "Speaking speed" to "बोलने की रफ़्तार", "Slow" to "धीमी", "Fast" to "तेज़",
        "Voice volume" to "आवाज़ की तेज़ी", "Response style" to "जवाब का अंदाज़",
        "Short" to "छोटा", "Balanced" to "मध्यम", "Detailed" to "विस्तार से",
        "Personality" to "व्यक्तित्व", "Friendly (like a brother)" to "दोस्ताना (भाई जैसा)", "Funny" to "हँसमुख", "Serious" to "गंभीर",
        "Start listening when the app opens" to "ऐप खुलते ही जार्विस सुनना शुरू करे",
        "App language" to "ऐप की भाषा",
        "🔊  Choose from voice list" to "🔊  Voice list में से चुनें", "▶  Test voice" to "▶  आवाज़ सुनें (Test)",
        "Memories — Jarvis remembers these, one per line" to "यादें — जार्विस इन्हें याद रखेगा, हर लाइन एक बात",
        "More about you (Profile)" to "आपके बारे में अतिरिक्त (Profile)",
        "🗑  Clear chat history" to "🗑  Chat History साफ़ करें",
        "Contacts — one per line:  bhai,بھائی=923001234567" to "Contacts — हर लाइन:  bhai,भाई=923001234567",
        "Links — one per line:  Name=link" to "Links — हर लाइन:  नाम=लिंक",
        "Display" to "डिस्प्ले", "⚫ Black" to "⚫ काला", "⚪ White" to "⚪ सफ़ेद",
        "Talk to Jarvis…" to "जार्विस से बात करें…", "Customize your AI experience" to "अपना AI अपने हिसाब से बनाएँ",
        "Ask me anything..." to "कुछ भी पूछें...", "💬  Chat" to "💬  चैट", "🖼  Create Image" to "🖼  तस्वीर बनाएँ",
        "Here to help" to "मदद के लिए हाज़िर", "Tap to Talk" to "बात करने के लिए दबाएँ",
        "Home" to "होम", "Chat" to "चैट", "History" to "हिस्ट्री", "Settings" to "सेटिंग्स",
        "Essential instructions — Jarvis always follows these" to "ज़रूरी हिदायतें — जार्विस हमेशा इन पर अमल करेगा",
        "Phone lock PIN (numbers only, used by the unlock command)" to "फ़ोन लॉक का PIN (सिर्फ़ नंबर, लॉक खोलने के लिए)",
        "Show floating Jarvis icon on screen" to "स्क्रीन पर तैरता हुआ जार्विस आइकन दिखाएँ",
        "Voice commands you can say" to "ये आदेश बोल सकते हैं",
        "Allow next missing permission" to "अगली बाक़ी इजाज़त दें",
        "✔  Save" to "✔  सेव करें",
        "AI SETTINGS" to "AI सेटिंग्स", "Configure your AI assistant" to "अपना AI असिस्टेंट सेट करें",
        "APP SETTINGS" to "ऐप सेटिंग्स", "Appearance and behavior" to "रूप और काम करने का तरीक़ा",
        "ABOUT" to "ऐप के बारे में", "App information" to "ऐप की जानकारी",
        "Connections" to "कनेक्शन", "Voice & language" to "आवाज़ और भाषा", "Chats & memory" to "चैट और यादें",
        "Contacts" to "संपर्क", "Links" to "लिंक", "Look & feel" to "रूप-रंग", "Permissions" to "इजाज़तें",
        "Auto control" to "ऑटो कंट्रोल", "About Hello Jarvis" to "हेलो जार्विस के बारे में",
        "Gemini key" to "Gemini key", "Ready" to "तैयार", "Not set" to "नहीं डाली",
        "saved chats" to "सेव चैट", "numbers" to "नंबर", "links" to "लिंक", "Black" to "काला", "White" to "सफ़ेद",
        "Quick actions and control" to "तुरंत कंट्रोल", "Everything in one place" to "सब कुछ एक जगह",
        "Listening…" to "सुन रहा हूँ…", "Thinking…" to "सोच रहा हूँ…", "Speaking…" to "बोल रहा हूँ…",
        "No chat yet.\nType above or tap the mic to talk." to "अभी कोई बात-चीत नहीं।\nऊपर लिखें या माइक दबाकर बात करें।",
        "History cleared" to "History साफ़ हो गई",
        "Saved ✔ (restart Jarvis if you changed the voice)" to "सेव हो गया ✔ (आवाज़ बदली हो तो जार्विस बंद करके दोबारा चलाएँ)",
        "Add your Gemini key first, then press Save" to "पहले Gemini key डालें और Save दबाएँ",
        "Jarvis is running — now press Home and speak" to "जार्विस चल पड़ा — अब Home दबाकर बोल सकते हैं",
        "Microphone permission is needed" to "माइक की इजाज़त के बिना जार्विस नहीं चलेगा",
        "Voice service not found" to "Voice सर्विस नहीं मिली", "No voice found" to "कोई voice नहीं मिली",
        "Choose voice" to "Voice चुनें", "Voice selected. Press Save" to "Voice चुन ली। Save दबाएँ", "Can't open" to "नहीं खुल सका",
        "Microphone" to "माइक", "Notifications" to "नोटिफ़िकेशन", "Display over other apps" to "दूसरे ऐप्स के ऊपर दिखाना",
        "Battery: don't optimize" to "बैटरी: बचत बंद", "Accessibility (phone control)" to "Accessibility (फ़ोन कंट्रोल)",
        "Allowed ✅" to "इजाज़त है ✅", "Not allowed ❌ — tap to allow" to "इजाज़त नहीं ❌ — दबाकर दें",
        "All permissions are allowed ✅" to "सारी इजाज़तें मिल चुकी हैं ✅",
        "Add links in Settings" to "Settings में लिंक डालें",
        "Default voice" to "Default voice",
        "Turn on Accessibility for Jarvis first (Settings → Permissions)" to "पहले Accessibility ऑन करें (Settings → Permissions)",
        "Sir, anything else?" to "सर, कुछ और?",
        "CMDS" to "• यूट्यूब खोलो, गाना लगाओ, लाइक करो, सब्सक्राइब करो\n• स्क्रीनशॉट लो\n• मोबाइल का लॉक खोलो / लॉक करो\n• टॉर्च ऑन / बंद\n• आवाज़ बढ़ाओ / कम करो\n• व्हाट्सऐप खोलो, भाई को मैसेज करो\n• स्क्रीन पढ़ो / कैमरे से देखो\n• किसी को कॉल करो, कॉल उठाओ, स्पीकर ऑन\n• ब्राइटनेस कम / ज़्यादा\n• व्हाट्सऐप पर किसका मैसेज आया\n• ChatGPT / Claude / Gemini से पूछो\n• उर्दू / अंग्रेज़ी / हिंदी में बात करो\n• कोई भी सवाल पूछें",
        "ABOUT_BODY" to "Hello Jarvis  v2.0\n\nबनाने वाले: Ali Usman King (King Brand)\n\nयह ऐप बैकग्राउंड में चलकर आपकी आवाज़ सुनता है और फ़ोन के काम ख़ुद करता है।\n\nGemini key और PIN सिर्फ़ आपके फ़ोन में एन्क्रिप्टेड रहते हैं।"
    )
}
