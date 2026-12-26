package com.gytech.gyresus.protocol

import kotlinx.serialization.Serializable
import java.security.MessageDigest

@Serializable
enum class ResusEventType {
    RESUSCITATION_STARTED,
    CPR_STARTED,
    CPR_PAUSED,
    CPR_RESUMED,
    AED_ATTACHED,
    AED_ANALYSIS_RECORDED,
    SHOCK_DELIVERED,
    MEDICATION_PREPARED,
    MEDICATION_ADMINISTERED,
    ADVANCED_AIRWAY_ESTABLISHED,
    RHYTHM_ASSESSED,
    ROSC,
    HANDOVER,
    RESUSCITATION_ENDED,
    NOTE,
    CORRECTION,
}

@Serializable
enum class EventSource {
    QUICK_SHORTCUT,
    DETAIL_FORM,
    CORRECTION,
}

/** Free-form key/value clinical details. Keys are stable; values are user-entered facts only. */
object EventDetailKeys {
    const val DEVICE = "device"
    const val ENERGY_KNOWN = "energy_known"
    const val ENERGY_JOULES = "energy_joules"
    const val ANALYSIS_RESULT = "analysis_result"
    const val MEDICATION_NAME = "medication_name"
    const val PREPARATION = "preparation"
    const val CONCENTRATION = "concentration"
    const val VOLUME_ML = "volume_ml"
    const val DOSE = "dose"
    const val DOSE_UNIT = "dose_unit"
    const val ROUTE = "route"
    const val AIRWAY_TYPE = "airway_type"
    const val AIRWAY_SIZE = "airway_size"
    const val AIRWAY_CONFIRMATION = "airway_confirmation"
    const val RHYTHM = "rhythm"
    const val END_REASON = "end_reason"
    const val HANDOVER_TO = "handover_to"
}

object EventDetailValues {
    const val DEVICE_AED = "AED"
    const val DEVICE_MANUAL = "MANUAL_DEFIBRILLATOR"
    const val ANALYSIS_SHOCK_ADVISED = "SHOCK_ADVISED"
    const val ANALYSIS_NON_SHOCKABLE = "NON_SHOCKABLE"
    const val ANALYSIS_UNKNOWN = "UNKNOWN"
    const val AIRWAY_ENDOTRACHEAL = "ENDOTRACHEAL"
    const val AIRWAY_SUPRAGLOTTIC = "SUPRAGLOTTIC"
    const val AIRWAY_OTHER = "OTHER"
    const val TRUE = "true"
    const val FALSE = "false"
}

@Serializable
data class CorrectionPayload(
    val correctedEventId: String,
    val reason: String,
    val replacementType: ResusEventType,
    val replacementOccurredAtEpochMs: Long,
    val replacementNotes: String,
    val replacementDetails: Map<String, String>,
)

@Serializable
data class EventPayload(
    val details: Map<String, String> = emptyMap(),
    val correction: CorrectionPayload? = null,
)

@Serializable
data class EventDraft(
    val type: ResusEventType,
    val occurredAtEpochMs: Long,
    val recordedAtEpochMs: Long,
    val notes: String = "",
    val details: Map<String, String> = emptyMap(),
    val source: EventSource = EventSource.QUICK_SHORTCUT,
)

@Serializable
data class CorrectionDraft(
    val correctedEventId: String,
    val reason: String,
    val replacementType: ResusEventType,
    val replacementOccurredAtEpochMs: Long,
    val replacementNotes: String = "",
    val replacementDetails: Map<String, String> = emptyMap(),
    val recordedAtEpochMs: Long,
)

@Serializable
data class RecordedEvent(
    val id: String,
    val sessionId: String,
    val sequence: Long,
    val type: ResusEventType,
    val occurredAtEpochMs: Long,
    val recordedAtEpochMs: Long,
    val source: EventSource,
    val details: Map<String, String> = emptyMap(),
    val notes: String = "",
    val correction: CorrectionPayload? = null,
    val correctsEventId: String? = null,
    val previousHash: String,
    val hash: String,
)

@Serializable
data class EffectiveEvent(
    val original: RecordedEvent,
    val type: ResusEventType,
    val occurredAtEpochMs: Long,
    val details: Map<String, String>,
    val notes: String,
    val corrections: List<RecordedEvent>,
) {
    val wasCorrected: Boolean get() = corrections.isNotEmpty()
    val latestCorrection: RecordedEvent? get() = corrections.lastOrNull()
    val sortKey: Long get() = occurredAtEpochMs
}

data class AuditProjection(
    val effective: List<EffectiveEvent>,
    val raw: List<RecordedEvent>,
    val orphanCorrections: List<RecordedEvent>,
)

enum class EventValidationCode {
    OCCURRENCE_TOO_FUTURE,
    OCCURRENCE_BEFORE_SESSION,
    NOTE_REQUIRED,
    TEXT_TOO_LONG,
    SHOCK_DEVICE_REQUIRED,
    SHOCK_ENERGY_FLAG_REQUIRED,
    SHOCK_ENERGY_INVALID,
    AED_ANALYSIS_RESULT_REQUIRED,
    MEDICATION_NAME_REQUIRED,
    NUMERIC_VALUE_INVALID,
    AIRWAY_TYPE_REQUIRED,
    RHYTHM_REQUIRED,
    END_REASON_REQUIRED,
    CORRECTION_REASON_REQUIRED,
    CORRECTION_TARGET_INVALID,
    CORRECTION_TARGET_CORRECTION,
    CORRECTION_TYPE_NOT_ALLOWED,
}

data class EventValidationIssue(val field: String, val code: EventValidationCode)

object EventValidator {
    private val allowedDevices = setOf(EventDetailValues.DEVICE_AED, EventDetailValues.DEVICE_MANUAL)
    private val allowedAnalysis = setOf(
        EventDetailValues.ANALYSIS_SHOCK_ADVISED,
        EventDetailValues.ANALYSIS_NON_SHOCKABLE,
        EventDetailValues.ANALYSIS_UNKNOWN,
    )
    private val allowedAirways = setOf(
        EventDetailValues.AIRWAY_ENDOTRACHEAL,
        EventDetailValues.AIRWAY_SUPRAGLOTTIC,
        EventDetailValues.AIRWAY_OTHER,
    )

    fun validateDraft(
        draft: EventDraft,
        sessionStartedAtEpochMs: Long,
        nowEpochMs: Long,
    ): List<EventValidationIssue> {
        val issues = mutableListOf<EventValidationIssue>()
        validateCommon(
            type = draft.type,
            occurredAt = draft.occurredAtEpochMs,
            recordedAt = draft.recordedAtEpochMs,
            notes = draft.notes,
            details = draft.details,
            sessionStartedAt = sessionStartedAtEpochMs,
            now = nowEpochMs,
            issues = issues,
        )
        if (draft.type == ResusEventType.CORRECTION) {
            issues += EventValidationIssue("type", EventValidationCode.CORRECTION_TYPE_NOT_ALLOWED)
        }
        return issues.distinct()
    }

    fun validateCorrection(
        draft: CorrectionDraft,
        target: RecordedEvent?,
        sessionStartedAtEpochMs: Long,
    ): List<EventValidationIssue> {
        val issues = mutableListOf<EventValidationIssue>()
        if (draft.correctedEventId.isBlank() || target == null) {
            issues += EventValidationIssue("correctedEventId", EventValidationCode.CORRECTION_TARGET_INVALID)
        }
        if (target?.type == ResusEventType.CORRECTION) {
            issues += EventValidationIssue("correctedEventId", EventValidationCode.CORRECTION_TARGET_CORRECTION)
        }
        if (draft.reason.isBlank()) {
            issues += EventValidationIssue("correctionReason", EventValidationCode.CORRECTION_REASON_REQUIRED)
        }
        if (draft.reason.length > MAX_TEXT_LENGTH) {
            issues += EventValidationIssue("correctionReason", EventValidationCode.TEXT_TOO_LONG)
        }
        if (draft.replacementType == ResusEventType.CORRECTION) {
            issues += EventValidationIssue("type", EventValidationCode.CORRECTION_TYPE_NOT_ALLOWED)
        } else {
            validateCommon(
                type = draft.replacementType,
                occurredAt = draft.replacementOccurredAtEpochMs,
                recordedAt = draft.recordedAtEpochMs,
                notes = draft.replacementNotes,
                details = draft.replacementDetails,
                sessionStartedAt = sessionStartedAtEpochMs,
                now = draft.recordedAtEpochMs,
                issues = issues,
            )
        }
        return issues.distinct()
    }

    private fun validateCommon(
        type: ResusEventType,
        occurredAt: Long,
        recordedAt: Long,
        notes: String,
        details: Map<String, String>,
        sessionStartedAt: Long,
        now: Long,
        issues: MutableList<EventValidationIssue>,
    ) {
        if (occurredAt > now + FUTURE_TOLERANCE_MS) {
            issues += EventValidationIssue("occurredAt", EventValidationCode.OCCURRENCE_TOO_FUTURE)
        }
        if (occurredAt < sessionStartedAt - START_TOLERANCE_MS) {
            issues += EventValidationIssue("occurredAt", EventValidationCode.OCCURRENCE_BEFORE_SESSION)
        }
        if (occurredAt > recordedAt + FUTURE_TOLERANCE_MS) {
            issues += EventValidationIssue("occurredAt", EventValidationCode.OCCURRENCE_TOO_FUTURE)
        }
        if (notes.length > MAX_TEXT_LENGTH || details.values.any { it.length > MAX_DETAIL_LENGTH }) {
            issues += EventValidationIssue("notes", EventValidationCode.TEXT_TOO_LONG)
        }
        when (type) {
            ResusEventType.SHOCK_DELIVERED -> {
                if (details[EventDetailKeys.DEVICE] !in allowedDevices) {
                    issues += EventValidationIssue(EventDetailKeys.DEVICE, EventValidationCode.SHOCK_DEVICE_REQUIRED)
                }
                val flag = details[EventDetailKeys.ENERGY_KNOWN]
                if (flag != EventDetailValues.TRUE && flag != EventDetailValues.FALSE) {
                    issues += EventValidationIssue(EventDetailKeys.ENERGY_KNOWN, EventValidationCode.SHOCK_ENERGY_FLAG_REQUIRED)
                } else if (flag == EventDetailValues.TRUE) {
                    val energy = details[EventDetailKeys.ENERGY_JOULES]?.trim()?.toDoubleOrNull()
                    if (energy == null || !energy.isFinite() || energy < 0.0 || energy > MAX_SANE_ENERGY_JOULES) {
                        issues += EventValidationIssue(EventDetailKeys.ENERGY_JOULES, EventValidationCode.SHOCK_ENERGY_INVALID)
                    }
                }
            }
            ResusEventType.AED_ANALYSIS_RECORDED -> {
                if (details[EventDetailKeys.ANALYSIS_RESULT] !in allowedAnalysis) {
                    issues += EventValidationIssue(EventDetailKeys.ANALYSIS_RESULT, EventValidationCode.AED_ANALYSIS_RESULT_REQUIRED)
                }
            }
            ResusEventType.MEDICATION_PREPARED,
            ResusEventType.MEDICATION_ADMINISTERED,
            -> {
                if (details[EventDetailKeys.MEDICATION_NAME].isNullOrBlank()) {
                    issues += EventValidationIssue(EventDetailKeys.MEDICATION_NAME, EventValidationCode.MEDICATION_NAME_REQUIRED)
                }
                for (key in listOf(EventDetailKeys.VOLUME_ML, EventDetailKeys.DOSE)) {
                    val raw = details[key]?.trim().orEmpty()
                    if (raw.isNotEmpty()) {
                        val number = raw.toDoubleOrNull()
                        if (number == null || !number.isFinite() || number < 0.0) {
                            issues += EventValidationIssue(key, EventValidationCode.NUMERIC_VALUE_INVALID)
                        }
                    }
                }
            }
            ResusEventType.ADVANCED_AIRWAY_ESTABLISHED -> {
                if (details[EventDetailKeys.AIRWAY_TYPE] !in allowedAirways) {
                    issues += EventValidationIssue(EventDetailKeys.AIRWAY_TYPE, EventValidationCode.AIRWAY_TYPE_REQUIRED)
                }
            }
            ResusEventType.RHYTHM_ASSESSED -> {
                if (details[EventDetailKeys.RHYTHM].isNullOrBlank()) {
                    issues += EventValidationIssue(EventDetailKeys.RHYTHM, EventValidationCode.RHYTHM_REQUIRED)
                }
            }
            ResusEventType.RESUSCITATION_ENDED -> {
                if (details[EventDetailKeys.END_REASON].isNullOrBlank()) {
                    issues += EventValidationIssue(EventDetailKeys.END_REASON, EventValidationCode.END_REASON_REQUIRED)
                }
            }
            ResusEventType.NOTE -> {
                if (notes.isBlank() && details.values.all { it.isBlank() }) {
                    issues += EventValidationIssue("notes", EventValidationCode.NOTE_REQUIRED)
                }
            }
            else -> Unit
        }
    }

    const val MAX_TEXT_LENGTH = 8_000
    const val MAX_DETAIL_LENGTH = 2_000
    const val MAX_SANE_ENERGY_JOULES = 1_000.0 // sanity bound only — not a suggested or permitted clinical range
    const val FUTURE_TOLERANCE_MS = 60_000L
    const val START_TOLERANCE_MS = 60_000L
}

object EventAudit {
    const val GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000"

    fun project(events: List<RecordedEvent>): AuditProjection {
        val ordered = events.sortedWith(compareBy<RecordedEvent> { it.sequence }.thenBy { it.id })
        val correctionsByTarget = ordered
            .filter { it.type == ResusEventType.CORRECTION && it.correction != null }
            .groupBy { it.correction!!.correctedEventId }
        val originals = ordered.filter { it.type != ResusEventType.CORRECTION }
        val originalsById = originals.associateBy { it.id }
        val effective = originals.map { original ->
            val corrections = correctionsByTarget[original.id].orEmpty()
            val latest = corrections.lastOrNull()?.correction
            EffectiveEvent(
                original = original,
                type = latest?.replacementType ?: original.type,
                occurredAtEpochMs = latest?.replacementOccurredAtEpochMs ?: original.occurredAtEpochMs,
                details = latest?.replacementDetails ?: original.details,
                notes = latest?.replacementNotes ?: original.notes,
                corrections = corrections,
            )
        }.sortedWith(
            compareBy<EffectiveEvent> { it.occurredAtEpochMs }
                .thenBy { it.original.sequence }
                .thenBy { it.original.id },
        )
        val orphanCorrections = ordered.filter {
            it.type == ResusEventType.CORRECTION &&
                (it.correction == null || it.correction.correctedEventId !in originalsById)
        }
        return AuditProjection(effective = effective, raw = ordered, orphanCorrections = orphanCorrections)
    }
}

object AuditHasher {
    /**
     * Hash-chain link over the stored representation. Ciphertext is authenticated by AES-GCM;
     * including it here also binds each ciphertext to its position in the chain.
     */
    fun hash(
        previousHash: String,
        id: String,
        sessionId: String,
        sequence: Long,
        type: ResusEventType,
        occurredAtEpochMs: Long,
        recordedAtEpochMs: Long,
        source: EventSource,
        correctsEventId: String?,
        detailsCipher: String,
        notesCipher: String,
    ): String {
        val fields = listOf(
            previousHash,
            id,
            sessionId,
            sequence.toString(),
            type.name,
            occurredAtEpochMs.toString(),
            recordedAtEpochMs.toString(),
            source.name,
            correctsEventId.orEmpty(),
            detailsCipher,
            notesCipher,
        )
        val canonical = buildString {
            for (field in fields) {
                append(field.length).append(':').append(field).append('|')
            }
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}

