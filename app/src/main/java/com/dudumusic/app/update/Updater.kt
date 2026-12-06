package com.dudumusic.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import com.dudumusic.app.BuildConfig
import com.dudumusic.app.Prefs
import com.dudumusic.app.probe.EventLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Over-the-air updates from the public GitHub repo's latest release.
 * Release APKs are built WITHOUT any keys (tools/release.sh); the keys already saved on the head unit stay.
 * Android itself refuses an update that is not signed with the same key, so a stranger can't push one.
 */
object Updater {
    const val REPO = "Beohocdev/dudu-music"
    private const val CHECK_EVERY_MS = 6 * 3600_000L

    data class Release(val version: String, val notes: String, val apkUrl: String, val size: Long)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val r: Release) : State
        data class Downloading(val r: Release, val pct: Int) : State
        data object Installing : State
        data class Error(val msg: String) : State
    }

    val state = MutableStateFlow<State>(State.Idle)

    /** Quiet check at most every 6 hours (app start). */
    suspend fun autoCheck(ctx: Context) {
        if (System.currentTimeMillis() - Prefs.lastUpdateCheck(ctx) < CHECK_EVERY_MS) return
        check(ctx, quiet = true)
    }

    suspend fun check(ctx: Context, quiet: Boolean = false) = withContext(Dispatchers.IO) {
        if (!quiet) state.value = State.Checking
        val result = runCatching { latest() }
        Prefs.setLastUpdateCheck(ctx, System.currentTimeMillis())
        result.fold({ r ->
            state.value = when {
                r != null && newer(r.version, BuildConfig.VERSION_NAME) -> State.Available(r)
                quiet -> State.Idle
                else -> State.UpToDate
            }
            EventLog.add("CAP NHAT", "Ban moi nhat: ${r?.version ?: "chua co"}, dang dung ${BuildConfig.VERSION_NAME}")
        }, { e ->
            if (!quiet) state.value = State.Error("Không kiểm tra được (mạng?): ${e.message}")
        })
    }

    private fun latest(): Release? {
        val conn = (URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "DuduMusic-updater")
        }
        try {
            if (conn.responseCode == 404) return null
            if (conn.responseCode != 200) error("GitHub trả về ${conn.responseCode}")
            val j = JSONObject(conn.inputStream.bufferedReader().readText())
            val assets = j.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) return Release(
                    j.getString("tag_name").removePrefix("v"), j.optString("body"),
                    a.getString("browser_download_url"), a.optLong("size")
                )
            }
            return null
        } finally { conn.disconnect() }
    }

    fun newer(a: String, b: String): Boolean {
        val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    suspend fun install(ctx: Context, r: Release) = withContext(Dispatchers.IO) {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            state.value = State.Error("Bật \"Cho phép cài ứng dụng\" cho DUDU Music ở màn vừa mở, rồi bấm Cập nhật lại.")
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return@withContext
        }
        runCatching {
            val file = File(ctx.cacheDir, "update.apk")
            download(r, file)
            state.value = State.Installing
            val pi = ctx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                .apply { setAppPackageName(ctx.packageName) }
            val id = pi.createSession(params)
            pi.openSession(id).use { s ->
                s.openWrite("base.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    s.fsync(out)
                }
                val pending = PendingIntent.getBroadcast(
                    ctx, id, Intent(ctx, UpdateReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                s.commit(pending.intentSender)
            }
            EventLog.add("CAP NHAT", "Dang cai ban ${r.version}")
        }.onFailure { state.value = State.Error("Cập nhật lỗi: ${it.message}") }
    }

    private fun download(r: Release, file: File) {
        var url = URL(r.apkUrl)
        var conn: HttpURLConnection
        var hops = 0
        while (true) {   // GitHub redirects to its file host
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000; readTimeout = 30_000; instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DuduMusic-updater")
            }
            if (conn.responseCode in 300..399 && hops++ < 5) {
                url = URL(url, conn.getHeaderField("Location")); conn.disconnect(); continue
            }
            break
        }
        if (conn.responseCode != 200) error("Tải về lỗi ${conn.responseCode}")
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: r.size
        conn.inputStream.use { inp ->
            file.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var lastPct = -1
                while (true) {
                    val n = inp.read(buf); if (n < 0) break
                    out.write(buf, 0, n); done += n
                    val pct = if (total > 0) (done * 100 / total).toInt() else 0
                    if (pct != lastPct) { lastPct = pct; state.value = State.Downloading(r, pct) }
                }
            }
        }
        conn.disconnect()
    }
}

/** Result of the system installer: asks the user to confirm, or reports an error. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (val st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                confirm?.let { runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.state.value = Updater.State.Idle
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "mã $st"
                Updater.state.value = Updater.State.Error("Không cài được bản mới: $msg")
                EventLog.add("LOI", "Cap nhat that bai: $msg")
            }
        }
    }
}
