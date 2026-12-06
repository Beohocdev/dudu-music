package com.dudumusic.app.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal Gemini REST client (no SDK). The key is the owner's own, typed in the app,
 * sent only to generativelanguage.googleapis.com in a header (never in the URL).
 */
class Gemini(private val apiKey: String, private val model: String) {

    class GeminiError(val code: Int, msg: String) : IOException(msg)

    /** One request: text prompt (+ optional WAV audio), JSON answer that follows [schema]. */
    suspend fun json(prompt: String, schema: JSONObject, wav: ByteArray? = null, temperature: Double = 0.7): JSONObject =
        withContext(Dispatchers.IO) {
            val parts = JSONArray().put(JSONObject().put("text", prompt))
            if (wav != null) parts.put(
                JSONObject().put("inline_data", JSONObject()
                    .put("mime_type", "audio/wav")
                    .put("data", Base64.encodeToString(wav, Base64.NO_WRAP)))
            )
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                .put("generationConfig", JSONObject()
                    .put("temperature", temperature)
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", schema))
            val resp = http("POST", "$BASE/models/${model.removePrefix("models/")}:generateContent", body.toString())
            val text = resp.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                ?.optJSONArray("parts")?.let { ps -> (0 until ps.length()).joinToString("") { ps.getJSONObject(it).optString("text") } }
                ?: throw GeminiError(0, "AI không trả lời (có thể bị chặn nội dung)")
            try { JSONObject(text) } catch (e: Exception) { throw GeminiError(0, "AI trả lời sai định dạng") }
        }

    /** Models this key can use for generateContent, newest "flash" first. */
    suspend fun listModels(): List<String> = withContext(Dispatchers.IO) {
        val r = http("GET", "$BASE/models?pageSize=200", null)
        val arr = r.optJSONArray("models") ?: JSONArray()
        (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { m -> m.optJSONArray("supportedGenerationMethods")?.toString()?.contains("generateContent") == true }
            .map { it.getString("name").removePrefix("models/") }
            .sortedWith(compareByDescending<String> { score(it) }.thenByDescending { it })
    }

    private fun http(method: String, url: String, body: String?): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 90_000
            c.setRequestProperty("x-goog-api-key", apiKey)
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(txt).getJSONObject("error").getString("message") }.getOrDefault(txt.take(200))
                throw GeminiError(code, friendly(code, msg))
            }
            return JSONObject(txt)
        } catch (e: java.net.UnknownHostException) {
            throw GeminiError(0, "Không có mạng")
        } catch (e: java.net.SocketTimeoutException) {
            throw GeminiError(0, "Mạng yếu, AI trả lời quá lâu")
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private const val BASE = "https://generativelanguage.googleapis.com/v1beta"

        /** Prefer plain "flash" models (fast, free tier), avoid image/tts/live/embedding variants. */
        fun score(name: String): Int {
            val n = name.lowercase()
            if (listOf("image", "tts", "live", "embedding", "audio", "thinking", "exp", "preview", "computer").any { it in n }) return -100
            var s = 0
            if ("flash" in n) s += 50
            if ("lite" in n) s -= 10
            if ("pro" in n) s -= 5
            if ("latest" in n) s += 3
            Regex("gemini-(\\d+(?:\\.\\d+)?)").find(n)?.groupValues?.get(1)?.toDoubleOrNull()?.let { s += (it * 10).toInt() }
            return s
        }

        fun friendly(code: Int, msg: String): String = when {
            code == 429 -> "Hết lượt AI miễn phí tạm thời, chờ khoảng 1 phút rồi thử lại."
            code == 400 && msg.contains("API key", true) -> "Key Gemini sai. Vào Cài AI nhập lại."
            code == 403 -> "Key Gemini không có quyền (hoặc bị khoá): $msg"
            code == 404 -> "Model AI không còn. Vào Cài AI bấm \"Thử key\" để chọn model mới."
            code >= 500 -> "Máy chủ AI đang lỗi, thử lại sau."
            else -> "AI lỗi $code: $msg"
        }
    }
}
