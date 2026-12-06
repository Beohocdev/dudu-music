package com.dudumusic.app.tg

import android.content.Context
import com.dudumusic.app.library.LibraryDb
import com.dudumusic.app.probe.EventLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.drinkless.tdlib.TdApi

/** Lists the owner's chats and indexes the songs inside the chosen channels. */
object TgLibrary {
    data class ChatRow(val id: Long, val title: String, val kind: String)

    /** chatId -> "đang quét: 1.234 bài" */
    val progress = MutableStateFlow<Map<Long, String>>(emptyMap())

    private val audioExt = Regex("(?i)\\.(mp3|m4a|flac|ogg|opus|wav|aac|wma|ape|alac)$")

    suspend fun myChats(): List<ChatRow> {
        // Load the main list until TDLib says there is no more (error 404).
        for (i in 0 until 10) {
            if (runCatching { Tg.call(TdApi.LoadChats(TdApi.ChatListMain(), 200)) }.isFailure) break
        }
        val ids = Tg.call(TdApi.GetChats(TdApi.ChatListMain(), 1000)).chatIds
        return ids.toList().mapNotNull { id -> runCatching { row(Tg.call(TdApi.GetChat(id))) }.getOrNull() }
            .sortedWith(compareBy<ChatRow> { kindOrder(it.kind) }.thenBy { it.title.lowercase() })
    }

    private fun kindOrder(k: String) = when (k) { "Channel" -> 0; "Nhóm" -> 1; "Tin đã lưu" -> 2; else -> 3 }

    private fun row(c: TdApi.Chat): ChatRow {
        val kind = when (val t = c.type) {
            is TdApi.ChatTypeSupergroup -> if (t.isChannel) "Channel" else "Nhóm"
            is TdApi.ChatTypeBasicGroup -> "Nhóm"
            is TdApi.ChatTypePrivate -> "Cá nhân"
            else -> "Khác"
        }
        return ChatRow(c.id, c.title.ifBlank { "Tin đã lưu" }, kind)
    }

    /** "@kenhnhac", "kenhnhac" or "https://t.me/kenhnhac" -> chat. */
    suspend fun findPublic(text: String): ChatRow {
        val name = text.trim().substringAfter("t.me/").substringAfter("@").substringBefore('/').substringBefore('?')
        return row(Tg.call(TdApi.SearchPublicChat(name)))
    }

    /** Scans every audio message (and audio files sent as documents) of a chat into the library. */
    suspend fun index(ctx: Context, chatId: Long, chatTitle: String) {
        val db = LibraryDb.get(ctx)
        db.setSource(chatId, chatTitle, true)
        var total = 0
        fun show(msg: String) { progress.value = progress.value + (chatId to msg) }
        show("Đang quét…")
        try {
            for (filter in listOf<TdApi.SearchMessagesFilter>(TdApi.SearchMessagesFilterAudio(), TdApi.SearchMessagesFilterDocument())) {
                var from = 0L
                while (true) {
                    val q = TdApi.SearchChatMessages()
                    q.chatId = chatId
                    q.query = ""
                    q.fromMessageId = from
                    q.offset = 0
                    q.limit = 100
                    q.filter = filter
                    val r = callWithFloodWait(q) { show(it) }
                    val batch = r.messages.mapNotNull { toTrack(it, chatTitle) }
                    if (batch.isNotEmpty()) db.upsertTracks(batch)
                    total += batch.size
                    show("Đang quét: $total bài")
                    if (r.nextFromMessageId == 0L || r.messages.isEmpty()) break
                    from = r.nextFromMessageId
                }
            }
            db.markIndexed(chatId)
            show("Xong: $total bài")
            EventLog.add("TELEGRAM", "Quet '$chatTitle': $total bai")
        } catch (e: Exception) {
            show("Lỗi: ${e.message}")
            EventLog.add("LOI", "Quet '$chatTitle' loi: ${e.message}")
        }
    }

    /** Telegram answers 429 "retry after N" when we scan too fast: wait and try again. */
    private suspend fun callWithFloodWait(q: TdApi.SearchChatMessages, show: (String) -> Unit): TdApi.FoundChatMessages {
        while (true) {
            try {
                return Tg.call(q)
            } catch (e: TgError) {
                if (e.code != 429) throw e
                val wait = Regex("(\\d+)").findAll(e.message ?: "").lastOrNull()?.value?.toLongOrNull() ?: 10
                show("Telegram bắt chờ ${wait}s…")
                delay((wait + 1) * 1000)
            }
        }
    }

    private fun toTrack(m: TdApi.Message, chatTitle: String): Pair<LibraryDb.Track, String>? {
        return when (val c = m.content) {
            is TdApi.MessageAudio -> {
                val a = c.audio
                val (t, ar) = guess(a.title, a.performer, a.fileName)
                LibraryDb.Track(m.chatId, m.id, t, ar, a.duration, a.audio.size, a.mimeType, chatTitle) to a.fileName
            }
            is TdApi.MessageDocument -> {
                val d = c.document
                if (!d.mimeType.startsWith("audio/") && !audioExt.containsMatchIn(d.fileName)) return null
                val (t, ar) = guess("", "", d.fileName)
                LibraryDb.Track(m.chatId, m.id, t, ar, 0, d.document.size, d.mimeType, chatTitle) to d.fileName
            }
            else -> null
        }
    }

    /** Fills a missing title/artist from a file name like "Artist - Title.mp3". */
    private fun guess(title: String?, performer: String?, fileName: String?): Pair<String, String> {
        val base = (fileName ?: "").replace(audioExt, "").replace('_', ' ').trim()
        var t = title?.trim().orEmpty()
        var a = performer?.trim().orEmpty()
        if (t.isEmpty() || a.isEmpty()) {
            val parts = base.split(" - ", limit = 2)
            if (parts.size == 2) {
                if (a.isEmpty()) a = parts[0].trim()
                if (t.isEmpty()) t = parts[1].trim()
            }
        }
        if (t.isEmpty()) t = base.ifEmpty { "Không tên" }
        return t to a
    }
}
