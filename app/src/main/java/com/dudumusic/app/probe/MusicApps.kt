package com.dudumusic.app.probe

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore

/** Finds music apps on the head unit and sends them "play this search" (how we'd hand off to YT Music / Zing). */
object MusicApps {
    const val YT_MUSIC = "com.google.android.apps.youtube.music"

    data class App(val pkg: String, val label: String, val playFromSearch: Boolean)

    fun find(ctx: Context): List<App> {
        val pm = ctx.packageManager
        val searchPkgs = pm.queryIntentActivities(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH), 0)
            .map { it.activityInfo.packageName }.toSet()
        val launchers = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        ).map { it.activityInfo.packageName }.toSet()
        val musicy = Regex("(?i)youtube|zing|music|mp3|spotify|nhaccuatui|nct|audio|player|syu")
        val pkgs = (searchPkgs + launchers.filter { musicy.containsMatchIn(it) }).filter { it != ctx.packageName }
        return pkgs.map { p ->
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() }.getOrDefault(p)
            App(p, label, p in searchPkgs)
        }.sortedWith(compareByDescending<App> { it.playFromSearch }.thenBy { it.label })
    }

    fun isInstalled(ctx: Context, pkg: String) = runCatching {
        ctx.packageManager.getPackageInfo(pkg, 0); true
    }.getOrElse { e -> if (e is PackageManager.NameNotFoundException) false else false }

    fun playFromSearch(ctx: Context, pkg: String, query: String) {
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .setPackage(pkg)
            .putExtra(SearchManager.QUERY, query)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
            .onSuccess { EventLog.add("APP NHAC", "Gui 'tim & phat: $query' -> $pkg: DA GUI (xem app do co tu phat khong)") }
            .onFailure { EventLog.add("APP NHAC", "Gui tim & phat -> $pkg THAT BAI: ${it.message}") }
    }

    fun openSearchPage(ctx: Context, pkg: String, query: String) {
        val i = if (pkg == YT_MUSIC) {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(query))).setPackage(pkg)
        } else {
            Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra(SearchManager.QUERY, query)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
            .onSuccess { EventLog.add("APP NHAC", "Mo trang tim '$query' trong $pkg: DA GUI") }
            .onFailure { EventLog.add("APP NHAC", "Mo trang tim trong $pkg THAT BAI: ${it.message}") }
    }

    fun open(ctx: Context, pkg: String) {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) { EventLog.add("APP NHAC", "$pkg khong co man hinh mo"); return }
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { EventLog.add("APP NHAC", "Mo $pkg loi: ${it.message}") }
    }
}
