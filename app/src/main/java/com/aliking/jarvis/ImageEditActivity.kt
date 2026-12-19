package com.aliking.jarvis

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Photo Studio: pick a photo and watch it being drawn like a pencil sketch; or change background / clothes with AI. */
class ImageEditActivity : Activity() {
    private var photo: Bitmap? = null      // the picture the styles start from
    private var result: Bitmap? = null     // the finished styled picture (what gets saved)
    private lateinit var canvasView: SketchView
    private lateinit var play: TextView
    private lateinit var prog: SeekBar
    private lateinit var speedTxt: TextView
    private lateinit var status: TextView
    private val ui = Handler(Looper.getMainLooper())
    private var camUri: Uri? = null
    private var busy = false

    // ---- reveal animation state ----
    private var tiles = IntArray(0)         // tile indexes in drawing order
    private var tileSize = 8
    private var cols = 0
    private var shown = 0                   // how many tiles are drawn
    private var playing = false
    private var speed = 4
    private var last = 0L
    private var paper: Bitmap? = null       // what is drawn so far
    private var pcv: Canvas? = null
    private var fullPaper = true            // true when the whole picture is shown (AI edit results)

    private val tick = object : Runnable {
        override fun run() {
            if (!playing) return
            val now = System.currentTimeMillis()
            val dt = (now - last).coerceAtMost(100); last = now
            val per = max(1f, tiles.size / 40000f * 1000f) // tiles per second at 1x (whole picture ~40 s)
            val add = (per * speed * dt / 1000f).toInt().coerceAtLeast(1)
            advance(min(tiles.size, shown + add))
            if (shown >= tiles.size) { playing = false; play.text = "▶" ; return }
            ui.postDelayed(this, 16)
        }
    }

    override fun onCreate(b: Bundle?) {
        setTheme(Ui.theme(this))
        super.onCreate(b)
        val d = resources.displayMetrics.density
        val pad = (12 * d).toInt()
        val root = LinearLayout(this); root.orientation = LinearLayout.VERTICAL; root.setPadding(pad, pad, pad, pad)

        val title = TextView(this); title.text = T.t(this, "🎨  Photo Studio"); title.textSize = 21f
        title.setTextColor(Ui.color(this, R.attr.cText)); title.gravity = Gravity.CENTER
        root.addView(title, LinearLayout.LayoutParams(-1, -2))

        canvasView = SketchView()
        val lp = LinearLayout.LayoutParams(-1, 0, 1f); lp.topMargin = pad / 2; lp.bottomMargin = pad / 2
        root.addView(canvasView, lp)

        status = TextView(this); status.textSize = 13f; status.gravity = Gravity.CENTER
        status.setTextColor(Ui.color(this, R.attr.cSub)); status.text = T.t(this, "Choose a photo from the gallery or camera")
        root.addView(status)

        // controls card: play, progress, speed
        val card = LinearLayout(this); card.orientation = LinearLayout.VERTICAL
        card.background = resources.getDrawable(R.drawable.bg_card, theme); card.setPadding(pad, pad / 2, pad, pad / 2)
        val r1 = LinearLayout(this); r1.gravity = Gravity.CENTER_VERTICAL
        play = TextView(this); play.text = "▶"; play.textSize = 26f; play.gravity = Gravity.CENTER
        play.setTextColor(Ui.color(this, R.attr.cAccent)); play.setOnClickListener { togglePlay() }
        r1.addView(play, LinearLayout.LayoutParams((48 * d).toInt(), (48 * d).toInt()))
        prog = SeekBar(this); prog.max = 1000
        prog.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, user: Boolean) { if (user && tiles.isNotEmpty()) { playing = false; play.text = "▶"; seekTo((v / 1000f * tiles.size).toInt()) } }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        r1.addView(prog, LinearLayout.LayoutParams(0, -2, 1f))
        val rep = TextView(this); rep.text = "↻"; rep.textSize = 26f; rep.gravity = Gravity.CENTER
        rep.setTextColor(Ui.color(this, R.attr.cAccent)); rep.setOnClickListener { replay() }
        r1.addView(rep, LinearLayout.LayoutParams((48 * d).toInt(), (48 * d).toInt()))
        card.addView(r1)
        val r2 = LinearLayout(this); r2.gravity = Gravity.CENTER_VERTICAL
        speedTxt = TextView(this); speedTxt.text = T.t(this, "Speed") + " 4x"; speedTxt.textSize = 12f
        speedTxt.setTextColor(Ui.color(this, R.attr.cSub))
        r2.addView(speedTxt, LinearLayout.LayoutParams((86 * d).toInt(), -2))
        val sp = SeekBar(this); sp.max = 7; sp.progress = 3
        sp.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, user: Boolean) { speed = v + 1; speedTxt.text = T.t(this@ImageEditActivity, "Speed") + " ${speed}x" }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        r2.addView(sp, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(r2)
        root.addView(card, LinearLayout.LayoutParams(-1, -2))

        fun chips(vararg items: Pair<String, () -> Unit>) {
            val hs = HorizontalScrollView(this); hs.isHorizontalScrollBarEnabled = false
            val row = LinearLayout(this); hs.addView(row)
            for ((name, f) in items) {
                val t = TextView(this); t.text = T.t(this, name); t.textSize = 14f; t.gravity = Gravity.CENTER
                t.setTextColor(Ui.color(this, R.attr.cText)); t.background = resources.getDrawable(R.drawable.bg_chip, theme)
                t.setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
                val l = LinearLayout.LayoutParams(-2, (42 * d).toInt()); l.rightMargin = (8 * d).toInt(); l.topMargin = (8 * d).toInt()
                t.setOnClickListener { f() }
                row.addView(t, l)
            }
            root.addView(hs)
        }
        chips("📂  Gallery" to { pick() }, "📷  Camera" to { camera() }, "💾  Save" to { save(false) }, "📤  Share" to { save(true) })
        chips("✏  Pencil sketch" to { style(0) }, "🖍  Colour pencil" to { style(1) }, "🎭  Cartoon" to { style(2) }, "⚡  Neon lines" to { style(3) })
        chips("🌄  Change background" to { aiAsk("Change background", "Which background? e.g. beach, neon city, mountains", "Change ONLY the background of this photo to: %s. Keep the person, face, pose and clothes exactly the same.") },
            "👕  Change clothes" to { aiAsk("Change clothes", "Which clothes? e.g. black suit, white shalwar kameez", "Change ONLY the clothes of the person in this photo to: %s. Keep the face, pose and background exactly the same.") },
            "✨  AI edit" to { aiAsk("AI edit", "What should change? e.g. make it a neon portrait", "Edit this photo as follows, keeping the person recognisable: %s.") })
        setContentView(root)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    private fun need(): Bitmap? { val p = photo; if (p == null) toast(T.t(this, "Choose a photo first")); return p }

    // ---------------- picking ----------------
    private fun pick() { startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), T.t(this, "Picture")), 21) }

    private fun camera() {
        try {
            val v = ContentValues()
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "jarvis_studio_" + System.currentTimeMillis() + ".jpg")
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            camUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
            val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            if (camUri != null) i.putExtra(MediaStore.EXTRA_OUTPUT, camUri)
            startActivityForResult(i, 22)
        } catch (e: Exception) { toast(T.t(this, "Could not open the camera")) }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 21 && res == RESULT_OK && data?.data != null) load(data.data!!, false)
        if (req == 22) {
            val u = camUri
            if (res == RESULT_OK && u != null) load(u, true) else if (u != null) { try { contentResolver.delete(u, null, null) } catch (e: Exception) { } }
        }
    }

    private fun load(u: Uri, deleteAfter: Boolean) {
        try {
            val o = BitmapFactory.Options(); o.inJustDecodeBounds = true
            contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1
            while (o.outWidth / s > 1100 || o.outHeight / s > 1100) s *= 2
            val o2 = BitmapFactory.Options(); o2.inSampleSize = s
            val bm = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o2) }
            if (deleteAfter) { try { contentResolver.delete(u, null, null) } catch (e: Exception) { } }
            if (bm == null) { toast(T.t(this, "Could not open the picture")); return }
            photo = bm; result = bm
            showFull(bm)
            status.text = T.t(this, "Now choose a style below")
        } catch (e: Exception) { toast(T.t(this, "Could not open the picture")) }
    }

    // ---------------- showing ----------------
    private fun showFull(b: Bitmap) {
        playing = false; play.text = "▶"
        ui.removeCallbacks(tick)
        fullPaper = true
        paper = b; pcv = null; tiles = IntArray(0); shown = 0; prog.progress = 1000
        result = b
        canvasView.invalidate()
    }

    private fun startReveal(sk: Bitmap) {
        // order tiles: top to bottom in rows, left-right then right-left, blank paper skipped
        val ts = max(5, sk.width / 100)
        val c = (sk.width + ts - 1) / ts; val r = (sk.height + ts - 1) / ts
        val px = IntArray(sk.width * sk.height); sk.getPixels(px, 0, sk.width, 0, 0, sk.width, sk.height)
        val list = ArrayList<Int>(c * r)
        for (ty in 0 until r) {
            val rowList = ArrayList<Int>()
            for (tx in 0 until c) {
                var dark = 0; var n = 0
                var y = ty * ts
                while (y < min(sk.height, (ty + 1) * ts)) {
                    var x = tx * ts
                    while (x < min(sk.width, (tx + 1) * ts)) { val p = px[y * sk.width + x]; dark += 255 - ((p shr 8) and 255); n++; x += 2 }
                    y += 2
                }
                if (n > 0 && dark / n > 10) rowList.add(ty * c + tx)
            }
            if (ty % 2 == 1) rowList.reverse()
            list.addAll(rowList)
        }
        tiles = list.toIntArray(); tileSize = ts; cols = c; shown = 0
        fullPaper = false
        val pb = Bitmap.createBitmap(sk.width, sk.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(pb); cv.drawColor(PAPER)
        paper = pb; pcv = cv; src = sk
        prog.progress = 0
        playing = true; play.text = "⏸"; last = System.currentTimeMillis()
        ui.removeCallbacks(tick); ui.post(tick)
        canvasView.invalidate()
    }

    private var src: Bitmap? = null

    private fun advance(to: Int) {
        val cv = pcv ?: return
        val s = src ?: return
        val r = Rect()
        for (i in shown until to) {
            val t = tiles[i]; val tx = t % cols; val ty = t / cols
            r.set(tx * tileSize, ty * tileSize, min(s.width, (tx + 1) * tileSize), min(s.height, (ty + 1) * tileSize))
            cv.drawBitmap(s, r, r, null)
        }
        shown = to
        if (tiles.isNotEmpty()) prog.progress = (shown * 1000L / tiles.size).toInt()
        canvasView.invalidate()
    }

    private fun seekTo(n: Int) {
        val cv = pcv ?: return
        val s = src ?: return
        if (n < shown) { cv.drawColor(PAPER); shown = 0 }
        advance(min(tiles.size, n))
    }

    private fun togglePlay() {
        if (tiles.isEmpty()) { toast(T.t(this, "Choose a style first")); return }
        if (shown >= tiles.size) { replay(); return }
        playing = !playing; play.text = if (playing) "⏸" else "▶"
        if (playing) { last = System.currentTimeMillis(); ui.removeCallbacks(tick); ui.post(tick) }
    }

    private fun replay() {
        val cv = pcv ?: run { toast(T.t(this, "Choose a style first")); return }
        cv.drawColor(PAPER); shown = 0; prog.progress = 0
        playing = true; play.text = "⏸"; last = System.currentTimeMillis()
        ui.removeCallbacks(tick); ui.post(tick)
    }

    // ---------------- styles (done on the phone) ----------------
    private fun style(k: Int) {
        val p = need() ?: return
        if (busy) return
        busy = true; status.text = T.t(this, "Drawing…")
        Thread {
            val out = try { Sketcher.make(p, k) } catch (e: Throwable) { null }
            ui.post {
                busy = false
                if (out == null) { toast(T.t(this, "Not enough memory, try a smaller photo")); return@post }
                result = out
                status.text = T.t(this, "Watch it being drawn. Save or share when done.")
                startReveal(out)
            }
        }.start()
    }

    // ---------------- AI edits (Gemini) ----------------
    private fun aiAsk(titleKey: String, hint: String, template: String) {
        val p = need() ?: return
        val e = EditText(this); e.hint = T.t(this, hint)
        AlertDialog.Builder(this).setTitle(T.t(this, titleKey)).setView(e)
            .setPositiveButton("OK") { _, _ ->
                val w = e.text.toString().trim()
                if (w.isNotEmpty()) aiRun(p, template.replace("%s", w))
            }.setNegativeButton(T.t(this, "Cancel"), null).show()
    }

    private fun aiRun(p: Bitmap, instruction: String) {
        if (busy) return
        busy = true; status.text = T.t(this, "AI is working… (up to 1 minute)")
        Thread {
            val err = arrayOf("")
            val bo = ByteArrayOutputStream(); p.compress(Bitmap.CompressFormat.JPEG, 88, bo)
            val bytes = Brain.imageEdit(this, bo.toByteArray(), instruction, err)
            val bm = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            ui.post {
                busy = false
                if (bm == null) {
                    status.text = T.t(this, "AI picture failed") + ": " + err[0]
                } else {
                    photo = bm
                    status.text = T.t(this, "Done. You can now draw it as a sketch too.")
                    showFull(bm)
                }
            }
        }.start()
    }

    // ---------------- save / share ----------------
    private fun save(share: Boolean) {
        val bm = result ?: run { toast(T.t(this, "Choose a photo first")); return }
        try {
            val v = ContentValues()
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "Jarvis_${System.currentTimeMillis()}.png")
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Jarvis")
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
            contentResolver.openOutputStream(uri)!!.use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (share) {
                val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(i, "Share"))
            } else toast(T.t(this, "Saved to Gallery ✔ (Pictures/Jarvis)"))
        } catch (e: Exception) { toast(T.t(this, "Could not save")) }
    }

    override fun onPause() { playing = false; ui.removeCallbacks(tick); if (tiles.isNotEmpty()) play.text = "▶"; super.onPause() }

    companion object { const val PAPER = 0xFFE8E5DA.toInt() }

    // ---------------- the drawing board ----------------
    private inner class SketchView : View(this@ImageEditActivity) {
        private val p = Paint(Paint.FILTER_BITMAP_FLAG)
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dst = Rect()
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val bg = Paint().apply { color = if (fullPaper && paper == null) 0 else PAPER }
            c.drawRoundRect(0f, 0f, w, h, 28f, 28f, bg)
            val b = paper ?: return
            val sc = min(w / b.width, h / b.height)
            val dw = (b.width * sc).toInt(); val dh = (b.height * sc).toInt()
            val l = ((w - dw) / 2).toInt(); val t = ((h - dh) / 2).toInt()
            dst.set(l, t, l + dw, t + dh)
            c.drawBitmap(b, null, dst, p)
            if (!fullPaper && shown in 1 until tiles.size) {
                val ti = tiles[shown - 1]; val tx = (ti % cols + 0.5f) * tileSize; val ty = (ti / cols + 0.5f) * tileSize
                val x = l + tx * sc; val y = t + ty * sc
                pen.shader = RadialGradient(x, y, 26f, intArrayOf(0xFFFF8A00.toInt(), 0x55FF8A00, 0x00FF8A00), null, Shader.TileMode.CLAMP)
                c.drawCircle(x, y, 26f, pen)
            }
        }
    }
}

/** Turns a photo into a pencil sketch, colour pencil, cartoon or neon lines. */
object Sketcher {
    private const val PAPER_R = 232; private const val PAPER_G = 229; private const val PAPER_B = 218

    private fun blur(a: IntArray, w: Int, h: Int, r: Int): IntArray {
        var src = a
        repeat(2) {
            val tmp = IntArray(w * h)
            for (y in 0 until h) {
                var sum = 0
                for (x in -r..r) sum += src[y * w + x.coerceIn(0, w - 1)]
                for (x in 0 until w) {
                    tmp[y * w + x] = sum / (2 * r + 1)
                    sum += src[y * w + (x + r + 1).coerceAtMost(w - 1)] - src[y * w + (x - r).coerceAtLeast(0)]
                }
            }
            val out = IntArray(w * h)
            for (x in 0 until w) {
                var sum = 0
                for (y in -r..r) sum += tmp[y.coerceIn(0, h - 1) * w + x]
                for (y in 0 until h) {
                    out[y * w + x] = sum / (2 * r + 1)
                    sum += tmp[(y + r + 1).coerceAtMost(h - 1) * w + x] - tmp[(y - r).coerceAtLeast(0) * w + x]
                }
            }
            src = out
        }
        return src
    }

    /** kind: 0 pencil, 1 colour pencil, 2 cartoon, 3 neon lines */
    fun make(photo: Bitmap, kind: Int): Bitmap {
        val sc = min(1f, 900f / max(photo.width, photo.height))
        val bm = if (sc < 1f) Bitmap.createScaledBitmap(photo, (photo.width * sc).toInt(), (photo.height * sc).toInt(), true) else photo
        val w = bm.width; val h = bm.height
        val px = IntArray(w * h); bm.getPixels(px, 0, w, 0, 0, w, h)
        val gray = IntArray(w * h) { val p = px[it]; (0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255)).toInt() }
        val inv = IntArray(w * h) { 255 - gray[it] }
        val bl = blur(inv, w, h, max(3, min(w, h) / 70))
        // colour dodge: the classic pencil-drawing trick
        val line = IntArray(w * h) {
            val d = (gray[it] * 255) / (256 - bl[it]).coerceAtLeast(1)
            d.coerceIn(0, 255)
        }
        val out = IntArray(w * h)
        for (i in 0 until w * h) {
            // stronger darks so the pencil lines are visible, light areas stay paper
            val l = (255 - ((255 - line[i]) * 1.5f).toInt()).coerceIn(0, 255)
            var rr = 0
            var gg = 0
            var bb = 0
            val p = px[i]; val pr = (p shr 16) and 255; val pg = (p shr 8) and 255; val pb = p and 255
            when (kind) {
                0 -> { rr = PAPER_R * l / 255; gg = PAPER_G * l / 255; bb = PAPER_B * l / 255 }
                1 -> { val k = 0.35f + 0.65f * l / 255f; rr = (pr * 0.55f * k + PAPER_R * 0.45f * l / 255f).toInt(); gg = (pg * 0.55f * k + PAPER_G * 0.45f * l / 255f).toInt(); bb = (pb * 0.55f * k + PAPER_B * 0.45f * l / 255f).toInt() }
                2 -> {
                    val e = if (l < 110) 0.15f else 1f
                    rr = (((pr / 48) * 48 + 24) * e).toInt()
                    gg = (((pg / 48) * 48 + 24) * e).toInt()
                    bb = (((pb / 48) * 48 + 24) * e).toInt()
                }
                else -> { val e = (255 - l) / 255f; rr = (e * 30).toInt(); gg = (e * 229).toInt().coerceAtMost(255); bb = (e * 255).toInt() }
            }
            out[i] = (0xFF shl 24) or (rr.coerceIn(0, 255) shl 16) or (gg.coerceIn(0, 255) shl 8) or bb.coerceIn(0, 255)
        }
        val res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        res.setPixels(out, 0, w, 0, 0, w, h)
        return res
    }
}
