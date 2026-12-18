package com.aliking.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.animation.ObjectAnimator
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.json.JSONObject
import java.util.Locale

class JarvisService : Service() {

    companion object {
        @Volatile var running = false
        @Volatile var state = "idle"
        val chat = StringBuilder()
        var listener: ((String, String) -> Unit)? = null
        private val ui = Handler(Looper.getMainLooper())
        @Volatile var appVisible = false
        @Volatile var instance: JarvisService? = null
        fun bubbleRefresh() { ui.post { instance?.updateBubble() } }
        fun sayExternal(t: String) { ui.post { instance?.sayText(t) } }
        fun visionExternal(arg: String) { ui.post { instance?.visionFromApp(arg) } }
        fun onWhatsApp(i: JarvisNotifications.Item) { ui.post { instance?.announce(i) } }
        fun onIncomingCall(who: String) { ui.post { instance?.announceCall(who) } }

        fun emit(role: String, text: String) {
            if (role == "user") chat.append("\n🧑  ").append(text).append("\n")
            if (role == "jarvis") chat.append("🤖  ").append(text).append("\n")
            if (role == "state") state = text
            ui.post { listener?.invoke(role, text) }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private fun L(en: String, ur: String, hi: String) = when (Prefs.vlang(this)) { "hi" -> hi; "en" -> en; else -> ur }
    private fun more(): String = L("Sir, anything else?", "سر، کچھ اور؟", "सर, कुछ और?")
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speaking = false
    private var busy = false
    private var stopped = false
    private var pending: JSONObject? = null
    private var wakeOnlyUntil = 0L
    private var warnedOverlay = false
    private val hist = mutableListOf<Pair<String, String>>()
    private var audio: AudioManager? = null
    private var busySince = 0L
    private var speakSince = 0L
    private var lastListen = 0L
    private val dog = object : Runnable {
        override fun run() {
            if (stopped) return
            val now = System.currentTimeMillis()
            if (busy && now - busySince > 40000) { busy = false; pending = null }
            if (speaking && now - speakSince > 90000) { speaking = false; try { tts?.stop() } catch (e: Exception) { } }
            if (!busy && !speaking && now - lastListen > 25000) startListening()
            main.postDelayed(this, 10000)
        }
    }

    private val YES = listOf("ہاں", "جی", "جی ہاں", "yes", "haan", "han", "ji", "ok", "okay", "اوکے", "ٹھیک", "بھیج دو", "بھیج دیں", "بھیجو", "بھیج", "send", "bhej do", "bhejo", "کر دو", "بھیج دے", "हाँ", "हां", "जी", "ठीक", "भेज दो")
    private val NO = listOf("نہیں", "نہ", "نا ", "no", "nahi", "nahin", "نہ کرو", "رک", "نہیں بھیجو", "नहीं", "मत", "रुको")
    private val WAKE = listOf("جارویس", "جاروس", "جارویز", "جارویس", "jarvis", "जार्विस", "जारविस", "जार्वीस", "جاروز", "جارِس")
    private val MEDIA_QUIET_MS = 10 * 60 * 1000L

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val t = tts!!
                applyTtsLang()
                applyVoice()
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { main.post { emit("state", "speaking"); pulse(true) } }
                    override fun onDone(id: String?) { main.post { speaking = false; afterSpeak() } }
                    @Deprecated("x") override fun onError(id: String?) { main.post { speaking = false; afterSpeak() } }
                })
                ttsReady = true
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        startFg()
        if (wl == null) try {
            wl = (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "jarvis:svc")
            wl?.acquire()
        } catch (e: Exception) { }
        running = true
        updateBubble()
        stopped = false
        muteBeep(true)
        main.removeCallbacks(dog); main.postDelayed(dog, 10000)
        emit("state", "listening")
        val typed = intent?.getStringExtra("typed")
        if (!typed.isNullOrBlank()) {
            handle(typed, typed = true)
        } else if (!speaking && !busy) {
            greetOnce()
            startListening()
        }
        return START_STICKY
    }

    private var wl: android.os.PowerManager.WakeLock? = null
    private var greeted = false
    private fun greetOnce() {
        if (greeted) return
        greeted = true
        speak(L("Yes sir, I am listening.", "جی سر، میں سن رہا ہوں۔", "जी सर, मैं सुन रहा हूँ।"))
    }

    private fun applyTtsLang() {
        val t = tts ?: return
        val want = when (Prefs.vlang(this)) { "hi" -> Locale("hi", "IN"); "en" -> Locale("en", "IN"); else -> Locale("ur", "PK") }
        var r = t.setLanguage(want)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            r = t.setLanguage(Locale("hi", "IN"))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) t.setLanguage(Locale.ENGLISH)
        }
        applyVoice()
    }

    private fun applyVoice() {
        val t = tts ?: return
        val pitch = when (Prefs.get(this, "pitch", "robot")) { "boy" -> 0.8f; "normal" -> 1.0f; "girl" -> 1.25f; else -> 0.55f }
        val speed = when (Prefs.get(this, "speed", "normal")) { "slow" -> 0.8f; "fast" -> 1.15f; else -> 0.95f }
        t.setPitch(pitch); t.setSpeechRate(speed)
        val vn = Prefs.get(this, "voice")
        if (vn.isNotBlank()) {
            try { t.voices?.firstOrNull { it.name == vn }?.let { t.voice = it } } catch (e: Exception) { }
        }
    }

    private fun startFg() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("jarvis", "Jarvis", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, JarvisService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "jarvis")
            .setContentTitle(L("JARVIS is listening", "JARVIS سن رہا ہے", "JARVIS सुन रहा है"))
            .setContentText(L("Say: open YouTube, play a song, take a screenshot…", "بولیں: یوٹیوب چلاؤ، سکرین شاٹ لو…", "बोलिए: यूट्यूब चलाओ, स्क्रीनशॉट लो…"))
            .setSmallIcon(R.drawable.ic_mic)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, L("Stop", "بند کریں", "बंद करें"), stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, n)
    }

    private fun muteBeep(on: Boolean) {
        try {
            audio?.adjustStreamVolume(
                AudioManager.STREAM_NOTIFICATION,
                if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0
            )
        } catch (e: Exception) { }
    }

    // ---------------- listening ----------------
    private fun startListening() {
        if (stopped || speaking || busy) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            emit("jarvis", L("Speech recognition (Google) is not available on this phone.", "اس فون پر آواز پہچاننے والی سروس (Google) نہیں ملی۔", "इस फ़ोन पर आवाज़ पहचानने वाली सर्विस (Google) नहीं मिली।"))
            return
        }
        lastListen = System.currentTimeMillis()
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer!!.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) { emit("state", "listening") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                private var lastPart = ""
                private var partRunnable: Runnable? = null
                private var fired = false
                override fun onPartialResults(p: Bundle?) {
                    val t = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                    if (t.isBlank() || fired) return
                    lastPart = t
                    partRunnable?.let { main.removeCallbacks(it) }
                    val r = Runnable {
                        if (!fired && !busy && !speaking && Quick.parse(lastPart) != null) {
                            fired = true
                            try { recognizer?.cancel() } catch (e: Exception) { }
                            handle(lastPart)
                        }
                    }
                    partRunnable = r
                    main.postDelayed(r, 450)   // same words for 0.45 s = he has finished
                }
                override fun onEvent(t: Int, p: Bundle?) {}
                override fun onResults(r: Bundle?) {
                    partRunnable?.let { main.removeCallbacks(it) }
                    if (fired) return
                    val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    val conf = r?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)?.firstOrNull() ?: 1f
                    // background noise / far voices usually come with a very low confidence: ignore them
                    if (!t.isNullOrBlank() && conf > 0.01f && conf < 0.35f && !isWake(t)) { restartSoon(200); return }
                    if (!t.isNullOrBlank()) handle(t) else restartSoon(300)
                }
                override fun onError(e: Int) {
                    when (e) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            emit("jarvis", L("Microphone permission is missing.", "مائیک کی اجازت نہیں ہے۔", "माइक की इजाज़त नहीं है।")); stopSelf()
                        }
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> restartSoon(250)
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> restartSoon(1200)
                        else -> restartSoon(1500)
                    }
                }
            })
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, when (Prefs.vlang(this)) { "hi" -> "hi-IN"; "en" -> "en-IN"; else -> "ur-PK" })
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            recognizer!!.startListening(i)
        } catch (e: Exception) {
            restartSoon(2000)
        }
    }

    private fun restartSoon(ms: Long) {
        if (stopped) return
        main.postDelayed({ startListening() }, ms)
    }

    private fun afterSpeak() {
        if (stopped) return
        pulse(false)
        emit("state", "listening")
        restartSoon(300)
    }

    // ---------------- thinking ----------------
    private fun isWake(t: String): Boolean {
        val l = t.lowercase()
        return WAKE.any { l.contains(it.lowercase()) }
    }

    private fun has(t: String, words: List<String>): Boolean {
        val l = " " + t.lowercase().trim() + " "
        return words.any { l.contains(" " + it.trim().lowercase() + " ") || l.trim() == it.trim().lowercase() }
    }

    private fun handle(text: String, typed: Boolean = false) {
        // after music started, only react when "Jarvis" is said (so the song does not give commands)
        if (!typed && System.currentTimeMillis() < wakeOnlyUntil && pending == null && !isWake(text)) {
            restartSoon(300); return
        }
        val quick = Quick.parse(text)
        val secret = quick?.any { it.kind == "phone" && it.arg == "unlock" } == true
        if (secret) emit("user", "🔓 ••••") else { emit("user", text); Prefs.addHistory(this, text) }

        val p = pending
        if (p != null) {
            pending = null
            val isCall = p.optString("action") == "incoming_call"
            if (p.optString("action") == "wa_read") {
                if (has(text, YES)) readNotifs() else speak(L("Okay sir.", "ٹھیک ہے سر۔", "ठीक है सर।"))
                return
            }
            if (has(text, YES)) { execute(p); speak(if (isCall) ack() else done(p)); return }
            if (has(text, NO)) {
                if (isCall) PhoneControl.run(this, "end_call")
                speak(L("Okay, cancelled.", "ٹھیک ہے، منسوخ کر دیا۔", "ठीक है, रद्द कर दिया।")); return
            }
        }
        // common commands are done at once, without waiting for the internet
        if (quick != null) { recognizer?.cancel(); runQuick(quick); return }
        busy = true
        busySince = System.currentTimeMillis()
        emit("state", "thinking")
        recognizer?.cancel()
        Thread {
            val r = Brain.ask(this, text, hist)
            main.post {
                busy = false
                hist.add("user" to text)
                hist.add("model" to r.toString())
                respond(r)
            }
        }.start()
    }

    private fun done(p: JSONObject) = L("Sending.", "بھیج رہا ہوں۔", "भेज रहा हूँ।")

    fun sayText(t: String) {
        val msg = if (t.isBlank()) L("Sorry sir, I could not see it clearly.", "معاف کیجیے سر، مجھے صاف نظر نہیں آیا۔", "माफ़ कीजिए सर, मुझे साफ़ नहीं दिखा।") else t
        emit("jarvis", msg)
        speak(msg + " " + more())
    }

    fun visionFromApp(arg: String) {
        if (arg == "screen" && JarvisAccessibility.inst != null) {
            PhoneControl.run(this, "home")   // leave Jarvis so the other screen is what gets read
            main.postDelayed({ runVision("screen") }, 1300)
        } else runVision(arg)
    }

    private fun runVision(arg: String) {
        warnOverlay()
        if (arg == "screen") {
            if (JarvisAccessibility.inst == null) {
                speak(L("Please turn on Accessibility for Jarvis in Settings, Permissions.", "پہلے Settings، Permissions میں Accessibility آن کریں۔", "पहले Settings, Permissions में Accessibility ऑन करें।")); return
            }
            emit("state", "thinking")
            Vision.screen(this) { ans -> main.post { sayText(ans) } }
        } else {
            speak(L("Opening the camera. Show me the thing.", "کیمرہ کھول رہا ہوں، چیز دکھائیں۔", "कैमरा खोल रहा हूँ, चीज़ दिखाइए।"))
            try { startActivity(Intent(this, LookActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
        }
    }

    private fun ack() = more()

    private fun runQuick(cmds: List<Quick.Cmd>) {
        if (cmds.size == 1 && cmds[0].kind == "vision") { runVision(cmds[0].arg); return }
        warnOverlay()
        var ok = true
        var noAcc = false
        var media = false
        var say: String? = null
        var aiPrompt: String? = null
        for (c in cmds) {
            when (c.kind) {
                "lang" -> { Prefs.put(this, "vlang", c.arg); applyTtsLang(); say = L("Okay, I will speak English now. ", "ٹھیک ہے، اب میں اردو میں بات کروں گا۔ ", "ठीक है, अब मैं हिंदी में बात करूँगा। ") + more() }
                "notif" -> { readNotifs(); return }
                "call" -> {
                    val num = Prefs.findNumber(this, c.arg)
                    if (num == null) { speak(L("I could not find ${c.arg} in contacts. Please allow Contacts in Permissions.", "${c.arg} رابطوں میں نہیں ملا۔ Permissions میں Contacts کی اجازت دیں۔", "${c.arg} कॉन्टैक्ट्स में नहीं मिला। Permissions में Contacts की इजाज़त दें।")); return }
                    Actions.call(this, num, c.like)
                    say = L("Calling ${c.arg}.", "${c.arg} کو کال کر رہا ہوں۔", "${c.arg} को कॉल कर रहा हूँ।")
                }
                "ai" -> {
                    if (JarvisAccessibility.inst == null) { noAcc = true }
                    else if (!Actions.openApp(this, c.app)) { ok = false }
                    else {
                        aiPrompt = c.arg
                        say = L("Opening ${c.app} and sending your request, sir.", "${c.app} کھول کر آپ کی بات بھیج رہا ہوں سر۔", "${c.app} खोलकर आपकी बात भेज रहा हूँ सर।")
                    }
                }
                "youtube" -> { Actions.youtube(this, c.arg, c.like, c.sub); if (c.arg.isNotBlank()) media = true }
                "open" -> if (!Actions.openApp(this, c.app)) ok = false
                "phone" -> {
                    if (c.arg.startsWith("brightness") && !PhoneControl.canWriteSettings(this)) { needWrite(); return }
                    if (c.arg == "unlock" && Prefs.get(this, "pin").isBlank()) {
                        speak(L("Please save your phone PIN in Settings, Auto control.", "پہلے Settings، Auto control میں فون کا PIN محفوظ کریں۔", "पहले Settings, Auto control में फ़ोन का PIN सेव करें।")); return
                    }
                    if (c.arg == "unlock") main.postDelayed({
                        if ((getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked)
                            speak(L("Sorry sir, I could not unlock. Please check the PIN in Settings, Auto control.", "معاف کیجیے سر، لاک نہیں کھل سکا۔ Settings، Auto control میں PIN چیک کریں۔", "माफ़ कीजिए सर, लॉक नहीं खुला। Settings, Auto control में PIN चेक करें।"))
                    }, 12000)
                    if (!PhoneControl.run(this, c.arg)) { ok = false; if (PhoneControl.needsAccessibility(c.arg) && JarvisAccessibility.inst == null) noAcc = true }
                }
            }
        }
        if (media) wakeOnlyUntil = System.currentTimeMillis() + MEDIA_QUIET_MS
        when {
            noAcc -> speak(L("Please turn on Accessibility for Jarvis in Settings, Permissions.", "پہلے Settings، Permissions میں Accessibility آن کریں۔", "पहले Settings, Permissions में Accessibility ऑन करें।"))
            !ok -> speak(L("Sorry sir, I could not do that.", "معاف کیجیے سر، یہ نہیں ہو سکا۔", "माफ़ कीजिए सर, यह नहीं हो सका।"))
            else -> speak(say ?: ack())
        }
        aiPrompt?.let { pr ->
            main.postDelayed({ JarvisAccessibility.inst?.typeAndSend(pr) { } }, 3500)
        }
    }

    private fun needWrite() {
        speak(L("Please allow Modify system settings for Jarvis, then say it again.", "پہلے Jarvis کو Modify system settings کی اجازت دیں، پھر دوبارہ بولیں۔", "पहले Jarvis को Modify system settings की इजाज़त दें, फिर दोबारा बोलें।"))
        try { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
    }

    private fun readNotifs() {
        if (!JarvisNotifications.connected) {
            speak(L("Please allow Notification access for Jarvis in Settings, Permissions.", "پہلے Settings، Permissions میں Notification access کی اجازت دیں۔", "पहले Settings, Permissions में Notification access की इजाज़त दें।")); return
        }
        val l = JarvisNotifications.summary(12)
        if (l.isEmpty()) { speak(L("No new WhatsApp messages, sir.", "سر، کوئی نیا واٹس ایپ میسج نہیں ہے۔", "सर, कोई नया व्हाट्सऐप मैसेज नहीं है।")); return }
        val parts = l.groupBy { it.who }.entries.take(6).map { (who, ms) ->
            val v = ms.count { it.voice }
            val t = ms.lastOrNull { !it.voice }?.text?.take(90)
            val voiceTxt = if (v > 0) L("$v voice message", "$v وائس میسج", "$v वॉइस मैसेज") else ""
            val textTxt = if (t != null) L("message: $t", "میسج: $t", "मैसेज: $t") else ""
            L("$who sent ", "$who نے بھیجا: ", "$who ने भेजा: ") + listOf(voiceTxt, textTxt).filter { it.isNotBlank() }.joinToString(L(" and ", " اور ", " और "))
        }
        JarvisNotifications.clear()
        speak(parts.joinToString(". ") + ". " + L("Whom should I reply to?", "کس کو جواب دوں؟", "किसे जवाब दूँ?"))
    }

    private var lastWaAsk = 0L

    fun announce(i: JarvisNotifications.Item) {
        if (stopped || Prefs.get(this, "announce", "1") != "1") return
        if (speaking || busy || pending != null || System.currentTimeMillis() < wakeOnlyUntil) return
        val now = System.currentTimeMillis()
        if (now - lastWaAsk < 120000) return   // ask at most once in 2 minutes
        lastWaAsk = now
        pending = JSONObject().put("action", "wa_read")
        speak(L("Sir, shall I tell you about WhatsApp?", "سر، واٹس ایپ کے بارے میں بتاؤں؟", "सर, व्हाट्सऐप के बारे में बताऊँ?"))
    }

    fun announceCall(who: String) {
        if (stopped || speaking) return
        pending = JSONObject().put("action", "incoming_call")
        speak(L("Sir, $who is calling. Shall I answer?", "سر، $who کی کال آ رہی ہے۔ اٹھاؤں؟", "सर, $who की कॉल आ रही है। उठाऊँ?"))
    }

    private fun warnOverlay() {
        if (!Settings.canDrawOverlays(this) && !warnedOverlay) {
            warnedOverlay = true
            emit("jarvis", L("⚠ Allow \"Display over other apps\" in Settings, Permissions, otherwise apps cannot open from the background.", "⚠ Settings، Permissions میں \"Display over other apps\" کی اجازت دیں، ورنہ بیک گراؤنڈ سے ایپ نہیں کھلے گی۔", "⚠ Settings, Permissions में \"Display over other apps\" की इजाज़त दें, वरना बैकग्राउंड से ऐप नहीं खुलेगी।"))
        }
    }

    private fun respond(r: JSONObject) {
        val action = r.optString("action", "answer")
        val say = r.optString("say", "").trim()
        val follow = more()

        when (action) {
            "whatsapp" -> {
                val num = Prefs.findNumber(this, r.optString("contact"))
                if (num == null) {
                    speak(L("I could not find that name in Contacts.", "اس نام کا نمبر Settings میں نہیں ملا۔", "इस नाम का नंबर Settings में नहीं मिला।"))
                    return
                }
                pending = r
                r.put("number", num)
                val ask = L("Send to ${r.optString("contact")}: ${r.optString("text")}? Yes?",
                    "${r.optString("contact")} کو بھیج دوں: ${r.optString("text")}؟ ہاں؟",
                    "${r.optString("contact")} को भेज दूँ: ${r.optString("text")}। हाँ?")
                speak(ask)
            }
            "youtube", "open", "search", "call" -> {
                if (action == "call" && Prefs.findNumber(this, r.optString("contact")) == null) {
                    speak(L("I could not find that name in contacts. Please allow Contacts in Permissions.", "یہ نام رابطوں میں نہیں ملا۔ Permissions میں Contacts کی اجازت دیں۔", "यह नाम कॉन्टैक्ट्स में नहीं मिला। Permissions में Contacts की इजाज़त दें।")); return
                }
                execute(r)
                if (action == "youtube" && r.optString("query").isNotBlank())
                    wakeOnlyUntil = System.currentTimeMillis() + MEDIA_QUIET_MS
                speak(say.ifBlank { L("Okay sir.", "ٹھیک ہے سر۔", "ठीक है सर।") } + " " + follow)
            }
            "phone" -> {
                warnOverlay()
                val cmd = r.optString("cmd")
                if (cmd.startsWith("brightness") && !PhoneControl.canWriteSettings(this)) { needWrite(); return }
                if (cmd == "unlock" && Prefs.get(this, "pin").isBlank()) {
                    speak(L("Please save your phone PIN in Settings, Auto control.", "پہلے Settings، Auto control میں فون کا PIN محفوظ کریں۔", "पहले Settings, Auto control में फ़ोन का PIN सेव करें।"))
                } else if (PhoneControl.run(this, cmd)) speak(ack())
                else if (PhoneControl.needsAccessibility(cmd) && JarvisAccessibility.inst == null)
                    speak(L("Please turn on Accessibility for Jarvis in Settings, Permissions.", "پہلے Settings، Permissions میں Accessibility آن کریں۔", "पहले Settings, Permissions में Accessibility ऑन करें।"))
                else speak(L("Sorry sir, I could not do that.", "معاف کیجیے سر، یہ نہیں ہو سکا۔", "माफ़ कीजिए सर, यह नहीं हो सका।"))
            }
            "remember" -> {
                val t = r.optString("text").trim()
                if (t.isNotEmpty()) Prefs.put(this, "memories", (Prefs.get(this, "memories") + "\n" + t).trim())
                speak(say.ifBlank { L("Okay, I will remember.", "ٹھیک ہے، یاد رکھ لیا۔", "ठीक है, याद रख लिया।") } + " " + follow)
            }
            "stop" -> {
                speak(say.ifBlank { L("Goodbye", "اللہ حافظ", "अलविदा") })
                main.postDelayed({ stopSelf() }, 2500)
            }
            else -> speak(if (r.optBoolean("error")) say else "$say $follow")
        }
    }

    private fun execute(r: JSONObject) {
        warnOverlay()
        when (r.optString("action")) {
            "youtube" -> Actions.youtube(this, r.optString("query"), r.optBoolean("like"), r.optBoolean("subscribe"))
            "open" -> if (!Actions.openApp(this, r.optString("app"))) speak(L("I could not find that app.", "یہ ایپ نہیں ملی۔", "यह ऐप नहीं मिली।"))
            "search" -> Actions.search(this, r.optString("query"))
            "call" -> Prefs.findNumber(this, r.optString("contact"))?.let { Actions.call(this, it, r.optBoolean("speaker")) }
            "whatsapp" -> Actions.whatsapp(this, r.optString("number"), r.optString("text"))
            "incoming_call" -> PhoneControl.run(this, "answer_call")
        }
    }

    // ---------------- speaking ----------------
    private fun aiVoiceOn() = Prefs.get(this, "aivoice", "1") == "1" && Prefs.get(this, "key").isNotBlank()
    private fun vol() = (Prefs.get(this, "volume", "90").toIntOrNull() ?: 90).coerceIn(10, 100) / 100f

    private fun speak(text: String) {
        emit("jarvis", text)
        if (!ttsReady && !aiVoiceOn()) { afterSpeak(); return }
        speaking = true
        emit("state", "thinking")   // the mouth opens only when the sound really starts
        recognizer?.cancel()
        speakSince = System.currentTimeMillis()
        if (aiVoiceOn()) speakAi(text) else speakDevice(text)
    }

    private fun speakDevice(text: String) {
        if (!ttsReady) { speaking = false; afterSpeak(); return }
        val bd = Bundle()
        bd.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol())
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, bd, "u" + System.nanoTime())
    }

    private fun speakAi(text: String) {
        Thread {
            val style = Prefs.get(this, "pitch", "robot")
            val pcm = Voice.fetch(this, text.take(700), style)?.let { if (style == "robot") Voice.robot(it) else it }
            if (stopped) { main.post { speaking = false }; return@Thread }
            if (pcm == null) { main.post { speakDevice(text) }; return@Thread }
            try {
                Voice.play(this, pcm, vol()) { main.post { emit("state", "speaking"); pulse(true) } }
            } catch (e: Exception) { }
            main.post { speaking = false; afterSpeak() }
        }.start()
    }

    // ---------------- floating round icon ----------------
    private var bubble: ImageView? = null
    private var wm: WindowManager? = null
    private var glow: View? = null
    private var glowAnim: ObjectAnimator? = null

    fun updateBubble() {
        val can = !stopped && running && !appVisible && Settings.canDrawOverlays(this)
        val want = can && Prefs.get(this, "bubble", "1") == "1"
        if (want && bubble == null) addBubble() else if (!want && bubble != null) removeBubble()
        val wantGlow = can && Prefs.get(this, "glow", "1") == "1"
        if (wantGlow && glow == null) addGlow() else if (!wantGlow && glow != null) removeGlow()
    }

    private fun addGlow() {
        try {
            val w = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val v = EdgeGlowView(this)
            val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
            w.addView(v, lp)
            wm = w; glow = v
            glowAnim = null
        } catch (e: Exception) { glow = null }
    }

    private fun removeGlow() {
        try { glowAnim?.cancel() } catch (e: Exception) { }
        glowAnim = null
        try { glow?.let { wm?.removeView(it) } } catch (e: Exception) { }
        glow = null
    }

    private fun addBubble() {
        try {
            val w = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val d = resources.displayMetrics.density
            val iv = ImageView(this)
            iv.setImageResource(R.drawable.ali_photo)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setBackgroundResource(R.drawable.bg_photo_cyan)
            val pd = (3 * d).toInt()
            iv.setPadding(pd, pd, pd, pd)
            Ui.circle(iv)
            val size = (58 * d).toInt()
            val lp = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = resources.displayMetrics.widthPixels - size - (4 * d).toInt()
            lp.y = (resources.displayMetrics.heightPixels * 0.35f).toInt()
            var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
            iv.setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - sx).toInt(); val dy = (e.rawY - sy).toInt()
                        if (Math.abs(dx) > 12 * d || Math.abs(dy) > 12 * d) moved = true
                        if (moved) { lp.x = ox + dx; lp.y = oy + dy; try { w.updateViewLayout(iv, lp) } catch (x: Exception) { } }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) {
                        try { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) } catch (x: Exception) { }
                    }
                }
                true
            }
            w.addView(iv, lp)
            wm = w; bubble = iv
        } catch (e: Exception) { bubble = null }
    }

    private fun removeBubble() {
        try { bubble?.let { wm?.removeView(it) } } catch (e: Exception) { }
        bubble = null
    }

    private fun pulse(on: Boolean) {
        val b = bubble ?: return
        b.animate().scaleX(if (on) 1.25f else 1f).scaleY(if (on) 1.25f else 1f).setDuration(200).start()
    }

    override fun onDestroy() {
        removeBubble()
        removeGlow()
        Voice.stop()
        try { wl?.release() } catch (e: Exception) { }
        instance = null
        stopped = true
        main.removeCallbacks(dog)
        running = false
        muteBeep(false)
        try { recognizer?.destroy() } catch (e: Exception) { }
        try { tts?.stop(); tts?.shutdown() } catch (e: Exception) { }
        emit("state", "idle")
        super.onDestroy()
    }
}
