package com.dudumusic.app.probe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.dudumusic.app.MainActivity
import com.dudumusic.app.R

/** Keeps the process (and SystemEvents) alive across ignition off/on during the M0 test. */
class ProbeService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Ghi su kien", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n: Notification = Notification.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle("DUDU Music")
            .setContentText("Dang ghi su kien tat/no may (M0)")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
        EventLog.add("DICH VU", "ProbeService dang chay")
        return START_STICKY
    }

    override fun onDestroy() {
        EventLog.add("DICH VU", "ProbeService bi dung")
        super.onDestroy()
    }

    companion object {
        private const val CH = "probe"
        fun start(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, ProbeService::class.java)) }
                .onFailure { EventLog.add("LOI", "Khong bat duoc ProbeService: ${it.message}") }
        }
    }
}
