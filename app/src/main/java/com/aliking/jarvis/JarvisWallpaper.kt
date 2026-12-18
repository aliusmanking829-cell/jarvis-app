package com.aliking.jarvis

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/** Jarvis lives inside the phone: neon picture with spinning rings behind your icons, and a rainbow light around the screen. */
class JarvisWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = JEngine()

    inner class JEngine : Engine() {
        private val h = Handler(Looper.getMainLooper())
        private var visible = false
        private var t = 0f
        private var art: Bitmap? = null
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val rainbow = intArrayOf(0xFFFF2D55.toInt(), 0xFFFFC400.toInt(), 0xFF39FF14.toInt(), 0xFF00E5FF.toInt(), 0xFF3D5AFE.toInt(), 0xFFD500F9.toInt(), 0xFFFF2D55.toInt())
        private val m = Matrix()
        private val loop = object : Runnable {
            override fun run() { draw(); if (visible) h.postDelayed(this, 33) }
        }

        override fun onCreate(sh: SurfaceHolder?) {
            super.onCreate(sh)
            try { art = BitmapFactory.decodeResource(resources, R.drawable.ali_photo) } catch (e: Throwable) { }
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            h.removeCallbacks(loop)
            if (v) h.post(loop)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder?) { visible = false; h.removeCallbacks(loop); super.onSurfaceDestroyed(holder) }
        override fun onSurfaceChanged(holder: SurfaceHolder?, f: Int, w: Int, hh: Int) { super.onSurfaceChanged(holder, f, w, hh); draw() }

        private fun draw() {
            val sh = surfaceHolder ?: return
            val c = try { sh.lockCanvas() } catch (e: Exception) { null } ?: return
            try { paint(c) } finally { try { sh.unlockCanvasAndPost(c) } catch (e: Exception) { } }
        }

        private fun paint(c: Canvas) {
            t += 0.033f
            val w = c.width.toFloat(); val hgt = c.height.toFloat()
            val speaking = JarvisService.running && JarvisService.state == "speaking"
            // dark background
            p.shader = LinearGradient(0f, 0f, 0f, hgt, intArrayOf(0xFF03060F.toInt(), 0xFF071233.toInt(), 0xFF02040A.toInt()), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, hgt, p); p.shader = null

            val cx = w / 2f; val cy = hgt * 0.34f
            val rad = min(w, hgt) * 0.40f
            // spinning rings behind the picture
            val pulse = if (speaking) 1f + 0.05f * sin(t * 14f) else 1f
            for (i in 0..2) {
                val r = rad * (1.12f + i * 0.13f) * pulse
                ring.strokeWidth = (3 + (2 - i) * 2) * resources.displayMetrics.density
                val a = t * (45f + i * 25f) * (if (i % 2 == 0) 1f else -1f)
                ring.color = when (i) { 0 -> 0xFF00E5FF.toInt(); 1 -> 0xFFD500F9.toInt(); else -> 0xFF3D5AFE.toInt() }
                ring.alpha = 220 - i * 40
                c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), a, 110f, false, ring)
                c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), a + 180f, 70f, false, ring)
            }
            // glow behind
            p.shader = RadialGradient(cx, cy, rad * 1.6f, intArrayOf(0x6600B4FF, 0x00000000), null, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, rad * 1.6f, p); p.shader = null

            // the Jarvis picture, faded into the dark at its edges
            art?.let { b ->
                val s = rad * 2f
                val dst = RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2)
                val sv = c.saveLayer(dst, null)
                c.drawBitmap(b, null, dst, p)
                p.shader = RadialGradient(cx, cy, s / 2f, intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP)
                p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
                c.drawRect(dst, p)
                p.xfermode = null; p.shader = null
                c.restoreToCount(sv)
            }

            // rainbow light that runs around the whole screen
            val d = resources.displayMetrics.density
            val sw = SweepGradient(w / 2f, hgt / 2f, rainbow, null)
            m.setRotate(t * 110f, w / 2f, hgt / 2f); sw.setLocalMatrix(m)
            edge.shader = sw
            for (i in 3 downTo 0) {
                val s = (3f + i * 5f) * d
                edge.strokeWidth = s
                edge.alpha = if (i == 0) 255 else 40 + (3 - i) * 20
                val inset = if (i == 0) s / 2f else 0f
                c.drawRoundRect(RectF(inset, inset, w - inset, hgt - inset), 30f * d, 30f * d, edge)
            }
        }
    }
}
