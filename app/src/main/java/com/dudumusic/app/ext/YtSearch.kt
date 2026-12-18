package com.dudumusic.app.ext

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.Html
import android.util.LruCache
import com.dudumusic.app.Prefs
import com.dudumusic.app.library.VnText
import com.dudumusic.app.probe.EventLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * In-app search with the official YouTube Data API v3 (search.list, music videos) and the owner's own API key.
 * Only titles, channel names and thumbnails come back; the song itself is played by the official YouTube Music app.
 *
 * Quota: one search costs 100 of the free 10,000 units/day, so results are cached for a week and nothing polls.
 */
object YtSearch {
    data class Hit(val id: String, val title: String, val channel: String, val thumb: String)

    class YtError(msg: String) : IOException(msg)

    private const val TTL_MS = 7L * 24 * 3600 * 1000
    private const val MAX_CACHED = 60

    private fun cache(c: Context) = c.getSharedPreferences("yt_cache", Context.MODE_PRIVATE)
    private fun norm(q: String) = VnText.norm(q).trim().replace(Regex("\\s+"), " ")

    fun hasKey(c: Context) = Prefs.ytKey(c).isNotBlank()

    suspend fun search(ctx: Context, query: String): List<Hit> = withContext(Dispatchers.IO) {
        val key = Prefs.ytKey(ctx).ifBlank { throw YtError("Chưa nhập key YouTube (Cài đặt → YouTube / Zing)") }
        val k = norm(query)
        cached(ctx, k)?.let { return@withContext it }
        val url = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&videoCategoryId=10" +
            "&maxResults=20&regionCode=VN&safeSearch=none&fields=items(id/videoId,snippet(title,channelTitle,thumbnails/medium/url))" +
            "&q=" + URLEncoder.encode(query, "UTF-8")
        val json = http(ctx, url, key)
        val items = json.optJSONArray("items") ?: JSONArray()
        val hits = (0 until items.length()).mapNotNull { i ->
            val it = items.getJSONObject(i)
            val id = it.optJSONObject("id")?.optString("videoId").orEmpty()
            val sn = it.optJSONObject("snippet") ?: return@mapNotNull null
            if (id.isBlank()) null else Hit(
                id = id,
                title = unescape(sn.optString("title")),
                channel = unescape(sn.optString("channelTitle")).removeSuffix(" - Topic"),
                thumb = sn.optJSONObject("thumbnails")?.optJSONObject("medium")?.optString("url").orEmpty(),
            )
        }
        save(ctx, k, hits)
        EventLog.add("YOUTUBE API", "Tim '$query': ${hits.size} ket qua (ton 100 don vi quota)")
        hits
    }

    private fun unescape(s: String) = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString()

    private fun cached(c: Context, k: String): List<Hit>? {
        val raw = cache(c).getString(k, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            if (System.currentTimeMillis() - o.getLong("t") > TTL_MS) return null
            val a = o.getJSONArray("h")
            (0 until a.length()).map { a.getJSONObject(it) }
                .map { Hit(it.getString("i"), it.getString("n"), it.getString("c"), it.getString("u")) }
        }.getOrNull()
    }

    private fun save(c: Context, k: String, hits: List<Hit>) {
        val sp = cache(c)
        val a = JSONArray()
        hits.forEach { a.put(JSONObject().put("i", it.id).put("n", it.title).put("c", it.channel).put("u", it.thumb)) }
        val e = sp.edit().putString(k, JSONObject().put("t", System.currentTimeMillis()).put("h", a).toString())
        // Drop the oldest entries beyond the cap.
        val all = sp.all.mapNotNull { (key, v) -> runCatching { key to JSONObject(v as String).getLong("t") }.getOrNull() }
        if (all.size >= MAX_CACHED) all.sortedBy { it.second }.take(all.size - MAX_CACHED + 1).forEach { e.remove(it.first) }
        e.apply()
    }

    private fun http(ctx: Context, url: String, key: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("x-goog-api-key", key)          // key in a header, never in the URL / logs
            // So a key restricted to "Android apps" (package + SHA-1) in Google Cloud also works.
            c.setRequestProperty("X-Android-Package", ctx.packageName)
            certSha1(ctx)?.let { c.setRequestProperty("X-Android-Cert", it) }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val err = runCatching { JSONObject(body).getJSONObject("error") }.getOrNull()
                val reason = err?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason").orEmpty()
                val msg = when {
                    reason.contains("quota", true) || reason == "dailyLimitExceeded" -> "Hết lượt tìm YouTube hôm nay (quota). Mai dùng lại được."
                    reason == "keyInvalid" || code == 400 && body.contains("API key", true) -> "Key YouTube sai. Kiểm tra lại ở Cài đặt."
                    reason == "accessNotConfigured" || body.contains("has not been used", true) ->
                        "Key chưa bật \"YouTube Data API v3\" trong Google Cloud."
                    code == 403 -> "YouTube từ chối key (403${if (reason.isNotBlank()) ": $reason" else ""})."
                    else -> "Lỗi YouTube $code${if (reason.isNotBlank()) ": $reason" else ""}"
                }
                EventLog.add("LOI", "YouTube API $code $reason")
                throw YtError(msg)
            }
            return JSONObject(body)
        } catch (e: YtError) {
            throw e
        } catch (e: IOException) {
            throw YtError("Không có mạng hoặc YouTube không trả lời")
        } finally {
            c.disconnect()
        }
    }

    private var sha1: String? = null
    private fun certSha1(ctx: Context): String? = sha1 ?: runCatching {
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val cert = info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray() ?: return null
        MessageDigest.getInstance("SHA-1").digest(cert).joinToString("") { "%02X".format(it) }
    }.getOrNull().also { sha1 = it }

    // ---- Thumbnails (from i.ytimg.com, as returned by the API) ----
    private val thumbs = LruCache<String, Bitmap>(80)

    suspend fun thumb(url: String): Bitmap? {
        if (url.isBlank()) return null
        thumbs.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 10_000; c.readTimeout = 15_000
                c.inputStream.use { BitmapFactory.decodeStream(it) }.also { c.disconnect() }
            }.getOrNull()?.also { thumbs.put(url, it) }
        }
    }
}
