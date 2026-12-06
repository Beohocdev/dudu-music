package com.dudumusic.app.ai

import android.content.Context
import com.dudumusic.app.AppScope
import com.dudumusic.app.Prefs
import com.dudumusic.app.ext.ExternalMusic
import com.dudumusic.app.library.LibraryDb
import com.dudumusic.app.library.VnText
import com.dudumusic.app.probe.EventLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Voice/text request -> playlist from the owner's own library, in two AI passes:
 *  1. understand the request (from audio or text) and brainstorm real songs + search words;
 *  2. after we look those up in the library, pick and order songs that really exist (ids only).
 * Every song played is therefore playable; nothing is invented.
 */
object AiDj {
    sealed class State {
        data object Idle : State()
        data object Listening : State()
        data class Thinking(val step: String) : State()
        /** [where] = "Telegram" or the outside app's name (YouTube Music, Zing…). */
        data class Done(val name: String, val count: Int, val heard: String, val reply: String, val missing: List<String>, val where: String = "Telegram") : State()
        data class Error(val msg: String, val heard: String = "") : State()
    }

    data class Suggestion(val name: String, val desc: String, val request: String)

    val state = MutableStateFlow<State>(State.Idle)
    val suggestions = MutableStateFlow<List<Suggestion>>(emptyList())
    val suggesting = MutableStateFlow(false)

    /** Set by MainActivity: play these tracks now (called on the main thread). */
    @Volatile var player: ((List<LibraryDb.Track>) -> Unit)? = null
    /** Set by MainActivity: lower the music while the mic listens. */
    @Volatile var duck: ((Boolean) -> Unit)? = null

    private var job: Job? = null

    fun hasKey(ctx: Context) = Prefs.geminiKey(ctx).isNotBlank()

    private fun gemini(ctx: Context) = Gemini(Prefs.geminiKey(ctx), Prefs.geminiModel(ctx))

    /** Mic button / steering-wheel voice key: start listening, or stop early if already listening. */
    fun voice(ctx: Context) {
        if (state.value == State.Listening) { VoiceRecorder.stop(); return }
        if (job?.isActive == true) return
        if (!hasKey(ctx)) { state.value = State.Error("Chưa có key Gemini. Bấm \"Cài AI\" để nhập."); return }
        val app = ctx.applicationContext
        job = AppScope.launch {
            state.value = State.Listening
            withContext(Dispatchers.Main) { duck?.invoke(true) }
            val wav = try {
                VoiceRecorder.record(Prefs.micSource(app))
            } catch (e: Exception) {
                state.value = State.Error("Mic lỗi: ${e.message}"); null
            } finally {
                withContext(Dispatchers.Main) { duck?.invoke(false) }
            }
            if (wav == null) {
                if (state.value == State.Listening) state.value = State.Error("Không nghe thấy gì. Bấm mic rồi nói lại nhé.")
                return@launch
            }
            run(app, wav, null)
        }
    }

    fun ask(ctx: Context, text: String) {
        if (text.isBlank() || job?.isActive == true) return
        if (!hasKey(ctx)) { state.value = State.Error("Chưa có key Gemini. Bấm \"Cài AI\" để nhập."); return }
        val app = ctx.applicationContext
        job = AppScope.launch { run(app, null, text.trim()) }
    }

    // ------------------------------------------------------------------

    private suspend fun run(ctx: Context, wav: ByteArray?, text: String?) {
        val db = LibraryDb.get(ctx)
        var heard = text ?: ""
        try {
            val total = db.count()
            val src = Prefs.playSource(ctx)
            val ext = ExternalMusic.preferred(ctx)
            if (total == 0 && (src == "tg" || ext == null)) {
                state.value = State.Error(if (ext == null) "Kho Telegram trống và màn chưa cài YouTube Music/Zing." else "Kho nhạc trống. Vào tab Telegram thêm channel trước."); return
            }
            val g = gemini(ctx)

            // ---- pass 1: understand + brainstorm ----
            state.value = State.Thinking(if (wav != null) "Đang nghe hiểu yêu cầu…" else "Đang hiểu yêu cầu…")
            val p1 = g.json(pass1Prompt(db, text), pass1Schema(), wav, temperature = 0.8)
            heard = p1.optString("transcript").ifBlank { heard }
            if (!p1.optBoolean("is_music_request", true)) {
                state.value = State.Error("Mình chỉ biết chọn nhạc thôi 😅", heard); return
            }
            val want = p1.optInt("count", 30).coerceIn(5, 80)
            var name = p1.optString("playlist_name").ifBlank { heard.take(30) }
            val aiSongs = p1.optJSONArray("songs").objects().map { it.optString("title") to it.optString("artist") }
            val terms = p1.optJSONArray("search_terms").strings()
            val outside = p1.optString("outside_query").ifBlank { heard }
            EventLog.add("AI", "Nghe: '$heard' -> ${aiSongs.size} bai goi y, ${terms.size} tu khoa")

            // Outside app (YouTube Music / Zing): chosen, or the library is empty.
            if (ext != null && (src == "ext" || total == 0)) { handOff(ctx, ext, outside, name, heard); return }

            // ---- look up in the library ----
            state.value = State.Thinking("Đang tìm trong kho ${"%,d".format(total)} bài…")
            val (candidates, matchedNames) = withContext(Dispatchers.IO) { candidates(db, total, aiSongs, terms) }
            if (candidates.isEmpty()) {
                if (ext != null && src == "auto") { handOff(ctx, ext, outside, name, heard); return }
                state.value = State.Error("Kho chưa có bài nào hợp \"$heard\".", heard); return
            }

            // ---- pass 2: pick from what really exists ----
            state.value = State.Thinking("Đang chọn ${minOf(want, candidates.size)} bài hợp nhất…")
            val p2 = g.json(pass2Prompt(heard, want, candidates), pass2Schema(), null, temperature = 0.4)
            val ids = p2.optJSONArray("ids").ints()
            val seen = HashSet<String>()
            val picked = ids.mapNotNull { candidates.getOrNull(it - 1) }
                .filter { seen.add(VnText.norm(it.title) + "|" + VnText.norm(it.artist)) }
                .take(want)
            // "auto": too few real matches in Telegram -> let YouTube Music / Zing play it instead.
            if (picked.size < MIN_LIBRARY_SONGS && ext != null && src == "auto") { handOff(ctx, ext, outside, name, heard); return }
            if (picked.isEmpty()) {
                state.value = State.Error("Kho chưa có bài hợp \"$heard\". Thử thêm channel khác nhé.", heard); return
            }
            name = p2.optString("playlist_name").ifBlank { name }
            val reply = p2.optString("reply")
            val missing = aiSongs.filter { (t, a) -> "$t|$a" !in matchedNames }.take(8).map { (t, a) -> "$t – $a" }

            withContext(Dispatchers.IO) { db.savePlaylist(name, heard, picked) }
            withContext(Dispatchers.Main) { player?.invoke(picked) }
            EventLog.add("AI", "Playlist '$name': ${picked.size} bai")
            state.value = State.Done(name, picked.size, heard, reply, missing)
        } catch (e: Exception) {
            EventLog.add("LOI", "AI: ${e.message}")
            state.value = State.Error(e.message ?: "AI lỗi", heard)
        }
    }

    private suspend fun handOff(ctx: Context, app: ExternalMusic.App, query: String, name: String, heard: String) {
        val ok = withContext(Dispatchers.Main) { ExternalMusic.play(ctx, app, query) }
        state.value = if (ok) State.Done(name, 0, heard, "Đang mở \"$query\" trên ${app.label}.", emptyList(), app.label)
        else State.Error("Không gửi được sang ${app.label}.", heard)
    }

    private const val MIN_LIBRARY_SONGS = 5

    /** Library songs that could fit: fuzzy matches of AI's songs + songs containing the search words. */
    private fun candidates(
        db: LibraryDb, total: Int, aiSongs: List<Pair<String, String>>, terms: List<String>,
    ): Pair<List<LibraryDb.Track>, Set<String>> {
        val out = LinkedHashMap<String, LibraryDb.Track>()
        fun add(t: LibraryDb.Track) { out.putIfAbsent(VnText.norm(t.title) + "|" + VnText.norm(t.artist), t) }
        val matched = HashSet<String>()

        if (total <= MAX_CANDIDATES) {
            db.search("", MAX_CANDIDATES).forEach(::add)       // small library: let the AI see everything
        }
        for ((title, artist) in aiSongs) {
            val tt = VnText.tokens(title)
            if (tt.isEmpty()) continue
            val at = VnText.tokens(artist).toSet()
            val key = tt.maxByOrNull { it.length }!!
            var best: LibraryDb.Track? = null
            var bestScore = 0.0
            for (c in db.containing(key, 80)) {
                val ct = VnText.tokens(c.title).toSet()
                val titleSim = tt.count { it in ct }.toDouble() / tt.size
                val extra = (ct.size - tt.size).coerceAtLeast(0) * 0.04          // "Bài X (Remix 2020)" ranks lower
                val artistHit = at.isNotEmpty() && VnText.tokens(c.artist + " " + c.title).any { it in at }
                val score = titleSim * 0.8 + (if (artistHit) 0.2 else 0.0) - extra
                if (score > bestScore) { bestScore = score; best = c }
            }
            if (best != null && bestScore >= 0.7) { add(best); matched += "$title|$artist" }
        }
        for (term in terms) db.containing(term, 60).forEach(::add)
        if (out.size < 60) db.randomSample(150).forEach(::add)
        return out.values.take(MAX_CANDIDATES) to matched
    }

    private const val MAX_CANDIDATES = 350

    private fun pass1Prompt(db: LibraryDb, text: String?): String {
        val channels = db.sources().filter { it.enabled }.joinToString(", ") { it.title }.ifBlank { "(none yet)" }
        val artists = db.topArtists(40).joinToString(", ") { it.first }
        val req = if (text != null) "The driver typed this request: \"$text\"." else "The driver's spoken request is in the attached audio (Vietnamese, maybe mixed with other languages; car noise and music may be in the background)."
        return """
You are the DJ of a music player in a car in Vietnam. $req
Requests are often vague, e.g. "nhạc Hoa 8x", "nhạc xưa nghe trên xe", "bolero buồn", "mấy bài của Đan Trường", "nhạc sôi động chống buồn ngủ".
The driver's library comes from these Telegram channels: $channels
Most common artists in the library: $artists

Return JSON:
- transcript: the request exactly as said (Vietnamese).
- is_music_request: false only if it is clearly not about music.
- playlist_name: short Vietnamese playlist name (max 5 words).
- count: how many songs the driver wants (default 30, max 80).
- search_terms: up to 15 short words likely found in titles/artists/file names of fitting songs in this library (artist names as commonly written in Vietnam, genre words like "bolero", "remix", "hoa", key title words). No generic words like "nhạc", "bài hát".
- songs: 40 real, well-known songs that fit (title + main artist). For foreign songs use the title most common in Vietnam.
- outside_query: one short search phrase to start this music in YouTube Music (a well-known playlist/mix name or "artist + style"), e.g. "Teresa Teng greatest hits", "nhạc bolero trữ tình hay nhất".
""".trimIndent()
    }

    private fun pass2Prompt(heard: String, want: Int, cands: List<LibraryDb.Track>): String {
        val list = cands.mapIndexed { i, t -> "${i + 1}|${t.title}|${t.artist}|${t.chatTitle}" }.joinToString("\n")
        return """
Driver's request: "$heard"
Below are songs that EXIST in the driver's library (id|title|artist|channel). Choose up to $want songs that fit the request best,
in a good order for listening while driving (strong opener, vary artists, no two versions of the same song).
Use only ids from this list. If only a few fit, return only those (do not pad with songs that don't fit).
Also give: playlist_name (short Vietnamese), reply (one short friendly Vietnamese sentence telling the driver what is playing).

$list
""".trimIndent()
    }

    private fun pass1Schema() = obj(
        "transcript" to str(), "is_music_request" to JSONObject().put("type", "BOOLEAN"),
        "playlist_name" to str(), "count" to JSONObject().put("type", "INTEGER"), "outside_query" to str(),
        "search_terms" to arr(str()),
        "songs" to arr(obj("title" to str(), "artist" to str())),
    )

    private fun pass2Schema() = obj(
        "ids" to arr(JSONObject().put("type", "INTEGER")), "playlist_name" to str(), "reply" to str(),
    )

    // ---------------- playlist ideas from the library ----------------

    fun suggest(ctx: Context) {
        if (suggesting.value) return
        if (!hasKey(ctx)) { state.value = State.Error("Chưa có key Gemini. Bấm \"Cài AI\" để nhập."); return }
        val app = ctx.applicationContext
        AppScope.launch {
            suggesting.value = true
            try {
                val db = LibraryDb.get(app)
                val channels = db.sources().filter { it.enabled }.joinToString(", ") { "${it.title} (${it.count})" }
                val artists = db.topArtists(60).joinToString(", ") { "${it.first} (${it.second})" }
                val sample = db.randomSample(150).joinToString("\n") { "${it.title} – ${it.artist}" }
                val prompt = """
You are the DJ of a car music player in Vietnam. Suggest 8 playlists the driver would enjoy, built ONLY from what this library really contains.
Channels: $channels
Top artists (song count): $artists
Random sample of songs:
$sample

For each: name (short Vietnamese), desc (one short Vietnamese line), request (a Vietnamese request sentence a driver would say to get this playlist).
""".trimIndent()
                val r = gemini(app).json(prompt, obj("playlists" to arr(obj("name" to str(), "desc" to str(), "request" to str()))), null, 0.9)
                val list = r.optJSONArray("playlists").objects().map { Suggestion(it.optString("name"), it.optString("desc"), it.optString("request")) }
                    .filter { it.name.isNotBlank() && it.request.isNotBlank() }
                suggestions.value = list
                Prefs.saveAiSuggestions(app, JSONArray(list.map { JSONObject().put("n", it.name).put("d", it.desc).put("r", it.request) }).toString())
            } catch (e: Exception) {
                state.value = State.Error(e.message ?: "AI lỗi")
            } finally {
                suggesting.value = false
            }
        }
    }

    fun loadSavedSuggestions(ctx: Context) {
        if (suggestions.value.isNotEmpty()) return
        suggestions.value = runCatching {
            JSONArray(Prefs.aiSuggestions(ctx)).objects().map { Suggestion(it.optString("n"), it.optString("d"), it.optString("r")) }
        }.getOrDefault(emptyList())
    }

    // ---------------- small JSON helpers ----------------
    private fun str() = JSONObject().put("type", "STRING")
    private fun arr(items: JSONObject) = JSONObject().put("type", "ARRAY").put("items", items)
    private fun obj(vararg props: Pair<String, JSONObject>) = JSONObject().put("type", "OBJECT")
        .put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
        .put("required", JSONArray(props.map { it.first }))

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
    private fun JSONArray?.ints(): List<Int> = if (this == null) emptyList() else (0 until length()).map { optInt(it, -1) }.filter { it > 0 }
}
