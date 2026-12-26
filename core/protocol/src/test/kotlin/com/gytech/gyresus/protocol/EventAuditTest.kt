package com.gytech.gyresus.protocol

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class EventAuditTest {
    private val start = 1_800_000_000_000L
    private val now = start + 60_000

    private fun draft(
        type: ResusEventType,
        details: Map<String, String> = emptyMap(),
        notes: String = "",
        occurred: Long = start + 5_000,
        source: EventSource = EventSource.DETAIL_FORM,
    ) = EventDraft(type, occurred, now, notes, details, source)

    @Test
    fun shockValidationAcceptsActualValuesAndUnknownButNeverInventsEnergy() {
        fun shock(details: Map<String, String>) = EventValidator.validateDraft(
            draft(ResusEventType.SHOCK_DELIVERED, details), start, now,
        )
        assertThat(shock(mapOf(EventDetailKeys.DEVICE to EventDetailValues.DEVICE_AED, EventDetailKeys.ENERGY_KNOWN to "false"))).isEmpty()
        assertThat(shock(mapOf(EventDetailKeys.DEVICE to EventDetailValues.DEVICE_AED, EventDetailKeys.ENERGY_KNOWN to "true", EventDetailKeys.ENERGY_JOULES to "150"))).isEmpty()
        assertThat(shock(mapOf(EventDetailKeys.DEVICE to EventDetailValues.DEVICE_MANUAL, EventDetailKeys.ENERGY_KNOWN to "true", EventDetailKeys.ENERGY_JOULES to "360"))).isEmpty()
        assertThat(shock(mapOf(EventDetailKeys.DEVICE to EventDetailValues.DEVICE_MANUAL, EventDetailKeys.ENERGY_KNOWN to "true", EventDetailKeys.ENERGY_JOULES to "200.5"))).isEmpty()

        val noDevice = shock(mapOf(EventDetailKeys.ENERGY_KNOWN to "false"))
        assertThat(noDevice.map { it.code }).contains(EventValidationCode.SHOCK_DEVICE_REQUIRED)
        val negative = shock(mapOf(EventDetailKeys.DEVICE to EventDetailValues.DEVICE_MANUAL, EventDetailKeys.ENERGY_KNOWN to "true", EventDetailKeys.ENERGY_JOULES to "-1"))
        assertThat(negative.map { it.code }).contains(EventValidationCode.SHOCK_ENERGY_INVALID)
        val nonNumeric = shock(mapOf(EventDetailKeys.DEVICE to EventDetailValues.DEVICE_MANUAL, EventDetailKeys.ENERGY_KNOWN to "true", EventDetailKeys.ENERGY_JOULES to "high"))
        assertThat(nonNumeric.map { it.code }).contains(EventValidationCode.SHOCK_ENERGY_INVALID)
        val noFlag = shock(mapOf(EventDetailKeys.DEVICE to EventDetailValues.DEVICE_AED))
        assertThat(noFlag.map { it.code }).contains(EventValidationCode.SHOCK_ENERGY_FLAG_REQUIRED)
    }

    @Test
    fun structuredEventsRequireOnlyDocumentedFieldsNotClinicalRecipes() {
        assertThat(EventValidator.validateDraft(draft(ResusEventType.MEDICATION_PREPARED, mapOf(EventDetailKeys.MEDICATION_NAME to "As documented")), start, now)).isEmpty()
        assertThat(EventValidator.validateDraft(draft(ResusEventType.MEDICATION_PREPARED), start, now).map { it.code })
            .contains(EventValidationCode.MEDICATION_NAME_REQUIRED)
        val badDose = EventValidator.validateDraft(
            draft(ResusEventType.MEDICATION_ADMINISTERED, mapOf(EventDetailKeys.MEDICATION_NAME to "As documented", EventDetailKeys.DOSE to "not-a-number")),
            start, now,
        )
        assertThat(badDose.map { it.code }).contains(EventValidationCode.NUMERIC_VALUE_INVALID)
        assertThat(EventValidator.validateDraft(draft(ResusEventType.ADVANCED_AIRWAY_ESTABLISHED, mapOf(EventDetailKeys.AIRWAY_TYPE to EventDetailValues.AIRWAY_SUPRAGLOTTIC)), start, now)).isEmpty()
        assertThat(EventValidator.validateDraft(draft(ResusEventType.ADVANCED_AIRWAY_ESTABLISHED), start, now).map { it.code })
            .contains(EventValidationCode.AIRWAY_TYPE_REQUIRED)
        assertThat(EventValidator.validateDraft(draft(ResusEventType.RHYTHM_ASSESSED), start, now).map { it.code })
            .contains(EventValidationCode.RHYTHM_REQUIRED)
        assertThat(EventValidator.validateDraft(draft(ResusEventType.RESUSCITATION_ENDED), start, now).map { it.code })
            .contains(EventValidationCode.END_REASON_REQUIRED)
        assertThat(EventValidator.validateDraft(draft(ResusEventType.NOTE), start, now).map { it.code })
            .contains(EventValidationCode.NOTE_REQUIRED)
        assertThat(EventValidator.validateDraft(draft(ResusEventType.HANDOVER), start, now)).isEmpty()
    }

    @Test
    fun lateEntryAllowedButFutureAndPreSessionEntriesRejected() {
        val late = draft(ResusEventType.CPR_STARTED, occurred = start + 1_000)
        assertThat(EventValidator.validateDraft(late, start, now)).isEmpty()
        assertThat(EventValidator.validateDraft(late.copy(occurredAtEpochMs = now + 61_000), start, now).map { it.code })
            .contains(EventValidationCode.OCCURRENCE_TOO_FUTURE)
        assertThat(EventValidator.validateDraft(late.copy(occurredAtEpochMs = start - 61_000), start, now).map { it.code })
            .contains(EventValidationCode.OCCURRENCE_BEFORE_SESSION)
        assertThat(EventValidator.validateDraft(late.copy(type = ResusEventType.CORRECTION), start, now).map { it.code })
            .contains(EventValidationCode.CORRECTION_TYPE_NOT_ALLOWED)
    }

    @Test
    fun correctionValidationRequiresReasonAndNonCorrectionTarget() {
        val original = recorded(sequence = 1, type = ResusEventType.ROSC)
        val correctionEvent = recorded(sequence = 2, type = ResusEventType.CORRECTION)
        val base = CorrectionDraft(
            correctedEventId = original.id,
            reason = "Corrected note after review",
            replacementType = ResusEventType.ROSC,
            replacementOccurredAtEpochMs = original.occurredAtEpochMs,
            replacementNotes = "corrected",
            recordedAtEpochMs = now,
        )
        assertThat(EventValidator.validateCorrection(base, original, start)).isEmpty()
        assertThat(EventValidator.validateCorrection(base.copy(reason = ""), original, start).map { it.code })
            .contains(EventValidationCode.CORRECTION_REASON_REQUIRED)
        assertThat(EventValidator.validateCorrection(base.copy(correctedEventId = "missing"), null, start).map { it.code })
            .contains(EventValidationCode.CORRECTION_TARGET_INVALID)
        assertThat(EventValidator.validateCorrection(base.copy(correctedEventId = correctionEvent.id), correctionEvent, start).map { it.code })
            .contains(EventValidationCode.CORRECTION_TARGET_CORRECTION)
        assertThat(EventValidator.validateCorrection(base.copy(replacementType = ResusEventType.CORRECTION), original, start).map { it.code })
            .contains(EventValidationCode.CORRECTION_TYPE_NOT_ALLOWED)
    }

    @Test
    fun projectionKeepsOriginalsAndAppliesLatestLinkedCorrection() {
        val original = recorded(sequence = 1, id = "original", type = ResusEventType.CPR_STARTED, notes = "original note")
        val unrelated = recorded(sequence = 2, id = "unrelated", type = ResusEventType.ROSC, occurred = start + 20_000)
        val first = correction(sequence = 3, id = "corr1", target = original, reason = "first", notes = "first corrected", occurred = original.occurredAtEpochMs)
        val second = correction(sequence = 4, id = "corr2", target = original, reason = "second", notes = "second corrected", occurred = original.occurredAtEpochMs + 2_000)
        val orphan = correction(sequence = 5, id = "orphan", target = original.copy(id = "missing"), reason = "orphan", notes = "none", occurred = start + 1_000)
        val projection = EventAudit.project(listOf(second, unrelated, original, orphan, first))

        assertThat(projection.raw.map { it.sequence }).containsExactly(1L, 2L, 3L, 4L, 5L).inOrder()
        assertThat(projection.effective).hasSize(2)
        val effective = projection.effective.first { it.original.id == "original" }
        assertThat(effective.notes).isEqualTo("second corrected")
        assertThat(effective.occurredAtEpochMs).isEqualTo(original.occurredAtEpochMs + 2_000)
        assertThat(effective.original.notes).isEqualTo("original note")
        assertThat(effective.original.details).isEqualTo(original.details)
        assertThat(effective.corrections.map { it.id }).containsExactly("corr1", "corr2").inOrder()
        assertThat(effective.wasCorrected).isTrue()
        assertThat(effective.latestCorrection?.id).isEqualTo("corr2")
        assertThat(projection.effective.map { it.original.id }).containsExactly("original", "unrelated").inOrder()
        assertThat(projection.orphanCorrections.map { it.id }).containsExactly("orphan")
    }

    @Test
    fun auditHasherIsDeterministicLengthPrefixedAndTamperSensitive() {
        val base = AuditHasher.hash(
            EventAudit.GENESIS_HASH, "id", "session", 1, ResusEventType.ROSC, 10, 20,
            EventSource.QUICK_SHORTCUT, null, "details", "notes",
        )
        val repeat = AuditHasher.hash(
            EventAudit.GENESIS_HASH, "id", "session", 1, ResusEventType.ROSC, 10, 20,
            EventSource.QUICK_SHORTCUT, null, "details", "notes",
        )
        assertThat(base).isEqualTo(repeat)
        assertThat(base).hasLength(64)
        assertThat(
            AuditHasher.hash(
                EventAudit.GENESIS_HASH, "id", "session", 1, ResusEventType.ROSC, 10, 20,
                EventSource.QUICK_SHORTCUT, null, "details!", "notes",
            ),
        ).isNotEqualTo(base)
        assertThat(
            AuditHasher.hash(
                EventAudit.GENESIS_HASH, "id", "session", 1, ResusEventType.ROSC, 10, 20,
                EventSource.QUICK_SHORTCUT, null, "details", "notes ",
            ),
        ).isNotEqualTo(base)
        // Concatenation ambiguity is removed by length-prefixing each field.
        val one = AuditHasher.hash("prev", "ab", "c", 1, ResusEventType.ROSC, 10, 20, EventSource.QUICK_SHORTCUT, null, "d", "n")
        val two = AuditHasher.hash("prev", "a", "bc", 1, ResusEventType.ROSC, 10, 20, EventSource.QUICK_SHORTCUT, null, "d", "n")
        assertThat(one).isNotEqualTo(two)
    }

    private fun recorded(
        sequence: Long,
        id: String = "event-$sequence",
        type: ResusEventType,
        occurred: Long = start + 5_000,
        notes: String = "",
        details: Map<String, String> = emptyMap(),
    ): RecordedEvent = RecordedEvent(
        id = id,
        sessionId = "session",
        sequence = sequence,
        type = type,
        occurredAtEpochMs = occurred,
        recordedAtEpochMs = now,
        source = if (type == ResusEventType.CORRECTION) EventSource.CORRECTION else EventSource.DETAIL_FORM,
        details = details,
        notes = notes,
        previousHash = "prev",
        hash = "hash-$sequence",
    )

    private fun correction(
        sequence: Long,
        id: String,
        target: RecordedEvent,
        reason: String,
        notes: String,
        occurred: Long,
    ): RecordedEvent {
        val payload = CorrectionPayload(
            correctedEventId = target.id,
            reason = reason,
            replacementType = target.type,
            replacementOccurredAtEpochMs = occurred,
            replacementNotes = notes,
            replacementDetails = target.details,
        )
        return RecordedEvent(
            id = id,
            sessionId = "session",
            sequence = sequence,
            type = ResusEventType.CORRECTION,
            occurredAtEpochMs = occurred,
            recordedAtEpochMs = now,
            source = EventSource.CORRECTION,
            correction = payload,
            correctsEventId = target.id,
            previousHash = "prev",
            hash = "hash-$sequence",
        )
    }
}
