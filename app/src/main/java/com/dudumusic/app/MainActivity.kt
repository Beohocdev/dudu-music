package com.dudumusic.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.dudumusic.app.playback.PlaybackService
import com.dudumusic.app.probe.EventLog
import com.dudumusic.app.probe.ProbeService
import com.dudumusic.app.ui.AppScreen
import kotlinx.coroutines.launch
import com.dudumusic.app.ui.toItem
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

class MainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    val controller = mutableStateOf<MediaController?>(null)
    val lastKey = mutableStateOf("Chưa bấm nút nào")
    val tab = mutableStateOf(com.dudumusic.app.ui.Tab.LIB)
    /** Tab to go back to when the big player is closed. */
    var lastTab = com.dudumusic.app.ui.Tab.LIB
    private var resumeFromBoot = false

    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Prefs.addUserTrackUri(this, uri.toString())
        val name = Uri.decode(uri.lastPathSegment ?: "File").substringAfterLast('/').substringAfterLast(':')
        controller.value?.addMediaItem(
            0,
            MediaItem.Builder().setMediaId(uri.toString())
                .setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist("File trong máy").build())
                .build()
        )
        EventLog.add("PHAT", "Them file: $name")
    }

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        EventLog.add("MIC", if (ok) "Da cap quyen mic" else "Bi tu choi quyen mic")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        resumeFromBoot = intent.getBooleanExtra(EXTRA_FROM_BOOT, false)
        if (resumeFromBoot) EventLog.add("KHOI DONG", "App da mo sau khi khoi dong")
        ProbeService.start(this)
        com.dudumusic.app.ai.AiDj.player = { tracks ->
            controller.value?.let { c ->
                c.shuffleModeEnabled = false
                c.setMediaItems(tracks.map { it.toItem() }, 0, 0)
                c.prepare(); c.play()
            }
        }
        com.dudumusic.app.ext.ExternalMusic.pauseOurs = { controller.value?.pause() }
        com.dudumusic.app.ai.AiDj.duck = { on -> controller.value?.volume = if (on) 0.15f else 1f }
        if (savedInstanceState == null && Prefs.tgApiId(this) == 0) tab.value = com.dudumusic.app.ui.Tab.TG
        setContent { AppScreen(this) }
        AppScope.launch { com.dudumusic.app.update.Updater.autoCheck(this@MainActivity) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_FROM_BOOT, false)) {
            EventLog.add("KHOI DONG", "App dua len truoc sau khi khoi dong")
            resumeFromBoot = true
            controller.value?.let { resumeIfWanted(it) }
        }
    }

    override fun onStart() {
        super.onStart()
        com.dudumusic.app.ext.ExtNow.start(this)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val f = MediaController.Builder(this, token).buildAsync()
        controllerFuture = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull() ?: return@addListener
            controller.value = c
            if (resumeFromBoot) resumeIfWanted(c)
        }, MoreExecutors.directExecutor())
    }

    private fun resumeIfWanted(c: Player) {
        resumeFromBoot = false
        val want = Prefs.wasPlaying(this)
        EventLog.add("PHAT", "Sau khoi dong: muon phat=$want, tu phat tiep=${Prefs.resumeOnWake(this)}")
        if (want && Prefs.resumeOnWake(this) && !c.isPlaying) {
            c.play()
            EventLog.add("PHAT", "Da goi phat tiep sau khoi dong")
        }
    }

    override fun onResume() {
        super.onResume()
        com.dudumusic.app.ext.LandscapeHold.off()   // back on our own (landscape) screen
    }

    override fun onStop() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller.value = null
        super.onStop()
    }

    /** Steering-wheel keys sometimes reach the foreground window instead of the media session. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Skip ordinary typing (letters, digits, delete) so the log only shows real buttons.
        val typing = event.isPrintingKey || event.keyCode == KeyEvent.KEYCODE_DEL || event.keyCode == KeyEvent.KEYCODE_SPACE
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && !typing) {
            val dev = event.device?.name ?: "?"
            val txt = "${KeyEvent.keyCodeToString(event.keyCode)} (${event.keyCode}), scan=${event.scanCode}, tu: $dev"
            lastKey.value = txt
            EventLog.add("NUT (man hinh)", txt)
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && event.keyCode in VOICE_KEYS) {
            startVoice()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    fun openOverlaySettings() {
        runCatching {
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }.onFailure { EventLog.add("LOI", "Khong mo duoc cai dat quyen: ${it.message}") }
    }

    /** Mic button or steering-wheel voice key. */
    fun startVoice() {
        if (!hasMic()) { askMicPermission(); return }
        tab.value = com.dudumusic.app.ui.Tab.AI
        com.dudumusic.app.ai.AiDj.voice(this)
    }

    fun pickAudioFile() = pickAudio.launch(arrayOf("audio/*"))

    fun hasMic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun askMicPermission() = askMic.launch(Manifest.permission.RECORD_AUDIO)

    val micSources = listOf(
        MediaRecorder.AudioSource.MIC,
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
    )

    companion object {
        const val EXTRA_FROM_BOOT = "from_boot"
        private val VOICE_KEYS = setOf(KeyEvent.KEYCODE_VOICE_ASSIST, KeyEvent.KEYCODE_SEARCH, KeyEvent.KEYCODE_ASSIST)
    }
}
