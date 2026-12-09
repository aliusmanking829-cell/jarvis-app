package com.aliking.jarvis

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

private data class Row(val icon: String, val title: String, val sub: String, val target: Int)

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var waveL: WaveView
    private lateinit var waveR: WaveView
    private lateinit var hud: HudView
    private lateinit var pages: List<View>
    private lateinit var tvs: List<TextView>
    private lateinit var ics: List<ImageView>
    private lateinit var edtAsk: EditText
    private lateinit var edtChat: EditText
    private lateinit var chat: TextView
    private lateinit var chatScroll: ScrollView
    private lateinit var avatarHome: ImageView
    private lateinit var pageSub: View
    private val subs = listOf(R.id.subConn, R.id.subVoice, R.id.subMem, R.id.subContacts, R.id.subLinks, R.id.subLook, R.id.subPhone, R.id.subAbout)
    private var avAnim: ValueAnimator? = null
    private var inSub = false
    private var voiceTts: TextToSpeech? = null
    private var ttsReady = false
    private val handler = Handler(Looper.getMainLooper())
    private var lastTotal = 0L
    private var lastIdle = 0L
    private val poll = object : Runnable {
        override fun run() { updateStats(); handler.postDelayed(this, 2500) }
    }
    private val d get() = resources.displayMetrics.density

    override fun onCreate(b: Bundle?) {
        setTheme(Ui.theme(this))
        super.onCreate(b)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.txtStatus)
        waveL = findViewById(R.id.waveL)
        waveR = findViewById(R.id.waveR)
        hud = findViewById(R.id.hud)
        edtAsk = findViewById(R.id.edtAsk)
        edtChat = findViewById(R.id.edtChat)
        chat = findViewById(R.id.txtChat)
        chatScroll = findViewById(R.id.chatScroll)
        avatarHome = findViewById(R.id.avatarHome)
        pageSub = findViewById(R.id.pageSub)
        pages = listOf(R.id.pageHome, R.id.pageChat, R.id.pageHistory, R.id.pageSettings).map { findViewById<View>(it) }
        tvs = listOf(R.id.tvHome, R.id.tvChat, R.id.tvHistory, R.id.tvSettings).map { findViewById<TextView>(it) }
        ics = listOf(R.id.icHome, R.id.icChat, R.id.icHistory, R.id.icSettings).map { findViewById<ImageView>(it) }

        findViewById<View>(R.id.navHome).setOnClickListener { select(0) }
        findViewById<View>(R.id.navChat).setOnClickListener { select(1) }
        findViewById<View>(R.id.navHistory).setOnClickListener { select(2) }
        findViewById<View>(R.id.navSettings).setOnClickListener { select(3) }
        findViewById<View>(R.id.btnTopSettings).setOnClickListener { select(3) }
        findViewById<View>(R.id.btnMenu).setOnClickListener { select(2) }
        findViewById<View>(R.id.btnMic).setOnClickListener { toggle() }
        findViewById<View>(R.id.btnCenter).setOnClickListener { toggle() }
        findViewById<View>(R.id.btnBack).setOnClickListener { select(3) }
        findViewById<View>(R.id.btnSend).setOnClickListener { sendTyped(edtAsk, true) }
        findViewById<View>(R.id.btnChatSend).setOnClickListener { sendTyped(edtChat, false) }
        edtAsk.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_SEND) { sendTyped(edtAsk, true); true } else false }
        edtChat.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_SEND) { sendTyped(edtChat, false); true } else false }

        findViewById<View>(R.id.card1).setOnClickListener { select(1); edtChat.requestFocus() }
        findViewById<View>(R.id.card2).setOnClickListener { startActivity(Intent(this, ImageEditActivity::class.java)) }
        findViewById<View>(R.id.card3).setOnClickListener { showLinks() }

        findViewById<View>(R.id.btnVoice).setOnClickListener { pickVoice() }
        findViewById<View>(R.id.btnTest).setOnClickListener { testVoice() }
        findViewById<View>(R.id.btnClearHist).setOnClickListener {
            Prefs.put(this, "history", ""); JarvisService.chat.setLength(0)
            Toast.makeText(this, "History صاف ہو گئی", Toast.LENGTH_SHORT).show(); refreshChat(); refreshHistory()
        }
        findViewById<View>(R.id.btnOverlay).setOnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        findViewById<View>(R.id.btnBattery).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        findViewById<View>(R.id.btnAcc).setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

        for (id in listOf(R.id.subConn, R.id.subVoice, R.id.subMem, R.id.subContacts, R.id.subLinks, R.id.subLook)) addSave(findViewById(id))

        loadSettings()
        waveL.setActive(true); waveR.setActive(true)
        buildApps()
        showAvatar()
        applyHomeStyle()
        select(0)
        if (Prefs.get(this, "auto", "0") == "1" && Prefs.get(this, "key").isNotBlank() && !JarvisService.running &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startJarvis(null)
        if (Prefs.get(this, "key").isBlank()) {
            select(3); openSub(R.id.subConn, "Connections")
            Toast.makeText(this, "پہلے Gemini key ڈالیں اور Save دبائیں", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        JarvisService.listener = { role, _ -> if (role == "state") applyState(JarvisService.state) else refreshChat() }
        applyState(if (JarvisService.running) JarvisService.state else "idle")
        refreshChat(); refreshHistory(); updatePerm()
        if (!inSub) buildList()
        hud.run(true)
        handler.post(poll)
    }

    override fun onPause() {
        JarvisService.listener = null
        handler.removeCallbacks(poll)
        hud.run(false)
        stopAvatarAnim()
        super.onPause()
    }

    override fun onDestroy() {
        try { voiceTts?.shutdown() } catch (e: Exception) { }
        super.onDestroy()
    }

    override fun onBackPressed() {
        if (inSub) select(3) else super.onBackPressed()
    }

    // ---------- live phone numbers ----------
    private fun updateStats() {
        try {
            val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
            hud.ramPct = if (mi.totalMem > 0) (((mi.totalMem - mi.availMem) * 100) / mi.totalMem).toInt() else 0
            val bi = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val lv = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
            val sc = bi?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            hud.battPct = if (sc > 0) lv * 100 / sc else 0
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val n = cm.activeNetwork
            hud.online = n != null && cm.getNetworkCapabilities(n)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            hud.cpuLabel = cpuLabel()
        } catch (e: Exception) { }
    }

    private fun cpuLabel(): String {
        try {
            val l = File("/proc/stat").bufferedReader().use { it.readLine() }
            val p = l.split(" ").filter { it.isNotEmpty() }.drop(1).map { it.toLong() }
            val idle = p[3] + p[4]; val total = p.sum()
            val dT = total - lastTotal; val dI = idle - lastIdle
            val first = lastTotal == 0L
            lastTotal = total; lastIdle = idle
            if (!first && dT > 0) return "${((dT - dI) * 100 / dT).toInt()}%"
            return "…"
        } catch (e: Exception) {
            return "${Runtime.getRuntime().availableProcessors()} Core"
        }
    }

    // ---------- look ----------
    private fun showAvatar() {
        val targets = listOf<ImageView>(findViewById(R.id.avatarSet), findViewById(R.id.btnCenter), findViewById(R.id.chatAvatar), avatarHome)
        for (iv in targets) iv.setImageResource(R.drawable.ali_photo)
        val a = findViewById<ImageView>(R.id.avatarSet)
        a.setBackgroundResource(R.drawable.bg_photo_cyan); a.setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        a.scaleType = ImageView.ScaleType.CENTER_CROP; Ui.circle(a)
        val c = findViewById<ImageView>(R.id.chatAvatar)
        c.setBackgroundResource(R.drawable.bg_photo_cyan); c.setPadding((3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt())
        c.scaleType = ImageView.ScaleType.CENTER_CROP; Ui.circle(c)
        val m = findViewById<ImageView>(R.id.btnCenter)
        m.scaleType = ImageView.ScaleType.CENTER_CROP; Ui.circle(m)
        findViewById<TextView>(R.id.chatTitle).text = "JARVIS 👑"
        findViewById<TextView>(R.id.txtBigName).text = Prefs.OWNER_NAME
    }

    private fun applyHomeStyle() {
        hud.visibility = View.VISIBLE
        findViewById<View>(R.id.photoBlock).visibility = View.GONE
        findViewById<TextView>(R.id.tvLeftName).text = Prefs.LEFT_NAME
        findViewById<TextView>(R.id.tvRightName).text = Prefs.RIGHT_NAME
    }

    // ---------- photo-style sway ----------
    private fun stopAvatarAnim() {
        avAnim?.cancel(); avAnim = null
        avatarHome.rotation = 0f; avatarHome.scaleX = 1f; avatarHome.scaleY = 1f; avatarHome.translationY = 0f
    }

    private fun animateAvatar(speaking: Boolean) {
        stopAvatarAnim()
        return
        avatarHome.pivotX = avatarHome.width / 2f
        avatarHome.pivotY = avatarHome.height * 0.92f
        val amp = if (speaking) 1.0f else 0.35f
        avAnim = ValueAnimator.ofFloat(0f, 6.2832f).apply {
            duration = if (speaking) 900L else 2800L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val v = it.animatedValue as Float
                avatarHome.rotation = 1.8f * amp * sin(v)
                val sc = 1f + 0.018f * amp * abs(sin(v * 2f))
                avatarHome.scaleX = sc; avatarHome.scaleY = sc
                avatarHome.translationY = -5f * d * amp * abs(sin(v))
            }
            start()
        }
    }

    private fun applyState(s: String) {
        val lis = s == "listening" || s == "thinking"
        val spk = s == "speaking"
        hud.listening = lis; hud.speaking = spk
        waveL.setActive(true); waveR.setActive(true)
        status.text = when (s) {
            "listening" -> "سن رہا ہوں…"
            "thinking" -> "سوچ رہا ہوں…"
            "speaking" -> "بول رہا ہوں…"
            else -> "Tap to Talk"
        }
        if (s == "idle") stopAvatarAnim() else animateAvatar(spk)
    }

    private fun refreshChat() {
        chat.text = if (JarvisService.chat.isEmpty()) "ابھی کوئی بات چیت نہیں۔\nاوپر لکھ کر یا مائیک دبا کر بات کریں۔" else JarvisService.chat.toString()
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun refreshHistory() {
        findViewById<TextView>(R.id.txtHistory).text =
            Prefs.get(this, "history").split("\n").filter { it.isNotBlank() }.reversed().joinToString("\n\n") { "•  $it" }
    }

    private fun select(i: Int) {
        inSub = false
        pageSub.visibility = View.GONE
        pages.forEachIndexed { k, p -> p.visibility = if (k == i) View.VISIBLE else View.GONE }
        val sub = Ui.color(this, R.attr.cSub); val acc = Ui.color(this, R.attr.cAccent)
        tvs.forEachIndexed { k, t -> t.setTextColor(if (k == i) acc else sub) }
        ics.forEachIndexed { k, v -> v.setColorFilter(if (k == i) acc else sub) }
        if (i == 2) refreshHistory()
        if (i == 3) { updatePerm(); buildList() }
    }

    // ---------- bottom shortcut icons ----------
    private fun buildApps() {
        val row = findViewById<LinearLayout>(R.id.appsRow)
        row.removeAllViews()
        fun tile(name: String, pkgs: List<String>, emoji: String, click: () -> Unit) {
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL; box.gravity = Gravity.CENTER
            box.background = resources.getDrawable(R.drawable.bg_card, theme)
            val lp = LinearLayout.LayoutParams(0, (84 * d).toInt(), 1f); lp.setMargins((3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt())
            box.layoutParams = lp
            var icon: android.graphics.drawable.Drawable? = null
            for (p in pkgs) { try { icon = packageManager.getApplicationIcon(p); break } catch (e: Exception) { } }
            if (icon != null) {
                val iv = ImageView(this); iv.setImageDrawable(icon)
                box.addView(iv, LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt()))
            } else {
                val t = TextView(this); t.text = emoji; t.textSize = 26f; t.gravity = Gravity.CENTER
                box.addView(t, LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt()))
            }
            val tv = TextView(this); tv.text = name; tv.textSize = 11f; tv.gravity = Gravity.CENTER
            tv.setTextColor(Ui.color(this, R.attr.cText))
            box.addView(tv, LinearLayout.LayoutParams(-2, -2))
            box.setOnClickListener { try { click() } catch (e: Exception) { Toast.makeText(this, "$name نہیں کھل سکا", Toast.LENGTH_SHORT).show() } }
            row.addView(box)
        }
        tile("YouTube", listOf("com.google.android.youtube"), "▶") { Actions.openApp(this, "youtube") }
        tile("Chrome", listOf("com.android.chrome"), "🌐") { Actions.openApp(this, "chrome") }
        tile("WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b"), "💬") { Actions.openApp(this, "whatsapp") }
        tile("Files", listOf("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.android.documentsui", "com.mi.android.globalFileexplorer"), "📁") {
            val pm = packageManager
            val i = listOf("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer", "com.android.documentsui")
                .firstNotNullOfOrNull { pm.getLaunchIntentForPackage(it) }
            startActivity(i ?: Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
        }
        tile("Settings", listOf("com.android.settings"), "⚙") { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    // ---------- AI links (round box) ----------
    private fun showLinks() {
        val items = Prefs.get(this, "links", Prefs.DEFAULT_LINKS).lines().mapNotNull {
            val i = it.indexOf('='); if (i > 0 && it.substring(i + 1).trim().startsWith("http")) it.substring(0, i).trim() to it.substring(i + 1).trim() else null
        }
        val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL
        box.setPadding((18 * d).toInt(), (18 * d).toInt(), (18 * d).toInt(), (10 * d).toInt())
        box.background = resources.getDrawable(R.drawable.bg_card, theme)
        var dlg: AlertDialog? = null
        for ((name, url) in items) {
            val c = TextView(this); c.text = "🌐   $name"; c.textSize = 17f; c.gravity = Gravity.CENTER
            c.setTextColor(Ui.color(this, R.attr.cText)); c.background = resources.getDrawable(R.drawable.bg_chip, theme)
            val lp = LinearLayout.LayoutParams(-1, (50 * d).toInt()); lp.bottomMargin = (10 * d).toInt()
            box.addView(c, lp)
            c.setOnClickListener {
                dlg?.dismiss()
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) { }
            }
        }
        if (items.isEmpty()) { val t = TextView(this); t.text = "Settings میں AI Links ڈالیں"; t.setTextColor(Ui.color(this, R.attr.cText)); box.addView(t) }
        val made = AlertDialog.Builder(this).setView(box).create()
        dlg = made
        made.window?.setBackgroundDrawableResource(android.R.color.transparent)
        made.show()
    }

    // ---------- voice ----------
    private fun withTts(cb: (TextToSpeech) -> Unit) {
        val t = voiceTts
        if (t != null && ttsReady) { cb(t); return }
        voiceTts = TextToSpeech(this) { st ->
            runOnUiThread {
                val x = voiceTts
                if (st == TextToSpeech.SUCCESS && x != null) { ttsReady = true; cb(x) }
                else Toast.makeText(this, "Voice سروس نہیں ملی", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun pitchVal() = when (selectedPitch()) { "boy" -> 0.8f; "normal" -> 1.0f; "girl" -> 1.25f; else -> 0.55f }
    private fun speedVal() = when (selectedSpeed()) { "slow" -> 0.8f; "fast" -> 1.15f; else -> 0.95f }
    private fun selectedPitch() = when {
        findViewById<RadioButton>(R.id.pBoy).isChecked -> "boy"
        findViewById<RadioButton>(R.id.pNormal).isChecked -> "normal"
        findViewById<RadioButton>(R.id.pGirl).isChecked -> "girl"
        else -> "robot"
    }
    private fun selectedSpeed() = if (findViewById<RadioButton>(R.id.sSlow).isChecked) "slow" else if (findViewById<RadioButton>(R.id.sFast).isChecked) "fast" else "normal"

    private fun testVoice() {
        withTts { t ->
            val hi = findViewById<RadioButton>(R.id.langHi).isChecked
            var r = t.setLanguage(if (hi) Locale("hi", "IN") else Locale("ur", "PK"))
            if (r < 0) r = t.setLanguage(Locale("hi", "IN"))
            val vn = Prefs.get(this, "voice")
            if (vn.isNotBlank()) { try { t.voices?.firstOrNull { it.name == vn }?.let { t.voice = it } } catch (e: Exception) { } }
            t.setPitch(pitchVal()); t.setSpeechRate(speedVal())
            val s = if (hi) "जी अली उस्मान किंग सर, मैं जार्विस हूँ।" else "جی علی عثمان کنگ سر، میں جارویس ہوں۔"
            t.speak(s, TextToSpeech.QUEUE_FLUSH, null, "demo")
        }
    }

    private fun pickVoice() {
        withTts { t ->
            val vs = try { t.voices?.toList() ?: emptyList() } catch (e: Exception) { emptyList() }
            val ok = vs.filter { it.locale.language in listOf("ur", "hi", "pa", "en") && !it.isNetworkConnectionRequired }
                .ifEmpty { vs.filter { it.locale.language in listOf("ur", "hi", "pa", "en") } }
                .sortedBy { it.locale.toString() + it.name }
            if (ok.isEmpty()) { Toast.makeText(this, "کوئی voice نہیں ملی", Toast.LENGTH_LONG).show(); return@withTts }
            val names = ok.map { "${it.locale.displayLanguage} (${it.locale.country})  ·  ${it.name}" }.toTypedArray()
            AlertDialog.Builder(this).setTitle("Voice چنیں").setItems(names) { _, w ->
                val v = ok[w]
                Prefs.put(this, "voice", v.name)
                try {
                    t.voice = v; t.setPitch(pitchVal()); t.setSpeechRate(speedVal())
                    val s = if (v.locale.language == "ur") "جی علی عثمان کنگ سر، میں جارویس ہوں۔"
                            else if (v.locale.language == "hi") "जी अली उस्मान किंग सर, मैं जार्विस हूँ।"
                            else "Hello Ali King sir, I am Jarvis."
                    t.speak(s, TextToSpeech.QUEUE_FLUSH, null, "demo")
                } catch (e: Exception) { }
                Toast.makeText(this, "Voice چن لی۔ Save دبائیں", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Default voice") { _, _ -> Prefs.put(this, "voice", "") }.show()
        }
    }

    // ---------- start / stop ----------
    private fun toggle() {
        if (JarvisService.running) {
            stopService(Intent(this, JarvisService::class.java))
            applyState("idle")
            return
        }
        if (!prepare()) return
        startJarvis(null)
    }

    private fun prepare(): Boolean {
        if (Prefs.get(this, "key").isBlank()) { select(3); openSub(R.id.subConn, "Connections"); Toast.makeText(this, "پہلے Gemini key ڈالیں", Toast.LENGTH_LONG).show(); return false }
        val need = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isNotEmpty()) { requestPermissions(need.toTypedArray(), 7); return false }
        return true
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(c, p, r)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startJarvis(null)
        else Toast.makeText(this, "مائیک کی اجازت کے بغیر جارویس نہیں چلے گا", Toast.LENGTH_LONG).show()
    }

    private fun startJarvis(typed: String?) {
        val i = Intent(this, JarvisService::class.java)
        if (typed != null) i.putExtra("typed", typed)
        startForegroundService(i)
        if (typed == null) Toast.makeText(this, "جارویس چل پڑا — اب Home دبا کر بول سکتے ہیں", Toast.LENGTH_LONG).show()
    }

    private fun sendTyped(e: EditText, goChat: Boolean) {
        val t = e.text.toString().trim()
        if (t.isEmpty()) return
        if (!prepare()) return
        e.setText("")
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(e.windowToken, 0)
        startJarvis(t)
        if (goChat) select(1)
    }

    // ---------- settings (grouped list like LIA) ----------
    private fun openSub(id: Int, title: String) {
        for (s in subs) findViewById<View>(s).visibility = if (s == id) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.txtSubTitle).text = title
        pages.forEach { it.visibility = View.GONE }
        pageSub.visibility = View.VISIBLE
        inSub = true
        if (id == R.id.subPhone) updatePerm()
    }

    private fun buildList() {
        val list = findViewById<LinearLayout>(R.id.setList)
        list.removeAllViews()
        val keyOk = Prefs.get(this, "key").isNotBlank()
        val nChat = Prefs.get(this, "history").split("\n").count { it.isNotBlank() }
        val nCon = Prefs.get(this, "contacts").lines().count { it.contains("=") && it.substringAfter("=").any { c -> c.isDigit() } }
        val nLinks = Prefs.get(this, "links", Prefs.DEFAULT_LINKS).lines().count { it.contains("http") }
        val pitchName = when (Prefs.get(this, "pitch", "robot")) { "girl" -> "لڑکی"; "boy" -> "لڑکا"; "normal" -> "عام"; else -> "روبوٹ" }
        val ov = Settings.canDrawOverlays(this)
        group(list, "AI SETTINGS", "Configure your AI assistant", listOf(
            Row("🔑", "Connections", "Gemini key · " + (if (keyOk) "Ready ✔" else "Not set ✖"), R.id.subConn),
            Row("🔊", "Voice & language", "$pitchName · ${if (Prefs.lang(this) == "hi") "हिन्दी" else "اردو"} · ${Prefs.get(this, "volume", "90")}%", R.id.subVoice),
            Row("🧠", "Chats & memory", "$nChat saved chats · یادیں", R.id.subMem),
            Row("📒", "Contacts", "$nCon numbers", R.id.subContacts),
            Row("🌐", "AI Links", "$nLinks links", R.id.subLinks)
        ))
        group(list, "APP SETTINGS", "Appearance and behavior", listOf(
            Row("🎨", "Look & feel", (if (Prefs.get(this, "theme", "dark") == "light") "White" else "Black") + " · Jarvis Robot", R.id.subLook),
            Row("📱", "Phone control", "Quick actions and permissions · " + (if (ov) "✅" else "❌"), R.id.subPhone)
        ))
        group(list, "ABOUT", "App information", listOf(
            Row("ℹ", "About Hello Jarvis", "v1.7 · Made by Ali Usman King", R.id.subAbout)
        ))
        findViewById<TextView>(R.id.txtAbout).text =
            "Hello Jarvis  v1.7\n\nبنانے والے: ${Prefs.name(this)} (King Brand)\n\nیہ ایپ آپ کے فون پر بیک گراؤنڈ میں چل کر آپ کی آواز سنتی ہے اور YouTube، WhatsApp وغیرہ خود کھولتی ہے۔\n\nGemini key صرف آپ کے فون میں رہتی ہے۔"
    }

    private fun group(parent: LinearLayout, title: String, caption: String, rows: List<Row>) {
        val h = TextView(this); h.text = "✦  $title"; h.textSize = 14f; h.letterSpacing = 0.12f
        h.setTextColor(Ui.color(this, R.attr.cAccent)); h.typeface = android.graphics.Typeface.DEFAULT_BOLD
        val hl = LinearLayout.LayoutParams(-1, -2); hl.topMargin = (22 * d).toInt()
        parent.addView(h, hl)
        val c = TextView(this); c.text = caption; c.textSize = 12f; c.setTextColor(Ui.color(this, R.attr.cSub))
        parent.addView(c, LinearLayout.LayoutParams(-1, -2))
        val card = LinearLayout(this); card.orientation = LinearLayout.VERTICAL
        card.background = resources.getDrawable(R.drawable.bg_card, theme)
        card.setPadding((6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt())
        val cl = LinearLayout.LayoutParams(-1, -2); cl.topMargin = (8 * d).toInt()
        parent.addView(card, cl)
        rows.forEachIndexed { i, r ->
            val line = LinearLayout(this); line.orientation = LinearLayout.HORIZONTAL; line.gravity = Gravity.CENTER_VERTICAL
            line.setPadding((10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt())
            val ic = TextView(this); ic.text = r.icon; ic.textSize = 19f; ic.gravity = Gravity.CENTER
            ic.background = resources.getDrawable(R.drawable.bg_round_btn, theme)
            line.addView(ic, LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt()))
            val mid = LinearLayout(this); mid.orientation = LinearLayout.VERTICAL
            val t1 = TextView(this); t1.text = r.title; t1.textSize = 16f; t1.setTextColor(Ui.color(this, R.attr.cText))
            val t2 = TextView(this); t2.text = r.sub; t2.textSize = 12f; t2.setTextColor(Ui.color(this, R.attr.cSub))
            mid.addView(t1); mid.addView(t2)
            val ml = LinearLayout.LayoutParams(0, -2, 1f); ml.leftMargin = (12 * d).toInt()
            line.addView(mid, ml)
            val ar = TextView(this); ar.text = "›"; ar.textSize = 26f; ar.setTextColor(Ui.color(this, R.attr.cSub))
            line.addView(ar)
            line.setOnClickListener { openSub(r.target, r.title) }
            card.addView(line)
            if (i < rows.size - 1) {
                val v = View(this); v.setBackgroundColor((Ui.color(this, R.attr.cStroke) and 0x00FFFFFF) or 0x44000000)
                val vl = LinearLayout.LayoutParams(-1, 1); vl.leftMargin = (10 * d).toInt(); vl.rightMargin = (10 * d).toInt()
                card.addView(v, vl)
            }
        }
    }

    private fun addSave(parent: LinearLayout) {
        val b = TextView(this)
        b.text = "✔  Save"; b.textSize = 15f; b.gravity = Gravity.CENTER; b.setTextColor(0xFFFFFFFF.toInt())
        b.background = resources.getDrawable(R.drawable.bg_btn, theme)
        val lp = LinearLayout.LayoutParams(-1, (50 * d).toInt()); lp.topMargin = (16 * d).toInt()
        b.setOnClickListener { saveSettings() }
        parent.addView(b, lp)
    }

    private fun loadSettings() {
        findViewById<EditText>(R.id.setKey).setText(Prefs.get(this, "key"))
        findViewById<EditText>(R.id.setContacts).setText(Prefs.get(this, "contacts", "bhai,بھائی,بھائی جان="))
        findViewById<EditText>(R.id.setMem).setText(Prefs.get(this, "memories"))
        findViewById<EditText>(R.id.setLinks).setText(Prefs.get(this, "links", Prefs.DEFAULT_LINKS))
        findViewById<EditText>(R.id.setProfile).setText(Prefs.get(this, "profile"))
        findViewById<RadioButton>(if (Prefs.lang(this) == "hi") R.id.langHi else R.id.langUr).isChecked = true
        findViewById<RadioButton>(if (Prefs.get(this, "theme", "dark") == "light") R.id.thLight else R.id.thDark).isChecked = true
        findViewById<RadioButton>(when (Prefs.get(this, "pitch", "robot")) { "boy" -> R.id.pBoy; "normal" -> R.id.pNormal; "girl" -> R.id.pGirl; else -> R.id.pRobot }).isChecked = true
        findViewById<SeekBar>(R.id.setVol).progress = (Prefs.get(this, "volume", "90").toIntOrNull() ?: 90)
        findViewById<RadioButton>(when (Prefs.get(this, "style", "bal")) { "short" -> R.id.stShort; "long" -> R.id.stLong; else -> R.id.stBal }).isChecked = true
        findViewById<RadioButton>(when (Prefs.get(this, "persona", "normal")) { "friendly" -> R.id.peFriendly; "funny" -> R.id.peFunny; "serious" -> R.id.peSerious; else -> R.id.peNormal }).isChecked = true
        findViewById<Switch>(R.id.setAuto).isChecked = Prefs.get(this, "auto", "0") == "1"
        findViewById<RadioButton>(when (Prefs.get(this, "speed", "normal")) { "slow" -> R.id.sSlow; "fast" -> R.id.sFast; else -> R.id.sNormal }).isChecked = true
    }

    private fun saveSettings() {
        val oldTheme = Prefs.get(this, "theme", "dark")
        Prefs.put(this, "key", findViewById<EditText>(R.id.setKey).text.toString().trim())
        Prefs.put(this, "contacts", findViewById<EditText>(R.id.setContacts).text.toString())
        Prefs.put(this, "memories", findViewById<EditText>(R.id.setMem).text.toString())
        Prefs.put(this, "links", findViewById<EditText>(R.id.setLinks).text.toString())
        Prefs.put(this, "profile", findViewById<EditText>(R.id.setProfile).text.toString())
        Prefs.put(this, "lang", if (findViewById<RadioButton>(R.id.langHi).isChecked) "hi" else "ur")
        val newTheme = if (findViewById<RadioButton>(R.id.thLight).isChecked) "light" else "dark"
        Prefs.put(this, "theme", newTheme)
        Prefs.put(this, "volume", findViewById<SeekBar>(R.id.setVol).progress.toString())
        Prefs.put(this, "style", if (findViewById<RadioButton>(R.id.stShort).isChecked) "short" else if (findViewById<RadioButton>(R.id.stLong).isChecked) "long" else "bal")
        Prefs.put(this, "persona", when { findViewById<RadioButton>(R.id.peFriendly).isChecked -> "friendly"; findViewById<RadioButton>(R.id.peFunny).isChecked -> "funny"; findViewById<RadioButton>(R.id.peSerious).isChecked -> "serious"; else -> "normal" })
        Prefs.put(this, "auto", if (findViewById<Switch>(R.id.setAuto).isChecked) "1" else "0")
        Prefs.put(this, "pitch", selectedPitch())
        Prefs.put(this, "speed", selectedSpeed())
        applyHomeStyle(); showAvatar()
        Toast.makeText(this, "Save ہو گیا ✔ (آواز بدلی ہو تو جارویس بند کر کے دوبارہ چلائیں)", Toast.LENGTH_LONG).show()
        if (newTheme != oldTheme) recreate()
    }

    private fun updatePerm() {
        val ov = Settings.canDrawOverlays(this)
        val bat = (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
        val acc = try { Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains(packageName) == true } catch (e: Exception) { false }
        findViewById<TextView>(R.id.txtPerm).text =
            "Display over apps: ${if (ov) "✅" else "❌"}\nBattery: ${if (bat) "✅" else "❌"}\nAccessibility: ${if (acc) "✅" else "❌"}"
    }
}
