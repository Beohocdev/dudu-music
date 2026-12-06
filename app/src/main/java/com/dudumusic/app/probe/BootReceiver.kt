package com.dudumusic.app.probe

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.dudumusic.app.MainActivity
import com.dudumusic.app.Prefs
import com.dudumusic.app.playback.PlaybackService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        EventLog.init(ctx)
        EventLog.add("KHOI DONG", intent.action ?: "?")
        ProbeService.start(ctx)
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) resumeWithoutUi(ctx)
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED && Prefs.autoOpenOnBoot(ctx)) {
            EventLog.add("KHOI DONG", "Quyen hien tren app khac=${if (Settings.canDrawOverlays(ctx)) "CO" else "chua"}")
            runCatching {
                ctx.startActivity(
                    Intent(ctx, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(MainActivity.EXTRA_FROM_BOOT, true)
                )
            }.onSuccess { EventLog.add("KHOI DONG", "Da goi mo app (mo that thi se co dong \"App da mo sau khi khoi dong\")") }
             .onFailure { EventLog.add("LOI", "Khong mo duoc app: ${it.message}") }
        }
    }

    /** Plan B for "ignition on -> keep playing": talk to the media session directly, no screen needed. */
    private fun resumeWithoutUi(ctx: Context) {
        if (!Prefs.resumeOnWake(ctx) || !Prefs.wasPlaying(ctx)) {
            EventLog.add("PHAT", "Khoi dong: khong phat tiep (muon phat=${Prefs.wasPlaying(ctx)})")
            return
        }
        val app = ctx.applicationContext
        val pending = goAsync()
        val f = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        f.addListener({
            runCatching { f.get().play() }
                .onSuccess { EventLog.add("PHAT", "Khoi dong: da phat tiep qua MediaSession (khong can mo app)") }
                .onFailure { EventLog.add("LOI", "Khoi dong: phat tiep loi: ${it.message}") }
            Handler(Looper.getMainLooper()).postDelayed({ MediaController.releaseFuture(f) }, 3000)
            pending.finish()
        }, ContextCompat.getMainExecutor(app))
    }
}
