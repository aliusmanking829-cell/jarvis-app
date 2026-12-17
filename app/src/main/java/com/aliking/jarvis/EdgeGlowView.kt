package com.aliking.jarvis

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/** Soft neon light around the screen edge (drawn once; the service only fades its alpha, so it is cheap). */
class EdgeGlowView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val w = width.toFloat(); val h = height.toFloat()
        val r = 30f * d
        for (i in 4 downTo 0) {
            val sw = (3f + i * 5f) * d
            p.strokeWidth = sw
            val a = if (i == 0) 235 else (26 + (4 - i) * 14)
            p.color = Color.argb(a, 40, 190, 255)
            val inset = if (i == 0) sw / 2f else 0f
            canvas.drawRoundRect(RectF(inset, inset, w - inset, h - inset), r, r, p)
        }
    }
}
