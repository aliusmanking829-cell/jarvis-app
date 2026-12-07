package com.aliking.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var wave: WaveView
    private lateinit var pages: List<View>
    private lateinit var tvs: List<TextView>
    private lateinit var ics: List<ImageView>
    private lateinit var edtAsk: EditText
    private lateinit var chat: TextView
    private lateinit var chatScroll: ScrollView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.txtStatus)
        wave = findViewById(R.id.wave)
        edtAsk = findViewById(R.id.edtAsk)
        chat = findViewById(R.id.txtChat)
        chatScroll = findViewById(R.id.pageChat)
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
        findViewById<View>(R.id.btnSend).setOnClickListener { sendTyped() }
        edtAsk.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_SEND) { sendTyped(); true } else false }
        findViewById<View>(R.id.card1).setOnClickListener { cmd("یوٹیوب کھولو") }
        findViewById<View>(R.id.card2).setOnClickListener { cmd("کوئی اچھا سا پرانا گانا یوٹیوب پر چلاؤ") }
        findViewById<View>(R.id.card3).setOnClickListener { cmd("واٹس ایپ کھولو") }

        // settings page
        findViewById<View>(R.id.btnSave).setOnClickListener { saveSettings() }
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
        loadSettings()
        select(0)
        if (Prefs.get(this, "key").isBlank()) {
            select(3)
            Toast.makeText(this, "پہلے Gemini key ڈالیں اور Save دبائیں", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        JarvisService.listener = { role, text ->
            when (role) {
                "state" -> applyState(text)
                else -> refreshChat()
            }
        }
        applyState(if (JarvisService.running) JarvisService.state else "idle")
        refreshChat()
        findViewById<TextView>(R.id.txtHistory).text =
            Prefs.get(this, "history").split("\n").filter { it.isNotBlank() }.reversed().joinToString("\n\n") { "•  $it" }
        updatePerm()
    }

    override fun onPause() {
        JarvisService.listener = null
        super.onPause()
    }

    private fun applyState(s: String) {
        when (s) {
            "listening" -> { status.text = "سن رہا ہوں…"; wave.setActive(true) }
            "thinking" -> { status.text = "سوچ رہا ہوں…"; wave.setActive(true) }
            "speaking" -> { status.text = "بول رہا ہوں…"; wave.setActive(true) }
            else -> { status.text = "Tap to Talk"; wave.setActive(false) }
        }
    }

    private fun refreshChat() {
        chat.text = if (JarvisService.chat.isEmpty()) "ابھی کوئی بات چیت نہیں۔\nمائیک دبا کر بولیں۔" else JarvisService.chat.toString()
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun select(i: Int) {
        pages.forEachIndexed { k, p -> p.visibility = if (k == i) View.VISIBLE else View.GONE }
        tvs.forEachIndexed { k, t -> t.setTextColor(if (k == i) 0xFFFFB347.toInt() else 0xFF8A88B8.toInt()) }
        ics.forEachIndexed { k, v -> v.setColorFilter(if (k == i) 0xFFFFB347.toInt() else 0xFF8A88B8.toInt()) }
        if (i == 2) findViewById<TextView>(R.id.txtHistory).text =
            Prefs.get(this, "history").split("\n").filter { it.isNotBlank() }.reversed().joinToString("\n\n") { "•  $it" }
        if (i == 3) updatePerm()
    }

    private fun toggle() {
        if (JarvisService.running) {
            stopService(Intent(this, JarvisService::class.java))
            applyState("idle")
            return
        }
        if (Prefs.get(this, "key").isBlank()) { select(3); Toast.makeText(this, "پہلے Gemini key ڈالیں", Toast.LENGTH_LONG).show(); return }
        val need = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.POST_NOTIFICATIONS)
        if (need.isNotEmpty()) { requestPermissions(need.toTypedArray(), 7); return }
        startJarvis(null)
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

    private fun cmd(t: String) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { toggle(); return }
        if (Prefs.get(this, "key").isBlank()) { toggle(); return }
        startJarvis(t)
    }

    private fun sendTyped() {
        val t = edtAsk.text.toString().trim()
        if (t.isEmpty()) return
        edtAsk.setText("")
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(edtAsk.windowToken, 0)
        cmd(t)
        select(1)
    }

    private fun loadSettings() {
        findViewById<EditText>(R.id.setKey).setText(Prefs.get(this, "key"))
        findViewById<EditText>(R.id.setName).setText(Prefs.name(this))
        findViewById<EditText>(R.id.setContacts).setText(Prefs.get(this, "contacts", "bhai,بھائی,بھائی جان="))
        findViewById<EditText>(R.id.setProfile).setText(Prefs.get(this, "profile"))
        findViewById<RadioButton>(if (Prefs.lang(this) == "hi") R.id.langHi else R.id.langUr).isChecked = true
    }

    private fun saveSettings() {
        Prefs.put(this, "key", findViewById<EditText>(R.id.setKey).text.toString().trim())
        Prefs.put(this, "name", findViewById<EditText>(R.id.setName).text.toString().trim())
        Prefs.put(this, "contacts", findViewById<EditText>(R.id.setContacts).text.toString())
        Prefs.put(this, "profile", findViewById<EditText>(R.id.setProfile).text.toString())
        Prefs.put(this, "lang", if (findViewById<RadioButton>(R.id.langHi).isChecked) "hi" else "ur")
        Toast.makeText(this, "Save ہو گیا ✔ (اگر جارویس چل رہا ہے تو ایک بار بند کر کے دوبارہ چلائیں)", Toast.LENGTH_LONG).show()
    }

    private fun updatePerm() {
        val ov = Settings.canDrawOverlays(this)
        val bat = (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
        val acc = try { Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains(packageName) == true } catch (e: Exception) { false }
        findViewById<TextView>(R.id.txtPerm).text =
            "Display over apps: ${if (ov) "✅" else "❌"}\nBattery: ${if (bat) "✅" else "❌"}\nAccessibility: ${if (acc) "✅" else "❌"}"
    }
}
