package com.gytech.gyresus.data

import android.content.Context
import androidx.room.Room
import com.google.common.truth.Truth.assertThat
import com.gytech.gyresus.protocol.AuditHasher
import com.gytech.gyresus.protocol.CorrectionDraft
import com.gytech.gyresus.protocol.DocumentationProtocol
import com.gytech.gyresus.protocol.EventDetailKeys
import com.gytech.gyresus.protocol.EventDetailValues
import com.gytech.gyresus.protocol.EventDraft
import com.gytech.gyresus.protocol.EventSource
import com.gytech.gyresus.protocol.EventValidationCode
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.ProtocolSessionEngine
import com.gytech.gyresus.protocol.ResusEventType
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.protocol.SessionStatus
import com.gytech.gyresus.protocol.TrainingProtocols
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * A JVM AES-GCM cipher used only for local Room/Robolectric tests. Device tests exercise the
 * Android Keystore implementation separately.
 */
private class TestAesGcmCipher : PayloadCipher {
    private val key = SecretKeySpec(ByteArray(32) { (it * 7 + 3).toByte() }, "AES")
    private val random = SecureRandom()

    override fun encrypt(plaintext: String, associatedData: String): String {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
        val body = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return "t1:" + Base64.getEncoder().encodeToString(iv + body)
    }

    override fun decrypt(ciphertext: String, associatedData: String): String {
        require(ciphertext.startsWith("t1:")) { "unknown test ciphertext" }
        val packed = Base64.getDecoder().decode(ciphertext.removePrefix("t1:"))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, packed.copyOfRange(0, 12)))
        cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
        return String(cipher.doFinal(packed.copyOfRange(12, packed.size)), Charsets.UTF_8)
    }

    override fun status(): CipherKeyStatus = CipherKeyStatus(ready = true, description = "test-only AES key")
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionRepositoryTest {
    private lateinit var context: Context
    private lateinit var db: GyResusDatabase
    private lateinit var cipher: TestAesGcmCipher
    private lateinit var repository: SessionRepository

    private val monoStart = 10_000L
    private val wallStart = 1_800_000_000_000L

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, GyResusDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cipher = TestAesGcmCipher()
        repository = SessionRepository(db, cipher)
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase("gyresus-reopen-test.db")
    }

    private suspend fun createTraining(
        category: PatientCategory = PatientCategory.ADULT,
        sessionId: String = "test-session",
    ): SessionRecord = repository.createSession(
        kind = SessionKind.TRAINING,
        mode = SessionMode.TRAINING,
        category = category,
        definition = TrainingProtocols.forCategory(category),
        nowMonotonicMs = monoStart,
        nowWallMs = wallStart,
        bootCount = 9,
        sessionId = sessionId,
    )

    @Test
    fun appendOnlyEventsCorrectionsEncryptionAndIntegrityWorkTogether() = runBlocking {
        val session = createTraining()
        assertThat(session.status).isEqualTo(SessionStatus.ACTIVE)
        assertThat(session.nextEventSequence).isEqualTo(1L)
        assertThat(session.lastEventHash).isEqualTo(com.gytech.gyresus.protocol.EventAudit.GENESIS_HASH)

        val cpr = repository.appendEvent(
            EventDraft(
                type = ResusEventType.CPR_STARTED,
                occurredAtEpochMs = wallStart + 1_000,
                recordedAtEpochMs = wallStart + 1_200,
                source = EventSource.QUICK_SHORTCUT,
            ),
        )
        assertThat(cpr.sequence).isEqualTo(1L)
        assertThat(cpr.previousHash).isEqualTo(session.lastEventHash)
        assertThat(cpr.hash).hasLength(64)

        val shock = repository.appendEvent(
            EventDraft(
                type = ResusEventType.SHOCK_DELIVERED,
                occurredAtEpochMs = wallStart + 2_000,
                recordedAtEpochMs = wallStart + 2_100,
                notes = "Actual energy documented",
                details = mapOf(
                    EventDetailKeys.DEVICE to EventDetailValues.DEVICE_MANUAL,
                    EventDetailKeys.ENERGY_KNOWN to EventDetailValues.TRUE,
                    EventDetailKeys.ENERGY_JOULES to "360",
                ),
                source = EventSource.DETAIL_FORM,
            ),
        )
        assertThat(shock.sequence).isEqualTo(2L)
        assertThat(shock.previousHash).isEqualTo(cpr.hash)
        assertThat(shock.details[EventDetailKeys.ENERGY_JOULES]).isEqualTo("360")

        val duplicateTap = repository.appendEvent(
            EventDraft(
                type = ResusEventType.CPR_STARTED,
                occurredAtEpochMs = wallStart + 2_500,
                recordedAtEpochMs = wallStart + 2_600,
                source = EventSource.QUICK_SHORTCUT,
            ),
        )
        assertThat(duplicateTap.id).isNotEqualTo(cpr.id)
        assertThat(duplicateTap.sequence).isEqualTo(3L)
        assertThat(duplicateTap.previousHash).isEqualTo(shock.hash)

        val correction = repository.appendCorrection(
            CorrectionDraft(
                correctedEventId = cpr.id,
                reason = "Details entered after quick tap",
                replacementType = ResusEventType.CPR_STARTED,
                replacementOccurredAtEpochMs = cpr.occurredAtEpochMs,
                replacementNotes = "Pulse felt after compressions",
                replacementDetails = emptyMap(),
                recordedAtEpochMs = wallStart + 3_000,
            ),
        )
        assertThat(correction.sequence).isEqualTo(4L)
        assertThat(correction.type).isEqualTo(ResusEventType.CORRECTION)
        assertThat(correction.correctsEventId).isEqualTo(cpr.id)
        assertThat(correction.correction?.replacementNotes).isEqualTo("Pulse felt after compressions")
        assertThat(correction.previousHash).isEqualTo(duplicateTap.hash)

        val raw = repository.getEvents(session.id)
        assertThat(raw.map { it.id }).containsExactly(cpr.id, shock.id, duplicateTap.id, correction.id).inOrder()
        assertThat(raw.map { it.id }.toSet()).hasSize(4)
        val original = raw.first { it.id == cpr.id }
        assertThat(original.notes).isEmpty()
        assertThat(original.details).isEmpty()
        assertThat(original.hash).isEqualTo(cpr.hash)
        assertThat(original.correction).isNull()
        assertThat(raw.first { it.id == shock.id }.notes).isEqualTo("Actual energy documented")

        val detail = repository.getSessionDetail(session.id, wallStart + 4_000)!!
        assertThat(detail.integrity.valid).isTrue()
        assertThat(detail.integrity.checkedEvents).isEqualTo(4)
        assertThat(detail.integrity.problems).isEmpty()
        val effective = detail.projection.effective.first { it.original.id == cpr.id }
        assertThat(effective.notes).isEqualTo("Pulse felt after compressions")
        assertThat(effective.wasCorrected).isTrue()
        assertThat(effective.original.notes).isEmpty()
        assertThat(detail.projection.effective.count { it.original.id == cpr.id }).isEqualTo(1)
        assertThat(detail.projection.effective.map { it.original.id }).containsExactly(cpr.id, shock.id, duplicateTap.id)

        // The persisted rows are ciphertext, not clear-text clinical notes or energies.
        val cursor = db.openHelper.readableDatabase.query("SELECT detailsCipher, notesCipher, correctsEventId, hash FROM events ORDER BY sequence")
        cursor.use {
            while (it.moveToNext()) {
                val details = it.getString(0)
                val notes = it.getString(1)
                assertThat(details).startsWith("t1:")
                assertThat(notes).startsWith("t1:")
                assertThat(details).doesNotContain("360")
                assertThat(notes).doesNotContain("Pulse felt")
                assertThat(it.getString(3)).hasLength(64)
            }
        }
        assertThat(repository.runDatabaseIntegrityCheck().ok).isTrue()
    }

    @Test
    fun invalidEventRollsBackWithoutAdvancingChainHead() = runBlocking {
        val session = createTraining(sessionId = "rollback-session")
        val badDraft = EventDraft(
            type = ResusEventType.SHOCK_DELIVERED,
            occurredAtEpochMs = wallStart + 1_000,
            recordedAtEpochMs = wallStart + 1_100,
            details = mapOf(EventDetailKeys.ENERGY_KNOWN to EventDetailValues.FALSE),
            source = EventSource.DETAIL_FORM,
        )
        val error = runCatching { repository.appendEvent(badDraft) }.exceptionOrNull()
        assertThat(error).isInstanceOf(EventValidationException::class.java)
        assertThat((error as EventValidationException).issues.map { it.code }).contains(EventValidationCode.SHOCK_DEVICE_REQUIRED)
        val unchanged = repository.getSession(session.id)!!
        assertThat(unchanged.nextEventSequence).isEqualTo(1L)
        assertThat(unchanged.lastEventHash).isEqualTo(com.gytech.gyresus.protocol.EventAudit.GENESIS_HASH)
        assertThat(repository.getEvents(session.id)).isEmpty()

        val valid = repository.appendEvent(
            EventDraft(
                type = ResusEventType.NOTE,
                occurredAtEpochMs = wallStart + 1_500,
                recordedAtEpochMs = wallStart + 1_600,
                notes = "Only a valid statement is appended",
                source = EventSource.DETAIL_FORM,
            ),
        )
        assertThat(valid.sequence).isEqualTo(1L)
        assertThat(repository.getSession(session.id)!!.nextEventSequence).isEqualTo(2L)
    }

    @Test
    fun shockUnknownEnergyNormalizesWithoutInventingValue() = runBlocking {
        createTraining(sessionId = "unknown-energy")
        val unknown = repository.appendEvent(
            EventDraft(
                type = ResusEventType.SHOCK_DELIVERED,
                occurredAtEpochMs = wallStart + 500,
                recordedAtEpochMs = wallStart + 600,
                details = mapOf(
                    EventDetailKeys.DEVICE to EventDetailValues.DEVICE_AED,
                    EventDetailKeys.ENERGY_KNOWN to EventDetailValues.FALSE,
                    EventDetailKeys.ENERGY_JOULES to "999",
                ),
                source = EventSource.DETAIL_FORM,
            ),
        )
        assertThat(unknown.details[EventDetailKeys.DEVICE]).isEqualTo(EventDetailValues.DEVICE_AED)
        assertThat(unknown.details[EventDetailKeys.ENERGY_KNOWN]).isEqualTo(EventDetailValues.FALSE)
        assertThat(unknown.details).doesNotContainKey(EventDetailKeys.ENERGY_JOULES)
    }

    @Test
    fun onlyOneActiveSessionAndRealGovernanceBoundaryAreEnforced() = runBlocking {
        val first = createTraining(sessionId = "active-one")
        val conflict = runCatching { createTraining(sessionId = "active-two") }.exceptionOrNull()
        assertThat(conflict).isInstanceOf(ActiveSessionExistsException::class.java)
        assertThat(repository.getActiveSession()?.id).isEqualTo(first.id)

        val engine = ProtocolSessionEngine(first.snapshot, TrainingProtocols.adult)
        val finished = engine.finish(monoStart + 10_000, wallStart + 10_000)
        repository.completeSession(first.id, finished, "Training scenario ended", "", wallStart + 10_000)
        assertThat(repository.getActiveSession()).isNull()
        val completed = repository.getSession(first.id)!!
        assertThat(completed.status).isEqualTo(SessionStatus.COMPLETED)
        assertThat(completed.endReason).isEqualTo("Training scenario ended")
        assertThat(completed.endedAtEpochMs).isEqualTo(wallStart + 10_000)

        // Training-only content cannot be persisted as a real record.
        val badReal = runCatching {
            repository.createSession(
                SessionKind.REAL, SessionMode.PROFESSIONAL, PatientCategory.ADULT,
                TrainingProtocols.adult, monoStart, wallStart, 9, "bad-real",
            )
        }.exceptionOrNull()
        assertThat(badReal).isInstanceOf(IllegalArgumentException::class.java)
        // Training records must use Training mode and a training-only protocol.
        val badTrainingMode = runCatching {
            repository.createSession(
                SessionKind.TRAINING, SessionMode.BYSTANDER, PatientCategory.ADULT,
                TrainingProtocols.adult, monoStart, wallStart, 9, "bad-training-mode",
            )
        }.exceptionOrNull()
        assertThat(badTrainingMode).isInstanceOf(IllegalArgumentException::class.java)

        val docReal = repository.createSession(
            SessionKind.REAL, SessionMode.PROFESSIONAL, PatientCategory.ADULT,
            DocumentationProtocol.definition, monoStart, wallStart, 9, "doc-real",
        )
        assertThat(docReal.kind).isEqualTo(SessionKind.REAL)
        assertThat(docReal.mode).isEqualTo(SessionMode.PROFESSIONAL)
        assertThat(docReal.category).isEqualTo(PatientCategory.ADULT)
    }

    @Test
    fun completedSessionKeepsEndReasonEncryptedAndAllowsCorrectionsOnly() = runBlocking {
        val session = createTraining(category = PatientCategory.CHILD, sessionId = "completed-session")
        val event = repository.appendEvent(
            EventDraft(
                ResusEventType.HANDOVER,
                occurredAtEpochMs = wallStart + 1_000,
                recordedAtEpochMs = wallStart + 1_100,
                notes = "Handover note with comma, quote \" and newline\nline two",
                source = EventSource.DETAIL_FORM,
            ),
        )
        val engine = ProtocolSessionEngine(session.snapshot, TrainingProtocols.child)
        engine.tick(monoStart + 5_000)
        val finalSnapshot = engine.finish(monoStart + 12_345, wallStart + 12_345)
        val completed = repository.completeSession(
            sessionId = session.id,
            snapshot = finalSnapshot,
            endReason = "Training finished by facilitator",
            handoverNotes = "Synthetic handover notes",
            nowEpochMs = wallStart + 12_345,
        )
        assertThat(completed.recordedDurationMs).isEqualTo(12_345)
        assertThat(completed.endReason).isEqualTo("Training finished by facilitator")
        assertThat(completed.endHandover).isEqualTo("Synthetic handover notes")

        val cursor = db.openHelper.readableDatabase.query("SELECT endReasonCipher, endHandoverCipher, engineSnapshotJson FROM sessions WHERE id = ?", arrayOf(session.id))
        cursor.use {
            assertThat(it.moveToFirst()).isTrue()
            assertThat(it.getString(0)).startsWith("t1:")
            assertThat(it.getString(0)).doesNotContain("facilitator")
            assertThat(it.getString(1)).startsWith("t1:")
            assertThat(it.getString(1)).doesNotContain("handover notes")
            assertThat(it.getString(2)).contains("\"ended\":true")
        }

        // New ordinary events require the active recorder and are rejected once ended.
        val afterEnd = runCatching {
            repository.appendEvent(
                EventDraft(ResusEventType.NOTE, wallStart + 13_000, wallStart + 13_100, "Late ordinary event", source = EventSource.DETAIL_FORM),
            )
        }.exceptionOrNull()
        assertThat(afterEnd).isInstanceOf(SessionNotFoundException::class.java)

        // Linked corrections remain append-only and are allowed after completion.
        val correction = repository.appendCorrection(
            CorrectionDraft(
                correctedEventId = event.id,
                reason = "Clarify after handover",
                replacementType = ResusEventType.HANDOVER,
                replacementOccurredAtEpochMs = event.occurredAtEpochMs,
                replacementNotes = "Clarified handover note",
                replacementDetails = mapOf(EventDetailKeys.HANDOVER_TO to "Receiving team"),
                recordedAtEpochMs = wallStart + 20_000,
            ),
        )
        assertThat(correction.sequence).isEqualTo(2L)
        val detail = repository.getSessionDetail(session.id, wallStart + 21_000)!!
        assertThat(detail.integrity.valid).isTrue()
        assertThat(detail.projection.effective.single().notes).isEqualTo("Clarified handover note")
        assertThat(detail.projection.raw.first { it.id == event.id }.notes).contains("Handover note with comma")

        val csv = CsvExport.format(listOf(detail))
        assertThat(csv).contains("TRAINING_SIMULATION")
        assertThat(csv).contains("HANDOVER")
        assertThat(csv).contains("\"Handover note with comma, quote \"\" and newline\nline two\"")
        assertThat(csv).contains("CORRECTION")
        assertThat(csv).contains("Clarify after handover")
        assertThat(csv).contains("Training finished by facilitator")
    }

    @Test
    fun fileDatabasePersistsSessionEventsCorrectionsAndEncryptionAcrossReopen() = runBlocking {
        val name = "gyresus-reopen-test.db"
        context.deleteDatabase(name)
        var fileDb = Room.databaseBuilder(context, GyResusDatabase::class.java, name).allowMainThreadQueries().build()
        var repo = SessionRepository(fileDb, cipher)
        val session = repo.createSession(
            SessionKind.TRAINING, SessionMode.TRAINING, PatientCategory.INFANT, TrainingProtocols.infant,
            monoStart, wallStart, 4, "persisted-session",
        )
        val original = repo.appendEvent(
            EventDraft(ResusEventType.CPR_STARTED, wallStart + 500, wallStart + 600, source = EventSource.QUICK_SHORTCUT),
        )
        repo.appendCorrection(
            CorrectionDraft(
                correctedEventId = original.id,
                reason = "Add observation",
                replacementType = ResusEventType.CPR_STARTED,
                replacementOccurredAtEpochMs = original.occurredAtEpochMs,
                replacementNotes = "Persisted correction",
                recordedAtEpochMs = wallStart + 900,
            ),
        )
        val engine = ProtocolSessionEngine(session.snapshot, TrainingProtocols.infant)
        val finished = engine.finish(monoStart + 42_000, wallStart + 42_000)
        repo.completeSession(session.id, finished, "Training saved", "", wallStart + 42_000)
        fileDb.close()

        fileDb = Room.databaseBuilder(context, GyResusDatabase::class.java, name).allowMainThreadQueries().build()
        repo = SessionRepository(fileDb, cipher)
        val loaded = repo.getSessionDetail("persisted-session", wallStart + 50_000)!!
        assertThat(loaded.session.category).isEqualTo(PatientCategory.INFANT)
        assertThat(loaded.session.status).isEqualTo(SessionStatus.COMPLETED)
        assertThat(loaded.session.recordedDurationMs).isEqualTo(42_000)
        assertThat(loaded.session.endReason).isEqualTo("Training saved")
        assertThat(loaded.projection.effective.single().notes).isEqualTo("Persisted correction")
        assertThat(loaded.projection.raw).hasSize(2)
        assertThat(loaded.integrity.valid).isTrue()
        assertThat(repo.getAllSessions()).hasSize(1)
        fileDb.close()
        context.deleteDatabase(name)
        Unit
    }

    @Test
    fun integrityDetectsTamperedCiphertextAndTruncatedChain() = runBlocking {
        val session = createTraining(sessionId = "tamper-session")
        val first = repository.appendEvent(
            EventDraft(ResusEventType.CPR_STARTED, wallStart + 1_000, wallStart + 1_100, source = EventSource.QUICK_SHORTCUT),
        )
        repository.appendEvent(
            EventDraft(ResusEventType.ROSC, wallStart + 2_000, wallStart + 2_100, source = EventSource.QUICK_SHORTCUT),
        )
        assertThat(repository.verifyIntegrity(session.id, wallStart + 3_000).valid).isTrue()

        // Direct raw SQL simulates casual database tampering; the application itself has no update
        // or delete event API.
        db.openHelper.writableDatabase.execSQL(
            "UPDATE events SET notesCipher = ? WHERE id = ?",
            arrayOf("t1:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", first.id),
        )
        val tampered = repository.verifyIntegrity(session.id, wallStart + 4_000)
        assertThat(tampered.valid).isFalse()
        assertThat(tampered.problems.joinToString()).contains("chain hash does not match")
        assertThat(tampered.problems.joinToString()).contains("encrypted payload failed authentication")
        assertThat(runCatching { repository.getSessionDetail(session.id, wallStart + 4_500) }.exceptionOrNull())
            .isInstanceOf(StorageException::class.java)
    }

    @Test
    fun tailRemovalIsDetectedByChainHeadAndSequenceChecks() = runBlocking {
        val localDb = Room.inMemoryDatabaseBuilder(context, GyResusDatabase::class.java).allowMainThreadQueries().build()
        val repo = SessionRepository(localDb, cipher)
        val session = repo.createSession(
            SessionKind.TRAINING, SessionMode.TRAINING, PatientCategory.ADULT, TrainingProtocols.adult,
            monoStart, wallStart, 2, "tail-session",
        )
        repo.appendEvent(EventDraft(ResusEventType.CPR_STARTED, wallStart + 1_000, wallStart + 1_100, source = EventSource.QUICK_SHORTCUT))
        val second = repo.appendEvent(EventDraft(ResusEventType.ROSC, wallStart + 2_000, wallStart + 2_100, source = EventSource.QUICK_SHORTCUT))
        assertThat(repo.verifyIntegrity(session.id, wallStart + 3_000).valid).isTrue()
        localDb.openHelper.writableDatabase.execSQL("DELETE FROM events WHERE id = ?", arrayOf(second.id))
        val report = repo.verifyIntegrity(session.id, wallStart + 4_000)
        assertThat(report.valid).isFalse()
        assertThat(report.problems.joinToString()).contains("Session chain head does not match the last event")
        assertThat(report.problems.joinToString()).contains("Session next sequence does not match")
        localDb.close()
    }

}
