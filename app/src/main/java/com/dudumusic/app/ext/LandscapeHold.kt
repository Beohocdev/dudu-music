package com.dudumusic.app.ext

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.dudumusic.app.Prefs
import com.dudumusic.app.probe.EventLog

/**
 * Zing MP3 locks itself to portrait, which turns the whole car screen sideways. While an outside music app we
 * opened is in front, a 1 px invisible, untouchable window of ours asks Android for landscape; Android lets a
 * window above the app decide the rotation. Nothing in the other app is changed. Needs "Display over other apps".
 * Released as soon as DUDU Music is back in front.
 */
object LandscapeHold {
    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null

    fun on(ctx: Context) {
        val c = ctx.applicationContext
        if (!Prefs.extLandscape(c)) return
        if (!Settings.canDrawOverlays(c)) {
            EventLog.add("NGUON NGOAI", "Chua cap quyen \"Hien thi tren app khac\": khong giu duoc man ngang")
            return
        }
        // Added right away when already on the main thread, so the other app never gets to turn the screen first.
        if (Looper.myLooper() == Looper.getMainLooper()) add(c) else main.post { add(c) }
    }

    private fun add(c: Context) {
        if (view != null) return
        val v = View(c)
        val lp = WindowManager.LayoutParams(
            1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            screenOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            title = "DuduLandscape"
        }
        runCatching { c.getSystemService(WindowManager::class.java).addView(v, lp); view = v }
            .onFailure { EventLog.add("LOI", "Khong giu duoc man ngang: ${it.message}") }
    }

    fun off() {
        main.post {
            val v = view ?: return@post
            view = null
            runCatching { v.context.getSystemService(WindowManager::class.java).removeViewImmediate(v) }
        }
    }
}
