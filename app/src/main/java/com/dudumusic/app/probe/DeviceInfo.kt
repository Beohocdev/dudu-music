package com.dudumusic.app.probe

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DeviceInfo {
    fun lines(ctx: Context): List<Pair<String, String>> {
        val dm = ctx.resources.displayMetrics
        val stat = StatFs(ctx.filesDir.absolutePath)
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val net = when {
            caps == null -> "không có mạng"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "4G/di động"
            else -> "khác"
        }
        fun granted(p: String) = if (ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) "CÓ" else "chưa"
        return listOf(
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Máy" to "${Build.MANUFACTURER} ${Build.MODEL} / ${Build.HARDWARE}",
            "Màn hình" to "${dm.widthPixels}x${dm.heightPixels} px, ${dm.densityDpi} dpi, ${(dm.widthPixels / dm.density).toInt()}x${(dm.heightPixels / dm.density).toInt()} dp",
            "Bộ nhớ trong còn trống" to "${stat.availableBytes / 1_000_000_000.0}".take(5) + " GB",
            "Mạng" to net,
            "Thời gian máy chạy (không tính lúc ngủ)" to "${SystemClock.uptimeMillis() / 60000} phút",
            "Tổng thời gian ngủ sâu" to "${(SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()) / 60000} phút",
            "YouTube Music" to if (MusicApps.isInstalled(ctx, MusicApps.YT_MUSIC)) "đã cài" else "CHƯA cài",
            "Quyền mic" to granted(Manifest.permission.RECORD_AUDIO),
            "Quyền hiển thị trên app khác (để tự mở khi khởi động)" to if (android.provider.Settings.canDrawOverlays(ctx)) "CÓ" else "chưa",
            "Quyền đọc log (READ_LOGS, cấp qua adb)" to granted(Manifest.permission.READ_LOGS),
            "File nhật ký" to (EventLog.logFile()?.absolutePath ?: "-"),
        )
    }

    /** Saves the system log (needs READ_LOGS granted over adb, otherwise only our own lines). */
    suspend fun saveLogcat(ctx: Context): String = withContext(Dispatchers.IO) {
        try {
            val p = ProcessBuilder("logcat", "-d", "-v", "time").redirectErrorStream(true).start()
            val all = p.inputStream.bufferedReader().readLines()
            val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
            val name = "logcat_" + SimpleDateFormat("ddMM_HHmmss", Locale.US).format(Date()) + ".txt"
            val f = File(dir, name)
            f.writeText(all.takeLast(20000).joinToString("\n"))
            val hint = Regex("(?i)acc|sleep|wake|syu|media_button|keycode|audiofocus|boot")
            val hits = all.count { hint.containsMatchIn(it) }
            val msg = "Luu ${all.size} dong log (${hits} dong lien quan) -> ${f.absolutePath}"
            EventLog.add("LOGCAT", msg)
            msg
        } catch (e: Exception) {
            val msg = "Khong luu duoc logcat: ${e.message}"
            EventLog.add("LOI", msg)
            msg
        }
    }
}
