package com.aliking.jarvis

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.sin

class WaveView(c: Context, a: AttributeSet?) : View(c, a) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFA66BFF.toInt(); strokeCap = Paint.Cap.ROUND
    }
    private var phase = 0f
    private var active = false
    private val anim = ValueAnimator.ofFloat(0f, 6.2831f).apply {
        duration = 900; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }

    fun setActive(on: Boolean) {
        active = on
        if (on) { if (!anim.isStarted) anim.start() } else { anim.cancel(); invalidate() }
    }

    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val d = resources.displayMetrics.density
        val n = 34
        val left = w * 0.18f; val right = w * 0.82f
        val step = (right - left) / (n - 1)
        paint.strokeWidth = 2.2f * d
        for (i in 0 until n) {
            val x = left + i * step
            val env = 1f - abs((i - n / 2f) / (n / 2f))
            val amp = if (active) (0.25f + 0.75f * abs(sin(phase + i * 0.55f))) * env else 0.0f
            val half = (1.5f * d) + amp * (h / 2f - 2f * d)
            canvas.drawLine(x, h / 2f - half, x, h / 2f + half, paint)
        }
    }
}
