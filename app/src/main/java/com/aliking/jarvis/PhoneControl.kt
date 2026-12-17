package com.aliking.jarvis

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.KeyEvent

/** Voice-controlled phone actions. Returns false if the action could not be done. */
object PhoneControl {
    private var torch = false

    fun needsAccessibility(cmd: String) = cmd in listOf("screenshot", "home", "back", "recents", "notifications", "lock", "unlock", "scroll_down", "scroll_up", "like", "subscribe", "save_image")

    fun run(ctx: Context, cmd: String): Boolean {
        val acc = JarvisAccessibility.inst
        if (needsAccessibility(cmd) && acc == null) return false
        val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            when (cmd) {
                "screenshot" -> acc!!.global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
                "home" -> acc!!.global(AccessibilityService.GLOBAL_ACTION_HOME)
                "back" -> acc!!.global(AccessibilityService.GLOBAL_ACTION_BACK)
                "recents" -> acc!!.global(AccessibilityService.GLOBAL_ACTION_RECENTS)
                "notifications" -> acc!!.global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
                "lock" -> acc!!.global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                "unlock" -> { acc!!.unlock(Prefs.get(ctx, "pin")); true }
                "scroll_down" -> { acc!!.scroll(true); true }
                "scroll_up" -> { acc!!.scroll(false); true }
                "like" -> { JarvisAccessibility.armYoutube(true, false); true }
                "subscribe" -> { JarvisAccessibility.armYoutube(false, true); true }
                "save_image" -> acc!!.clickLabel(listOf("save image", "save", "download", "سیو", "محفوظ", "सेव", "डाउनलोड"))
                "speaker_on" -> speaker(ctx, audio, true)
                "speaker_off" -> speaker(ctx, audio, false)
                "answer_call" -> answer(ctx)
                "end_call" -> endCall(ctx)
                "brightness_up", "brightness_down", "brightness_max", "brightness_min" -> bright(ctx, cmd)
                "torch_on" -> setTorch(ctx, true)
                "torch_off" -> setTorch(ctx, false)
                "vol_up" -> { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); true }
                "vol_down" -> { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); true }
                "mute" -> { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI); true }
                "play_pause" -> media(audio, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                "next" -> media(audio, KeyEvent.KEYCODE_MEDIA_NEXT)
                "prev" -> media(audio, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                else -> false
            }
        } catch (e: Exception) { false }
    }

    fun canWriteSettings(ctx: Context) = Settings.System.canWrite(ctx)

    private fun bright(ctx: Context, cmd: String): Boolean {
        if (!Settings.System.canWrite(ctx)) return false
        val cr = ctx.contentResolver
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val cur = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        val v = when (cmd) { "brightness_up" -> cur + 70; "brightness_down" -> cur - 70; "brightness_max" -> 255; else -> 8 }.coerceIn(5, 255)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, v)
        return true
    }

    private fun speaker(ctx: Context, audio: AudioManager, on: Boolean): Boolean {
        val acc = JarvisAccessibility.inst
        if (acc != null && acc.clickLabel(listOf("speaker", "اسپیکر", "سپیکر", "स्पीकर", "loud"), skipIfChecked = on)) return true
        audio.isSpeakerphoneOn = on
        return true
    }

    private fun answer(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
            (ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).acceptRingingCall(); return true
        }
        return JarvisAccessibility.inst?.clickLabel(listOf("answer", "accept", "جواب", "اٹینڈ", "उत्तर", "रिसीव")) == true
    }

    private fun endCall(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 28 && ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
            return (ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).endCall()
        }
        return JarvisAccessibility.inst?.clickLabel(listOf("decline", "reject", "end call", "hang up", "end", "مسترد", "کاٹ", "अस्वीकार", "समाप्त")) == true
    }

    private fun media(a: AudioManager, code: Int): Boolean {
        a.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        a.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return true
    }

    private fun setTorch(ctx: Context, on: Boolean): Boolean {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return false
        cm.setTorchMode(id, on)
        torch = on
        return true
    }
}
