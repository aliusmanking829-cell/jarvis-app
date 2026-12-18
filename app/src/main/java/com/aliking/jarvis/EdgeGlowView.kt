package com.aliking.jarvis

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.view.View
import android.view.animation.LinearInterpolator

/** Rainbow neon light that runs around the screen edge. */
class EdgeGlowView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val m = Matrix()
    private var shader: SweepGradient? = null
    private var angle = 0f
    private val anim = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3200; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { angle = it.animatedValue as Float; invalidate() }
    }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        shader = SweepGradient(w / 2f, h / 2f,
            intArrayOf(0xFFFF2D55.toInt(), 0xFFFFC400.toInt(), 0xFF39FF14.toInt(), 0xFF00E5FF.toInt(), 0xFF3D5AFE.toInt(), 0xFFD500F9.toInt(), 0xFFFF2D55.toInt()), null)
    }

    override fun onDraw(canvas: Canvas) {
        val sh = shader ?: return
        val d = resources.displayMetrics.density
        val w = width.toFloat(); val h = height.toFloat()
        val r = 30f * d
        m.setRotate(angle, w / 2f, h / 2f)
        sh.setLocalMatrix(m)
        p.shader = sh
        for (i in 3 downTo 0) {
            val sw = (3f + i * 5f) * d
            p.strokeWidth = sw
            p.alpha = if (i == 0) 255 else 38 + (3 - i) * 22
            val inset = if (i == 0) sw / 2f else 0f
            canvas.drawRoundRect(RectF(inset, inset, w - inset, h - inset), r, r, p)
        }
    }
}
