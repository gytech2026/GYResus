package com.gytech.gyresus.protocol

fun interface MonotonicClock {
    /** Milliseconds since boot, unaffected by wall-clock changes while the device stays powered. */
    fun elapsedRealtimeMs(): Long
}

fun interface WallClock {
    fun nowEpochMs(): Long
}

fun interface BootCounter {
    /** Android Settings.Global.BOOT_COUNT; null when unavailable on a test platform. */
    fun currentBootCount(): Int?
}

