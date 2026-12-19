package com.dudumusic.app.ext

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import com.dudumusic.app.MainActivity
import com.dudumusic.app.Prefs
import com.dudumusic.app.probe.EventLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Only here so Android lets us read the active media sessions (MediaSessionManager.getActiveSessions needs an
 * enabled notification listener). We never read, store or send anyone's notifications.
 */
class MediaListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        ExtNow.start(applicationContext)
    }
}

/**
 * What YouTube Music / YouTube / Zing MP3 is playing, read from their public media session, plus their play/pause/
 * next/seek buttons. The official app keeps doing the playing under the owner's own login; we only show it and
 * press its buttons, so the driver can stay on DUDU's screen.
 */
object ExtNow {
    data class Track(
        val pkg: String, val label: String,
        val title: String, val artist: String, val album: String, val art: Bitmap?,
        val state: Int, val pos: Long, val posAt: Long, val speed: Float, val dur: Long, val actions: Long,
    ) {
        val playing get() = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
        val canSeek get() = actions and PlaybackState.ACTION_SEEK_TO != 0L
        /** Position now, moved on from the last report while playing. */
        fun posNow(): Long {
            if (state != PlaybackState.STATE_PLAYING || posAt <= 0) return pos
            val p = pos + ((SystemClock.elapsedRealtime() - posAt) * speed).toLong()
            return if (dur > 0) p.coerceIn(0, dur) else p.coerceAtLeast(0)
        }
    }

    private val _track = MutableStateFlow<Track?>(null)
    /** The outside app's song, or null when none of them has an active session. */
    val track: StateFlow<Track?> = _track

    /** True after an outside app started playing, false once our own player starts: decides what the bar shows. */
    val preferExt = MutableStateFlow(false)

    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var msm: MediaSessionManager? = null
    private var listening = false
    private var retries = 0
    private val watched = LinkedHashMap<MediaController.Callback, MediaController>()
    private var current: MediaController? = null

    fun isWatched(pkg: String) =
        pkg == ExternalMusic.YT_MUSIC || pkg == ExternalMusic.YOUTUBE || pkg.contains("zing", ignoreCase = true)

    fun label(pkg: String) = when {
        pkg == ExternalMusic.YT_MUSIC -> "YouTube Music"
        pkg == ExternalMusic.YOUTUBE -> "YouTube"
        pkg.contains("zing", true) -> "Zing MP3"
        else -> pkg
    }

    fun hasAccess(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /** Settings screen where the owner switches DUDU Music on under "Notification access". */
    fun openAccessSettings(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { EventLog.add("LOI", "Khong mo duoc cai dat quyen thong bao: ${it.message}") }
    }

    private fun component(ctx: Context) = ComponentName(ctx, MediaListener::class.java)

    /** Safe to call often (app start, screen shown, listener connected). */
    fun start(ctx: Context) {
        val c = ctx.applicationContext
        main.post {
            app = c
            if (listening || !hasAccess(c)) return@post
            if (retries > 5) retries = 0
            val m = c.getSystemService(MediaSessionManager::class.java) ?: return@post
            try {
                m.addOnActiveSessionsChangedListener(sessionsChanged, component(c), main)
                msm = m
                listening = true
                onSessions(m.getActiveSessions(component(c)))
                EventLog.add("NGUON NGOAI", "Dang theo doi YouTube Music / YouTube / Zing")
            } catch (e: SecurityException) {
                listening = false
                // Right after an install/update Android may not have re-bound the listener yet: try again shortly.
                if (retries++ < 5) main.postDelayed({ start(c) }, 3_000)
                else EventLog.add("NGUON NGOAI", "Chua doc duoc phien nhac (quyen thong bao chua san sang): ${e.message}")
            }
        }
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { list -> onSessions(list.orEmpty()) }

    private fun onSessions(list: List<MediaController>) {
        watched.forEach { (cb, mc) -> mc.unregisterCallback(cb) }
        watched.clear()
        list.filter { isWatched(it.packageName) }.forEach { mc ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = changed(mc)
                override fun onMetadataChanged(metadata: MediaMetadata?) = changed(mc)
                override fun onSessionDestroyed() = refresh()
            }
            mc.registerCallback(cb, main)
            watched[cb] = mc
        }
        refresh()
        // An app may switch to a new session that is already playing: no state callback will follow for it.
        current?.let { checkReturn(it) }
    }

    private fun changed(mc: MediaController) {
        refresh()
        checkReturn(mc)
    }

    /** Pick the session to show: one that is playing, else the most important (Android sorts them). */
    private fun refresh() {
        val all = watched.values.toList()
        val pick = all.firstOrNull { isActive(it.playbackState?.state) && it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: all.firstOrNull { isActive(it.playbackState?.state) }
        current = pick
        val was = _track.value
        _track.value = pick?.let { toTrack(it) }
        val now = _track.value
        if (now != null && now.playing && (was == null || !was.playing || was.title != now.title)) {
            preferExt.value = true
            if (was?.title != now.title || was?.playing != true) EventLog.add("NGUON NGOAI", "${now.label} dang phat: ${now.title} - ${now.artist}")
        }
    }

    private fun isActive(s: Int?) = s != null && s != PlaybackState.STATE_NONE && s != PlaybackState.STATE_STOPPED &&
        s != PlaybackState.STATE_ERROR

    private fun toTrack(mc: MediaController): Track {
        val m = mc.metadata
        val ps = mc.playbackState
        fun s(k: String) = m?.getString(k).orEmpty()
        val art = m?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        return Track(
            pkg = mc.packageName, label = label(mc.packageName),
            title = s(MediaMetadata.METADATA_KEY_TITLE).ifBlank { s(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) },
            artist = s(MediaMetadata.METADATA_KEY_ARTIST).ifBlank { s(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) },
            album = s(MediaMetadata.METADATA_KEY_ALBUM),
            art = art,
            state = ps?.state ?: PlaybackState.STATE_NONE,
            pos = ps?.position ?: 0L, posAt = ps?.lastPositionUpdateTime ?: 0L,
            speed = ps?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            dur = m?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0) ?: 0L,
            actions = ps?.actions ?: 0L,
        )
    }

    // ---- Buttons: the outside app's own transport controls ----
    private fun ctl() = current?.transportControls
    fun toggle() { if (_track.value?.playing == true) ctl()?.pause() else ctl()?.play() }
    fun next() = ctl()?.skipToNext()
    fun prev() = ctl()?.skipToPrevious()
    fun seek(ms: Long) = ctl()?.seekTo(ms)
    fun openApp(ctx: Context) {
        val pkg = _track.value?.pkg ?: return
        ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
            LandscapeHold.on(ctx)
            runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { LandscapeHold.off() }
        }
    }

    // ---- Come back to DUDU's screen once the outside app is really playing ----
    private var returnUntil = 0L
    private var returnArmedAt = 0L
    private var returnSnapshot: Triple<String, Int, Long>? = null

    /** Called right after a hand-off. Gives up after [ms]. */
    fun armReturn(ctx: Context, ms: Long = 6_000) {
        app = ctx.applicationContext
        if (!Prefs.autoReturn(ctx)) return
        if (!hasAccess(ctx)) { EventLog.add("NGUON NGOAI", "Chua cap quyen doc thong bao: khong tu quay ve"); return }
        start(ctx)
        main.post {
            val t = _track.value
            returnSnapshot = t?.let { Triple(it.title, it.state, it.posNow()) }
            returnArmedAt = SystemClock.elapsedRealtime()
            returnUntil = returnArmedAt + ms
            main.removeCallbacks(giveUp)
            main.postDelayed(giveUp, ms + 50)
        }
    }

    /** One pending "stop waiting" at a time, so a new hand-off replaces the previous one. */
    private val giveUp = Runnable {
        if (returnUntil != 0L) {
            EventLog.add("NGUON NGOAI", "Qua ${(returnUntil - returnArmedAt) / 1000}s chua thay phat: o lai app ngoai")
            returnUntil = 0L
        }
    }

    private fun checkReturn(mc: MediaController) {
        if (returnUntil == 0L) return
        val nowT = SystemClock.elapsedRealtime()
        if (nowT > returnUntil) { giveUp.run(); return }
        val ps = mc.playbackState ?: return
        if (ps.state != PlaybackState.STATE_PLAYING) return
        val title = mc.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        // It was already playing before the hand-off: wait until a new song shows up, or the same one restarts.
        val snap = returnSnapshot
        val restarted = snap != null && snap.third > 5_000 && ps.position in 0..3_000
        if (snap != null && snap.second == PlaybackState.STATE_PLAYING && snap.first == title && !restarted) return
        returnUntil = 0L
        main.removeCallbacks(giveUp)
        // Give the app a moment to settle playback before it loses the screen.
        val wait = (900 - (nowT - returnArmedAt)).coerceAtLeast(300)
        main.postDelayed({ bringBack() }, wait)
    }

    /** Android only lets an app in the background come to the front with "Display over other apps". */
    fun canReturn(ctx: Context) = Settings.canDrawOverlays(ctx)

    private fun bringBack() {
        val c = app ?: return
        val ok = runCatching {
            c.startActivity(Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }.isSuccess
        // startActivity does not throw when Android blocks it, so say what really decides it.
        EventLog.add("NGUON NGOAI", when {
            !ok -> "Khong quay ve duoc DUDU Music"
            canReturn(c) -> "Da quay ve DUDU Music"
            else -> "Da goi quay ve, nhung chua cap quyen \"Hien thi tren app khac\" nen Android co the chan"
        })
    }
}
