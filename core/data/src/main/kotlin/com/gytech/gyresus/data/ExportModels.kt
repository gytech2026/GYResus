package com.gytech.gyresus.data

import com.gytech.gyresus.protocol.CorrectionPayload
import com.gytech.gyresus.protocol.EventDetailKeys
import com.gytech.gyresus.protocol.EventDetailValues
import com.gytech.gyresus.protocol.RecordedEvent
import com.gytech.gyresus.protocol.ResusEventType
import com.gytech.gyresus.protocol.SessionKind
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

object ExportText {
    private val timestamp: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).withZone(ZoneOffset.UTC)

    fun timestamp(epochMs: Long): String = timestamp.format(Instant.ofEpochMilli(epochMs))
    fun timestampShort(epochMs: Long): String =
        DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US).withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(epochMs)) + " UTC"

    fun duration(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L)) / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        else String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun recordClass(kind: SessionKind): String =
        if (kind == SessionKind.TRAINING) "TRAINING_SIMULATION" else "REAL_RECORD"

    fun eventType(type: ResusEventType): String = when (type) {
        ResusEventType.RESUSCITATION_STARTED -> "Resuscitation started"
        ResusEventType.CPR_STARTED -> "CPR started"
        ResusEventType.CPR_PAUSED -> "CPR paused"
        ResusEventType.CPR_RESUMED -> "CPR resumed"
        ResusEventType.AED_ATTACHED -> "AED attached"
        ResusEventType.AED_ANALYSIS_RECORDED -> "AED analysis recorded"
        ResusEventType.SHOCK_DELIVERED -> "Shock delivered"
        ResusEventType.MEDICATION_PREPARED -> "Medication prepared"
        ResusEventType.MEDICATION_ADMINISTERED -> "Medication administered"
        ResusEventType.ADVANCED_AIRWAY_ESTABLISHED -> "Advanced airway established"
        ResusEventType.RHYTHM_ASSESSED -> "Rhythm assessed"
        ResusEventType.ROSC -> "ROSC recorded"
        ResusEventType.HANDOVER -> "Handover"
        ResusEventType.RESUSCITATION_ENDED -> "Resuscitation ended"
        ResusEventType.NOTE -> "Free-text note"
        ResusEventType.CORRECTION -> "Correction"
    }

    fun detailLines(type: ResusEventType, details: Map<String, String>): List<String> {
        val lines = mutableListOf<String>()
        fun add(label: String, key: String) {
            details[key]?.takeIf { it.isNotBlank() }?.let { lines += "$label: $it" }
        }
        when (type) {
            ResusEventType.SHOCK_DELIVERED -> {
                when (details[EventDetailKeys.DEVICE]) {
                    EventDetailValues.DEVICE_AED -> lines += "Device: AED"
                    EventDetailValues.DEVICE_MANUAL -> lines += "Device: Manual defibrillator"
                    else -> lines += "Device: not recorded"
                }
                if (details[EventDetailKeys.ENERGY_KNOWN] == EventDetailValues.TRUE) {
                    add("Actual energy delivered (J)", EventDetailKeys.ENERGY_JOULES)
                } else {
                    lines += "Actual energy delivered: unknown"
                }
            }
            ResusEventType.AED_ANALYSIS_RECORDED -> {
                val result = when (details[EventDetailKeys.ANALYSIS_RESULT]) {
                    EventDetailValues.ANALYSIS_SHOCK_ADVISED -> "Shock advised"
                    EventDetailValues.ANALYSIS_NON_SHOCKABLE -> "Non-shockable"
                    else -> "Unknown / not recorded"
                }
                lines += "Analysis result: $result"
            }
            ResusEventType.MEDICATION_PREPARED,
            ResusEventType.MEDICATION_ADMINISTERED,
            -> {
                add("Medication", EventDetailKeys.MEDICATION_NAME)
                add("Preparation details", EventDetailKeys.PREPARATION)
                add("Concentration", EventDetailKeys.CONCENTRATION)
                add("Volume (mL)", EventDetailKeys.VOLUME_ML)
                add("Actual dose", EventDetailKeys.DOSE)
                add("Dose unit", EventDetailKeys.DOSE_UNIT)
                add("Route", EventDetailKeys.ROUTE)
            }
            ResusEventType.ADVANCED_AIRWAY_ESTABLISHED -> {
                val airway = when (details[EventDetailKeys.AIRWAY_TYPE]) {
                    EventDetailValues.AIRWAY_ENDOTRACHEAL -> "Endotracheal tube"
                    EventDetailValues.AIRWAY_SUPRAGLOTTIC -> "Supraglottic airway"
                    EventDetailValues.AIRWAY_OTHER -> "Other"
                    else -> "Not recorded"
                }
                lines += "Airway type: $airway"
                add("Airway size / detail", EventDetailKeys.AIRWAY_SIZE)
                add("Confirmation / notes", EventDetailKeys.AIRWAY_CONFIRMATION)
            }
            ResusEventType.RHYTHM_ASSESSED -> add("Rhythm", EventDetailKeys.RHYTHM)
            ResusEventType.RESUSCITATION_ENDED -> add("Reason recorded", EventDetailKeys.END_REASON)
            ResusEventType.HANDOVER -> add("Handed over to", EventDetailKeys.HANDOVER_TO)
            else -> Unit
        }
        // Preserve any additional documented keys without dropping data.
        val displayed = when (type) {
            ResusEventType.SHOCK_DELIVERED -> setOf(
                EventDetailKeys.DEVICE, EventDetailKeys.ENERGY_KNOWN, EventDetailKeys.ENERGY_JOULES,
            )
            ResusEventType.AED_ANALYSIS_RECORDED -> setOf(EventDetailKeys.ANALYSIS_RESULT)
            ResusEventType.MEDICATION_PREPARED,
            ResusEventType.MEDICATION_ADMINISTERED,
            -> setOf(
                EventDetailKeys.MEDICATION_NAME, EventDetailKeys.PREPARATION, EventDetailKeys.CONCENTRATION,
                EventDetailKeys.VOLUME_ML, EventDetailKeys.DOSE, EventDetailKeys.DOSE_UNIT, EventDetailKeys.ROUTE,
            )
            ResusEventType.ADVANCED_AIRWAY_ESTABLISHED -> setOf(
                EventDetailKeys.AIRWAY_TYPE, EventDetailKeys.AIRWAY_SIZE, EventDetailKeys.AIRWAY_CONFIRMATION,
            )
            ResusEventType.RHYTHM_ASSESSED -> setOf(EventDetailKeys.RHYTHM)
            ResusEventType.RESUSCITATION_ENDED -> setOf(EventDetailKeys.END_REASON)
            ResusEventType.HANDOVER -> setOf(EventDetailKeys.HANDOVER_TO)
            else -> emptySet()
        }
        details.filterKeys { it !in displayed }.forEach { (key, value) -> lines += "$key: $value" }
        return lines
    }

    fun correctionLines(correction: CorrectionPayload): List<String> {
        val lines = mutableListOf<String>()
        lines += "Corrects event: ${correction.correctedEventId}"
        lines += "Correction reason: ${correction.reason}"
        lines += "Replacement type: ${eventType(correction.replacementType)}"
        lines += "Replacement occurrence: ${timestamp(correction.replacementOccurredAtEpochMs)}"
        lines += detailLines(correction.replacementType, correction.replacementDetails)
        if (correction.replacementNotes.isNotBlank()) lines += "Replacement notes: ${correction.replacementNotes}"
        return lines
    }
}

object CsvExport {
    private val columns = listOf(
        "record_class", "session_id", "protocol_id", "protocol_version", "patient_category", "session_mode",
        "session_started_utc", "session_ended_utc", "duration_ms", "end_reason", "end_handover",
        "event_sequence", "event_id", "event_type", "occurred_at_utc", "recorded_at_utc", "source",
        "corrects_event_id", "details", "notes", "previous_hash", "hash",
    )

    fun format(details: List<SessionDetail>): String {
        val rows = mutableListOf<List<String>>()
        rows += columns
        for (detail in details) {
            val session = detail.session
            val common = listOf(
                ExportText.recordClass(session.kind),
                session.id,
                session.protocolId,
                session.protocolVersion,
                session.category.name,
                session.mode.name,
                ExportText.timestamp(session.startedAtEpochMs),
                session.endedAtEpochMs?.let(ExportText::timestamp).orEmpty(),
                session.recordedDurationMs.toString(),
                session.endReason.orEmpty(),
                session.endHandover.orEmpty(),
            )
            val events = detail.projection.raw
            if (events.isEmpty()) {
                rows += common + List(11) { "" }
            } else {
                for (event in events) {
                    val correction = event.correction
                    val detailsText = if (event.type == ResusEventType.CORRECTION && correction != null) {
                        ExportText.correctionLines(correction).joinToString("; ")
                    } else {
                        ExportText.detailLines(event.type, event.details).joinToString("; ")
                    }
                    rows += common + listOf(
                        event.sequence.toString(),
                        event.id,
                        event.type.name,
                        ExportText.timestamp(event.occurredAtEpochMs),
                        ExportText.timestamp(event.recordedAtEpochMs),
                        event.source.name,
                        event.correctsEventId.orEmpty(),
                        detailsText,
                        event.notes,
                        event.previousHash,
                        event.hash,
                    )
                }
            }
        }
        return rows.joinToString("\r\n") { row -> row.joinToString(",") { escape(it) } } + "\r\n"
    }

    private fun escape(value: String): String {
        val safe = value.replace("\u0000", "")
        return if (safe.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else {
            safe
        }
    }
}

object CsvExportFileName {
    fun forSessions(sessions: List<SessionRecord>): String {
        val prefix = if (sessions.size == 1 && sessions.first().isTraining) "GYResus-TRAINING" else "GYResus-history"
        return "$prefix.csv"
    }
}

@Suppress("unused")
private fun RecordedEvent.exportTypeLabel(): String = ExportText.eventType(type)
