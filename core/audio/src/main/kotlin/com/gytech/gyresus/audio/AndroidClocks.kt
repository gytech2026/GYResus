package com.gytech.gyresus.audio

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.gytech.gyresus.protocol.BootCounter
import com.gytech.gyresus.protocol.MonotonicClock
import com.gytech.gyresus.protocol.WallClock

class AndroidMonotonicClock : MonotonicClock {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
}

class AndroidWallClock : WallClock {
    override fun nowEpochMs(): Long = System.currentTimeMillis()
}

class AndroidBootCounter(context: Context) : BootCounter {
    private val appContext = context.applicationContext

    override fun currentBootCount(): Int? = try {
        Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
    } catch (_: Exception) {
        null
    }
}

