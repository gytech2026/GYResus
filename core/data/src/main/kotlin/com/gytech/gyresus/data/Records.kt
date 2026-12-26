package com.gytech.gyresus.data

import com.gytech.gyresus.protocol.AuditProjection
import com.gytech.gyresus.protocol.EngineSnapshot
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.RecordedEvent
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.protocol.SessionStatus

data class SessionRecord(
    val id: String,
    val kind: SessionKind,
    val mode: SessionMode,
    val category: PatientCategory,
    val protocolId: String,
    val protocolVersion: String,
    val protocolTitleKey: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
    val status: SessionStatus,
    val endReason: String?,
    val endHandover: String?,
    val snapshot: EngineSnapshot,
    val nextEventSequence: Long,
    val lastEventHash: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
) {
    val isTraining: Boolean get() = kind == SessionKind.TRAINING

    fun elapsedMsAt(nowMonotonicMs: Long): Long {
        if (status == SessionStatus.COMPLETED) {
            return snapshot.totalElapsedAtEndMs ?: snapshot.elapsedAtAnchorMs
        }
        return snapshot.elapsedAtAnchorMs + (nowMonotonicMs - snapshot.monotonicAnchorMs).coerceAtLeast(0L)
    }

    val recordedDurationMs: Long
        get() = snapshot.totalElapsedAtEndMs ?: snapshot.elapsedAtAnchorMs
}

data class IntegrityReport(
    val valid: Boolean,
    val checkedEvents: Int,
    val problems: List<String>,
    val verifiedAtEpochMs: Long,
)

data class SessionDetail(
    val session: SessionRecord,
    val events: List<RecordedEvent>,
    val projection: AuditProjection,
    val integrity: IntegrityReport,
)

data class DatabaseCheckResult(
    val ok: Boolean,
    val detail: String,
)

class StorageException(message: String, cause: Throwable? = null) : Exception(message, cause)
class ActiveSessionExistsException(sessionId: String) : Exception("An active session already exists: $sessionId")
class SessionNotFoundException(sessionId: String) : Exception("Session not found: $sessionId")
class SessionAlreadyCompletedException(sessionId: String) : Exception("Session is already completed: $sessionId")

class EventValidationException(
    val issues: List<com.gytech.gyresus.protocol.EventValidationIssue>,
) : Exception("Event validation failed: ${issues.joinToString { "${it.field}:${it.code}" }}")

