package com.gytech.gyresus.audio

import android.content.Context
import android.util.Log
import com.gytech.gyresus.data.ActiveSessionExistsException
import com.gytech.gyresus.data.AppSettings
import com.gytech.gyresus.data.EventValidationException
import com.gytech.gyresus.data.SessionAlreadyCompletedException
import com.gytech.gyresus.data.SessionNotFoundException
import com.gytech.gyresus.data.SessionRecord
import com.gytech.gyresus.data.StorageException
import com.gytech.gyresus.protocol.CorrectionDraft
import com.gytech.gyresus.protocol.EngineSnapshot
import com.gytech.gyresus.protocol.EngineTickResult
import com.gytech.gyresus.protocol.EventDraft
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.ProtocolAction
import com.gytech.gyresus.protocol.ProtocolDefinition
import com.gytech.gyresus.protocol.ProtocolIntendedUse
import com.gytech.gyresus.protocol.ProtocolSessionEngine
import com.gytech.gyresus.protocol.ProtocolStateKind
import com.gytech.gyresus.protocol.RecordedEvent
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.protocol.SessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class GuidanceStatus {
    STOPPED,
    PLAYING,
    PAUSED_BY_USER,
    INTERRUPTED,
    DOCUMENTATION_ONLY,
}

data class SessionUiState(
    val session: SessionRecord,
    val definition: ProtocolDefinition,
    val snapshot: EngineSnapshot,
    val elapsedMs: Long,
    val stateElapsedMs: Long,
    val stateRemainingMs: Long?,
    val guidanceStatus: GuidanceStatus,
    val interruption: AudioInterruptionReason? = null,
    val beatTick: Long = 0L,
    val recoveredThisRun: Boolean = false,
) {
    val guidancePlaying: Boolean get() = guidanceStatus == GuidanceStatus.PLAYING
    val canResumeGuidance: Boolean
        get() = guidanceStatus == GuidanceStatus.PAUSED_BY_USER || guidanceStatus == GuidanceStatus.INTERRUPTED
    val isTraining: Boolean get() = session.kind == SessionKind.TRAINING
}

data class RecoveryCandidate(
    val session: SessionRecord,
    val estimatedAfterReboot: Boolean,
    val elapsedMs: Long,
)

/**
 * Application-scoped guidance coordinator. Owns the protocol engine snapshot, timing ticker,
 * metronome job and wake lock. All persistence errors are reported to a flow without cancelling
 * the audio jobs.
 */
class SessionCoordinator(private val runtime: ResusRuntime) {
    private val context: Context = runtime.appContext
    private val repository = runtime.repository
    private val audio = runtime.audioEngine
    private val registry = runtime.registry
    private val clock = runtime.monotonicClock
    private val wall = runtime.wallClock
    private val boot = runtime.bootCounter
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val engineMutex = Mutex()
    private val wakeLock = SessionWakeLock(context)

    private val _uiState = MutableStateFlow<SessionUiState?>(null)
    val uiState: StateFlow<SessionUiState?> = _uiState.asStateFlow()

    private val _recovery = MutableStateFlow<RecoveryCandidate?>(null)
    val recovery: StateFlow<RecoveryCandidate?> = _recovery.asStateFlow()

    private val _storageError = MutableStateFlow<String?>(null)
    val storageError: StateFlow<String?> = _storageError.asStateFlow()

    @Volatile private var currentSettings: AppSettings = AppSettings()
    @Volatile private var engine: ProtocolSessionEngine? = null
    @Volatile private var activeSessionId: String? = null
    @Volatile private var guidanceStatus: GuidanceStatus = GuidanceStatus.STOPPED
    @Volatile private var interruption: AudioInterruptionReason? = null
    @Volatile private var recoveredThisRun: Boolean = false
    private var tickerJob: Job? = null
    private var beatJob: Job? = null
    private var tickerGeneration: Long = 0L
    private var nextTrainingLabelAtElapsedMs: Long = Long.MAX_VALUE

    init {
        scope.launch {
            runtime.settingsRepository.settings
                .catch { error -> reportStorageError(error) }
                .collect { settings ->
                    currentSettings = settings
                    audio.applySettings(settings)
                }
        }
        audio.onInterruption = { reason ->
            scope.launch { handleAudioInterruption(reason) }
        }
    }

    fun reportStorageError(error: Throwable) {
        val message = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        Log.e("GYResus", "Storage operation failed: $message", error)
        _storageError.value = message
    }

    fun clearStorageError() {
        _storageError.value = null
    }

    /** Cold-launch / Home refresh. Never emits audio or starts a service by itself. */
    suspend fun refreshRecoveryCandidate() {
        if (activeSessionId != null || _uiState.value != null) return
        try {
            val session = repository.getActiveSession()
            if (session == null) {
                _recovery.value = null
                return
            }
            val definition = registry.definition(session.protocolId, session.protocolVersion)
            if (definition == null) {
                reportStorageError(StorageException("Active session protocol is not in this build: ${session.protocolId}@${session.protocolVersion}"))
                return
            }
            val nowMono = clock.elapsedRealtimeMs()
            val outcome = ProtocolSessionEngine.recover(session.snapshot, nowMono, wall.nowEpochMs(), boot.currentBootCount())
            val recoveredEngine = ProtocolSessionEngine(outcome.snapshot, definition)
            val tick = recoveredEngine.tick(nowMono)
            val recoveredSession = session.copy(snapshot = tick.snapshot)
            _recovery.value = RecoveryCandidate(
                session = recoveredSession,
                estimatedAfterReboot = outcome.estimatedAfterReboot,
                elapsedMs = recoveredEngine.currentElapsedMs(nowMono),
            )
        } catch (error: StorageException) {
            reportStorageError(error)
        } catch (error: Exception) {
            reportStorageError(StorageException("Unable to check for an unfinished session", error))
        }
    }

    /**
     * Creates a session row. Governance checks here complement (and do not replace) the repository
     * and protocol registry gates.
     */
    suspend fun createSession(
        kind: SessionKind,
        mode: SessionMode,
        category: PatientCategory,
        definition: ProtocolDefinition,
    ): Result<SessionRecord> {
        val governanceError: String? = when {
            kind == SessionKind.TRAINING && (
                mode != SessionMode.TRAINING ||
                    definition.intendedUse != ProtocolIntendedUse.TRAINING_ONLY ||
                    !registry.isUsableForTraining(definition) ||
                    registry.trainingProtocol(category)?.let { it.id == definition.id && it.version == definition.version } != true
                ) -> "Training Mode requires a registered, valid, training-only protocol for the selected category"
            kind == SessionKind.REAL && mode == SessionMode.TRAINING -> "Training mode cannot create a real-session record"
            kind == SessionKind.REAL && definition.intendedUse == ProtocolIntendedUse.TRAINING_ONLY ->
                "Real-world guidance is locked: training-only protocols can never run as a real session"
            kind == SessionKind.REAL && definition.intendedUse == ProtocolIntendedUse.DOCUMENTATION_ONLY &&
                mode != SessionMode.PROFESSIONAL -> "Documentation-only mode is available only in Professional preference"
            kind == SessionKind.REAL && definition.intendedUse == ProtocolIntendedUse.REAL_GUIDANCE_CANDIDATE &&
                !registry.realGuidanceDecision(category).allowed -> "No clinically approved, digest-matched protocol is present in this build"
            else -> null
        }
        if (governanceError != null) return Result.failure(IllegalStateException(governanceError))
        return try {
            val nowMono = clock.elapsedRealtimeMs()
            val record = repository.createSession(
                kind = kind,
                mode = mode,
                category = category,
                definition = definition,
                nowMonotonicMs = nowMono,
                nowWallMs = wall.nowEpochMs(),
                bootCount = boot.currentBootCount(),
            )
            _recovery.value = null
            Result.success(record)
        } catch (error: ActiveSessionExistsException) {
            Result.failure(error)
        } catch (error: StorageException) {
            reportStorageError(error)
            Result.failure(error)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /** Must be called from a user-initiated foreground action. */
    fun startGuidance(sessionId: String, recovery: Boolean = false): Result<Unit> {
        return try {
            ResusForegroundService.startSession(context, sessionId, recovery)
            Result.success(Unit)
        } catch (error: Exception) {
            reportStorageError(StorageException("Unable to start the foreground audio service", error))
            Result.failure(error)
        }
    }

    fun onServiceStarted(sessionId: String, recovery: Boolean) {
        scope.launch {
            engineMutex.withLock {
                if (activeSessionId == sessionId && guidanceStatus != GuidanceStatus.STOPPED) return@withLock
                if (activeSessionId != null) {
                    ResusForegroundService.stop(context)
                    return@withLock
                }
                val session = try { repository.getSession(sessionId) } catch (error: StorageException) {
                    reportStorageError(error)
                    ResusForegroundService.stop(context)
                    return@withLock
                }
                if (session == null || session.status != SessionStatus.ACTIVE) {
                    ResusForegroundService.stop(context)
                    return@withLock
                }
                val definition = registry.definition(session.protocolId, session.protocolVersion)
                if (definition == null || !registry.isUsableForTraining(definition)) {
                    reportStorageError(StorageException("Session protocol is not available in this build"))
                    ResusForegroundService.stop(context)
                    return@withLock
                }
                val nowMono = clock.elapsedRealtimeMs()
                val nowWall = wall.nowEpochMs()
                val outcome = ProtocolSessionEngine.recover(session.snapshot, nowMono, nowWall, boot.currentBootCount())
                val newEngine = ProtocolSessionEngine(outcome.snapshot, definition)
                val tick = newEngine.tick(nowMono)
                if (tick.dirty) {
                    try { repository.saveEngineCheckpoint(tick.snapshot, nowWall) } catch (error: StorageException) { reportStorageError(error) }
                }
                engine = newEngine
                activeSessionId = sessionId
                recoveredThisRun = recovery || outcome.estimatedAfterReboot
                _recovery.value = null
                tickerGeneration++
                tickerJob?.cancel()
                beatJob?.cancel()
                val documentOnly = definition.intendedUse == ProtocolIntendedUse.DOCUMENTATION_ONLY
                when {
                    documentOnly -> {
                        guidanceStatus = GuidanceStatus.DOCUMENTATION_ONLY
                        interruption = null
                        audio.playVoiceSequence(listOf(newEngine.currentState.promptKey), repetition = 1)
                    }
                    else -> {
                        val granted = audio.startSessionAudio()
                        if (granted) {
                            guidanceStatus = GuidanceStatus.PLAYING
                            interruption = null
                            if (!wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)) {
                                audio.stopSessionAudio()
                                guidanceStatus = GuidanceStatus.INTERRUPTED
                                interruption = AudioInterruptionReason.WAKE_LOCK_EXPIRED
                            }
                        } else {
                            guidanceStatus = GuidanceStatus.INTERRUPTED
                            interruption = AudioInterruptionReason.AUDIO_FOCUS_DENIED
                            wakeLock.release()
                        }
                    }
                }
                val sessionSnapshot = newEngine.snapshot
                val baseSession = session.copy(snapshot = sessionSnapshot, status = SessionStatus.ACTIVE)
                val guidanceAllowed = definition.intendedUse != ProtocolIntendedUse.DOCUMENTATION_ONLY
                _uiState.value = SessionUiState(
                    session = baseSession,
                    definition = definition,
                    snapshot = sessionSnapshot,
                    elapsedMs = newEngine.currentElapsedMs(nowMono),
                    stateElapsedMs = newEngine.stateElapsedMs(nowMono),
                    stateRemainingMs = newEngine.stateRemainingMs(nowMono),
                    guidanceStatus = guidanceStatus,
                    interruption = interruption,
                    recoveredThisRun = recoveredThisRun,
                )
                startTickerJob(sessionId, definition, tickerGeneration)
                if (guidanceAllowed && guidanceStatus == GuidanceStatus.PLAYING) {
                    nextTrainingLabelAtElapsedMs = newEngine.currentElapsedMs(nowMono) + TRAINING_LABEL_INTERVAL_MS
                    val prompt = newEngine.currentState.promptKey
                    val cues = when {
                        recoveredThisRun -> listOf("recovered_announcement", prompt)
                        definition.intendedUse == ProtocolIntendedUse.TRAINING_ONLY -> listOf("training_intro", prompt)
                        else -> listOf(prompt)
                    }
                    audio.playVoiceSequence(cues, repetition = 1)
                    startBeatLoopIfNeededLocked()
                } else if (guidanceAllowed && guidanceStatus == GuidanceStatus.INTERRUPTED) {
                    // Timing continues. No stale prompts. UI offers Resume audio.
                }
            }
        }
    }

    private fun startTickerJob(sessionId: String, definition: ProtocolDefinition, generation: Long) {
        var lastCheckpointMono = clock.elapsedRealtimeMs()
        var lastAudioStatusRefreshMono = 0L
        tickerJob = scope.launch {
            while (isActive && generation == tickerGeneration && activeSessionId == sessionId) {
                val nowMono = clock.elapsedRealtimeMs()
                val nowWall = wall.nowEpochMs()
                if (nowMono - lastAudioStatusRefreshMono >= AUDIO_STATUS_REFRESH_MS) {
                    lastAudioStatusRefreshMono = nowMono
                    audio.refreshOutputStatus()
                }
                var wakeLockExpired = false
                var dueTrainingLabel = false
                engineMutex.withLock {
                    val currentEngine = engine ?: return@withLock
                    val tick = currentEngine.tick(nowMono)
                    if (tick.dirty) {
                        try { repository.saveEngineCheckpoint(tick.snapshot, nowWall) } catch (error: StorageException) { reportStorageError(error) }
                        if (guidanceStatus == GuidanceStatus.PLAYING) {
                            beatJob?.cancel()
                            if (currentEngine.currentState.kind == ProtocolStateKind.COMPRESSIONS) startBeatLoopLocked()
                            val cue = tick.cues.lastOrNull()
                            if (cue != null) audio.playVoice(cue, currentSettings.voiceRepetition)
                        }
                        if (definition.intendedUse == ProtocolIntendedUse.TRAINING_ONLY) {
                            nextTrainingLabelAtElapsedMs = currentEngine.currentElapsedMs(nowMono) + TRAINING_LABEL_INTERVAL_MS
                        }
                    }
                    if (nowMono - lastCheckpointMono >= CHECKPOINT_INTERVAL_MS) {
                        lastCheckpointMono = nowMono
                        val checkpoint = currentEngine.checkpoint(nowMono, nowWall)
                        try { repository.saveEngineCheckpoint(checkpoint, nowWall) } catch (error: StorageException) { reportStorageError(error) }
                    }
                    publishUiStateLocked(currentEngine, nowMono)
                    if (guidanceStatus == GuidanceStatus.PLAYING && !wakeLock.isHeld) wakeLockExpired = true
                    if (definition.intendedUse == ProtocolIntendedUse.TRAINING_ONLY &&
                        guidanceStatus == GuidanceStatus.PLAYING &&
                        currentEngine.snapshot.kind == SessionKind.TRAINING &&
                        currentEngine.currentElapsedMs(nowMono) >= nextTrainingLabelAtElapsedMs
                    ) {
                        dueTrainingLabel = true
                    }
                }
                if (wakeLockExpired) {
                    handleAudioInterruption(AudioInterruptionReason.WAKE_LOCK_EXPIRED)
                } else if (dueTrainingLabel && !audio.isVoiceActive()) {
                    engineMutex.withLock {
                        val currentEngine = engine ?: return@withLock
                        if (guidanceStatus == GuidanceStatus.PLAYING && !audio.isVoiceActive() &&
                            currentEngine.currentElapsedMs(nowMono) >= nextTrainingLabelAtElapsedMs
                        ) {
                            audio.playVoice("training_periodic", repetition = 1)
                            nextTrainingLabelAtElapsedMs = currentEngine.currentElapsedMs(nowMono) + TRAINING_LABEL_INTERVAL_MS
                        }
                    }
                }
                delay(TICK_INTERVAL_MS)
            }
        }
    }

    private fun startBeatLoopIfNeededLocked() {
        val state = engine?.currentState ?: return
        if (state.kind != ProtocolStateKind.COMPRESSIONS || state.metronomeBpm == null) return
        if (guidanceStatus != GuidanceStatus.PLAYING) return
        startBeatLoopLocked()
    }

    private fun startBeatLoopLocked() {
        beatJob?.cancel()
        val currentEngine = engine ?: return
        val state = currentEngine.currentState
        val bpm = state.metronomeBpm ?: return
        val maxBeats = state.compressionsInRound ?: Int.MAX_VALUE
        val generation = tickerGeneration
        val stateId = state.id
        beatJob = scope.launch {
            val scheduler = MetronomeScheduler(bpm, anchorMs = clock.elapsedRealtimeMs())
            while (isActive && generation == tickerGeneration && guidanceStatus == GuidanceStatus.PLAYING) {
                val latestEngine = engine ?: break
                if (latestEngine.currentState.id != stateId) break
                val now = clock.elapsedRealtimeMs()
                val due = scheduler.poll(now)
                for (beat in due) {
                    if (beat.index >= maxBeats) break
                    if (guidanceStatus != GuidanceStatus.PLAYING) break
                    audio.playTick()
                    _uiState.update { current ->
                        current?.takeIf { it.session.id == activeSessionId }?.copy(beatTick = current.beatTick + 1)
                    }
                }
                if (scheduler.nextIndex() >= maxBeats) {
                    // Let the timing ticker advance to the next state; never play a 31st beat.
                    delay(20L)
                } else {
                    val waitMs = (scheduler.nextBeatAtMs() - clock.elapsedRealtimeMs()).coerceAtLeast(1L)
                    delay(waitMs)
                }
            }
        }
    }

    private fun publishUiStateLocked(currentEngine: ProtocolSessionEngine, nowMono: Long) {
        val id = activeSessionId ?: return
        val previous = _uiState.value ?: return
        if (previous.session.id != id) return
        val snap = currentEngine.snapshot
        _uiState.value = previous.copy(
            session = previous.session.copy(snapshot = snap),
            snapshot = snap,
            elapsedMs = currentEngine.currentElapsedMs(nowMono),
            stateElapsedMs = currentEngine.stateElapsedMs(nowMono),
            stateRemainingMs = currentEngine.stateRemainingMs(nowMono),
            guidanceStatus = guidanceStatus,
            interruption = interruption,
            recoveredThisRun = recoveredThisRun,
        )
    }

    private suspend fun handleAudioInterruption(reason: AudioInterruptionReason) {
        engineMutex.withLock {
            if (activeSessionId == null || guidanceStatus != GuidanceStatus.PLAYING) return@withLock
            guidanceStatus = GuidanceStatus.INTERRUPTED
            interruption = reason
            beatJob?.cancel()
            audio.stopSessionAudio()
            wakeLock.release()
            val currentEngine = engine ?: return@withLock
            try {
                val checkpoint = currentEngine.checkpoint(clock.elapsedRealtimeMs(), wall.nowEpochMs())
                repository.saveEngineCheckpoint(checkpoint, wall.nowEpochMs())
            } catch (error: StorageException) {
                reportStorageError(error)
            }
            publishUiStateLocked(currentEngine, clock.elapsedRealtimeMs())
        }
    }

    fun pauseGuidanceByUser() {
        scope.launch {
            engineMutex.withLock {
                if (guidanceStatus != GuidanceStatus.PLAYING) return@withLock
                guidanceStatus = GuidanceStatus.PAUSED_BY_USER
                interruption = null
                beatJob?.cancel()
                audio.stopSessionAudio()
                wakeLock.release()
                val currentEngine = engine ?: return@withLock
                publishUiStateLocked(currentEngine, clock.elapsedRealtimeMs())
            }
        }
    }

    fun resumeGuidanceByUser() {
        scope.launch {
            engineMutex.withLock {
                if (guidanceStatus != GuidanceStatus.PAUSED_BY_USER && guidanceStatus != GuidanceStatus.INTERRUPTED) {
                    return@withLock
                }
                val currentEngine = engine ?: return@withLock
                val granted = audio.startSessionAudio()
                if (!granted) {
                    guidanceStatus = GuidanceStatus.INTERRUPTED
                    interruption = AudioInterruptionReason.AUDIO_FOCUS_DENIED
                    wakeLock.release()
                    publishUiStateLocked(currentEngine, clock.elapsedRealtimeMs())
                    return@withLock
                }
                if (!wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)) {
                    audio.stopSessionAudio()
                    guidanceStatus = GuidanceStatus.INTERRUPTED
                    interruption = AudioInterruptionReason.WAKE_LOCK_EXPIRED
                    publishUiStateLocked(currentEngine, clock.elapsedRealtimeMs())
                    return@withLock
                }
                guidanceStatus = GuidanceStatus.PLAYING
                interruption = null
                val prompt = currentEngine.currentState.promptKey
                audio.playVoiceSequence(listOf("audio_resumed", prompt), repetition = 1)
                if (currentEngine.snapshot.kind == SessionKind.TRAINING) {
                    nextTrainingLabelAtElapsedMs = currentEngine.currentElapsedMs(clock.elapsedRealtimeMs()) + TRAINING_LABEL_INTERVAL_MS
                }
                beatJob?.cancel()
                startBeatLoopIfNeededLocked()
                publishUiStateLocked(currentEngine, clock.elapsedRealtimeMs())
            }
        }
    }

    suspend fun performProtocolAction(action: ProtocolAction): Boolean {
        return try {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock false
                if (guidanceStatus == GuidanceStatus.STOPPED || guidanceStatus == GuidanceStatus.DOCUMENTATION_ONLY) {
                    return@withLock false
                }
                val nowMono = clock.elapsedRealtimeMs()
                val nowWall = wall.nowEpochMs()
                val result = currentEngine.perform(action, nowMono, nowWall)
                if (!result.accepted) return@withLock false
                try { repository.saveEngineCheckpoint(result.snapshot, nowWall) } catch (error: StorageException) { reportStorageError(error) }
                beatJob?.cancel()
                if (guidanceStatus == GuidanceStatus.PLAYING) {
                    startBeatLoopIfNeededLocked()
                    result.cues.lastOrNull()?.let { audio.playVoice(it, currentSettings.voiceRepetition) }
                    if (currentEngine.snapshot.kind == SessionKind.TRAINING) {
                        nextTrainingLabelAtElapsedMs = currentEngine.currentElapsedMs(nowMono) + TRAINING_LABEL_INTERVAL_MS
                    }
                }
                publishUiStateLocked(currentEngine, nowMono)
                true
            }
        } catch (error: StorageException) {
            reportStorageError(error)
            false
        } catch (error: Exception) {
            false
        }
    }

    suspend fun recordEvent(draft: EventDraft): RecordedEvent {
        return try {
            repository.appendEvent(draft)
        } catch (error: StorageException) {
            reportStorageError(error)
            throw error
        }
    }

    suspend fun recordCorrection(draft: CorrectionDraft): RecordedEvent {
        return try {
            repository.appendCorrection(draft)
        } catch (error: StorageException) {
            reportStorageError(error)
            throw error
        }
    }

    suspend fun endActiveSession(endReason: String, handoverNotes: String): Result<SessionRecord> {
        if (endReason.isBlank()) return Result.failure(IllegalArgumentException("A documented end reason is required"))
        return try {
            engineMutex.withLock {
                val currentEngine = engine ?: return@withLock Result.failure(IllegalStateException("No active session is being guided"))
                val sessionId = activeSessionId ?: return@withLock Result.failure(IllegalStateException("No active session"))
                val nowMono = clock.elapsedRealtimeMs()
                val nowWall = wall.nowEpochMs()
                val elapsed = currentEngine.currentElapsedMs(nowMono)
                val finalSnapshot = currentEngine.snapshot.copy(
                    elapsedAtAnchorMs = elapsed,
                    monotonicAnchorMs = nowMono,
                    wallAnchorMs = nowWall,
                    ended = true,
                    endedAtEpochMs = nowWall,
                    totalElapsedAtEndMs = elapsed,
                )
                val completed = repository.completeSession(
                    sessionId = sessionId,
                    snapshot = finalSnapshot,
                    endReason = endReason,
                    handoverNotes = handoverNotes,
                    nowEpochMs = nowWall,
                )
                stopGuidanceLocked(stopService = true)
                Result.success(completed)
            }
        } catch (error: StorageException) {
            reportStorageError(error)
            Result.failure(error)
        } catch (error: SessionAlreadyCompletedException) {
            Result.failure(error)
        } catch (error: SessionNotFoundException) {
            Result.failure(error)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private suspend fun stopGuidanceLocked(stopService: Boolean) {
        tickerGeneration++
        tickerJob?.cancel()
        tickerJob = null
        beatJob?.cancel()
        beatJob = null
        audio.stopSessionAudio()
        wakeLock.release()
        guidanceStatus = GuidanceStatus.STOPPED
        interruption = null
        activeSessionId = null
        engine = null
        recoveredThisRun = false
        _uiState.value = null
        if (stopService) ResusForegroundService.stop(context)
    }

    /**
     * Called when the service is destroyed. A normal end already cleared state. Otherwise the
     * session remains ACTIVE in Room and is offered for deliberate recovery; stale prompts are not
     * automatically replayed.
     */
    fun onServiceDestroyed() {
        scope.launch {
            var shouldRefresh = false
            engineMutex.withLock {
                if (activeSessionId != null && guidanceStatus != GuidanceStatus.STOPPED) {
                    val currentEngine = engine
                    if (currentEngine != null && !currentEngine.snapshot.ended) {
                        try {
                            val nowMono = clock.elapsedRealtimeMs()
                            val checkpoint = currentEngine.checkpoint(nowMono, wall.nowEpochMs())
                            repository.saveEngineCheckpoint(checkpoint, wall.nowEpochMs())
                        } catch (error: StorageException) {
                            reportStorageError(error)
                        }
                    }
                    tickerGeneration++
                    tickerJob?.cancel()
                    tickerJob = null
                    beatJob?.cancel()
                    beatJob = null
                    audio.stopSessionAudio()
                    wakeLock.release()
                    activeSessionId = null
                    engine = null
                    guidanceStatus = GuidanceStatus.STOPPED
                    interruption = null
                    _uiState.value = null
                    shouldRefresh = true
                }
            }
            if (shouldRefresh) refreshRecoveryCandidate()
        }
    }

    /**
     * For tests/manual QA only: cancels in-memory jobs without touching persisted records.
     */
    fun shutdownForTests() {
        scope.cancel()
        wakeLock.release()
        audio.stopSessionAudio()
    }

    companion object {
        const val TICK_INTERVAL_MS = 100L
        const val CHECKPOINT_INTERVAL_MS = 5_000L
        const val AUDIO_STATUS_REFRESH_MS = 1_000L
        const val TRAINING_LABEL_INTERVAL_MS = 45_000L
        const val WAKE_LOCK_TIMEOUT_MS = 4L * 60L * 60L * 1000L
    }
}
