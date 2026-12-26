package com.gytech.gyresus.audio

import android.content.Context
import com.gytech.gyresus.data.DocumentExporter
import com.gytech.gyresus.data.GyResusDatabase
import com.gytech.gyresus.data.KeystorePayloadCipher
import com.gytech.gyresus.data.PayloadCipher
import com.gytech.gyresus.data.SessionRepository
import com.gytech.gyresus.data.SettingsRepository
import com.gytech.gyresus.protocol.BootCounter
import com.gytech.gyresus.protocol.MonotonicClock
import com.gytech.gyresus.protocol.ProtocolRegistry
import com.gytech.gyresus.protocol.WallClock

/**
 * Application-process singleton. Activity/Compose, the foreground service and their coroutines all
 * use this graph, so audio/timing never depend on an Activity lifecycle.
 */
class ResusRuntime private constructor(context: Context) {
    val appContext: Context = context.applicationContext
    val database: GyResusDatabase = GyResusDatabase.build(appContext)
    val cipher: PayloadCipher = KeystorePayloadCipher()
    val repository: SessionRepository = SessionRepository(database, cipher)
    val settingsRepository: SettingsRepository = SettingsRepository(appContext)
    val registry: ProtocolRegistry = ProtocolRegistry.Production
    val exporter: DocumentExporter = DocumentExporter(appContext)
    val audioEngine: ResusAudioEngine = ResusAudioEngine(appContext)
    val monotonicClock: MonotonicClock = AndroidMonotonicClock()
    val wallClock: WallClock = AndroidWallClock()
    val bootCounter: BootCounter = AndroidBootCounter(appContext)
    val coordinator: SessionCoordinator = SessionCoordinator(this)

    companion object {
        @Volatile private var instance: ResusRuntime? = null

        fun get(context: Context): ResusRuntime {
            val existing = instance
            if (existing != null) return existing
            return synchronized(this) {
                instance ?: ResusRuntime(context.applicationContext).also { instance = it }
            }
        }
    }
}

