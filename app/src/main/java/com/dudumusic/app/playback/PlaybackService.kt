package com.dudumusic.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.annotation.OptIn
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.dudumusic.app.tg.RoutingDataSourceFactory
import com.dudumusic.app.tg.Tg
import androidx.media3.common.Timeline
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.dudumusic.app.MainActivity
import com.dudumusic.app.Prefs
import com.dudumusic.app.probe.EventLog
import com.dudumusic.app.probe.SystemEvents

/**
 * Media3 session: steering-wheel / Bluetooth keys arrive here when the app owns media playback.
 * M0 logs every key and every command so we can see what the FYT ROM really sends.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var exo: ExoPlayer
    private val main = Handler(Looper.getMainLooper())

    private val saver = object : Runnable {
        override fun run() {
            if (exo.isPlaying) saveSpot()
            main.postDelayed(this, 10_000)
        }
    }

    private val sysListener: (String) -> Unit = { action ->
        main.post {
            when (action) {
                Intent.ACTION_SCREEN_OFF -> {
                    saveSpot()
                    EventLog.add("PHAT", "Man tat: dang phat=${exo.isPlaying}, muon phat=${Prefs.wasPlaying(this)}")
                }
                Intent.ACTION_SCREEN_ON -> maybeResume("man sang lai")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        EventLog.init(this)
        exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(RoutingDataSourceFactory(this)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exo.repeatMode = Player.REPEAT_MODE_ALL
        exo.addListener(logger)
        loadPlaylist()

        val player = LoggingPlayer(exo)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player)
            .setCallback(callback)
            .setSessionActivity(open)
            .build()
        SystemEvents.onEvent(sysListener)
        main.postDelayed(saver, 10_000)
        EventLog.add("PHAT", "PlaybackService san sang (${exo.mediaItemCount} bai)")
    }

    private fun item(id: String, title: String, artist: String) = MediaItem.Builder()
        .setUri(Uri.parse(id)).setMediaId(id)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).build())
        .build()

    private fun loadPlaylist() {
        val saved = Prefs.queue(this).mapNotNull { line ->
            val p = line.split('\t')
            if (p.isEmpty() || p[0].isBlank()) null else item(p[0], p.getOrElse(1) { "" }, p.getOrElse(2) { "" })
        }
        if (saved.isNotEmpty()) {
            val idx = Prefs.lastIndex(this).coerceIn(0, saved.size - 1)
            exo.setMediaItems(saved, idx, Prefs.lastPosMs(this))
            exo.prepare()
            return
        }
        val items = mutableListOf<MediaItem>()
        Prefs.userTrackUris(this).forEach { u ->
            items += MediaItem.Builder()
                .setUri(Uri.parse(u))
                .setMediaId(u)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(Uri.decode(u.substringAfterLast('/')).substringAfterLast(':').substringAfterLast('/'))
                        .setArtist("File trong may").build()
                ).build()
        }
        ToneTracks.ensure(this).forEach { t ->
            items += MediaItem.Builder()
                .setUri(Uri.fromFile(t.file))
                .setMediaId(t.file.name)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(t.title).setArtist("DUDU Music M0").build())
                .build()
        }
        val idx = Prefs.lastIndex(this).coerceIn(0, items.size - 1)
        exo.setMediaItems(items, idx, Prefs.lastPosMs(this))
        exo.prepare()
    }

    private fun maybeResume(why: String) {
        val want = Prefs.wasPlaying(this)
        val on = Prefs.resumeOnWake(this)
        EventLog.add("PHAT", "$why: muon phat=$want, tu phat tiep=${if (on) "BAT" else "TAT"}, dang phat=${exo.isPlaying}")
        if (on && want && !exo.isPlaying) {
            exo.play()
            EventLog.add("PHAT", "Da goi phat tiep")
        }
    }

    private fun saveQueue() {
        val ids = (0 until exo.mediaItemCount).map { exo.getMediaItemAt(it) }
        // Only Telegram/user queues are worth restoring; the generated test tones are rebuilt anyway.
        if (ids.none { it.mediaId.startsWith("tg:") }) { Prefs.saveQueue(this, emptyList()); return }
        Prefs.saveQueue(this, ids.map { m ->
            val md = m.mediaMetadata
            listOf(m.mediaId, md.title?.toString().orEmpty(), md.artist?.toString().orEmpty())
                .joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
        })
    }

    /** Starts downloading the next 2 Telegram songs in the background so weak 4G doesn't stop the music. */
    private fun prefetchNext() {
        if (!Tg.isReady || exo.mediaItemCount == 0) return
        val next = (1..2).map { (exo.currentMediaItemIndex + it) % exo.mediaItemCount }
            .distinct().filter { it != exo.currentMediaItemIndex }
            .map { exo.getMediaItemAt(it).mediaId }.filter { it.startsWith("tg:") }
        if (next.isEmpty()) return
        Thread {
            for (id in next) runCatching {
                val u = Uri.parse(id)
                val f = Tg.audioFileOf(u.getQueryParameter("c")!!.toLong(), u.getQueryParameter("m")!!.toLong())
                if (!f.local.isDownloadingCompleted) Tg.download(f.id, 1, 0)
            }
        }.start()
    }

    private fun saveSpot() {
        Prefs.saveSpot(this, exo.currentMediaItemIndex, exo.currentPosition)
    }

    private val callback = object : MediaSession.Callback {
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            val ke: KeyEvent? = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            } else {
                @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
            }
            if (ke != null && ke.action == KeyEvent.ACTION_DOWN) {
                EventLog.add("NUT (MediaSession)", "${KeyEvent.keyCodeToString(ke.keyCode)} (${ke.keyCode}) tu ${controllerInfo.packageName}")
            }
            return super.onMediaButtonEvent(session, controllerInfo, intent)
        }

        /** Items added by our UI carry the content:// uri in mediaId; rebuild the playable item here. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val fixed = mediaItems.map { m ->
                if (m.localConfiguration != null) m
                else m.buildUpon().setUri(Uri.parse(m.mediaId)).build()
            }.toMutableList()
            return Futures.immediateFuture(fixed)
        }

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            if (controller.packageName != packageName) {
                EventLog.add("KET NOI", "Dieu khien tu: ${controller.packageName}")
            }
            return super.onConnect(session, controller)
        }
    }

    private val logger = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val why = when (reason) {
                Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "nguoi dung/nut"
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "MAT AUDIO FOCUS"
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "ROT LOA/BLUETOOTH (noisy)"
                Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "tu xa"
                Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "het bai"
                else -> "ly do $reason"
            }
            EventLog.add("PHAT", "${if (playWhenReady) "Phat" else "Dung"} ($why)")
            // Remember what the DRIVER wants; system pauses (focus loss, noisy) keep the wish to play.
            if (playWhenReady) Prefs.setWasPlaying(this@PlaybackService, true)
            else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) Prefs.setWasPlaying(this@PlaybackService, false)
            saveSpot()
        }

        override fun onPlaybackSuppressionReasonChanged(reason: Int) {
            if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                EventLog.add("PHAT", "Tam im (ly do $reason: thuong la app khac/chi duong dang noi)")
            } else {
                EventLog.add("PHAT", "Het tam im")
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            EventLog.add("PHAT", "Bai: ${mediaItem?.mediaMetadata?.title}")
            saveSpot()
            prefetchNext()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) saveQueue()
        }

        override fun onPlayerError(error: PlaybackException) {
            EventLog.add("LOI", "Phat loi: ${error.errorCodeName} ${error.message}")
            // 4G drops: keep retrying while the driver still wants music.
            if (Prefs.wasPlaying(this@PlaybackService)) {
                main.postDelayed({
                    if (exo.playerError != null && Prefs.wasPlaying(this@PlaybackService)) {
                        EventLog.add("PHAT", "Thu phat lai sau loi")
                        exo.prepare()
                        exo.play()
                    }
                }, 5_000)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        saveSpot()
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        EventLog.add("PHAT", "PlaybackService dong")
        saveSpot()
        SystemEvents.off(sysListener)
        main.removeCallbacksAndMessages(null)
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** Logs commands that come from controllers (steering wheel, Bluetooth, notification, our UI). */
    private class LoggingPlayer(p: Player) : ForwardingPlayer(p) {
        override fun play() { EventLog.add("LENH", "play"); super.play() }
        override fun pause() { EventLog.add("LENH", "pause"); super.pause() }
        override fun seekToNext() { EventLog.add("LENH", "bai sau"); super.seekToNext() }
        override fun seekToNextMediaItem() { EventLog.add("LENH", "bai sau"); super.seekToNextMediaItem() }
        override fun seekToPrevious() { EventLog.add("LENH", "bai truoc"); super.seekToPrevious() }
        override fun seekToPreviousMediaItem() { EventLog.add("LENH", "bai truoc"); super.seekToPreviousMediaItem() }
    }
}
