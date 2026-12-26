package com.gytech.gyresus

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gytech.gyresus.audio.RecoveryCandidate
import com.gytech.gyresus.audio.ResusRuntime
import com.gytech.gyresus.audio.SessionUiState
import com.gytech.gyresus.audio.VoiceResources
import com.gytech.gyresus.data.AppSettings
import com.gytech.gyresus.data.CipherKeyStatus
import com.gytech.gyresus.data.DatabaseCheckResult
import com.gytech.gyresus.data.KeystorePayloadCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val runtime: ResusRuntime = ResusRuntime.get(application)
    val uiState: StateFlow<SessionUiState?> = runtime.coordinator.uiState
    val recovery: StateFlow<RecoveryCandidate?> = runtime.coordinator.recovery
    val storageError: StateFlow<String?> = runtime.coordinator.storageError

    val settings: StateFlow<AppSettings?> = runtime.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _trainingArmed = MutableStateFlow(false)
    val trainingArmed: StateFlow<Boolean> = _trainingArmed.asStateFlow()

    private val _keyStatus = MutableStateFlow<CipherKeyStatus?>(null)
    val keyStatus: StateFlow<CipherKeyStatus?> = _keyStatus.asStateFlow()

    private val _databaseCheck = MutableStateFlow<DatabaseCheckResult?>(null)
    val databaseCheck: StateFlow<DatabaseCheckResult?> = _databaseCheck.asStateFlow()

    private val _startupPromptPlayed = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            runtime.coordinator.refreshRecoveryCandidate()
        }
        refreshKeyStatus()
        runDatabaseIntegrityCheck()
    }

    /** UI/audio language are deliberately handled separately from this transient training arming. */
    fun armTrainingMode() {
        _trainingArmed.value = true
        runtime.audioEngine.playVoicePreview("training_intro")
    }

    fun exitTrainingMode() {
        _trainingArmed.value = false
    }

    fun playStartupPromptOnceIfEnabled(settings: AppSettings) {
        if (_startupPromptPlayed.value || !settings.startupAudio) return
        _startupPromptPlayed.value = true
        runtime.audioEngine.applySettings(settings)
        runtime.audioEngine.playVoicePreview("startup_safety")
    }

    fun playStartupPromptNow() {
        runtime.audioEngine.playVoicePreview("startup_safety")
    }

    fun dismissStorageError() = runtime.coordinator.clearStorageError()

    fun refreshKeyStatus() {
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                (runtime.cipher as? KeystorePayloadCipher)?.ensureKey()
                    ?: CipherKeyStatus(ready = false, description = "Unsupported cipher implementation")
            }
            _keyStatus.value = status
        }
    }

    fun runDatabaseIntegrityCheck() {
        _databaseCheck.value = null
        viewModelScope.launch {
            _databaseCheck.value = runtime.repository.runDatabaseIntegrityCheck()
        }
    }

    fun voicePackAvailable(tag: String): Boolean =
        VoiceResources.cues.all { VoiceResources.rawId(tag, it) != null }
}

