package com.aliking.jarvis

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

class ImageEditActivity : Activity() {
    private var orig: Bitmap? = null
    private var cur: Bitmap? = null
    private lateinit var iv: ImageView

    override fun onCreate(b: Bundle?) {
        setTheme(Ui.theme(this))
        super.onCreate(b)
        val d = resources.displayMetrics.density
        val pad = (14 * d).toInt()
        val root = LinearLayout(this); root.orientation = LinearLayout.VERTICAL; root.setPadding(pad, pad, pad, pad)

        val title = TextView(this); title.text = "🖼  Create Image"; title.textSize = 22f
        title.setTextColor(Ui.color(this, R.attr.cText)); title.gravity = Gravity.CENTER
        root.addView(title, LinearLayout.LayoutParams(-1, -2))

        iv = ImageView(this); iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.background = resources.getDrawable(R.drawable.bg_card, theme)
        val lp = LinearLayout.LayoutParams(-1, 0, 1f); lp.topMargin = pad; lp.bottomMargin = pad
        root.addView(iv, lp)

        val hint = TextView(this); hint.text = T.t(this, "Choose a picture first, then edit it below")
        hint.setTextColor(Ui.color(this, R.attr.cSub)); hint.gravity = Gravity.CENTER; hint.textSize = 13f
        root.addView(hint)

        val hs = HorizontalScrollView(this); hs.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this); row.orientation = LinearLayout.HORIZONTAL
        hs.addView(row)
        fun fx(name: String, f: () -> Unit) {
            val t = TextView(this); t.text = name; t.textSize = 14f; t.gravity = Gravity.CENTER
            t.setTextColor(Ui.color(this, R.attr.cText)); t.background = resources.getDrawable(R.drawable.bg_chip, theme)
            t.setPadding((16 * d).toInt(), 0, (16 * d).toInt(), 0)
            val l = LinearLayout.LayoutParams(-2, (44 * d).toInt()); l.rightMargin = (8 * d).toInt(); l.topMargin = (8 * d).toInt()
            t.setOnClickListener { if (cur == null) toast(T.t(this, "Choose a picture first")) else f() }
            row.addView(t, l)
        }
        fx("⚫ B&W") { matrix(ColorMatrix().apply { setSaturation(0f) }) }
        fx("🟤 Sepia") { matrix(ColorMatrix(floatArrayOf(0.393f, 0.769f, 0.189f, 0f, 0f, 0.349f, 0.686f, 0.168f, 0f, 0f, 0.272f, 0.534f, 0.131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))) }
        fx("☀ Bright") { matrix(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, 40f, 0f, 1f, 0f, 0f, 40f, 0f, 0f, 1f, 0f, 40f, 0f, 0f, 0f, 1f, 0f))) }
        fx("🌙 Dark") { matrix(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, -40f, 0f, 1f, 0f, 0f, -40f, 0f, 0f, 1f, 0f, -40f, 0f, 0f, 0f, 1f, 0f))) }
        fx("◐ Contrast") { matrix(ColorMatrix(floatArrayOf(1.35f, 0f, 0f, 0f, -30f, 0f, 1.35f, 0f, 0f, -30f, 0f, 0f, 1.35f, 0f, -30f, 0f, 0f, 0f, 1f, 0f))) }
        fx("🎨 Vivid") { matrix(ColorMatrix().apply { setSaturation(1.7f) }) }
        fx("⟳ Rotate") { transform(Matrix().apply { postRotate(90f) }) }
        fx("⇋ Flip") { transform(Matrix().apply { postScale(-1f, 1f) }) }
        fx("✍ Text") { addText() }
        fx("↺ Reset") { cur = orig; iv.setImageBitmap(cur) }
        root.addView(hs)

        val bottom = LinearLayout(this); bottom.orientation = LinearLayout.HORIZONTAL
        fun big(text: String, f: () -> Unit) {
            val t = TextView(this); t.text = text; t.textSize = 16f; t.gravity = Gravity.CENTER
            t.setTextColor(0xFFFFFFFF.toInt()); t.background = resources.getDrawable(R.drawable.bg_btn, theme)
            val l = LinearLayout.LayoutParams(0, (52 * d).toInt(), 1f); l.topMargin = (12 * d).toInt(); l.leftMargin = (4 * d).toInt(); l.rightMargin = (4 * d).toInt()
            t.setOnClickListener { f() }
            bottom.addView(t, l)
        }
        big(T.t(this, "📂  Choose picture")) { pick() }
        big("💾  Save") { save() }
        root.addView(bottom)
        setContentView(root)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun pick() {
        startActivityForResult(Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), T.t(this, "Picture")), 21)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 21 && res == RESULT_OK && data?.data != null) {
            try {
                val u = data.data!!
                val o = BitmapFactory.Options(); o.inJustDecodeBounds = true
                contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
                var s = 1
                while (o.outWidth / s > 1800 || o.outHeight / s > 1800) s *= 2
                val o2 = BitmapFactory.Options(); o2.inSampleSize = s
                val bm = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o2) }
                if (bm != null) { orig = bm; cur = bm; iv.setImageBitmap(bm) } else toast(T.t(this, "Could not open the picture"))
            } catch (e: Exception) { toast(T.t(this, "Could not open the picture")) }
        }
    }

    private fun matrix(cm: ColorMatrix) {
        val src = cur ?: return
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); p.colorFilter = ColorMatrixColorFilter(cm)
        Canvas(out).drawBitmap(src, 0f, 0f, p)
        cur = out; iv.setImageBitmap(out)
    }

    private fun transform(m: Matrix) {
        val src = cur ?: return
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        cur = out; iv.setImageBitmap(out)
    }

    private fun addText() {
        val e = EditText(this); e.hint = T.t(this, "What to write on the picture?")
        AlertDialog.Builder(this).setTitle("Text").setView(e).setPositiveButton("OK") { _, _ ->
            val t = e.text.toString()
            val src = cur ?: return@setPositiveButton
            if (t.isBlank()) return@setPositiveButton
            val out = src.copy(Bitmap.Config.ARGB_8888, true)
            val c = Canvas(out)
            val size = out.width / 11f
            val fill = Paint(Paint.ANTI_ALIAS_FLAG); fill.color = 0xFFFFFFFF.toInt(); fill.textSize = size; fill.textAlign = Paint.Align.CENTER; fill.isFakeBoldText = true
            val stroke = Paint(fill); stroke.color = 0xFF000000.toInt(); stroke.style = Paint.Style.STROKE; stroke.strokeWidth = size / 8
            val x = out.width / 2f; val y = out.height - size * 1.2f
            c.drawText(t, x, y, stroke); c.drawText(t, x, y, fill)
            cur = out; iv.setImageBitmap(out)
        }.setNegativeButton("Cancel", null).show()
    }

    private fun save() {
        val bm = cur ?: run { toast(T.t(this, "Choose a picture first")); return }
        val name = "Jarvis_${System.currentTimeMillis()}.jpg"
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues()
                v.put(MediaStore.Images.Media.DISPLAY_NAME, name)
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Jarvis")
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
                contentResolver.openOutputStream(uri)!!.use { bm.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                toast(T.t(this, "Saved to Gallery ✔ (Pictures/Jarvis)"))
            } else {
                val f = File(getExternalFilesDir(null), name)
                f.outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                toast("Save: ${f.absolutePath}")
            }
        } catch (e: Exception) { toast(T.t(this, "Could not save")) }
    }
}
