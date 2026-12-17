package com.aliking.jarvis

import android.content.Context
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

/** Lets Jarvis look at the screen or at a camera photo (through Gemini) and speak what it sees. */
object Vision {
    const val SCREEN_TASK = "This is a screenshot of the user's phone. Read the important visible text aloud for him and briefly say what is on the screen. If any text is in English or another language, translate it into the reply language. Keep it under 8 short sentences and skip battery, clock and menus."
    const val CAMERA_TASK = "The user is showing this to the phone camera. Say clearly what it is, then explain the correct way to use or handle it in simple steps. If there is text on it, read it and translate it into the reply language. Keep it under 6 short sentences."

    fun jpeg(b: Bitmap): ByteArray {
        val m = 1280f
        val sc = minOf(1f, m / maxOf(b.width, b.height).toFloat())
        val s = if (sc < 1f) Bitmap.createScaledBitmap(b, (b.width * sc).toInt(), (b.height * sc).toInt(), true) else b
        val o = ByteArrayOutputStream()
        s.compress(Bitmap.CompressFormat.JPEG, 75, o)
        return o.toByteArray()
    }

    /** Needs the Accessibility service. [done] is called from a background thread. */
    fun screen(ctx: Context, done: (String) -> Unit) {
        val acc = JarvisAccessibility.inst
        if (acc == null) { done(""); return }
        acc.screenshot { bmp ->
            val txt = acc.screenText()
            Thread {
                if (bmp != null) done(Brain.vision(ctx, jpeg(bmp), txt, SCREEN_TASK))
                else if (txt.isNotBlank()) done(Brain.vision(ctx, null, txt, SCREEN_TASK))
                else done("")
            }.start()
        }
    }

    fun camera(ctx: Context, jpeg: ByteArray): String = Brain.vision(ctx, jpeg, "", CAMERA_TASK)
}
