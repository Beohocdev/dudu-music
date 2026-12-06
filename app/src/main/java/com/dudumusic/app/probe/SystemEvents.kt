package com.dudumusic.app.probe

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat

/**
 * Logs every system broadcast that could mean "ignition off / on" on a FYT head unit.
 * Runtime-registered, so it lives as long as the process (ProbeService keeps it alive).
 */
object SystemEvents {
    private var registered = false
    private val listeners = mutableListOf<(String) -> Unit>()

    fun onEvent(l: (String) -> Unit) { synchronized(listeners) { listeners += l } }
    fun off(l: (String) -> Unit) { synchronized(listeners) { listeners -= l } }

    private val actions = listOf(
        Intent.ACTION_SCREEN_ON,
        Intent.ACTION_SCREEN_OFF,
        Intent.ACTION_USER_PRESENT,
        Intent.ACTION_SHUTDOWN,
        Intent.ACTION_POWER_CONNECTED,
        Intent.ACTION_POWER_DISCONNECTED,
        Intent.ACTION_DREAMING_STARTED,
        Intent.ACTION_DREAMING_STOPPED,
        Intent.ACTION_HEADSET_PLUG,
        Intent.ACTION_TIME_CHANGED,
        AudioManager.ACTION_AUDIO_BECOMING_NOISY,
        BluetoothDevice.ACTION_ACL_CONNECTED,
        BluetoothDevice.ACTION_ACL_DISCONNECTED,
        "android.net.conn.CONNECTIVITY_CHANGE",
        // Names seen on various FYT/syu ROMs; harmless if this ROM never sends them.
        "com.syu.ms.acc_on", "com.syu.ms.acc_off",
        "com.fyt.boot.ACCON", "com.fyt.boot.ACCOFF",
        "android.intent.action.ACC_ON", "android.intent.action.ACC_OFF",
        "com.android.action.ACC_ON", "com.android.action.ACC_OFF",
        "autochips.intent.action.QB_POWERON", "autochips.intent.action.QB_POWEROFF",
    )

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val a = intent.action ?: return
            val extras = intent.extras?.keySet()?.joinToString(",") { k ->
                "$k=${runCatching { intent.extras?.get(k) }.getOrNull()}"
            } ?: ""
            EventLog.add("SU KIEN", a.substringAfterLast('.') + if (extras.isNotEmpty()) " {$extras}" else "")
            synchronized(listeners) { listeners.toList() }.forEach { it(a) }
        }
    }

    fun register(ctx: Context) {
        if (registered) return
        registered = true
        val f = IntentFilter().apply { actions.forEach { addAction(it) } }
        ContextCompat.registerReceiver(ctx.applicationContext, receiver, f, ContextCompat.RECEIVER_EXPORTED)
    }
}
