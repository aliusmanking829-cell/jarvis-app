package com.aliking.jarvis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.TypedValue
import android.view.ViewOutlineProvider
import android.widget.ImageView
import java.io.File

object Ui {
    val AVATARS = intArrayOf(R.drawable.avatar_0, R.drawable.avatar_1, R.drawable.avatar_2, R.drawable.avatar_3)

    fun theme(c: Context) = if (Prefs.get(c, "theme", "dark") == "light") R.style.AppThemeLight else R.style.AppTheme

    fun color(c: Context, attr: Int): Int {
        val tv = TypedValue()
        c.theme.resolveAttribute(attr, tv, true)
        return tv.data
    }

    fun customAvatar(c: Context): Bitmap? {
        val f = File(c.filesDir, "avatar.jpg")
        return if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }

    fun circle(iv: ImageView) {
        iv.outlineProvider = ViewOutlineProvider.BACKGROUND
        iv.clipToOutline = true
    }
}
