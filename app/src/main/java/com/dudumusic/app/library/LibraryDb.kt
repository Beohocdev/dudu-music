package com.dudumusic.app.library

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Index of songs found in Telegram channels (only metadata; audio stays in Telegram). */
class LibraryDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "library.db", null, 2) {

    data class Track(
        val chatId: Long, val msgId: Long, val title: String, val artist: String,
        val durationS: Int, val size: Long, val mime: String, val chatTitle: String,
    ) {
        val mediaId get() = "tg://msg?c=$chatId&m=$msgId"
    }

    data class Playlist(val id: Long, val name: String, val query: String, val count: Int, val created: Long)

    data class Source(val chatId: Long, val title: String, val enabled: Boolean, val count: Int, val lastIndexed: Long)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE tracks(
                chat_id INTEGER NOT NULL, msg_id INTEGER NOT NULL,
                title TEXT NOT NULL, artist TEXT NOT NULL, duration INTEGER NOT NULL,
                size INTEGER NOT NULL, mime TEXT NOT NULL, file_name TEXT NOT NULL,
                chat_title TEXT NOT NULL, norm TEXT NOT NULL, added INTEGER NOT NULL,
                PRIMARY KEY(chat_id, msg_id))"""
        )
        db.execSQL("CREATE TABLE sources(chat_id INTEGER PRIMARY KEY, title TEXT NOT NULL, enabled INTEGER NOT NULL, last_indexed INTEGER NOT NULL)")
        createPlaylists(db)
    }

    private fun createPlaylists(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS playlists(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, query TEXT NOT NULL, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS playlist_items(playlist_id INTEGER NOT NULL, pos INTEGER NOT NULL, chat_id INTEGER NOT NULL, msg_id INTEGER NOT NULL, PRIMARY KEY(playlist_id, pos))")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createPlaylists(db)
    }

    // ---------------- AI playlists ----------------

    fun savePlaylist(name: String, query: String, tracks: List<Track>): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val id = db.insert("playlists", null, ContentValues().apply {
                put("name", name); put("query", query); put("created", System.currentTimeMillis())
            })
            tracks.forEachIndexed { i, t ->
                db.insert("playlist_items", null, ContentValues().apply {
                    put("playlist_id", id); put("pos", i); put("chat_id", t.chatId); put("msg_id", t.msgId)
                })
            }
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    fun playlists(): List<Playlist> = readableDatabase.rawQuery(
        "SELECT p.id,p.name,p.query,p.created,(SELECT COUNT(*) FROM playlist_items i WHERE i.playlist_id=p.id) FROM playlists p ORDER BY p.created DESC",
        null
    ).use { c -> buildList { while (c.moveToNext()) add(Playlist(c.getLong(0), c.getString(1), c.getString(2), c.getInt(4), c.getLong(3))) } }

    fun playlistTracks(id: Long): List<Track> = readableDatabase.rawQuery(
        "SELECT t.chat_id,t.msg_id,t.title,t.artist,t.duration,t.size,t.mime,t.chat_title FROM playlist_items i " +
            "JOIN tracks t ON t.chat_id=i.chat_id AND t.msg_id=i.msg_id WHERE i.playlist_id=? ORDER BY i.pos",
        arrayOf(id.toString())
    ).use { c -> readTracks(c) }

    fun deletePlaylist(id: Long) {
        writableDatabase.execSQL("DELETE FROM playlist_items WHERE playlist_id=?", arrayOf(id))
        writableDatabase.execSQL("DELETE FROM playlists WHERE id=?", arrayOf(id))
    }

    // ---------------- helpers for the AI ----------------

    /** Songs whose normalized text contains [word] (accent-insensitive), only from enabled sources. */
    fun containing(word: String, limit: Int): List<Track> {
        val w = VnText.norm(word)
        if (w.length < 2) return emptyList()
        return readableDatabase.rawQuery(
            "SELECT t.chat_id,t.msg_id,t.title,t.artist,t.duration,t.size,t.mime,t.chat_title FROM tracks t " +
                "JOIN sources s ON s.chat_id=t.chat_id AND s.enabled=1 WHERE t.norm LIKE ? LIMIT $limit",
            arrayOf("%$w%")
        ).use { c -> readTracks(c) }
    }

    fun randomSample(limit: Int): List<Track> = readableDatabase.rawQuery(
        "SELECT t.chat_id,t.msg_id,t.title,t.artist,t.duration,t.size,t.mime,t.chat_title FROM tracks t " +
            "JOIN sources s ON s.chat_id=t.chat_id AND s.enabled=1 ORDER BY RANDOM() LIMIT $limit", null
    ).use { c -> readTracks(c) }

    /** Most frequent artists, for "suggest playlists from my library". */
    fun topArtists(limit: Int): List<Pair<String, Int>> = readableDatabase.rawQuery(
        "SELECT t.artist, COUNT(*) n FROM tracks t JOIN sources s ON s.chat_id=t.chat_id AND s.enabled=1 " +
            "WHERE t.artist<>'' GROUP BY lower(t.artist) ORDER BY n DESC LIMIT $limit", null
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) } }

    fun upsertTracks(list: List<Pair<Track, String>>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            for ((t, fileName) in list) {
                db.insertWithOnConflict("tracks", null, ContentValues().apply {
                    put("chat_id", t.chatId); put("msg_id", t.msgId)
                    put("title", t.title); put("artist", t.artist); put("duration", t.durationS)
                    put("size", t.size); put("mime", t.mime); put("file_name", fileName)
                    put("chat_title", t.chatTitle)
                    put("norm", VnText.norm("${t.title} ${t.artist} $fileName"))
                    put("added", now)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun setSource(chatId: Long, title: String, enabled: Boolean) {
        // Android 10 ships SQLite 3.22 (no UPSERT), so insert-or-ignore then update.
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO sources(chat_id,title,enabled,last_indexed) VALUES(?,?,?,0)",
            arrayOf(chatId, title, if (enabled) 1 else 0))
        db.execSQL("UPDATE sources SET title=?, enabled=? WHERE chat_id=?", arrayOf(title, if (enabled) 1 else 0, chatId))
    }

    fun markIndexed(chatId: Long) {
        writableDatabase.execSQL("UPDATE sources SET last_indexed=? WHERE chat_id=?", arrayOf(System.currentTimeMillis(), chatId))
    }

    fun removeSource(chatId: Long) {
        writableDatabase.execSQL("DELETE FROM sources WHERE chat_id=?", arrayOf(chatId))
        writableDatabase.execSQL("DELETE FROM tracks WHERE chat_id=?", arrayOf(chatId))
    }

    fun sources(): List<Source> = readableDatabase.rawQuery(
        "SELECT s.chat_id, s.title, s.enabled, s.last_indexed, (SELECT COUNT(*) FROM tracks t WHERE t.chat_id=s.chat_id) " +
            "FROM sources s ORDER BY s.title", null
    ).use { c ->
        buildList { while (c.moveToNext()) add(Source(c.getLong(0), c.getString(1), c.getInt(2) == 1, c.getInt(4), c.getLong(3))) }
    }

    fun count(): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM tracks t JOIN sources s ON s.chat_id=t.chat_id AND s.enabled=1", null
    ).use { it.moveToFirst(); it.getInt(0) }

    /** Every word must appear (accent-insensitive). Empty query = newest songs. */
    fun search(query: String, limit: Int = 300): List<Track> {
        val toks = VnText.tokens(query)
        val where = StringBuilder("s.enabled=1")
        val args = mutableListOf<String>()
        for (t in toks) { where.append(" AND t.norm LIKE ?"); args += "%$t%" }
        val order = if (toks.isEmpty()) "t.added DESC, t.msg_id DESC" else "length(t.norm) ASC"
        return readableDatabase.rawQuery(
            "SELECT t.chat_id,t.msg_id,t.title,t.artist,t.duration,t.size,t.mime,t.chat_title FROM tracks t " +
                "JOIN sources s ON s.chat_id=t.chat_id WHERE $where ORDER BY $order LIMIT $limit",
            args.toTypedArray()
        ).use { c -> readTracks(c) }
    }

    fun byChat(chatId: Long, limit: Int = 2000): List<Track> = readableDatabase.rawQuery(
        "SELECT chat_id,msg_id,title,artist,duration,size,mime,chat_title FROM tracks WHERE chat_id=? ORDER BY msg_id DESC LIMIT $limit",
        arrayOf(chatId.toString())
    ).use { c -> readTracks(c) }

    private fun readTracks(c: android.database.Cursor) = buildList {
        while (c.moveToNext()) add(
            Track(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getInt(4), c.getLong(5), c.getString(6), c.getString(7))
        )
    }

    companion object {
        @Volatile private var inst: LibraryDb? = null
        fun get(ctx: Context) = inst ?: synchronized(this) { inst ?: LibraryDb(ctx.applicationContext).also { inst = it } }
    }
}
