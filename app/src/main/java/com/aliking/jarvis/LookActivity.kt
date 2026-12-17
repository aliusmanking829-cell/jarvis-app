package com.aliking.jarvis

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore

/** Opens the camera, then Jarvis tells what the photo shows and how to use it. No screen of its own. */
class LookActivity : Activity() {
    private var uri: Uri? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        try {
            val v = ContentValues()
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "jarvis_look_" + System.currentTimeMillis() + ".jpg")
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
        } catch (e: Exception) { uri = null }
        if (uri != null) i.putExtra(MediaStore.EXTRA_OUTPUT, uri)
        try { startActivityForResult(i, 31) } catch (e: Exception) { finish() }
    }

    override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
        super.onActivityResult(rc, res, data)
        val u = uri
        val cr = applicationContext.contentResolver
        val ctx = applicationContext
        if (res != RESULT_OK) {
            if (u != null) { try { cr.delete(u, null, null) } catch (e: Exception) { } }
            finish(); return
        }
        val thumb = data?.extras?.get("data") as? Bitmap
        Thread {
            var bmp: Bitmap? = null
            try {
                if (u != null) {
                    val o = BitmapFactory.Options(); o.inSampleSize = 2
                    val ins = cr.openInputStream(u)
                    bmp = BitmapFactory.decodeStream(ins, null, o)
                    ins?.close()
                }
            } catch (e: Exception) { }
            val fin = bmp ?: thumb
            val ans = if (fin == null) "" else Vision.camera(ctx, Vision.jpeg(fin))
            if (u != null) { try { cr.delete(u, null, null) } catch (e: Exception) { } }
            JarvisService.sayExternal(ans)
        }.start()
        finish()
    }
}
