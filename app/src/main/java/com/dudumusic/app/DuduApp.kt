package com.dudumusic.app

import android.app.Application
import com.dudumusic.app.probe.EventLog
import com.dudumusic.app.probe.SystemEvents

/** Work that must outlive a screen (e.g. scanning a big channel). */
val AppScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

class DuduApp : Application() {
    override fun onCreate() {
        super.onCreate()
        EventLog.init(this)
        EventLog.add("APP", "Tien trinh khoi dong (process start)")
        SystemEvents.register(this)
        Prefs.adoptBuiltInKeys(this)
        com.dudumusic.app.tg.Tg.init(this)
        com.dudumusic.app.ext.ExtNow.start(this)
    }
}
