package com.gytech.gyresus.data

import androidx.room.withTransaction
import com.gytech.gyresus.protocol.AuditHasher
import com.gytech.gyresus.protocol.CorrectionDraft
import com.gytech.gyresus.protocol.CorrectionPayload
import com.gytech.gyresus.protocol.EngineSnapshot
import com.gytech.gyresus.protocol.EventAudit
import com.gytech.gyresus.protocol.EventDetailKeys
import com.gytech.gyresus.protocol.EventDetailValues
import com.gytech.gyresus.protocol.EventDraft
import com.gytech.gyresus.protocol.EventPayload
import com.gytech.gyresus.protocol.EventSource
import com.gytech.gyresus.protocol.EventValidator
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.ProtocolDefinition
import com.gytech.gyresus.protocol.ProtocolIntendedUse
import com.gytech.gyresus.protocol.RecordedEvent
import com.gytech.gyresus.protocol.ResusEventType
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.protocol.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Local source of truth. No network, analytics or cloud sync is involved.
 *
 * The append method is the only event-write path. Originals and corrections are appended in the
 * same Room transaction that advances the session chain head and sequence.
 */
class SessionRepository(
    private val database: GyResusDatabase,
    private val cipher: PayloadCipher,
    private val sessionIdFactory: () -> String = { UUID.randomUUID().toString() },
    private val json: Json = Json {
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
    },
) {
    private val sessionDao = database.sessionDao()
    private val eventDao = database.eventDao()

    fun observeSessions(): Flow<List<SessionRecord>> =
        sessionDao.observeAll().map { entities ->
            try {
                entities.map(::toRecord)
            } catch (error: StorageException) {
                throw error
            } catch (error: Exception) {
                throw StorageException("Unable to load session history", error)
            }
        }

    fun observeEvents(sessionId: String): Flow<List<RecordedEvent>> =
        eventDao.observeForSession(sessionId).map { entities -> entities.map(::decodeEvent) }

    fun observeAllEvents(): Flow<List<RecordedEvent>> =
        eventDao.observeAll().map { entities -> entities.map(::decodeEvent) }

    suspend fun getSession(sessionId: String): SessionRecord? {
        val entity = try {
            sessionDao.getById(sessionId)
        } catch (error: Exception) {
            throw StorageException("Unable to read session", error)
        } ?: return null
        return toRecord(entity)
    }

    suspend fun getActiveSession(): SessionRecord? {
        val entity = try {
            sessionDao.getActive()
        } catch (error: Exception) {
            throw StorageException("Unable to read active session", error)
        } ?: return null
        return toRecord(entity)
    }

    suspend fun getAllSessions(): List<SessionRecord> {
        val entities = try {
            sessionDao.getAll()
        } catch (error: Exception) {
            throw StorageException("Unable to read session history", error)
        }
        return entities.map(::toRecord)
    }

    suspend fun getEvents(sessionId: String): List<RecordedEvent> {
        val entities = try {
            eventDao.getForSession(sessionId)
        } catch (error: Exception) {
            throw StorageException("Unable to read session events", error)
        }
        return entities.map(::decodeEvent)
    }

    suspend fun createSession(
        kind: SessionKind,
        mode: SessionMode,
        category: PatientCategory,
        definition: ProtocolDefinition,
        nowMonotonicMs: Long,
        nowWallMs: Long,
        bootCount: Int?,
        sessionId: String = sessionIdFactory(),
    ): SessionRecord {
        require(kind == SessionKind.TRAINING || definition.intendedUse != ProtocolIntendedUse.TRAINING_ONLY) {
            "A training-only protocol cannot back a real-session record"
        }
        require(kind != SessionKind.TRAINING || (mode == SessionMode.TRAINING && definition.intendedUse == ProtocolIntendedUse.TRAINING_ONLY)) {
            "Training records must use TRAINING mode and a training-only protocol"
        }
        require(kind != SessionKind.REAL || mode != SessionMode.TRAINING) {
            "A real record cannot use TRAINING mode"
        }
        val snapshot = com.gytech.gyresus.protocol.ProtocolSessionEngine.newSnapshot(
            sessionId = sessionId,
            kind = kind,
            mode = mode,
            category = category,
            definition = definition,
            nowMonotonicMs = nowMonotonicMs,
            nowWallMs = nowWallMs,
            bootCount = bootCount,
        )
        val entity = SessionEntity(
            id = sessionId,
            kind = kind.name,
            mode = mode.name,
            category = category.name,
            protocolId = definition.id,
            protocolVersion = definition.version,
            protocolTitleKey = definition.titleKey,
            startedAtEpochMs = nowWallMs,
            endedAtEpochMs = null,
            status = SessionStatus.ACTIVE.name,
            endReasonCipher = null,
            endHandoverCipher = null,
            engineSnapshotJson = json.encodeToString(snapshot),
            nextEventSequence = 1L,
            lastEventHash = EventAudit.GENESIS_HASH,
            timingConfidence = snapshot.timingConfidence.name,
            createdAtEpochMs = nowWallMs,
            updatedAtEpochMs = nowWallMs,
        )
        try {
            database.withTransaction {
                val active = sessionDao.getActive()
                if (active != null) throw ActiveSessionExistsException(active.id)
                sessionDao.insert(entity)
            }
        } catch (error: ActiveSessionExistsException) {
            throw error
        } catch (error: Exception) {
            throw StorageException("Unable to create the session on this device", error)
        }
        return toRecord(entity)
    }

    suspend fun saveEngineCheckpoint(snapshot: EngineSnapshot, updatedAtEpochMs: Long) {
        if (snapshot.ended) return
        val encoded = json.encodeToString(snapshot)
        try {
            val updated = sessionDao.updateEngineCheckpoint(
                id = snapshot.sessionId,
                snapshotJson = encoded,
                confidence = snapshot.timingConfidence.name,
                updatedAt = updatedAtEpochMs,
            )
            if (updated == 0) throw StorageException("Session checkpoint was not saved because the session is no longer active")
        } catch (error: StorageException) {
            throw error
        } catch (error: Exception) {
            throw StorageException("Unable to save session checkpoint", error)
        }
    }

    suspend fun completeSession(
        sessionId: String,
        snapshot: EngineSnapshot,
        endReason: String,
        handoverNotes: String,
        nowEpochMs: Long,
    ): SessionRecord {
        require(endReason.isNotBlank()) { "A documented end reason is required" }
        require(snapshot.ended) { "Ended snapshot required" }
        val reasonCipher = cipher.encrypt(endReason.trim(), AAD_END_REASON)
        val handoverCipher = handoverNotes.trim().takeIf { it.isNotEmpty() }?.let { cipher.encrypt(it, AAD_HANDOVER) }
        val encoded = json.encodeToString(snapshot)
        try {
            val updated = sessionDao.complete(
                id = sessionId,
                endedAt = snapshot.endedAtEpochMs ?: nowEpochMs,
                reasonCipher = reasonCipher,
                handoverCipher = handoverCipher,
                snapshotJson = encoded,
                confidence = snapshot.timingConfidence.name,
                updatedAt = nowEpochMs,
            )
            if (updated == 0) {
                val existing = sessionDao.getById(sessionId) ?: throw SessionNotFoundException(sessionId)
                throw SessionAlreadyCompletedException(existing.id)
            }
        } catch (error: SessionNotFoundException) {
            throw error
        } catch (error: SessionAlreadyCompletedException) {
            throw error
        } catch (error: Exception) {
            throw StorageException("Unable to save the completed session", error)
        }
        return getSession(sessionId) ?: throw SessionNotFoundException(sessionId)
    }

    suspend fun appendEvent(draft: EventDraft): RecordedEvent {
        try {
            return database.withTransaction {
                val session = sessionDao.getActive() ?: throw SessionNotFoundException("active")
                if (session.status != SessionStatus.ACTIVE.name) {
                    throw SessionAlreadyCompletedException(session.id)
                }
                val issues = EventValidator.validateDraft(
                    draft = draft,
                    sessionStartedAtEpochMs = session.startedAtEpochMs,
                    nowEpochMs = draft.recordedAtEpochMs,
                )
                if (issues.isNotEmpty()) throw EventValidationException(issues)
                val normalizedDetails = normalizeDetails(draft.type, draft.details)
                val payload = EventPayload(details = normalizedDetails)
                val detailsCipher = cipher.encrypt(json.encodeToString(payload), AAD_EVENT_DETAILS)
                val notesCipher = cipher.encrypt(draft.notes.trim(), AAD_EVENT_NOTES)
                val sequence = session.nextEventSequence
                val id = UUID.randomUUID().toString()
                val hash = AuditHasher.hash(
                    previousHash = session.lastEventHash,
                    id = id,
                    sessionId = session.id,
                    sequence = sequence,
                    type = draft.type,
                    occurredAtEpochMs = draft.occurredAtEpochMs,
                    recordedAtEpochMs = draft.recordedAtEpochMs,
                    source = draft.source,
                    correctsEventId = null,
                    detailsCipher = detailsCipher,
                    notesCipher = notesCipher,
                )
                val entity = EventEntity(
                    sessionId = session.id,
                    sequence = sequence,
                    id = id,
                    type = draft.type.name,
                    occurredAtEpochMs = draft.occurredAtEpochMs,
                    recordedAtEpochMs = draft.recordedAtEpochMs,
                    source = draft.source.name,
                    detailsCipher = detailsCipher,
                    notesCipher = notesCipher,
                    correctsEventId = null,
                    previousHash = session.lastEventHash,
                    hash = hash,
                )
                eventDao.insert(entity)
                sessionDao.update(
                    session.copy(
                        nextEventSequence = sequence + 1,
                        lastEventHash = hash,
                        updatedAtEpochMs = draft.recordedAtEpochMs,
                    ),
                )
                RecordedEvent(
                    id = id,
                    sessionId = session.id,
                    sequence = sequence,
                    type = draft.type,
                    occurredAtEpochMs = draft.occurredAtEpochMs,
                    recordedAtEpochMs = draft.recordedAtEpochMs,
                    source = draft.source,
                    details = normalizedDetails,
                    notes = draft.notes.trim(),
                    previousHash = session.lastEventHash,
                    hash = hash,
                )
            }
        } catch (error: EventValidationException) {
            throw error
        } catch (error: SessionNotFoundException) {
            throw error
        } catch (error: SessionAlreadyCompletedException) {
            throw error
        } catch (error: CipherException) {
            throw StorageException(error.message ?: "Record encryption failed", error)
        } catch (error: StorageException) {
            throw error
        } catch (error: Exception) {
            throw StorageException("Unable to record the event", error)
        }
    }

    suspend fun appendCorrection(draft: CorrectionDraft): RecordedEvent {
        try {
            return database.withTransaction {
                val targetEntity = eventDao.getById(draft.correctedEventId)
                    ?: throw EventValidationException(
                        listOf(com.gytech.gyresus.protocol.EventValidationIssue("correctedEventId", com.gytech.gyresus.protocol.EventValidationCode.CORRECTION_TARGET_INVALID)),
                    )
                val session = sessionDao.getById(targetEntity.sessionId)
                    ?: throw SessionNotFoundException(targetEntity.sessionId)
                val target = decodeEvent(targetEntity)
                val issues = EventValidator.validateCorrection(
                    draft = draft,
                    target = target,
                    sessionStartedAtEpochMs = session.startedAtEpochMs,
                )
                if (issues.isNotEmpty()) throw EventValidationException(issues)
                val normalized = normalizeDetails(draft.replacementType, draft.replacementDetails)
                val payload = EventPayload(
                    details = emptyMap(),
                    correction = CorrectionPayload(
                        correctedEventId = target.id,
                        reason = draft.reason.trim(),
                        replacementType = draft.replacementType,
                        replacementOccurredAtEpochMs = draft.replacementOccurredAtEpochMs,
                        replacementNotes = draft.replacementNotes.trim(),
                        replacementDetails = normalized,
                    ),
                )
                val detailsCipher = cipher.encrypt(json.encodeToString(payload), AAD_EVENT_DETAILS)
                val notesCipher = cipher.encrypt("", AAD_EVENT_NOTES)
                val sequence = session.nextEventSequence
                val id = UUID.randomUUID().toString()
                val hash = AuditHasher.hash(
                    previousHash = session.lastEventHash,
                    id = id,
                    sessionId = session.id,
                    sequence = sequence,
                    type = ResusEventType.CORRECTION,
                    occurredAtEpochMs = draft.replacementOccurredAtEpochMs,
                    recordedAtEpochMs = draft.recordedAtEpochMs,
                    source = EventSource.CORRECTION,
                    correctsEventId = target.id,
                    detailsCipher = detailsCipher,
                    notesCipher = notesCipher,
                )
                val entity = EventEntity(
                    sessionId = session.id,
                    sequence = sequence,
                    id = id,
                    type = ResusEventType.CORRECTION.name,
                    occurredAtEpochMs = draft.replacementOccurredAtEpochMs,
                    recordedAtEpochMs = draft.recordedAtEpochMs,
                    source = EventSource.CORRECTION.name,
                    detailsCipher = detailsCipher,
                    notesCipher = notesCipher,
                    correctsEventId = target.id,
                    previousHash = session.lastEventHash,
                    hash = hash,
                )
                eventDao.insert(entity)
                sessionDao.update(
                    session.copy(
                        nextEventSequence = sequence + 1,
                        lastEventHash = hash,
                        updatedAtEpochMs = draft.recordedAtEpochMs,
                    ),
                )
                RecordedEvent(
                    id = id,
                    sessionId = session.id,
                    sequence = sequence,
                    type = ResusEventType.CORRECTION,
                    occurredAtEpochMs = draft.replacementOccurredAtEpochMs,
                    recordedAtEpochMs = draft.recordedAtEpochMs,
                    source = EventSource.CORRECTION,
                    notes = "",
                    correction = payload.correction,
                    correctsEventId = target.id,
                    previousHash = session.lastEventHash,
                    hash = hash,
                )
            }
        } catch (error: EventValidationException) {
            throw error
        } catch (error: SessionNotFoundException) {
            throw error
        } catch (error: CipherException) {
            throw StorageException(error.message ?: "Record encryption failed", error)
        } catch (error: StorageException) {
            throw error
        } catch (error: Exception) {
            throw StorageException("Unable to append the correction", error)
        }
    }

    suspend fun getSessionDetail(
        sessionId: String,
        nowEpochMs: Long,
    ): SessionDetail? {
        val session = getSession(sessionId) ?: return null
        val raw = try {
            eventDao.getForSession(sessionId).map(::decodeEvent)
        } catch (error: StorageException) {
            throw error
        } catch (error: Exception) {
            throw StorageException("Unable to decode session events", error)
        }
        return SessionDetail(
            session = session,
            events = raw,
            projection = EventAudit.project(raw),
            integrity = verifyIntegrity(sessionId, nowEpochMs),
        )
    }

    /**
     * Recomputes every link and authenticates every encrypted payload. This detects accidental or
     * casual tampering and storage corruption; it is not a remote attestation or tamper-proof log.
     */
    suspend fun verifyIntegrity(sessionId: String, nowEpochMs: Long): IntegrityReport {
        val sessionEntity = sessionDao.getById(sessionId)
        val allEntities = eventDao.getForSession(sessionId)
        val problems = mutableListOf<String>()
        if (sessionEntity == null) {
            return IntegrityReport(false, allEntities.size, listOf("Session metadata is missing"), nowEpochMs)
        }
        var expectedSequence = 1L
        var expectedPrevious = EventAudit.GENESIS_HASH
        val earlierEvents = mutableMapOf<String, ResusEventType>()
        for (entity in allEntities) {
            if (entity.sessionId != sessionId) problems += "Event ${entity.sequence}: wrong session id"
            if (entity.sequence != expectedSequence) {
                problems += "Sequence gap or duplicate near ${entity.sequence} (expected $expectedSequence)"
            }
            if (entity.previousHash != expectedPrevious) {
                problems += "Event ${entity.sequence}: previous-hash link does not match"
            }
            val eventType = runCatching { ResusEventType.valueOf(entity.type) }.getOrNull()
            val source = runCatching { EventSource.valueOf(entity.source) }.getOrNull()
            if (eventType == null) {
                problems += "Event ${entity.sequence}: unknown event type"
            }
            if (source == null) {
                problems += "Event ${entity.sequence}: unknown event source"
            }
            val recalculated = AuditHasher.hash(
                previousHash = entity.previousHash,
                id = entity.id,
                sessionId = entity.sessionId,
                sequence = entity.sequence,
                type = eventType ?: ResusEventType.NOTE,
                occurredAtEpochMs = entity.occurredAtEpochMs,
                recordedAtEpochMs = entity.recordedAtEpochMs,
                source = source ?: EventSource.DETAIL_FORM,
                correctsEventId = entity.correctsEventId,
                detailsCipher = entity.detailsCipher,
                notesCipher = entity.notesCipher,
            )
            if (recalculated != entity.hash) {
                problems += "Event ${entity.sequence}: chain hash does not match its contents"
            }
            try {
                val payload = json.decodeFromString<EventPayload>(cipher.decrypt(entity.detailsCipher, AAD_EVENT_DETAILS))
                cipher.decrypt(entity.notesCipher, AAD_EVENT_NOTES)
                if (eventType == ResusEventType.CORRECTION) {
                    val correction = payload.correction
                    if (correction == null || correction.correctedEventId != entity.correctsEventId) {
                        problems += "Event ${entity.sequence}: correction reference mismatch"
                    } else {
                        val targetType = earlierEvents[correction.correctedEventId]
                        if (targetType == null) {
                            problems += "Event ${entity.sequence}: correction refers to an event that is not earlier in this session"
                        } else if (targetType == ResusEventType.CORRECTION) {
                            problems += "Event ${entity.sequence}: correction refers to another correction"
                        }
                    }
                } else if (payload.correction != null || entity.correctsEventId != null) {
                    problems += "Event ${entity.sequence}: original event carries correction metadata"
                }
            } catch (_: Exception) {
                problems += "Event ${entity.sequence}: encrypted payload failed authentication"
            }
            earlierEvents[entity.id] = eventType ?: ResusEventType.NOTE
            expectedPrevious = entity.hash
            expectedSequence = entity.sequence + 1
        }
        if (sessionEntity.lastEventHash != expectedPrevious) {
            problems += "Session chain head does not match the last event"
        }
        if (sessionEntity.nextEventSequence != expectedSequence) {
            problems += "Session next sequence does not match the event count"
        }
        if (allEntities.map { it.id }.distinct().size != allEntities.size) {
            problems += "Duplicate event ids detected"
        }
        return IntegrityReport(
            valid = problems.isEmpty(),
            checkedEvents = allEntities.size,
            problems = problems,
            verifiedAtEpochMs = nowEpochMs,
        )
    }

    suspend fun runDatabaseIntegrityCheck(): DatabaseCheckResult = withContext(Dispatchers.IO) {
        try {
            val cursor = database.openHelper.readableDatabase.query("PRAGMA integrity_check")
            cursor.use {
                val ok = it.moveToFirst() && it.getString(0).equals("ok", ignoreCase = true)
                DatabaseCheckResult(ok, if (ok) "SQLite integrity_check: ok" else "SQLite integrity_check reported a problem")
            }
        } catch (error: Exception) {
            DatabaseCheckResult(false, error.message ?: "SQLite integrity check could not run")
        }
    }

    private fun toRecord(entity: SessionEntity): SessionRecord {
        try {
            val snapshot = json.decodeFromString<EngineSnapshot>(entity.engineSnapshotJson)
            val record = SessionRecord(
                id = entity.id,
                kind = SessionKind.valueOf(entity.kind),
                mode = SessionMode.valueOf(entity.mode),
                category = PatientCategory.valueOf(entity.category),
                protocolId = entity.protocolId,
                protocolVersion = entity.protocolVersion,
                protocolTitleKey = entity.protocolTitleKey,
                startedAtEpochMs = entity.startedAtEpochMs,
                endedAtEpochMs = entity.endedAtEpochMs,
                status = SessionStatus.valueOf(entity.status),
                endReason = entity.endReasonCipher?.let { cipher.decrypt(it, AAD_END_REASON) },
                endHandover = entity.endHandoverCipher?.let { cipher.decrypt(it, AAD_HANDOVER) },
                snapshot = snapshot,
                nextEventSequence = entity.nextEventSequence,
                lastEventHash = entity.lastEventHash,
                createdAtEpochMs = entity.createdAtEpochMs,
                updatedAtEpochMs = entity.updatedAtEpochMs,
            )
            if (snapshot.sessionId != record.id) {
                throw StorageException("Session timing snapshot belongs to a different session")
            }
            return record
        } catch (error: StorageException) {
            throw error
        } catch (error: Exception) {
            throw StorageException("Unable to decrypt or decode a session", error)
        }
    }

    private fun decodeEvent(entity: EventEntity): RecordedEvent {
        try {
            val type = ResusEventType.valueOf(entity.type)
            val source = EventSource.valueOf(entity.source)
            val payload = json.decodeFromString<EventPayload>(cipher.decrypt(entity.detailsCipher, AAD_EVENT_DETAILS))
            val notes = cipher.decrypt(entity.notesCipher, AAD_EVENT_NOTES)
            if (type == ResusEventType.CORRECTION && payload.correction == null) {
                throw StorageException("Correction event is missing its correction payload")
            }
            return RecordedEvent(
                id = entity.id,
                sessionId = entity.sessionId,
                sequence = entity.sequence,
                type = type,
                occurredAtEpochMs = entity.occurredAtEpochMs,
                recordedAtEpochMs = entity.recordedAtEpochMs,
                source = source,
                details = payload.details,
                notes = notes,
                correction = payload.correction,
                correctsEventId = entity.correctsEventId,
                previousHash = entity.previousHash,
                hash = entity.hash,
            )
        } catch (error: StorageException) {
            throw error
        } catch (error: Exception) {
            throw StorageException("Unable to decrypt an event payload", error)
        }
    }

    private fun normalizeDetails(
        type: ResusEventType,
        details: Map<String, String>,
    ): Map<String, String> {
        val normalized = linkedMapOf<String, String>()
        for ((key, value) in details) {
            val trimmed = value.trim()
            if (trimmed.isNotEmpty()) normalized[key] = trimmed
        }
        if (type == ResusEventType.SHOCK_DELIVERED) {
            if (normalized[EventDetailKeys.ENERGY_KNOWN] != EventDetailValues.TRUE) {
                normalized.remove(EventDetailKeys.ENERGY_JOULES)
                normalized[EventDetailKeys.ENERGY_KNOWN] = EventDetailValues.FALSE
            }
        }
        return normalized
    }

    companion object {
        const val AAD_EVENT_DETAILS = "gyresus.event.details.v1"
        const val AAD_EVENT_NOTES = "gyresus.event.notes.v1"
        const val AAD_END_REASON = "gyresus.session.end-reason.v1"
        const val AAD_HANDOVER = "gyresus.session.handover.v1"
    }
}
