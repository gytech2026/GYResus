package com.gytech.gyresus.protocol

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ProtocolSessionEngineTest {
    private val wallStart = 1_800_000_000_000L
    private val monoStart = 50_000L
    private val boot = 12

    private fun newEngine(
        definition: ProtocolDefinition = TrainingProtocols.adult,
        category: PatientCategory = PatientCategory.ADULT,
        kind: SessionKind = SessionKind.TRAINING,
        mode: SessionMode = SessionMode.TRAINING,
        sessionId: String = "test-session",
    ): ProtocolSessionEngine {
        val snapshot = ProtocolSessionEngine.newSnapshot(
            sessionId, kind, mode, category, definition, monoStart, wallStart, boot,
        )
        return ProtocolSessionEngine(snapshot, definition)
    }

    @Test
    fun initialAssessmentWaitsForHumanAndDoesNotStartCprUnconditionally() {
        val engine = newEngine()
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.ASSESSMENT)
        assertThat(engine.currentState.promptKey).isEqualTo("cue_adult_assess")
        assertThat(engine.stateRemainingMs(monoStart)).isNull()
        val tick = engine.tick(monoStart + 600_000)
        assertThat(tick.dirty).isFalse()
        assertThat(tick.cues).isEmpty()
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.ASSESSMENT)
        val rejected = engine.perform(ProtocolAction.RESUME_CPR, monoStart + 600_000, wallStart + 600_000)
        assertThat(rejected.accepted).isFalse()
        assertThat(rejected.rejection).isEqualTo(EngineRejection.ACTION_NOT_AVAILABLE)
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.ASSESSMENT)
    }

    @Test
    fun startCprEntersCompressionStateAndCuesOnce() {
        val engine = newEngine()
        val result = engine.perform(ProtocolAction.START_CPR, monoStart + 5_000, wallStart + 5_000)
        assertThat(result.accepted).isTrue()
        assertThat(result.cues).containsExactly("cue_adult_compress")
        val state = engine.currentState
        assertThat(state.kind).isEqualTo(ProtocolStateKind.COMPRESSIONS)
        assertThat(state.metronomeBpm).isEqualTo(110)
        assertThat(state.compressionsInRound).isEqualTo(30)
        assertThat(engine.currentElapsedMs(monoStart + 5_000)).isEqualTo(5_000)
        assertThat(engine.stateRemainingMs(monoStart + 5_000)).isEqualTo(TrainingProtocols.COMPRESSION_WINDOW_MS)
    }

    @Test
    fun compressionAndVentilationTimersAreDeterministic() {
        val engine = newEngine()
        engine.perform(ProtocolAction.START_CPR, monoStart, wallStart)
        val duration = TrainingProtocols.COMPRESSION_WINDOW_MS
        assertThat(duration).isEqualTo(16_364L)
        assertThat(engine.tick(monoStart + duration - 1).dirty).isFalse()
        val toBreath = engine.tick(monoStart + duration)
        assertThat(toBreath.dirty).isTrue()
        assertThat(engine.currentState.id).isEqualTo("adult_breathe_1")
        assertThat(toBreath.cues).containsExactly("cue_two_breaths")
        assertThat(engine.currentState.metronomeBpm).isNull()
        assertThat(engine.tick(monoStart + duration + TrainingProtocols.VENTILATION_WINDOW_MS - 1).dirty).isFalse()
        val toCompress = engine.tick(monoStart + duration + TrainingProtocols.VENTILATION_WINDOW_MS)
        assertThat(toCompress.dirty).isTrue()
        assertThat(engine.currentState.id).isEqualTo("adult_compress_2")
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.COMPRESSIONS)
        assertThat(toCompress.cues).containsExactly("cue_adult_compress")
        assertThat(engine.stateRemainingMs(monoStart + duration + TrainingProtocols.VENTILATION_WINDOW_MS))
            .isEqualTo(TrainingProtocols.COMPRESSION_WINDOW_MS)
    }

    @Test
    fun fiveCyclesLeadToCheckThenBackToCompressions() {
        val engine = newEngine()
        engine.perform(ProtocolAction.START_CPR, monoStart, wallStart)
        val cycle = TrainingProtocols.COMPRESSION_WINDOW_MS + TrainingProtocols.VENTILATION_WINDOW_MS
        val checkAt = 5 * cycle
        val result = engine.tick(monoStart + checkAt)
        assertThat(result.dirty).isTrue()
        assertThat(engine.currentState.id).isEqualTo("adult_cycle_check")
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.RHYTHM_CHECK)
        assertThat(result.cues).containsExactly("cue_cycle_check")
        assertThat(engine.tick(monoStart + checkAt + TrainingProtocols.CHECK_WINDOW_MS - 1).dirty).isFalse()
        val restart = engine.tick(monoStart + checkAt + TrainingProtocols.CHECK_WINDOW_MS)
        assertThat(restart.dirty).isTrue()
        assertThat(engine.currentState.id).isEqualTo("adult_compress_1")
    }

    @Test
    fun longGapReturnsOnlyCurrentCueAndNeverReplaysMissedPrompts() {
        val engine = newEngine()
        engine.perform(ProtocolAction.START_CPR, monoStart, wallStart)
        // More than 20 minutes without a tick: catch up without a burst of old voice prompts.
        val result = engine.tick(monoStart + 20 * 60_000L)
        assertThat(result.dirty).isTrue()
        assertThat(result.cues).hasSize(1)
        assertThat(result.cues.single()).isEqualTo(engine.currentState.promptKey)
        assertThat(engine.currentElapsedMs(monoStart + 20 * 60_000L)).isEqualTo(20 * 60_000L)
    }

    @Test
    fun pauseAedCheckAndRoscUseExplicitHumanActions() {
        val engine = newEngine()
        engine.perform(ProtocolAction.START_CPR, monoStart, wallStart)
        val paused = engine.perform(ProtocolAction.PAUSE_CPR, monoStart + 1_000, wallStart + 1_000)
        assertThat(paused.accepted).isTrue()
        assertThat(paused.cues).containsExactly("cue_cpr_paused")
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.CPR_PAUSED)
        assertThat(engine.tick(monoStart + 3_600_000).dirty).isFalse()
        val resumed = engine.perform(ProtocolAction.RESUME_CPR, monoStart + 4_000, wallStart + 4_000)
        assertThat(resumed.accepted).isTrue()
        assertThat(resumed.cues).containsExactly("cue_resume_compressions")
        assertThat(engine.currentState.id).isEqualTo("adult_compress_1")

        val aed = engine.perform(ProtocolAction.AED_CHECK, monoStart + 5_000, wallStart + 5_000)
        assertThat(aed.accepted).isTrue()
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.AED_CHECK)
        assertThat(aed.cues).containsExactly("cue_aed_check")
        val afterAed = engine.tick(monoStart + 5_000 + TrainingProtocols.CHECK_WINDOW_MS)
        assertThat(afterAed.dirty).isTrue()
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.COMPRESSIONS)

        val rosc = engine.perform(ProtocolAction.ROSC_RECORDED, monoStart + 16_000, wallStart + 16_000)
        assertThat(rosc.accepted).isTrue()
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.POST_ROSC)
        assertThat(rosc.cues).containsExactly("cue_post_rosc")
        assertThat(engine.tick(monoStart + 30_000_000).dirty).isFalse()
        assertThat(engine.currentState.kind).isEqualTo(ProtocolStateKind.POST_ROSC)
        assertThat(engine.currentElapsedMs(monoStart + 30_000_000)).isEqualTo(30_000_000)
    }

    @Test
    fun actionAfterUntickedAutoTransitionEmitsOnlyItsOwnCue() {
        val engine = newEngine()
        engine.perform(ProtocolAction.START_CPR, monoStart, wallStart)
        val afterCycle = monoStart + TrainingProtocols.COMPRESSION_WINDOW_MS + TrainingProtocols.VENTILATION_WINDOW_MS + 100
        val paused = engine.perform(ProtocolAction.PAUSE_CPR, afterCycle, wallStart + 40_000)
        assertThat(paused.accepted).isTrue()
        assertThat(paused.cues).containsExactly("cue_cpr_paused")
        assertThat(engine.currentElapsedMs(afterCycle)).isEqualTo(100L + TrainingProtocols.COMPRESSION_WINDOW_MS + TrainingProtocols.VENTILATION_WINDOW_MS)
    }

    @Test
    fun elapsedTimeIsMonotonicAndNeverStopsWhenAudioMightPause() {
        val engine = newEngine()
        val e = monoStart + 10_000
        assertThat(engine.currentElapsedMs(e)).isEqualTo(10_000)
        assertThat(engine.currentElapsedMs(e + 30_000)).isEqualTo(40_000)
        // Wall-clock movements cannot rewind or advance the active clock.
        engine.checkpoint(e + 30_000, wallStart - 86_400_000)
        assertThat(engine.currentElapsedMs(e + 35_000)).isEqualTo(45_000)
        val ended = engine.finish(e + 60_000, wallStart + 60_000)
        assertThat(ended.ended).isTrue()
        assertThat(ended.totalElapsedAtEndMs).isEqualTo(70_000)
        assertThat(engine.tick(e + 600_000).dirty).isFalse()
        assertThat(engine.currentElapsedMs(e + 600_000)).isEqualTo(70_000)
        val rejected = engine.perform(ProtocolAction.START_CPR, e + 600_000, wallStart + 600_000)
        assertThat(rejected.accepted).isFalse()
        assertThat(rejected.rejection).isEqualTo(EngineRejection.SESSION_ENDED)
        assertThat(engine.finish(e + 700_000, wallStart + 700_000).totalElapsedAtEndMs).isEqualTo(70_000)
    }

    @Test
    fun recoverySameBootUsesMonotonicClockEvenIfWallClockChanges() {
        val engine = newEngine()
        engine.perform(ProtocolAction.START_CPR, monoStart, wallStart)
        val saved = engine.checkpoint(monoStart + 5_000, wallStart + 5_000)
        val recovered = ProtocolSessionEngine.recover(
            saved = saved,
            nowMonotonicMs = monoStart + 32_500,
            nowWallMs = wallStart + 5_000 + 7_200_000,
            bootCount = boot,
        )
        assertThat(recovered.estimatedAfterReboot).isFalse()
        assertThat(recovered.elapsedMs).isEqualTo(32_500)
        assertThat(recovered.snapshot.timingConfidence).isEqualTo(TimingConfidence.MONOTONIC)
        assertThat(recovered.snapshot.monotonicAnchorMs).isEqualTo(monoStart + 32_500)
    }

    @Test
    fun recoveryAfterRebootUsesBoundedWallEstimateAndMarksIt() {
        val engine = newEngine()
        engine.perform(ProtocolAction.START_CPR, monoStart, wallStart)
        val saved = engine.checkpoint(monoStart + 20_000, wallStart + 20_000)
        val reboot = ProtocolSessionEngine.recover(
            saved = saved,
            nowMonotonicMs = 2_000,
            nowWallMs = wallStart + 45_000,
            bootCount = boot + 1,
        )
        assertThat(reboot.estimatedAfterReboot).isTrue()
        assertThat(reboot.elapsedMs).isEqualTo(45_000)
        assertThat(reboot.snapshot.timingConfidence).isEqualTo(TimingConfidence.WALL_ESTIMATED_AFTER_REBOOT)
        val recoveredEngine = ProtocolSessionEngine(reboot.snapshot, TrainingProtocols.adult)
        val catchUp = recoveredEngine.tick(2_000)
        assertThat(catchUp.dirty).isTrue()
        assertThat(catchUp.cues).hasSize(1)
        assertThat(recoveredEngine.currentState.kind).isEqualTo(ProtocolStateKind.COMPRESSIONS)
        assertThat(recoveredEngine.currentElapsedMs(2_000)).isEqualTo(45_000)

        // A backwards wall clock after reboot cannot subtract elapsed time.
        val backwards = ProtocolSessionEngine.recover(saved, 2_000, wallStart - 90_000, boot + 1)
        assertThat(backwards.elapsedMs).isEqualTo(20_000)
    }

    @Test
    fun newbornAtDeliveryHasItsOwnAssessmentBranchesAndNoMetronome() {
        val initial = newEngine(definition = TrainingProtocols.newborn, category = PatientCategory.NEWBORN_AT_DELIVERY)
        assertThat(initial.currentState.kind).isEqualTo(ProtocolStateKind.NEWBORN_INITIAL)
        assertThat(initial.currentState.metronomeBpm).isNull()
        assertThat(initial.currentState.transitions.map { it.action }).containsExactly(ProtocolAction.STABLE_NEWBORN, ProtocolAction.NEEDS_NEONATAL_TEAM)
        val routine = initial.perform(ProtocolAction.STABLE_NEWBORN, monoStart + 2_000, wallStart + 2_000)
        assertThat(routine.accepted).isTrue()
        assertThat(initial.currentState.kind).isEqualTo(ProtocolStateKind.NEWBORN_ROUTINE)
        assertThat(routine.cues).containsExactly("cue_newborn_routine")
        assertThat(initial.tick(monoStart + 100_000).dirty).isFalse()

        val escalated = newEngine(definition = TrainingProtocols.newborn, category = PatientCategory.NEWBORN_AT_DELIVERY)
        val needsTeam = escalated.perform(ProtocolAction.NEEDS_NEONATAL_TEAM, monoStart + 1_000, wallStart + 1_000)
        assertThat(needsTeam.accepted).isTrue()
        assertThat(escalated.currentState.kind).isEqualTo(ProtocolStateKind.NEWBORN_ESCALATE)
        assertThat(needsTeam.cues).containsExactly("cue_newborn_escalate")
        assertThat(escalated.perform(ProtocolAction.START_CPR, monoStart + 2_000, wallStart + 2_000).accepted).isFalse()
    }

    @Test
    fun documentationOnlyAndTrainingOptionsDiffer() {
        val doc = newEngine(
            definition = DocumentationProtocol.definition,
            kind = SessionKind.REAL,
            mode = SessionMode.PROFESSIONAL,
        )
        assertThat(doc.currentState.kind).isEqualTo(ProtocolStateKind.DOCUMENTATION_ONLY)
        assertThat(doc.currentState.autoAfterMs).isNull()
        assertThat(doc.currentState.metronomeBpm).isNull()
        assertThat(doc.tick(monoStart + 9_000_000).dirty).isFalse()
        assertThat(doc.perform(ProtocolAction.START_CPR, monoStart + 9_000_000, wallStart + 9_000_000).accepted).isFalse()
        assertThat(doc.currentElapsedMs(monoStart + 9_000_000)).isEqualTo(9_000_000)
    }
}
