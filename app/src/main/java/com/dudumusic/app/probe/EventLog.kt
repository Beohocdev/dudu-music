package com.dudumusic.app.probe

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * M0 probe log: every event goes to the screen and to
 * /sdcard/Android/data/com.dudumusic.app/files/m0_log.txt (pull with adb).
 *
 * Each line carries "ngu" = elapsedRealtime - uptimeMillis: that number only grows
 * while the CPU is in deep sleep, so a jump between two lines means the head unit slept.
 */
object EventLog {
    private const val MAX_LINES = 400
    private val fmt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.US)
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines

    @Volatile private var file: File? = null
    @Volatile private var lastSleepS = -1L

    fun init(ctx: Context) {
        if (file != null) return
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        file = File(dir, "m0_log.txt")
        // Show the tail of the previous runs so events from before a reboot stay visible.
        runCatching {
            val old = file!!.takeIf { it.exists() }?.readLines()?.takeLast(120) ?: emptyList()
            _lines.value = old.reversed()
        }
    }

    fun logFile(): File? = file

    @Synchronized
    fun add(tag: String, msg: String) {
        val sleepS = (SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()) / 1000
        val slept = if (lastSleepS >= 0 && sleepS - lastSleepS >= 5) " [VUA NGU ${sleepS - lastSleepS}s]" else ""
        lastSleepS = sleepS
        val line = "${fmt.format(Date())} | $tag | $msg | ngu=${sleepS}s$slept"
        _lines.value = (listOf(line) + _lines.value).take(MAX_LINES)
        runCatching { file?.appendText(line + "\n") }
        android.util.Log.i("DuduProbe", line)
    }

    fun clear() {
        _lines.value = emptyList()
        runCatching { file?.writeText("") }
    }
}
