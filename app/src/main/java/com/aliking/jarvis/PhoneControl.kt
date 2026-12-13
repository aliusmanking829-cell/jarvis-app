package com.aliking.jarvis

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.view.KeyEvent

/** Voice-controlled phone actions. Returns false if the action could not be done. */
object PhoneControl {
    private var torch = false

    fun needsAccessibility(cmd: String) = cmd in listOf("screenshot", "home", "back", "recents", "notifications", "lock", "unlock", "scroll_down", "scroll_up", "like", "subscribe")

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
