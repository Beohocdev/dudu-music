package com.dudumusic.app.tg

import android.content.Context
import android.os.Build
import com.dudumusic.app.Prefs
import com.dudumusic.app.probe.EventLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class TgError(val code: Int, message: String) : IOException("Telegram $code: $message")

/**
 * One TDLib client for the whole app (UI, indexer, player).
 * The owner types api_id / api_hash, phone, code and 2FA password in the app; nothing is stored in the repo.
 */
object Tg {
    sealed class Auth {
        data object NoKeys : Auth()
        data object Starting : Auth()
        data object WaitPhone : Auth()
        data class WaitQr(val link: String) : Auth()
        data class WaitCode(val where: String) : Auth()
        data class WaitPassword(val hint: String) : Auth()
        data object Ready : Auth()
        data class Other(val what: String) : Auth()
    }

    private val _auth = MutableStateFlow<Auth>(Auth.NoKeys)
    val auth: StateFlow<Auth> = _auth
    val lastError = MutableStateFlow("")

    @Volatile private var client: Client? = null
    private lateinit var app: Context

    /** Latest state of every file TDLib told us about (download progress). */
    private val files = ConcurrentHashMap<Int, TdApi.File>()
    private val fileLock = Object()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        if (Prefs.tgApiId(app) != 0 && Prefs.tgApiHash(app).isNotBlank()) start()
    }

    fun saveKeysAndStart(apiId: Int, apiHash: String) {
        Prefs.setTgKeys(app, apiId, apiHash.trim())
        start()
    }

    @Synchronized
    fun start() {
        if (client != null) return
        _auth.value = Auth.Starting
        runCatching { Client.execute(TdApi.SetLogVerbosityLevel(1)) }
        client = Client.create({ onUpdate(it) }, null, { e -> EventLog.add("LOI", "TDLib: ${e.message}") })
    }

    val isReady get() = _auth.value == Auth.Ready

    private fun onUpdate(o: TdApi.Object) {
        when (o) {
            is TdApi.UpdateAuthorizationState -> onAuth(o.authorizationState)
            is TdApi.UpdateFile -> {
                files[o.file.id] = o.file
                synchronized(fileLock) { fileLock.notifyAll() }
            }
        }
    }

    private fun onAuth(s: TdApi.AuthorizationState) {
        when (s) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val p = TdApi.SetTdlibParameters()
                p.useTestDc = false
                p.databaseDirectory = File(app.filesDir, "tdlib").absolutePath
                p.filesDirectory = File(app.getExternalFilesDir(null) ?: app.filesDir, "tdfiles").absolutePath
                p.databaseEncryptionKey = ByteArray(0)
                p.useFileDatabase = true
                p.useChatInfoDatabase = true
                p.useMessageDatabase = true
                p.useSecretChats = false
                p.apiId = Prefs.tgApiId(app)
                p.apiHash = Prefs.tgApiHash(app)
                p.systemLanguageCode = "vi"
                p.deviceModel = "DUDU Music (${Build.MODEL})"
                p.systemVersion = "Android ${Build.VERSION.RELEASE}"
                p.applicationVersion = "0.1"
                send(p)
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> _auth.value = Auth.WaitPhone
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> _auth.value = Auth.WaitQr(s.link)
            is TdApi.AuthorizationStateWaitCode -> _auth.value = Auth.WaitCode(codeWhere(s.codeInfo))
            is TdApi.AuthorizationStateWaitPassword -> _auth.value = Auth.WaitPassword(s.passwordHint ?: "")
            is TdApi.AuthorizationStateReady -> {
                _auth.value = Auth.Ready
                EventLog.add("TELEGRAM", "Da dang nhap")
            }
            is TdApi.AuthorizationStateLoggingOut -> _auth.value = Auth.Other("Đang đăng xuất…")
            is TdApi.AuthorizationStateClosing -> _auth.value = Auth.Other("Đang đóng…")
            is TdApi.AuthorizationStateClosed -> {
                client = null
                _auth.value = Auth.NoKeys
                if (Prefs.tgApiId(app) != 0) start()   // after log out, show the login screen again
            }
            else -> _auth.value = Auth.Other(
                "Telegram đòi bước ${s.javaClass.simpleName}. Hãy đăng nhập/cài đặt tài khoản trên điện thoại trước rồi thử lại."
            )
        }
    }

    private fun codeWhere(info: TdApi.AuthenticationCodeInfo?): String = when (info?.type) {
        is TdApi.AuthenticationCodeTypeTelegramMessage -> "Mã đã gửi vào app Telegram trên điện thoại"
        is TdApi.AuthenticationCodeTypeSms -> "Mã đã gửi qua SMS"
        is TdApi.AuthenticationCodeTypeCall -> "Telegram sẽ gọi điện đọc mã"
        else -> "Nhập mã Telegram vừa gửi"
    }

    // ---------------- calls ----------------

    private fun send(fn: TdApi.Function<*>) {
        client?.send(fn) { r -> if (r is TdApi.Error) report(r) }
    }

    private fun report(e: TdApi.Error) {
        lastError.value = when {
            e.message.contains("API_ID") || e.message.contains("API_HASH") ->
                "api_id / api_hash sai. Bấm \"Đổi khoá API\" để nhập lại."
            e.message.contains("PHONE_CODE_INVALID") -> "Mã sai, nhập lại."
            e.message.contains("PASSWORD_HASH_INVALID") -> "Mật khẩu 2 lớp sai."
            e.message.contains("PHONE_NUMBER_INVALID") -> "Số điện thoại sai (dạng +84…)."
            else -> "Lỗi ${e.code}: ${e.message}"
        }
        EventLog.add("LOI", "Telegram ${e.code}: ${e.message}")
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : TdApi.Object> call(fn: TdApi.Function<T>): T = suspendCancellableCoroutine { cont ->
        val c = client ?: return@suspendCancellableCoroutine cont.resumeWithException(TgError(0, "chưa khởi động"))
        c.send(fn) { r ->
            if (r is TdApi.Error) cont.resumeWithException(TgError(r.code, r.message)) else cont.resume(r as T)
        }
    }

    /** For player threads (never call from a TDLib callback). */
    @Suppress("UNCHECKED_CAST")
    fun <T : TdApi.Object> callBlocking(fn: TdApi.Function<T>, timeoutMs: Long = 20_000): T {
        val c = client ?: throw TgError(0, "chưa khởi động")
        val f = CompletableFuture<TdApi.Object>()
        c.send(fn) { f.complete(it) }
        val r = try { f.get(timeoutMs, TimeUnit.MILLISECONDS) } catch (e: Exception) { throw IOException("Telegram không trả lời", e) }
        if (r is TdApi.Error) throw TgError(r.code, r.message)
        return r as T
    }

    // ---------------- login actions (values typed by the owner) ----------------

    fun sendPhone(phone: String) { lastError.value = ""; client?.send(TdApi.SetAuthenticationPhoneNumber(phone.trim(), null)) { if (it is TdApi.Error) report(it) } }
    fun requestQr() { lastError.value = ""; client?.send(TdApi.RequestQrCodeAuthentication(LongArray(0))) { if (it is TdApi.Error) report(it) } }
    fun sendCode(code: String) { lastError.value = ""; client?.send(TdApi.CheckAuthenticationCode(code.trim())) { if (it is TdApi.Error) report(it) } }
    fun sendPassword(pw: String) { lastError.value = ""; client?.send(TdApi.CheckAuthenticationPassword(pw)) { if (it is TdApi.Error) report(it) } }
    /** Wrong api_id/api_hash typed: forget them and show the key form again. */
    fun resetKeys() {
        lastError.value = ""
        Prefs.setTgKeys(app, 0, "")
        val c = client
        if (c == null) _auth.value = Auth.NoKeys else c.send(TdApi.Close()) { }
    }

    fun logOut() { client?.send(TdApi.LogOut()) { if (it is TdApi.Error) report(it) } }

    // ---------------- files (for streaming) ----------------

    fun waitReady(timeoutMs: Long) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!isReady) {
            if (System.currentTimeMillis() > end) throw IOException("Telegram chưa sẵn sàng (chưa đăng nhập hoặc chưa có mạng)")
            Thread.sleep(200)
        }
    }

    /** Audio (or audio document) file of a channel message. */
    fun audioFileOf(chatId: Long, msgId: Long): TdApi.File {
        val m = callBlocking(TdApi.GetMessage(chatId, msgId))
        val f = when (val c = m.content) {
            is TdApi.MessageAudio -> c.audio.audio
            is TdApi.MessageDocument -> c.document.document
            else -> throw IOException("Tin nhắn không còn là bài hát")
        }
        files[f.id] = f
        return f
    }

    fun download(fileId: Int, priority: Int, offset: Long) {
        client?.send(TdApi.DownloadFile(fileId, priority, offset, 0, false)) { r ->
            if (r is TdApi.File) {
                files[r.id] = r
                synchronized(fileLock) { fileLock.notifyAll() }
            } else if (r is TdApi.Error) report(r)
        }
    }

    fun file(fileId: Int): TdApi.File? = files[fileId]

    /** Waits until TDLib has created the local file for [fileId]. */
    fun waitLocalPath(fileId: Int, timeoutMs: Long): String {
        val end = System.currentTimeMillis() + timeoutMs
        while (true) {
            val p = files[fileId]?.local?.path
            if (!p.isNullOrEmpty() && File(p).exists()) return p
            if (System.currentTimeMillis() > end) throw IOException("Không tải được bài (mạng yếu?)")
            synchronized(fileLock) { fileLock.wait(250) }
        }
    }

    /**
     * Bytes readable at [pos] right now; blocks until at least 1 byte or the end of the file.
     * Returns 0 at end of file.
     */
    fun readableAt(fileId: Int, pos: Long, totalSize: Long, timeoutMs: Long): Long {
        val end = System.currentTimeMillis() + timeoutMs
        var lastKick = 0L
        while (true) {
            val f = files[fileId]
            if (f != null && f.local.isDownloadingCompleted) {
                val size = if (f.size > 0) f.size else f.local.downloadedSize
                return (size - pos).coerceAtLeast(0)
            }
            if (totalSize in 1..pos) return 0
            val prefix = runCatching { callBlocking(TdApi.GetFileDownloadedPrefixSize(fileId, pos), 5_000).size }.getOrDefault(0L)
            if (prefix > 0) return prefix
            val now = System.currentTimeMillis()
            if (f != null && !f.local.isDownloadingActive && now - lastKick > 4_000) {
                download(fileId, 32, pos)   // e.g. after a seek or a dropped 4G connection
                lastKick = now
            }
            if (System.currentTimeMillis() > end) throw IOException("Mạng yếu: chờ dữ liệu quá lâu")
            synchronized(fileLock) { fileLock.wait(300) }
        }
    }
}
