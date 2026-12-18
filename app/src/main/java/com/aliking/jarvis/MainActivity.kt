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
import android.net.TrafficStats
import android.os.PowerManager
import android.os.SystemClock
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
import java.net.HttpURLConnection
import java.net.URL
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
    private val subs = listOf(R.id.subConn, R.id.subVoice, R.id.subMem, R.id.subContacts, R.id.subLinks, R.id.subLook, R.id.subPhone, R.id.subPerm, R.id.subAbout)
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
    private var lastRx = 0L
    private var lastNetT = 0L
    @Volatile private var liveMbps = 0.0
    @Volatile private var testMbps = 0.0
    @Volatile private var testing = false
    private var lastTest = 0L
    private fun tr(en: String) = T.t(this, en)

    override fun onCreate(b: Bundle?) {
        setTheme(Ui.theme(this))
        super.onCreate(b)
        setContentView(R.layout.activity_main)
        T.apply(this, findViewById(android.R.id.content))
        // v1.8: links are replaced once by the King Pro Six link
        if (Prefs.get(this, "mig21") != "1") { Prefs.put(this, "links", Prefs.DEFAULT_LINKS); Prefs.put(this, "aivoice", "1"); Prefs.put(this, "mig21", "1") }
        if (Prefs.get(this, "mig19") != "1") { Prefs.put(this, "links", Prefs.DEFAULT_LINKS); Prefs.put(this, "mig19", "1") }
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
        findViewById<View>(R.id.btnPermNext).setOnClickListener { grantNext() }
        findViewById<View>(R.id.btnHomeScreen).setOnClickListener {
            if (JarvisService.running) JarvisService.visionExternal("screen")
            else Toast.makeText(this, tr("Start Jarvis first (tap the mic)"), Toast.LENGTH_LONG).show()
        }
        findViewById<View>(R.id.btnHomeCam).setOnClickListener {
            if (JarvisService.running) startActivity(Intent(this, LookActivity::class.java))
            else Toast.makeText(this, tr("Start Jarvis first (tap the mic)"), Toast.LENGTH_LONG).show()
        }
        findViewById<View>(R.id.btnWallpaper).setOnClickListener {
            try {
                startActivity(Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, android.content.ComponentName(this, JarvisWallpaper::class.java)))
            } catch (e: Exception) {
                try { startActivity(Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } catch (x: Exception) { }
            }
        }
        findViewById<View>(R.id.btnLook).setOnClickListener {
            if (JarvisService.running) startActivity(Intent(this, LookActivity::class.java))
            else Toast.makeText(this, tr("Start Jarvis first (tap the mic)"), Toast.LENGTH_LONG).show()
        }

        findViewById<View>(R.id.btnVoice).setOnClickListener { pickVoice() }
        findViewById<View>(R.id.btnTest).setOnClickListener { testVoice() }
        findViewById<View>(R.id.btnClearHist).setOnClickListener {
            Prefs.put(this, "history", ""); JarvisService.chat.setLength(0)
            Toast.makeText(this, tr("History cleared"), Toast.LENGTH_SHORT).show(); refreshChat(); refreshHistory()
        }

        for (id in listOf(R.id.subConn, R.id.subVoice, R.id.subMem, R.id.subContacts, R.id.subLinks, R.id.subLook, R.id.subPhone)) addSave(findViewById(id))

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
            Toast.makeText(this, tr("Add your Gemini key first, then press Save"), Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        JarvisService.appVisible = true; JarvisService.bubbleRefresh()
        JarvisService.listener = { role, _ -> if (role == "state") applyState(JarvisService.state) else refreshChat() }
        applyState(if (JarvisService.running) JarvisService.state else "idle")
        refreshChat(); refreshHistory()
        if (!inSub) buildList()
        hud.run(true)
        handler.post(poll)
    }

    override fun onPause() {
        JarvisService.appVisible = false; JarvisService.bubbleRefresh()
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
            val now = SystemClock.elapsedRealtime()
            val rx = TrafficStats.getTotalRxBytes()
            if (lastNetT > 0 && rx >= 0 && lastRx >= 0) {
                val dt = (now - lastNetT) / 1000.0
                if (dt > 0) liveMbps = (rx - lastRx) * 8 / 1e6 / dt
            }
            lastRx = rx; lastNetT = now
            if (hud.online && !testing && now - lastTest > 20000) speedTest()
            val v = maxOf(liveMbps, testMbps)
            hud.netText = "↓ " + if (v < 1.0) "${(v * 1000).toInt()} Kbps" else String.format(Locale.US, "%.1f Mbps", v)
        } catch (e: Exception) { }
    }

    private fun speedTest() {
        testing = true
        lastTest = SystemClock.elapsedRealtime()
        Thread {
            try {
                val con = URL("https://speed.cloudflare.com/__down?bytes=300000").openConnection() as HttpURLConnection
                con.connectTimeout = 4000; con.readTimeout = 6000
                con.inputStream.use { ins ->
                    val buf = ByteArray(16384)
                    var r = ins.read(buf)
                    val t0 = System.nanoTime()
                    var n = 0L
                    while (r >= 0) { n += r; r = ins.read(buf) }
                    val sec = (System.nanoTime() - t0) / 1e9
                    if (sec > 0.01 && n > 0) testMbps = n * 8 / 1e6 / sec
                }
            } catch (e: Exception) { }
            testing = false
        }.start()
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
            "listening" -> tr("Listening…")
            "thinking" -> tr("Thinking…")
            "speaking" -> tr("Speaking…")
            else -> tr("Tap to Talk")
        }
        if (s == "idle") stopAvatarAnim() else animateAvatar(spk)
    }

    private fun refreshChat() {
        chat.text = if (JarvisService.chat.isEmpty()) tr("No chat yet.\nType above or tap the mic to talk.") else JarvisService.chat.toString()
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
        if (i == 0) findViewById<View>(R.id.pageHome).post { (findViewById<View>(R.id.pageHome) as android.widget.ScrollView).scrollTo(0, 0) }
        if (i == 2) refreshHistory()
        if (i == 3) { buildList() }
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
            box.setOnClickListener { try { click() } catch (e: Exception) { Toast.makeText(this, tr("Can't open") + " $name", Toast.LENGTH_SHORT).show() } }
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
        if (items.size == 1) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(items[0].second))) } catch (e: Exception) { }
            return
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
        if (items.isEmpty()) { val tv = TextView(this); tv.text = tr("Add links in Settings"); tv.setTextColor(Ui.color(this, R.attr.cText)); box.addView(tv) }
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
                else Toast.makeText(this, tr("Voice service not found"), Toast.LENGTH_LONG).show()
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
    private fun selectedLang() = when {
        findViewById<RadioButton>(R.id.langHi).isChecked -> "hi"
        findViewById<RadioButton>(R.id.langEn).isChecked -> "en"
        else -> "ur"
    }
    private fun selectedSpeed() = if (findViewById<RadioButton>(R.id.sSlow).isChecked) "slow" else if (findViewById<RadioButton>(R.id.sFast).isChecked) "fast" else "normal"

    private fun testVoice() {
        withTts { t ->
            val sel = selectedLang()
            var r = t.setLanguage(when (sel) { "hi" -> Locale("hi", "IN"); "en" -> Locale("en", "IN"); else -> Locale("ur", "PK") })
            if (r < 0) r = t.setLanguage(if (sel == "en") Locale.ENGLISH else Locale("hi", "IN"))
            val vn = Prefs.get(this, "voice")
            if (vn.isNotBlank()) { try { t.voices?.firstOrNull { it.name == vn }?.let { t.voice = it } } catch (e: Exception) { } }
            t.setPitch(pitchVal()); t.setSpeechRate(speedVal())
            t.speak(T.sample(this, sel), TextToSpeech.QUEUE_FLUSH, null, "demo")
        }
    }

    private fun pickVoice() {
        withTts { t ->
            val vs = try { t.voices?.toList() ?: emptyList() } catch (e: Exception) { emptyList() }
            val ok = vs.filter { it.locale.language in listOf("ur", "hi", "pa", "en") && !it.isNetworkConnectionRequired }
                .ifEmpty { vs.filter { it.locale.language in listOf("ur", "hi", "pa", "en") } }
                .sortedBy { it.locale.toString() + it.name }
            if (ok.isEmpty()) { Toast.makeText(this, tr("No voice found"), Toast.LENGTH_LONG).show(); return@withTts }
            val names = ok.map { "${it.locale.displayLanguage} (${it.locale.country})  ·  ${it.name}" }.toTypedArray()
            AlertDialog.Builder(this).setTitle(tr("Choose voice")).setItems(names) { _, w ->
                val v = ok[w]
                Prefs.put(this, "voice", v.name)
                try {
                    t.voice = v; t.setPitch(pitchVal()); t.setSpeechRate(speedVal())
                    val s = T.sample(this, if (v.locale.language == "ur") "ur" else if (v.locale.language == "hi") "hi" else "en")
                    t.speak(s, TextToSpeech.QUEUE_FLUSH, null, "demo")
                } catch (e: Exception) { }
                Toast.makeText(this, tr("Voice selected. Press Save"), Toast.LENGTH_SHORT).show()
            }.setNegativeButton(tr("Default voice")) { _, _ -> Prefs.put(this, "voice", "") }.show()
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
        if (Prefs.get(this, "key").isBlank()) { select(3); openSub(R.id.subConn, "Connections"); Toast.makeText(this, tr("Add your Gemini key first, then press Save"), Toast.LENGTH_LONG).show(); return false }
        val need = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isNotEmpty()) { requestPermissions(need.toTypedArray(), 7); return false }
        return true
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(c, p, r)
        if (c != 7) { buildPerms(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startJarvis(null)
        else Toast.makeText(this, tr("Microphone permission is needed"), Toast.LENGTH_LONG).show()
    }

    private fun startJarvis(typed: String?) {
        val i = Intent(this, JarvisService::class.java)
        if (typed != null) i.putExtra("typed", typed)
        startForegroundService(i)
        if (typed == null) Toast.makeText(this, tr("Jarvis is running — now press Home and speak"), Toast.LENGTH_LONG).show()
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
        findViewById<TextView>(R.id.txtSubTitle).text = tr(title)
        pages.forEach { it.visibility = View.GONE }
        pageSub.visibility = View.VISIBLE
        inSub = true
        if (id == R.id.subPerm) buildPerms()
    }

    private fun buildList() {
        val list = findViewById<LinearLayout>(R.id.setList)
        list.removeAllViews()
        val keyOk = Prefs.get(this, "key").isNotBlank()
        val nChat = Prefs.get(this, "history").split("\n").count { it.isNotBlank() }
        val nCon = Prefs.get(this, "contacts").lines().count { it.contains("=") && it.substringAfter("=").any { c -> c.isDigit() } }
        val nLinks = Prefs.get(this, "links", Prefs.DEFAULT_LINKS).lines().count { it.contains("http") }
        val pitchName = tr(when (Prefs.get(this, "pitch", "robot")) { "girl" -> "Girl"; "boy" -> "Boy"; "normal" -> "Normal"; else -> "Robot" })
        val langName = when (Prefs.lang(this)) { "hi" -> "हिन्दी"; "en" -> "English"; else -> "اردو" }
        group(list, "AI SETTINGS", "Configure your AI assistant", listOf(
            Row("🔑", "Connections", tr("Gemini key") + " · " + (if (keyOk) tr("Ready") + " ✔" else tr("Not set") + " ✖"), R.id.subConn),
            Row("🔊", "Voice & language", "$pitchName · $langName · ${Prefs.get(this, "volume", "90")}%", R.id.subVoice),
            Row("🧠", "Chats & memory", "$nChat " + tr("saved chats"), R.id.subMem),
            Row("📒", "Contacts", "$nCon " + tr("numbers"), R.id.subContacts),
            Row("🌐", "Links", "$nLinks " + tr("links"), R.id.subLinks)
        ))
        group(list, "APP SETTINGS", "Appearance and behavior", listOf(
            Row("🎨", "Look & feel", tr(if (Prefs.get(this, "theme", "dark") == "light") "White" else "Black") + " · Jarvis Robot", R.id.subLook),
            Row("🛡", "Permissions", permSummary(), R.id.subPerm),
            Row("🤖", "Auto control", tr("Quick actions and control"), R.id.subPhone)
        ))
        group(list, "ABOUT", "App information", listOf(
            Row("ℹ", "About Hello Jarvis", "v2.3 · Ali Usman King", R.id.subAbout)
        ))
        findViewById<TextView>(R.id.txtAbout).text = T.about(this)
        findViewById<TextView>(R.id.txtCmds).text = T.cmds(this)
    }

    private fun group(parent: LinearLayout, title: String, caption: String, rows: List<Row>) {
        val h = TextView(this); h.text = "✦  " + tr(title); h.textSize = 14f; h.letterSpacing = 0.12f
        h.setTextColor(Ui.color(this, R.attr.cAccent)); h.typeface = android.graphics.Typeface.DEFAULT_BOLD
        val hl = LinearLayout.LayoutParams(-1, -2); hl.topMargin = (22 * d).toInt()
        parent.addView(h, hl)
        val c = TextView(this); c.text = tr(caption); c.textSize = 12f; c.setTextColor(Ui.color(this, R.attr.cSub))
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
            val t1 = TextView(this); t1.text = tr(r.title); t1.textSize = 16f; t1.setTextColor(Ui.color(this, R.attr.cText))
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
        b.text = tr("✔  Save"); b.textSize = 15f; b.gravity = Gravity.CENTER; b.setTextColor(0xFFFFFFFF.toInt())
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
        findViewById<RadioButton>(when (Prefs.lang(this)) { "hi" -> R.id.langHi; "en" -> R.id.langEn; else -> R.id.langUr }).isChecked = true
        findViewById<EditText>(R.id.setInstr).setText(Prefs.get(this, "instr"))
        findViewById<EditText>(R.id.setPin).setText(Prefs.get(this, "pin"))
        findViewById<Switch>(R.id.setBubble).isChecked = Prefs.get(this, "bubble", "1") == "1"
        findViewById<Switch>(R.id.setGlow).isChecked = Prefs.get(this, "glow", "1") == "1"
        findViewById<Switch>(R.id.setAnnounce).isChecked = Prefs.get(this, "announce", "1") == "1"
        findViewById<Switch>(R.id.setAiVoice).isChecked = Prefs.get(this, "aivoice", "1") == "1"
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
        val oldLang = Prefs.lang(this)
        Prefs.put(this, "key", findViewById<EditText>(R.id.setKey).text.toString().trim())
        Prefs.put(this, "contacts", findViewById<EditText>(R.id.setContacts).text.toString())
        Prefs.put(this, "memories", findViewById<EditText>(R.id.setMem).text.toString())
        Prefs.put(this, "links", findViewById<EditText>(R.id.setLinks).text.toString())
        Prefs.put(this, "profile", findViewById<EditText>(R.id.setProfile).text.toString())
        val newLang = selectedLang()
        Prefs.put(this, "lang", newLang)
        if (newLang != oldLang) Prefs.put(this, "vlang", "")
        Prefs.put(this, "instr", findViewById<EditText>(R.id.setInstr).text.toString())
        Prefs.put(this, "pin", findViewById<EditText>(R.id.setPin).text.toString().filter { it.isDigit() })
        Prefs.put(this, "bubble", if (findViewById<Switch>(R.id.setBubble).isChecked) "1" else "0")
        Prefs.put(this, "glow", if (findViewById<Switch>(R.id.setGlow).isChecked) "1" else "0")
        Prefs.put(this, "announce", if (findViewById<Switch>(R.id.setAnnounce).isChecked) "1" else "0")
        Prefs.put(this, "aivoice", if (findViewById<Switch>(R.id.setAiVoice).isChecked) "1" else "0")
        JarvisService.bubbleRefresh()
        val newTheme = if (findViewById<RadioButton>(R.id.thLight).isChecked) "light" else "dark"
        Prefs.put(this, "theme", newTheme)
        Prefs.put(this, "volume", findViewById<SeekBar>(R.id.setVol).progress.toString())
        Prefs.put(this, "style", if (findViewById<RadioButton>(R.id.stShort).isChecked) "short" else if (findViewById<RadioButton>(R.id.stLong).isChecked) "long" else "bal")
        Prefs.put(this, "persona", when { findViewById<RadioButton>(R.id.peFriendly).isChecked -> "friendly"; findViewById<RadioButton>(R.id.peFunny).isChecked -> "funny"; findViewById<RadioButton>(R.id.peSerious).isChecked -> "serious"; else -> "normal" })
        Prefs.put(this, "auto", if (findViewById<Switch>(R.id.setAuto).isChecked) "1" else "0")
        Prefs.put(this, "pitch", selectedPitch())
        Prefs.put(this, "speed", selectedSpeed())
        applyHomeStyle(); showAvatar()
        Toast.makeText(this, T.t(this, "Saved ✔ (restart Jarvis if you changed the voice)"), Toast.LENGTH_LONG).show()
        if (newTheme != oldTheme || newLang != oldLang) recreate()
    }

    // ---------- all permissions in one place ----------
    private class Perm(val name: String, val ok: Boolean, val go: () -> Unit)

    private fun accOn() = try { Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains(packageName) == true } catch (e: Exception) { false }

    private fun perms(): List<Perm> {
        val l = mutableListOf<Perm>()
        l.add(Perm("Microphone", checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 8)
        })
        l.add(Perm("Notifications", Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 8)
        })
        l.add(Perm("Display over other apps", Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        l.add(Perm("Battery: don't optimize", (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)) {
            try { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
            catch (e: Exception) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        })
        l.add(Perm("Accessibility (phone control)", accOn()) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        l.add(Perm("Contacts and phone calls",
            checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS), 8)
        })
        l.add(Perm("Modify system settings (brightness)", Settings.System.canWrite(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        })
        l.add(Perm("Notification access (read WhatsApp)", try { Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true } catch (e: Exception) { false }) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        return l
    }

    private fun permSummary(): String {
        val p = perms()
        val miss = p.count { !it.ok }
        return if (miss == 0) tr("All permissions are allowed ✅") else "${p.size - miss}/${p.size} ✅"
    }

    private fun buildPerms() {
        val list = findViewById<LinearLayout>(R.id.permList)
        list.removeAllViews()
        for (p in perms()) {
            val row = LinearLayout(this); row.orientation = LinearLayout.VERTICAL
            row.background = resources.getDrawable(R.drawable.bg_card, theme)
            row.setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (12 * d).toInt())
            val a = TextView(this); a.text = (if (p.ok) "✅  " else "❌  ") + tr(p.name); a.textSize = 16f
            a.setTextColor(Ui.color(this, R.attr.cText))
            val b = TextView(this); b.text = tr(if (p.ok) "Allowed ✅" else "Not allowed ❌ — tap to allow"); b.textSize = 12f
            b.setTextColor(Ui.color(this, R.attr.cSub))
            row.addView(a); row.addView(b)
            val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = (10 * d).toInt()
            row.setOnClickListener { try { p.go() } catch (e: Exception) { } }
            list.addView(row, lp)
        }
    }

    private fun grantNext() {
        val p = perms().firstOrNull { !it.ok }
        if (p == null) { Toast.makeText(this, tr("All permissions are allowed ✅"), Toast.LENGTH_SHORT).show(); return }
        try { p.go() } catch (e: Exception) { }
    }
}
