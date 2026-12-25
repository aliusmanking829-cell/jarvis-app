package com.aliking.jarvis

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Region
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.sin

/** The neon Jarvis picture: spinning globe, moving light, talking mouth and live phone stats. */
class HudView(c: Context, a: AttributeSet?) : View(c, a) {
    private val art: Bitmap = BitmapFactory.decodeResource(resources, R.drawable.hud_art)
    private val src = Rect(0, 0, art.width, art.height)
    private val dst = RectF()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; color = 0xFFFFFFFF.toInt() }
    private val scan = Paint()
    private val clip = Path()
    private val sil = Path()
    private val ringP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val t0 = SystemClock.uptimeMillis()

    var speaking = false
    var listening = false
    var cpuLabel = "--"
    var ramPct = 0
    var online = true
    var battPct = 0
    var netText = "…"

    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { invalidate() }
    }

    fun run(on: Boolean) { if (on) { if (!anim.isStarted) anim.start() } else anim.cancel() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val maxW = MeasureSpec.getSize(wSpec)
        val ratio = art.height / art.width.toFloat()
        val hSize = MeasureSpec.getSize(hSpec)
        var w = maxW
        // if the screen gives us a limited height, shrink the picture to fit it (keeping its shape)
        if (MeasureSpec.getMode(hSpec) != MeasureSpec.UNSPECIFIED && hSize > 0) w = minOf(maxW, (hSize / ratio).toInt())
        w = maxOf(w, 1)
        setMeasuredDimension(w, (w * ratio).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val bh = h * 0.13f
        val k = w / 1024f
        val pts = floatArrayOf(385f,70f, 440f,40f, 470f,80f, 515f,12f, 560f,80f, 600f,40f, 633f,62f, 610f,140f, 660f,230f, 690f,330f, 760f,400f, 830f,460f, 880f,560f, 900f,752f, 120f,752f, 130f,640f, 190f,520f, 250f,450f, 330f,380f, 340f,300f, 380f,200f, 410f,140f)
        sil.reset()
        sil.moveTo(pts[0] * k, pts[1] * k)
        var i = 2
        while (i < pts.size) { sil.lineTo(pts[i] * k, pts[i + 1] * k); i += 2 }
        sil.close()
        scan.shader = LinearGradient(0f, -bh, 0f, bh, intArrayOf(0x0000B4FF, 0x4035D0FF, 0x0000B4FF), null, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val s = w / art.width
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        dst.set(0f, 0f, w, h)
        canvas.drawBitmap(art, src, dst, p)

        // moving light (up and down)
        val y = h * (0.5f + 0.5f * sin(t * 0.8f))
        canvas.save(); canvas.translate(0f, y)
        canvas.drawRect(0f, -h * 0.13f, w, h * 0.13f, scan)
        canvas.restore()

        // rotating rings behind the robot
        rings(canvas, s, t, w)

        // spinning globe
        val gx = 517f * s; val gy = 592f * s; val gr = 104f * s
        clip.reset(); clip.addCircle(gx, gy, gr, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        canvas.rotate(t * 16f, gx, gy)
        canvas.drawBitmap(art, src, dst, p)
        canvas.restore()
        fill.shader = null
        fill.color = ((18 + 14 * (0.5f + 0.5f * sin(t * 2f))).toInt() shl 24) or 0x0035D0FF
        canvas.drawCircle(gx, gy, gr, fill)

        // glowing eyes
        val ea = if (speaking) 150 else 70
        fill.color = (((ea * (0.6f + 0.4f * abs(sin(t * 5f)))).toInt()) shl 24) or 0x0090F0FF
        canvas.drawOval(RectF(430f * s, 262f * s, 482f * s, 286f * s), fill)
        canvas.drawOval(RectF(542f * s, 262f * s, 594f * s, 286f * s), fill)

        // talking mouth
        val mx = 512f * s; val my = 352f * s
        val open = when {
            speaking -> 5f + 26f * abs(sin(t * 10f)) * (0.55f + 0.45f * abs(sin(t * 3.3f)))
            listening -> 4f + 2f * abs(sin(t * 2f))
            else -> 3f
        } * s
        val mw = 62f * s
        for ((grow, alpha) in listOf(10f to 45, 5f to 100, 0f to 235)) {
            fill.color = (alpha shl 24) or (if (grow == 0f) 0x008CF3FF else 0x0035D0FF)
            val hh = open + grow * s
            canvas.drawRoundRect(RectF(mx - mw / 2 - grow * s, my - hh / 2, mx + mw / 2 + grow * s, my + hh / 2), hh / 2, hh / 2, fill)
        }

        // live panels (they cover the picture's fixed panels)
        panel(canvas, s, 10f, 160f, 242f, 306f)
        panel(canvas, s, 10f, 320f, 212f, 462f)
        panel(canvas, s, 760f, 160f, 1012f, 292f)
        panel(canvas, s, 798f, 320f, 1012f, 446f)
        label(canvas, s, "CPU", 106f, 205f, 28f, 0xFF9BE8FF.toInt()); label(canvas, s, cpuLabel, 106f, 262f, if (cpuLabel.length > 5) 30f else 44f, 0xFFFFFFFF.toInt())
        chip(canvas, s, 26f, 190f)
        label(canvas, s, "RAM", 106f, 370f, 28f, 0xFF9BE8FF.toInt()); label(canvas, s, "$ramPct%", 106f, 425f, 44f, 0xFFFFFFFF.toInt())
        bar(canvas, s, 22f, 436f, 200f, ramPct)
        label(canvas, s, "Internet", 850f, 205f, 26f, 0xFFFFFFFF.toInt())
        label(canvas, s, if (online) "Connected ✓" else "Offline", 850f, 240f, 28f, if (online) 0xFF2CF05A.toInt() else 0xFFFF5A5A.toInt())
        label(canvas, s, if (online) netText else "—", 850f, 278f, 28f, 0xFFFFD84A.toInt())
        stroke.color = 0xFF35D0FF.toInt(); stroke.strokeWidth = 3f * s
        canvas.drawCircle(808f * s, 222f * s, 22f * s, stroke); canvas.drawOval(RectF(796f * s, 200f * s, 820f * s, 244f * s), stroke)
        label(canvas, s, "Battery", 880f, 362f, 28f, 0xFF9BE8FF.toInt()); label(canvas, s, "$battPct%", 880f, 416f, 44f, 0xFFFFFFFF.toInt())
        bar(canvas, s, 814f, 428f, 1000f, battPct)
    }

    private fun rings(c: Canvas, s: Float, t: Float, w: Float) {
        val cx = 515f * s; val cy = 322f * s
        val specs = arrayOf(floatArrayOf(300f, 14f, 34f), floatArrayOf(262f, -22f, 24f), floatArrayOf(222f, 32f, 44f))
        c.save()
        c.clipRect(0f, 0f, w, 440f * s)
        c.clipOutPath(sil)
        for (sp in specs) {
            val r = sp[0] * s
            val rect = RectF(cx - r, cy - r, cx + r, cy + r)
            val base = t * sp[1]
            for (k in 0 until 4) {
                val a = base + k * 90f
                ringP.strokeWidth = 11f * s; ringP.color = 0x3035D0FF
                c.drawArc(rect, a, sp[2], false, ringP)
                ringP.strokeWidth = 4f * s; ringP.color = 0xFFB4F3FF.toInt()
                c.drawArc(rect, a, sp[2], false, ringP)
            }
        }
        c.restore()
    }

    private fun panel(c: Canvas, s: Float, l: Float, t: Float, r: Float, b: Float) {
        val rect = RectF(l * s, t * s, r * s, b * s)
        fill.color = 0xF2031428.toInt()
        c.drawRoundRect(rect, 16f * s, 16f * s, fill)
        stroke.color = 0x6635D0FF; stroke.strokeWidth = 7f * s
        c.drawRoundRect(rect, 16f * s, 16f * s, stroke)
        stroke.color = 0xFF35D0FF.toInt(); stroke.strokeWidth = 2f * s
        c.drawRoundRect(rect, 16f * s, 16f * s, stroke)
    }

    private fun label(c: Canvas, s: Float, str: String, x: Float, y: Float, size: Float, color: Int) {
        text.textSize = size * s; text.color = color
        c.drawText(str, x * s, y * s, text)
    }

    private fun chip(c: Canvas, s: Float, x: Float, y: Float) {
        stroke.color = 0xFF35D0FF.toInt(); stroke.strokeWidth = 4f * s
        c.drawRoundRect(RectF(x * s, y * s, (x + 56f) * s, (y + 56f) * s), 6f * s, 6f * s, stroke)
        fill.color = 0xFF35D0FF.toInt()
        c.drawRect(RectF((x + 16f) * s, (y + 16f) * s, (x + 40f) * s, (y + 40f) * s), fill)
    }

    private fun bar(c: Canvas, s: Float, l: Float, t: Float, r: Float, pct: Int) {
        fill.color = 0xFF0B2A45.toInt()
        c.drawRoundRect(RectF(l * s, t * s, r * s, (t + 16f) * s), 8f * s, 8f * s, fill)
        fill.color = if (pct < 20) 0xFFFF5A5A.toInt() else 0xFF2CF05A.toInt()
        val fr = (pct.coerceIn(0, 100) / 100f)
        c.drawRoundRect(RectF(l * s, t * s, (l + (r - l) * fr) * s, (t + 16f) * s), 8f * s, 8f * s, fill)
    }
}
