package com.gytech.gyresus.protocol

/**
 * Deterministic, persisted protocol runner. The engine never touches Android, audio or storage;
 * callers persist [EngineSnapshot] and turn cues into audio.
 *
 * Elapsed time is cumulative active session time. The recorder session clock is never paused:
 * pausing audio or a CPR step must not stop the clinical timeline.
 */
class ProtocolSessionEngine(
    initialSnapshot: EngineSnapshot,
    private val definition: ProtocolDefinition,
) {
    var snapshot: EngineSnapshot = initialSnapshot
        private set

    val currentState: ProtocolState
        get() = definition.state(snapshot.protocolStateId)
            ?: error("Protocol state '${snapshot.protocolStateId}' is not in ${definition.id}@${definition.version}")

    fun currentElapsedMs(nowMonotonicMs: Long): Long {
        if (snapshot.ended) return snapshot.totalElapsedAtEndMs ?: snapshot.elapsedAtAnchorMs
        return snapshot.elapsedAtAnchorMs + (nowMonotonicMs - snapshot.monotonicAnchorMs).coerceAtLeast(0L)
    }

    fun stateElapsedMs(nowMonotonicMs: Long): Long =
        (currentElapsedMs(nowMonotonicMs) - snapshot.stateEnteredAtElapsedMs).coerceAtLeast(0L)

    /** Milliseconds until the next timed transition, or null when this state waits for a human. */
    fun stateRemainingMs(nowMonotonicMs: Long): Long? {
        if (snapshot.ended) return null
        val after = currentState.autoAfterMs ?: return null
        return (after - stateElapsedMs(nowMonotonicMs)).coerceIn(0L, after)
    }

    /**
     * Advances all due automatic transitions without emitting missed cues. Only the final entered
     * state's prompt is returned. This is also used during recovery so stale prompts are not replayed.
     */
    fun tick(nowMonotonicMs: Long): EngineTickResult {
        if (snapshot.ended) return EngineTickResult(snapshot, dirty = false)
        val elapsed = currentElapsedMs(nowMonotonicMs)
        val advanced = advanceAutomaticTransitions(elapsed)
        if (!advanced.dirty) return EngineTickResult(snapshot, dirty = false)
        val wallAtAnchor = snapshot.wallAnchorMs + (elapsed - snapshot.elapsedAtAnchorMs)
        snapshot = advanced.snapshot.copy(
            elapsedAtAnchorMs = elapsed,
            monotonicAnchorMs = nowMonotonicMs,
            wallAnchorMs = wallAtAnchor,
            bootCount = snapshot.bootCount,
        )
        return EngineTickResult(snapshot, dirty = true, cues = advanced.cues)
    }

    fun perform(
        action: ProtocolAction,
        nowMonotonicMs: Long,
        nowWallMs: Long,
    ): EngineActionResult {
        val before = snapshot
        if (before.ended) {
            return EngineActionResult(before, accepted = false, rejection = EngineRejection.SESSION_ENDED)
        }
        val elapsed = currentElapsedMs(nowMonotonicMs)
        val catchUp = advanceAutomaticTransitions(elapsed)
        val stateNow = catchUp.snapshot.protocolStateId
        val transition = definition.state(stateNow)?.transitions?.firstOrNull { it.action == action }
        if (transition == null) {
            val anchored = catchUp.snapshot.copy(
                elapsedAtAnchorMs = elapsed,
                monotonicAnchorMs = nowMonotonicMs,
                wallAnchorMs = nowWallMs,
            )
            snapshot = anchored
            return EngineActionResult(
                snapshot = anchored,
                accepted = false,
                rejection = EngineRejection.ACTION_NOT_AVAILABLE,
                dirty = catchUp.dirty || anchored != before,
                cues = emptyList(),
            )
        }
        val target = definition.state(transition.targetStateId)
            ?: return EngineActionResult(
                snapshot = catchUp.snapshot,
                accepted = false,
                rejection = EngineRejection.UNKNOWN_STATE,
                dirty = catchUp.dirty,
            )
        snapshot = catchUp.snapshot.copy(
            protocolStateId = target.id,
            stateEnteredAtElapsedMs = elapsed,
            elapsedAtAnchorMs = elapsed,
            monotonicAnchorMs = nowMonotonicMs,
            wallAnchorMs = nowWallMs,
            ended = false,
        )
        return EngineActionResult(
            snapshot = snapshot,
            accepted = true,
            dirty = true,
            cues = listOf(transition.cueKey ?: target.promptKey),
        )
    }

    /**
     * Re-anchors the snapshot at the current monotonic and wall clocks. The caller should persist
     * the returned snapshot. This does not alter the displayed protocol state.
     */
    fun checkpoint(nowMonotonicMs: Long, nowWallMs: Long): EngineSnapshot {
        if (snapshot.ended) return snapshot
        val elapsed = currentElapsedMs(nowMonotonicMs)
        snapshot = snapshot.copy(
            elapsedAtAnchorMs = elapsed,
            monotonicAnchorMs = nowMonotonicMs,
            wallAnchorMs = nowWallMs,
        )
        return snapshot
    }

    fun finish(nowMonotonicMs: Long, nowWallMs: Long): EngineSnapshot {
        if (snapshot.ended) return snapshot
        val elapsed = currentElapsedMs(nowMonotonicMs)
        snapshot = snapshot.copy(
            elapsedAtAnchorMs = elapsed,
            monotonicAnchorMs = nowMonotonicMs,
            wallAnchorMs = nowWallMs,
            ended = true,
            endedAtEpochMs = nowWallMs,
            totalElapsedAtEndMs = elapsed,
        )
        return snapshot
    }

    private data class AdvanceResult(
        val snapshot: EngineSnapshot,
        val dirty: Boolean,
        val cues: List<String>,
    )

    private fun advanceAutomaticTransitions(elapsedMs: Long): AdvanceResult {
        var stateId = snapshot.protocolStateId
        var enteredAt = snapshot.stateEnteredAtElapsedMs
        var iterations = 0
        var lastCue: String? = null
        var changed = false
        while (true) {
            val state = definition.state(stateId) ?: break
            val after = state.autoAfterMs ?: break
            val dueAt = enteredAt + after
            if (elapsedMs < dueAt) break
            if (iterations >= MAX_AUTO_TRANSITIONS) break
            val targetId = state.autoTargetStateId ?: break
            val target = definition.state(targetId) ?: break
            stateId = target.id
            enteredAt = dueAt
            lastCue = target.promptKey
            changed = true
            iterations++
        }
        if (!changed) return AdvanceResult(snapshot, dirty = false, cues = emptyList())
        return AdvanceResult(
            snapshot = snapshot.copy(
                protocolStateId = stateId,
                stateEnteredAtElapsedMs = enteredAt,
            ),
            dirty = true,
            cues = listOfNotNull(lastCue),
        )
    }

    companion object {
        const val MAX_AUTO_TRANSITIONS = 10_000

        fun newSnapshot(
            sessionId: String,
            kind: SessionKind,
            mode: SessionMode,
            category: PatientCategory,
            definition: ProtocolDefinition,
            nowMonotonicMs: Long,
            nowWallMs: Long,
            bootCount: Int?,
        ): EngineSnapshot = EngineSnapshot(
            sessionId = sessionId,
            kind = kind,
            mode = mode,
            category = category,
            protocolId = definition.id,
            protocolVersion = definition.version,
            protocolStateId = definition.initialStateId,
            startedAtEpochMs = nowWallMs,
            elapsedAtAnchorMs = 0L,
            monotonicAnchorMs = nowMonotonicMs,
            wallAnchorMs = nowWallMs,
            bootCount = bootCount,
            stateEnteredAtElapsedMs = 0L,
            timingConfidence = TimingConfidence.MONOTONIC,
        )

        /**
         * Reconstructs timing after process death or reboot.
         * Same boot -> exact monotonic delta. Different boot -> wall-clock estimate, explicitly
         * marked and never treated as equivalent to monotonic timing.
         */
        fun recover(
            saved: EngineSnapshot,
            nowMonotonicMs: Long,
            nowWallMs: Long,
            bootCount: Int?,
        ): RecoveryOutcome {
            if (saved.ended) {
                return RecoveryOutcome(
                    snapshot = saved,
                    estimatedAfterReboot = saved.timingConfidence == TimingConfidence.WALL_ESTIMATED_AFTER_REBOOT,
                    elapsedMs = saved.totalElapsedAtEndMs ?: saved.elapsedAtAnchorMs,
                )
            }
            val sameBoot = if (saved.bootCount != null && bootCount != null) {
                saved.bootCount == bootCount
            } else {
                nowMonotonicMs >= saved.monotonicAnchorMs
            }
            val elapsed = if (sameBoot) {
                saved.elapsedAtAnchorMs + (nowMonotonicMs - saved.monotonicAnchorMs).coerceAtLeast(0L)
            } else {
                saved.elapsedAtAnchorMs + (nowWallMs - saved.wallAnchorMs).coerceAtLeast(0L)
            }
            val estimated = !sameBoot
            val confidence = if (estimated) TimingConfidence.WALL_ESTIMATED_AFTER_REBOOT else saved.timingConfidence
            val snapshot = saved.copy(
                elapsedAtAnchorMs = elapsed,
                monotonicAnchorMs = nowMonotonicMs,
                wallAnchorMs = nowWallMs,
                bootCount = bootCount ?: saved.bootCount,
                timingConfidence = confidence,
            )
            return RecoveryOutcome(snapshot = snapshot, estimatedAfterReboot = estimated, elapsedMs = elapsed)
        }
    }
}

