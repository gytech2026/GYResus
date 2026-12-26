package com.gytech.gyresus.audio

import android.content.Context
import android.os.PowerManager

/**
 * One non-reference-counted partial wake lock, acquired only while guidance audio is actually
 * playing and always bounded by a timeout. It is released on pause, interruption, end and service
 * destruction. Documentation-only recording never holds it.
 */
class SessionWakeLock(context: Context, private val tag: String = "GYResus:active-session") {
    private val powerManager = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var wakeLock: PowerManager.WakeLock? = null

    val isHeld: Boolean
        get() = try { wakeLock?.isHeld == true } catch (_: Exception) { false }

    fun acquire(timeoutMs: Long): Boolean {
        release()
        return try {
            val lock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag)
            lock.setReferenceCounted(false)
            lock.acquire(timeoutMs.coerceAtLeast(1_000L))
            wakeLock = lock
            lock.isHeld
        } catch (_: Exception) {
            wakeLock = null
            false
        }
    }

    fun release() {
        val lock = wakeLock
        wakeLock = null
        try {
            if (lock?.isHeld == true) lock.release()
        } catch (_: Exception) {
            // A timeout or process death may already have released it.
        }
    }
}

