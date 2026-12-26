package com.gytech.gyresus.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.gytech.gyresus.data.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.CopyOnWriteArrayList

/**
 * All audible/haptic output used by sessions, previews and the lock-screen test.
 * Owned by the application-scoped runtime, never by an Activity.
 */
class ResusAudioEngine(private val context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val soundPool: SoundPool
    private val tickSoundId: Int
    private val alertSoundId: Int
    private val confirmSoundId: Int

    private val _status = MutableStateFlow(AudioStatus())
    val status: StateFlow<AudioStatus> = _status.asStateFlow()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        handleFocusChange(change)
    }
    private val focusRequest: AudioFocusRequest =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setWillPauseWhenDucked(false)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(focusListener, mainHandler)
            .build()

    @Volatile private var volumes = AudioVolumes()
    @Volatile private var sessionAudioActive = false
    @Volatile private var focusHeld = false
    @Volatile private var ducked = false
    @Volatile private var currentRoute: OutputRoute = OutputRoute.UNKNOWN
    @Volatile private var activeRouteBaseline: OutputRoute? = null
    @Volatile private var deviceCallbackRegistered = false
    @Volatile private var noisyReceiverRegistered = false
    @Volatile private var voiceSpeaking = false
    @Volatile var onInterruption: ((AudioInterruptionReason) -> Unit)? = null

    private var voicePlayer: MediaPlayer? = null
    private val voiceQueue = ArrayDeque<String>()
    private val activePlayers = CopyOnWriteArrayList<MediaPlayer>()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = checkRouteChange()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = checkRouteChange()
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                interrupt(AudioInterruptionReason.BECAME_NOISY)
            }
        }
    }

    init {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attributes).build()
        tickSoundId = soundPool.load(appContext, R.raw.tick, 1)
        alertSoundId = soundPool.load(appContext, R.raw.alert, 1)
        confirmSoundId = soundPool.load(appContext, R.raw.confirm, 1)
        refreshOutputStatus()
    }

    fun applySettings(settings: AppSettings) {
        volumes = AudioVolumes(
            metronome = settings.metronomeVolume,
            voice = settings.voiceVolume,
            alert = settings.alertVolume,
            speechSpeed = settings.speechSpeed,
            voiceRepetition = settings.voiceRepetition,
            voiceLanguageTag = settings.voiceLanguage.tag,
            hapticBeat = settings.hapticBeat,
        )
    }

    /** Requests focus and begins route monitoring. Must be called while app/service is allowed to play. */
    fun startSessionAudio(): Boolean {
        stopVoiceOnMain()
        refreshOutputStatus()
        currentRoute = detectRoute()
        activeRouteBaseline = currentRoute
        sessionAudioActive = true
        registerRouteMonitoring()
        val result = audioManager.requestAudioFocus(focusRequest)
        val granted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        focusHeld = granted
        ducked = false
        updateFocusState(
            when {
                granted -> AudioFocusState.GAINED
                result == AudioManager.AUDIOFOCUS_REQUEST_FAILED -> AudioFocusState.DENIED
                else -> AudioFocusState.LOST
            },
        )
        if (!granted) {
            sessionAudioActive = false
            unregisterRouteMonitoring()
            updateStatus { it.copy(interruption = AudioInterruptionReason.AUDIO_FOCUS_DENIED) }
        } else {
            updateStatus { it.copy(interruption = null) }
        }
        return granted
    }

    fun stopSessionAudio() {
        sessionAudioActive = false
        unregisterRouteMonitoring()
        stopVoiceOnMain()
        abandonFocus()
        ducked = false
        activeRouteBaseline = null
        updateStatus { it.copy(focusState = AudioFocusState.NONE) }
    }

    /** Stops only voice playback (used by unit-like callers and during interruption). */
    fun stopVoice() {
        stopVoiceOnMain()
    }

    fun playVoiceSequence(cues: List<String>, repetition: Int = volumes.voiceRepetition) {
        if (cues.isEmpty()) return
        val snapshotCues = cues.toList()
        val repeats = repetition.coerceIn(1, 2)
        mainHandler.post {
            if (volumes.voice <= 0f) return@post
            releaseVoicePlayer()
            voiceQueue.clear()
            for (cue in snapshotCues) {
                repeat(repeats) { voiceQueue.addLast(cue) }
            }
            updateStatus { it.copy(notice = null) }
            playNextVoiceOnMain()
        }
    }

    fun playVoice(cue: String, repetition: Int = volumes.voiceRepetition) {
        playVoiceSequence(listOf(cue), repetition)
    }

    fun playVoicePreview(cue: String) {
        playVoiceSequence(listOf(cue), repetition = 1)
    }

    fun isVoiceActive(): Boolean = voiceSpeaking

    fun playTick() {
        val volume = (if (ducked) volumes.metronome * DUCK_FACTOR else volumes.metronome).coerceIn(0f, 1f)
        if (volume > 0f) {
            soundPool.play(tickSoundId, volume, volume, 2, 0, 1f)
        }
        if (volumes.hapticBeat) vibrateBeat()
    }

    fun playAlert() {
        val volume = (if (ducked) volumes.alert * DUCK_FACTOR else volumes.alert).coerceIn(0f, 1f)
        if (volume > 0f) soundPool.play(alertSoundId, volume, volume, 3, 0, 1f)
    }

    fun playConfirm() {
        val volume = (if (ducked) volumes.alert * DUCK_FACTOR else volumes.alert).coerceIn(0f, 1f)
        if (volume > 0f) soundPool.play(confirmSoundId, volume, volume, 1, 0, 1f)
    }

    fun refreshOutputStatus() {
        val route = detectRoute()
        if (sessionAudioActive && activeRouteBaseline != null) {
            if (route != currentRoute) {
                currentRoute = route
                updateStatus { it.copy(outputRoute = route) }
                if (route != activeRouteBaseline) {
                    interrupt(AudioInterruptionReason.OUTPUT_CHANGED, route)
                }
            }
        } else {
            currentRoute = route
            updateStatus { it.copy(outputRoute = route) }
        }
        val level = try { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) } catch (_: Exception) { 0 }
        val max = try { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) } catch (_: Exception) { 0 }
        val mutedByFlag = try { audioManager.isStreamMute(AudioManager.STREAM_MUSIC) } catch (_: Exception) { false }
        updateStatus {
            it.copy(
                mediaVolumeLevel = level,
                mediaVolumeMax = max,
                mediaVolumeMuted = level == 0 || mutedByFlag,
            )
        }
    }

    private fun checkRouteChange() {
        if (!sessionAudioActive) return
        val newRoute = detectRoute()
        if (newRoute != currentRoute) {
            currentRoute = newRoute
            updateStatus { it.copy(outputRoute = newRoute) }
            if (newRoute != activeRouteBaseline) {
                interrupt(AudioInterruptionReason.OUTPUT_CHANGED, newRoute)
            }
        }
    }

    private fun interrupt(reason: AudioInterruptionReason, route: OutputRoute? = null) {
        if (!sessionAudioActive) return
        sessionAudioActive = false
        unregisterRouteMonitoring()
        stopVoiceOnMain()
        abandonFocus()
        updateStatus {
            it.copy(
                focusState = when (reason) {
                    AudioInterruptionReason.FOCUS_LOST -> AudioFocusState.LOST
                    AudioInterruptionReason.FOCUS_LOST_TRANSIENT -> AudioFocusState.LOST_TRANSIENT
                    else -> it.focusState
                },
                interruption = reason,
                outputRoute = route ?: it.outputRoute,
            )
        }
        onInterruption?.invoke(reason)
    }

    private fun handleFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                focusHeld = true
                ducked = false
                updateFocusState(AudioFocusState.GAINED)
                // Deliberately does NOT resume audio. The coordinator requires a user action and
                // announces the current state rather than replaying missed prompts.
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                ducked = true
                updateFocusState(AudioFocusState.DUCKED)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                ducked = false
                focusHeld = false
                updateFocusState(AudioFocusState.LOST_TRANSIENT)
                interrupt(AudioInterruptionReason.FOCUS_LOST_TRANSIENT)
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                ducked = false
                focusHeld = false
                updateFocusState(AudioFocusState.LOST)
                interrupt(AudioInterruptionReason.FOCUS_LOST)
            }
        }
    }

    private fun abandonFocus() {
        if (focusHeld) {
            try {
                audioManager.abandonAudioFocusRequest(focusRequest)
            } catch (_: Exception) {
                // Best effort; focus is also released by the system when the process ends.
            }
        }
        focusHeld = false
    }

    private fun registerRouteMonitoring() {
        if (!deviceCallbackRegistered) {
            audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
            deviceCallbackRegistered = true
        }
        if (!noisyReceiverRegistered) {
            try {
                ContextCompat.registerReceiver(
                    appContext,
                    noisyReceiver,
                    IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                noisyReceiverRegistered = true
            } catch (_: Exception) {
                // Route callback still warns about device changes on supported devices.
            }
        }
    }

    private fun unregisterRouteMonitoring() {
        if (deviceCallbackRegistered) {
            try { audioManager.unregisterAudioDeviceCallback(deviceCallback) } catch (_: Exception) { }
            deviceCallbackRegistered = false
        }
        if (noisyReceiverRegistered) {
            try { appContext.unregisterReceiver(noisyReceiver) } catch (_: Exception) { }
            noisyReceiverRegistered = false
        }
    }

    private fun detectRoute(): OutputRoute {
        return try {
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
            val priority = listOf(
                AudioDeviceInfo.TYPE_BLE_HEADSET to OutputRoute.BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER to OutputRoute.BLE_SPEAKER,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to OutputRoute.BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO to OutputRoute.BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_USB_HEADSET to OutputRoute.USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE to OutputRoute.USB_DEVICE,
                AudioDeviceInfo.TYPE_WIRED_HEADSET to OutputRoute.WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES to OutputRoute.WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_HEARING_AID to OutputRoute.HEARING_AID,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER to OutputRoute.SPEAKER,
            )
            priority.firstOrNull { (type, _) -> devices.any { it.type == type } }?.second ?: OutputRoute.UNKNOWN
        } catch (_: Exception) {
            OutputRoute.UNKNOWN
        }
    }

    private fun updateFocusState(state: AudioFocusState) {
        updateStatus { it.copy(focusState = state) }
    }

    private fun updateStatus(block: (AudioStatus) -> AudioStatus) {
        _status.update(block)
    }

    private fun stopVoiceOnMain() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            releaseVoicePlayer()
            voiceQueue.clear()
        } else {
            mainHandler.post {
                releaseVoicePlayer()
                voiceQueue.clear()
            }
        }
    }

    private fun releaseVoicePlayer() {
        voiceSpeaking = false
        val player = voicePlayer
        voicePlayer = null
        activePlayers.remove(player)
        try {
            player?.setOnCompletionListener(null)
            player?.setOnErrorListener(null)
            player?.stop()
        } catch (_: Exception) { }
        try { player?.release() } catch (_: Exception) { }
    }

    private fun playNextVoiceOnMain() {
        if (voiceQueue.isEmpty()) {
            voiceSpeaking = false
            return
        }
        val cue = voiceQueue.removeFirst()
        val rawId = VoiceResources.rawId(volumes.voiceLanguageTag, cue)
        if (rawId == null) {
            voiceQueue.clear()
            voiceSpeaking = false
            updateStatus { it.copy(notice = AudioNotice.VOICE_ASSET_MISSING) }
            playAlert()
            return
        }
        val player = try {
            MediaPlayer.create(appContext, rawId)
        } catch (_: Exception) {
            null
        }
        if (player == null) {
            voiceQueue.clear()
            voiceSpeaking = false
            updateStatus { it.copy(notice = AudioNotice.VOICE_PLAYBACK_FAILED) }
            playAlert()
            return
        }
        voicePlayer = player
        activePlayers += player
        voiceSpeaking = true
        val gain = (if (ducked) volumes.voice * DUCK_FACTOR else volumes.voice).coerceIn(0f, 1f)
        player.setVolume(gain, gain)
        player.setOnCompletionListener {
            activePlayers.remove(player)
            if (voicePlayer === player) {
                voicePlayer = null
                voiceSpeaking = false
                try { player.release() } catch (_: Exception) { }
                playNextVoiceOnMain()
            }
        }
        player.setOnErrorListener { _, _, _ ->
            activePlayers.remove(player)
            if (voicePlayer === player) {
                voicePlayer = null
                voiceSpeaking = false
                voiceQueue.clear()
                try { player.release() } catch (_: Exception) { }
                updateStatus { it.copy(notice = AudioNotice.VOICE_PLAYBACK_FAILED) }
                playAlert()
            }
            true
        }
        try {
            player.start()
            try {
                val params = PlaybackParams().setSpeed(volumes.speechSpeed.coerceIn(0.8f, 1.2f)).setPitch(1.0f)
                player.playbackParams = params
            } catch (_: Exception) {
                // Some vendor codecs reject rate changes. Playback continues at normal speed.
            }
        } catch (_: Exception) {
            activePlayers.remove(player)
            voicePlayer = null
            voiceSpeaking = false
            voiceQueue.clear()
            try { player.release() } catch (_: Exception) { }
            updateStatus { it.copy(notice = AudioNotice.VOICE_PLAYBACK_FAILED) }
            playAlert()
        }
    }

    private fun vibrateBeat() {
        try {
            val effect = VibrationEffect.createOneShot(32L, 150)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(VibratorManager::class.java)
                manager?.defaultVibrator?.takeIf { it.hasVibrator() }?.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                val vibrator = appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.takeIf { it.hasVibrator() }?.vibrate(effect)
            }
        } catch (_: Exception) {
            // Haptics are optional; a device without a vibrator must not affect audio.
        }
    }

    private fun MediaPlayer.releaseQuietly() {
        try { release() } catch (_: Exception) { }
    }

    companion object {
        private const val DUCK_FACTOR = 0.35f
    }
}
