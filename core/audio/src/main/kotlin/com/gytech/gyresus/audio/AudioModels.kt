package com.gytech.gyresus.audio

enum class OutputRoute {
    SPEAKER,
    WIRED_HEADSET,
    WIRED_HEADPHONES,
    BLUETOOTH_A2DP,
    BLUETOOTH_SCO,
    BLE_HEADSET,
    BLE_SPEAKER,
    USB_HEADSET,
    USB_DEVICE,
    HEARING_AID,
    UNKNOWN,
}

enum class AudioFocusState {
    NONE,
    GAINED,
    DUCKED,
    LOST,
    LOST_TRANSIENT,
    DENIED,
}

enum class AudioInterruptionReason {
    FOCUS_LOST,
    FOCUS_LOST_TRANSIENT,
    BECAME_NOISY,
    OUTPUT_CHANGED,
    AUDIO_FOCUS_DENIED,
    WAKE_LOCK_EXPIRED,
    SERVICE_STOPPED,
}

enum class AudioNotice {
    VOICE_ASSET_MISSING,
    VOICE_PLAYBACK_FAILED,
}

data class AudioStatus(
    val outputRoute: OutputRoute = OutputRoute.UNKNOWN,
    val mediaVolumeLevel: Int = 0,
    val mediaVolumeMax: Int = 0,
    val mediaVolumeMuted: Boolean = false,
    val focusState: AudioFocusState = AudioFocusState.NONE,
    val interruption: AudioInterruptionReason? = null,
    val notice: AudioNotice? = null,
)

data class AudioVolumes(
    val metronome: Float = 0.75f,
    val voice: Float = 1.0f,
    val alert: Float = 0.9f,
    val speechSpeed: Float = 1.0f,
    val voiceRepetition: Int = 1,
    val voiceLanguageTag: String = "en",
    val hapticBeat: Boolean = true,
)

