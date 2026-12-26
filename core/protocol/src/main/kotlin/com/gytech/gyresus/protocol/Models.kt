package com.gytech.gyresus.protocol

import kotlinx.serialization.Serializable

@Serializable
enum class PatientCategory {
    ADULT,
    CHILD,
    INFANT,
    NEWBORN_AT_DELIVERY,
}

@Serializable
enum class SessionMode {
    BYSTANDER,
    PROFESSIONAL,
    TRAINING,
}

@Serializable
enum class SessionKind {
    REAL,
    TRAINING,
}

@Serializable
enum class SessionStatus {
    ACTIVE,
    COMPLETED,
}

@Serializable
enum class ReviewStatus {
    UNREVIEWED_DRAFT,
    IN_REVIEW,
    APPROVED,
    NOT_APPLICABLE,
}

@Serializable
enum class ProtocolIntendedUse {
    TRAINING_ONLY,
    DOCUMENTATION_ONLY,
    REAL_GUIDANCE_CANDIDATE,
}

@Serializable
enum class TimingConfidence {
    /** Elapsed time is derived from Android's boot-relative monotonic clock. */
    MONOTONIC,

    /** The device rebooted while a session was open; elapsed time is a wall-clock estimate. */
    WALL_ESTIMATED_AFTER_REBOOT,
}

@Serializable
data class ClinicalReview(
    val status: ReviewStatus,
    val reviewedBy: String? = null,
    val reviewedAt: String? = null,
    val approvalReference: String? = null,
    val notes: String = "",
)

/**
 * A sign-off record supplied by the release owner after a real, documented clinical review.
 * Production builds ship an empty approval list. Code checks are a release gate, not a substitute
 * for clinical or regulatory approval.
 */
@Serializable
data class ClinicalApproval(
    val protocolId: String,
    val protocolVersion: String,
    val contentDigest: String,
    val approvedBy: String,
    val approvedOn: String,
    val approvalReference: String,
    val scope: String,
)

@Serializable
data class GuidelineSource(
    val id: String,
    val organization: String,
    val title: String,
    val url: String,
    val publicationDate: String,
    val section: String,
    val accessedDate: String,
    val population: String,
)

@Serializable
enum class ProtocolStateKind {
    ASSESSMENT,
    COMPRESSIONS,
    VENTILATION,
    CPR_PAUSED,
    AED_CHECK,
    RHYTHM_CHECK,
    POST_ROSC,
    NEWBORN_INITIAL,
    NEWBORN_ROUTINE,
    NEWBORN_ESCALATE,
    DOCUMENTATION_ONLY,
}

@Serializable
enum class ProtocolAction {
    START_CPR,
    PAUSE_CPR,
    RESUME_CPR,
    AED_CHECK,
    ROSC_RECORDED,
    STABLE_NEWBORN,
    NEEDS_NEONATAL_TEAM,
}

@Serializable
data class ProtocolTransition(
    val action: ProtocolAction,
    val targetStateId: String,
    val labelKey: String,
    val cueKey: String? = null,
)

@Serializable
data class ProtocolState(
    val id: String,
    val kind: ProtocolStateKind,
    val promptKey: String,
    val nextStepLabelKey: String? = null,
    val autoAfterMs: Long? = null,
    val autoTargetStateId: String? = null,
    val transitions: List<ProtocolTransition> = emptyList(),
    val metronomeBpm: Int? = null,
    val compressionsInRound: Int? = null,
)

@Serializable
data class ProtocolDefinition(
    val id: String,
    val version: String,
    val titleKey: String,
    val summaryKey: String,
    val category: PatientCategory?,
    val guidelineId: String,
    val guidelineName: String,
    val guidelineVersion: String,
    val guidelinePublishedOn: String,
    val guidelineUrl: String,
    val sourceIds: List<String>,
    val boundaryTextKey: String? = null,
    val intendedUse: ProtocolIntendedUse,
    val review: ClinicalReview,
    val initialStateId: String,
    val states: List<ProtocolState>,
    val changeLog: String,
) {
    fun state(id: String): ProtocolState? = states.firstOrNull { it.id == id }
    fun initialState(): ProtocolState = requireNotNull(state(initialStateId)) {
        "Initial protocol state '$initialStateId' is missing from $id"
    }
}

@Serializable
enum class EngineRejection {
    SESSION_ENDED,
    UNKNOWN_STATE,
    ACTION_NOT_AVAILABLE,
    INVALID_CLOCK,
}

@Serializable
data class EngineSnapshot(
    val sessionId: String,
    val kind: SessionKind,
    val mode: SessionMode,
    val category: PatientCategory,
    val protocolId: String,
    val protocolVersion: String,
    val protocolStateId: String,
    val startedAtEpochMs: Long,
    /** Cumulative active elapsed time at the anchor, excluding no time (the recorder never pauses). */
    val elapsedAtAnchorMs: Long,
    val monotonicAnchorMs: Long,
    val wallAnchorMs: Long,
    val bootCount: Int? = null,
    val stateEnteredAtElapsedMs: Long = 0L,
    val timingConfidence: TimingConfidence = TimingConfidence.MONOTONIC,
    val ended: Boolean = false,
    val endedAtEpochMs: Long? = null,
    val totalElapsedAtEndMs: Long? = null,
)

@Serializable
data class EngineTickResult(
    val snapshot: EngineSnapshot,
    val dirty: Boolean,
    /** Only the final entered state's cue. Missed cues during catch-up are never replayed. */
    val cues: List<String> = emptyList(),
)

@Serializable
data class EngineActionResult(
    val snapshot: EngineSnapshot,
    val accepted: Boolean,
    val rejection: EngineRejection? = null,
    val dirty: Boolean = false,
    val cues: List<String> = emptyList(),
)

@Serializable
data class RecoveryOutcome(
    val snapshot: EngineSnapshot,
    val estimatedAfterReboot: Boolean,
    val elapsedMs: Long,
)
