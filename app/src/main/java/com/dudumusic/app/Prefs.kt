package com.dudumusic.app

import android.content.Context

/** Small settings for the M0 probe. */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("probe", Context.MODE_PRIVATE)

    fun autoOpenOnBoot(c: Context) = sp(c).getBoolean("autoOpen", true)
    fun setAutoOpenOnBoot(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoOpen", v).apply()

    fun resumeOnWake(c: Context) = sp(c).getBoolean("resumeWake", true)
    fun setResumeOnWake(c: Context, v: Boolean) = sp(c).edit().putBoolean("resumeWake", v).apply()

    /** True while music was playing when the screen went off / the app was killed. */
    fun wasPlaying(c: Context) = sp(c).getBoolean("wasPlaying", false)
    fun setWasPlaying(c: Context, v: Boolean) = sp(c).edit().putBoolean("wasPlaying", v).apply()

    fun lastIndex(c: Context) = sp(c).getInt("lastIndex", 0)
    fun lastPosMs(c: Context) = sp(c).getLong("lastPos", 0L)
    fun saveSpot(c: Context, index: Int, posMs: Long) =
        sp(c).edit().putInt("lastIndex", index).putLong("lastPos", posMs).apply()

    fun userTrackUris(c: Context): List<String> =
        sp(c).getString("userUris", "")!!.split('\n').filter { it.isNotBlank() }
    fun addUserTrackUri(c: Context, uri: String) {
        val list = (userTrackUris(c) + uri).distinct().takeLast(20)
        sp(c).edit().putString("userUris", list.joinToString("\n")).apply()
    }

    // ---- Telegram (typed by the owner in the app; never in the repo) ----
    /** Typed in the app, else the ones built in from dudu-music-keys/telegram.properties. */
    fun tgApiId(c: Context) = sp(c).getInt("tgApiId", 0).takeIf { it != 0 } ?: BuildConfig.TG_API_ID
    fun tgApiHash(c: Context) = sp(c).getString("tgApiHash", "")!!.ifBlank { BuildConfig.TG_API_HASH }
    fun setTgKeys(c: Context, id: Int, hash: String) =
        sp(c).edit().putInt("tgApiId", id).putString("tgApiHash", hash).apply()

    // ---- Saved play queue, so "ignition on -> keep playing" works for Telegram songs too ----
    /** One line per item: mediaId \t title \t artist */
    fun saveQueue(c: Context, lines: List<String>) =
        sp(c).edit().putString("queue", lines.joinToString("\n")).apply()
    fun queue(c: Context): List<String> =
        sp(c).getString("queue", "")!!.split('\n').filter { it.isNotBlank() }

    // ---- AI (Gemini key typed by the owner in the app) ----
    fun geminiKey(c: Context) = sp(c).getString("gemKey", "")!!.ifBlank { BuildConfig.GEMINI_KEY }
    fun geminiModel(c: Context) = sp(c).getString("gemModel", "gemini-2.5-flash")!!
    fun setGemini(c: Context, key: String, model: String) =
        sp(c).edit().putString("gemKey", key.trim()).putString("gemModel", model.trim()).apply()

    /** Mic source for voice requests (MediaRecorder.AudioSource); 6 = VOICE_RECOGNITION. */
    fun micSource(c: Context) = sp(c).getInt("micSrc", 6)
    fun setMicSource(c: Context, v: Int) = sp(c).edit().putInt("micSrc", v).apply()

    fun aiSuggestions(c: Context) = sp(c).getString("aiSuggest", "[]")!!
    fun saveAiSuggestions(c: Context, json: String) = sp(c).edit().putString("aiSuggest", json).apply()

    // ---- Where AI requests play: "auto" (Telegram library first, else outside app), "tg", "ext" ----
    fun playSource(c: Context) = sp(c).getString("playSrc", "auto")!!
    fun setPlaySource(c: Context, v: String) = sp(c).edit().putString("playSrc", v).apply()
    /** Package of the outside music app to use (YouTube Music / Zing / YouTube). */
    fun extApp(c: Context) = sp(c).getString("extApp", "")!!
    fun setExtApp(c: Context, v: String) = sp(c).edit().putString("extApp", v).apply()

    /** After sending a song to YouTube Music / Zing, come back to DUDU's screen once it plays. */
    fun autoReturn(c: Context) = sp(c).getBoolean("autoReturn", true)
    fun setAutoReturn(c: Context, v: Boolean) = sp(c).edit().putBoolean("autoReturn", v).apply()

    /** Keep the car screen landscape while an outside music app is open (Zing asks for portrait). */
    fun extLandscape(c: Context) = sp(c).getBoolean("extLandscape", true)
    fun setExtLandscape(c: Context, v: Boolean) = sp(c).edit().putBoolean("extLandscape", v).apply()

    /** YouTube Data API v3 key, typed by the owner in Settings (optional: enables in-app YouTube search). */
    fun ytKey(c: Context) = sp(c).getString("ytKey", "")!!
    fun setYtKey(c: Context, v: String) = sp(c).edit().putString("ytKey", v.trim()).apply()

    fun lastUpdateCheck(c: Context) = sp(c).getLong("updCheck", 0L)
    fun setLastUpdateCheck(c: Context, v: Long) = sp(c).edit().putLong("updCheck", v).apply()

    /**
     * Copy keys built into this APK (from dudu-music-keys) into the app's own storage, once.
     * OTA builds from GitHub carry no keys, so after an update the saved ones keep working.
     */
    fun adoptBuiltInKeys(c: Context) {
        val e = sp(c).edit()
        if (sp(c).getInt("tgApiId", 0) == 0 && BuildConfig.TG_API_ID != 0)
            e.putInt("tgApiId", BuildConfig.TG_API_ID).putString("tgApiHash", BuildConfig.TG_API_HASH)
        if (sp(c).getString("gemKey", "").isNullOrBlank() && BuildConfig.GEMINI_KEY.isNotBlank())
            e.putString("gemKey", BuildConfig.GEMINI_KEY)
        e.apply()
    }
}
