package com.dudumusic.app.ext

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import com.dudumusic.app.Prefs
import com.dudumusic.app.probe.EventLog
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * YouTube Music / YouTube / Zing MP3 as music sources, the legitimate way: the official app (where the owner
 * is logged in, e.g. with Premium) does the playing; we only tell it what to play ("play from search").
 * We never log in to those services or pull their streams ourselves.
 */
object ExternalMusic {
    const val YT_MUSIC = "com.google.android.apps.youtube.music"
    const val YOUTUBE = "com.google.android.youtube"
    const val ZING = "com.zing.mp3"

    data class App(val pkg: String, val label: String)

    /** "▶ YouTube Music · nhạc Hoa 8x" — shown on the player screen after a hand-off. */
    val last = MutableStateFlow("")

    /** Set by MainActivity: pause our own player so two apps don't play at once. */
    @Volatile var pauseOurs: (() -> Unit)? = null

    fun installed(ctx: Context): List<App> {
        val pm = ctx.packageManager
        val out = mutableListOf<App>()
        fun has(p: String) = runCatching { pm.getPackageInfo(p, 0); true }.getOrDefault(false)
        if (has(YT_MUSIC)) out += App(YT_MUSIC, "YouTube Music")
        // Zing's package name varies by build; find it among launcher apps.
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct()
            .filter { it.contains("zing", true) && it.contains("mp3", true) }
            .forEach { p -> out += App(p, "Zing MP3") }
        if (has(YOUTUBE)) out += App(YOUTUBE, "YouTube")
        return out
    }

    /** The app chosen in settings, or the first one installed. */
    fun preferred(ctx: Context): App? {
        val all = installed(ctx)
        return all.firstOrNull { it.pkg == Prefs.extApp(ctx) } ?: all.firstOrNull()
    }

    fun play(ctx: Context, app: App, query: String): Boolean {
        pauseOurs?.invoke()
        LandscapeHold.on(ctx)
        val search = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .setPackage(app.pkg)
            .putExtra(SearchManager.QUERY, query)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val ok = runCatching { ctx.startActivity(search) }.isSuccess || openSearch(ctx, app, query)
        if (!ok) LandscapeHold.off()
        last.value = if (ok) "▶ ${app.label} · $query" else ""
        EventLog.add("NGUON NGOAI", "${app.label} <- '$query': ${if (ok) "da gui" else "THAT BAI"}")
        // YT Music / YouTube start playing by themselves (~6 s). Zing only opens its search results, so wait
        // longer: once the owner taps a song there and it plays, DUDU comes back.
        if (ok) ExtNow.armReturn(ctx, if (app.pkg.contains("zing", true)) 45_000 else 6_000)
        return ok
    }

    /**
     * Opens one video found by the YouTube Data API search in YouTube Music (or the YouTube app if YT Music is
     * missing). The official app plays it under the owner's login; DUDU comes back to the front once it plays.
     */
    fun playVideo(ctx: Context, id: String, title: String): Boolean {
        pauseOurs?.invoke()
        val pm = ctx.packageManager
        fun has(p: String) = runCatching { pm.getPackageInfo(p, 0); true }.getOrDefault(false)
        val (pkg, url, label) = when {
            has(YT_MUSIC) -> Triple(YT_MUSIC, "https://music.youtube.com/watch?v=$id", "YouTube Music")
            has(YOUTUBE) -> Triple(YOUTUBE, "https://www.youtube.com/watch?v=$id", "YouTube")
            else -> return false
        }
        LandscapeHold.on(ctx)
        val ok = runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!ok) LandscapeHold.off()
        last.value = if (ok) "▶ $label · $title" else ""
        EventLog.add("NGUON NGOAI", "$label <- video $id: ${if (ok) "da gui" else "THAT BAI"}")
        if (ok) ExtNow.armReturn(ctx)
        return ok
    }

    private fun openSearch(ctx: Context, app: App, query: String): Boolean {
        val i = when (app.pkg) {
            YT_MUSIC -> Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(query)))
            YOUTUBE -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query)))
            else -> Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, query)
        }.setPackage(app.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { ctx.startActivity(i) }.isSuccess
    }

    fun open(ctx: Context, app: App) {
        ctx.packageManager.getLaunchIntentForPackage(app.pkg)?.let {
            LandscapeHold.on(ctx)
            runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { LandscapeHold.off() }
        }
    }

    /** Opens the store page so the owner can install YouTube Music / Zing on the head unit. */
    fun openStore(ctx: Context, pkg: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(market) }.isFailure) runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
