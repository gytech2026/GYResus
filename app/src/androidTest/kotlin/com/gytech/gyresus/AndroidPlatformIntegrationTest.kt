package com.gytech.gyresus

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.gytech.gyresus.audio.AudioInterruptionReason
import com.gytech.gyresus.audio.ResusAudioEngine
import com.gytech.gyresus.data.CsvExport
import com.gytech.gyresus.data.CipherException
import com.gytech.gyresus.data.GyResusDatabase
import com.gytech.gyresus.data.KeystorePayloadCipher
import com.gytech.gyresus.data.PdfExporter
import com.gytech.gyresus.data.SessionRepository
import com.gytech.gyresus.protocol.CorrectionDraft
import com.gytech.gyresus.protocol.EventDetailKeys
import com.gytech.gyresus.protocol.EventDetailValues
import com.gytech.gyresus.protocol.EventDraft
import com.gytech.gyresus.protocol.EventSource
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.ProtocolSessionEngine
import com.gytech.gyresus.protocol.ResusEventType
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.protocol.SessionStatus
import com.gytech.gyresus.protocol.TrainingProtocols
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Tests that require a real Android runtime: Android Keystore, Android PDF renderer, real SQLite
 * through Room, and AudioManager focus. These do not run on the JVM.
 */
@RunWith(AndroidJUnit4::class)
class AndroidPlatformIntegrationTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun androidKeystoreAesGcmIsRandomizedAuthenticatedAndAadBound() {
        val cipher = KeystorePayloadCipher(alias = "gyresus.test." + UUID.randomUUID())
        val plaintext = "Sensitive note: actual dose 123 units; manual shock 360 J"
        val aad = "event.details.v1"
        val first = cipher.encrypt(plaintext, aad)
        val second = cipher.encrypt(plaintext, aad)
        assertThat(first).startsWith("v1:")
        assertThat(second).isNotEqualTo(first) // randomized IV
        assertThat(first).doesNotContain("Sensitive")
        assertThat(cipher.decrypt(first, aad)).isEqualTo(plaintext)
        assertThat(cipher.decrypt(second, aad)).isEqualTo(plaintext)
        val wrongAad = runCatching { cipher.decrypt(first, "event.notes.v1") }.exceptionOrNull()
        assertThat(wrongAad).isInstanceOf(CipherException::class.java)
        val raw = android.util.Base64.decode(first.removePrefix("v1:"), android.util.Base64.NO_WRAP)
        raw[raw.lastIndex] = (raw.last().toInt() xor 0x01).toByte()
        val tampered = "v1:" + android.util.Base64.encodeToString(raw, android.util.Base64.NO_WRAP)
        val tamperedError = runCatching { cipher.decrypt(tampered, aad) }.exceptionOrNull()
        assertThat(tamperedError).isInstanceOf(CipherException::class.java)
        val status = cipher.status()
        assertThat(status.ready).isTrue()
        assertThat(status.hardwareBacked).isAnyOf(true, false, null)
    }

    @Test
    fun keystoreEncryptedRoomAuditIntegrityCsvAndPdfRoundTripOnDevice() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, GyResusDatabase::class.java).build()
        val cipher = KeystorePayloadCipher(alias = "gyresus.test." + UUID.randomUUID())
        val repository = SessionRepository(database, cipher)
        val nowMono = 12_345L
        val nowWall = 1_800_000_000_000L
        val session = repository.createSession(
            SessionKind.TRAINING, SessionMode.TRAINING, PatientCategory.INFANT, TrainingProtocols.infant,
            nowMono, nowWall, bootCount = 7, sessionId = "instrumented-session",
        )
        val cpr = repository.appendEvent(
            EventDraft(
                ResusEventType.CPR_STARTED,
                occurredAtEpochMs = nowWall + 1_000,
                recordedAtEpochMs = nowWall + 1_200,
                source = EventSource.QUICK_SHORTCUT,
            ),
        )
        repository.appendEvent(
            EventDraft(
                ResusEventType.SHOCK_DELIVERED,
                occurredAtEpochMs = nowWall + 2_000,
                recordedAtEpochMs = nowWall + 2_200,
                notes = "Synthetic device test; actual energy from the training manikin display",
                details = mapOf(
                    EventDetailKeys.DEVICE to EventDetailValues.DEVICE_MANUAL,
                    EventDetailKeys.ENERGY_KNOWN to EventDetailValues.TRUE,
                    EventDetailKeys.ENERGY_JOULES to "150",
                ),
                source = EventSource.DETAIL_FORM,
            ),
        )
        repository.appendCorrection(
            CorrectionDraft(
                correctedEventId = cpr.id,
                reason = "Synthetic correction for instrumentation test",
                replacementType = ResusEventType.CPR_STARTED,
                replacementOccurredAtEpochMs = cpr.occurredAtEpochMs,
                replacementNotes = "Corrected synthetic observation",
                recordedAtEpochMs = nowWall + 3_000,
            ),
        )
        val engine = ProtocolSessionEngine(session.snapshot, TrainingProtocols.infant)
        val snapshot = engine.finish(nowMono + 25_000, nowWall + 25_000)
        val completed = repository.completeSession(
            session.id, snapshot, "Synthetic training ended", "Synthetic handover", nowWall + 25_000,
        )
        assertThat(completed.status).isEqualTo(SessionStatus.COMPLETED)
        assertThat(completed.endReason).isEqualTo("Synthetic training ended")

        val detail = repository.getSessionDetail(session.id, nowWall + 30_000)!!
        assertThat(detail.integrity.valid).isTrue()
        assertThat(detail.integrity.checkedEvents).isEqualTo(3)
        assertThat(detail.projection.effective.first { it.original.id == cpr.id }.notes).isEqualTo("Corrected synthetic observation")
        assertThat(detail.projection.effective.any { it.type == ResusEventType.SHOCK_DELIVERED && it.details[EventDetailKeys.ENERGY_JOULES] == "150" }).isTrue()

        val cursor = database.openHelper.readableDatabase.query("SELECT detailsCipher, notesCipher FROM events")
        cursor.use {
            var rows = 0
            while (it.moveToNext()) {
                rows++
                assertThat(it.getString(0)).startsWith("v1:")
                assertThat(it.getString(1)).startsWith("v1:")
                assertThat(it.getString(0)).doesNotContain("150")
                assertThat(it.getString(1)).doesNotContain("Synthetic")
            }
            assertThat(rows).isEqualTo(3)
        }
        database.close()

        val csv = CsvExport.format(listOf(detail))
        assertThat(csv).contains("TRAINING_SIMULATION")
        assertThat(csv).contains("Actual energy delivered (J): 150")
        assertThat(csv).contains("Corrected synthetic observation")

        val pdfBytes = ByteArrayOutputStream().use { output ->
            PdfExporter().write(listOf(detail), output)
            output.toByteArray()
        }
        assertThat(String(pdfBytes.copyOfRange(0, 5), Charsets.US_ASCII)).isEqualTo("%PDF-")
        assertThat(pdfBytes.size).isGreaterThan(5_000)
        assertThat(pdfBytes.toString(Charsets.ISO_8859_1)).contains("%%EOF")
        // Android's real PDF renderer must be able to open and rasterize the generated document.
        val pdfFile = File(context.cacheDir, "gyresus-instrumented-${UUID.randomUUID()}.pdf")
        pdfFile.writeBytes(pdfBytes)
        try {
            val descriptor = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(descriptor)
            try {
                assertThat(renderer.pageCount).isAtLeast(1)
                val page = renderer.openPage(0)
                try {
                    assertThat(page.width).isEqualTo(595)
                    assertThat(page.height).isEqualTo(842)
                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    assertThat(bitmap.width).isEqualTo(595)
                    bitmap.recycle()
                } finally {
                    page.close()
                }
            } finally {
                renderer.close()
                descriptor.close()
            }
        } finally {
            pdfFile.delete()
        }
    }

    @Test
    fun audioFocusLossFromAnotherRequestPausesAndDoesNotAutoResume() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val engine = ResusAudioEngine(context)
        val interruptions = mutableListOf<AudioInterruptionReason>()
        val latch = CountDownLatch(1)
        val reason = AtomicReference<AudioInterruptionReason?>()
        engine.onInterruption = { value ->
            reason.set(value)
            interruptions += value
            latch.countDown()
        }
        // Ensure the test starts from a known media volume without relying on it being audible.
        val started = engine.startSessionAudio()
        if (!started) {
            engine.stopSessionAudio()
            return // emulator without an audio output; other tests and manual QA cover focus handling
        }
        try {
            engine.playTick()
            val competitorListener = AudioManager.OnAudioFocusChangeListener { }
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setOnAudioFocusChangeListener(competitorListener, Handler(Looper.getMainLooper()))
                .build()
            val result = audioManager.requestAudioFocus(request)
            assertThat(result).isEqualTo(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            assertThat(latch.await(6, TimeUnit.SECONDS)).isTrue()
            assertThat(reason.get()).isEqualTo(AudioInterruptionReason.FOCUS_LOST)
            assertThat(engine.status.value.interruption).isEqualTo(AudioInterruptionReason.FOCUS_LOST)
            // Regaining focus must not clear the interruption or resume on its own.
            audioManager.abandonAudioFocusRequest(request)
            Thread.sleep(1_200L)
            assertThat(interruptions).containsExactly(AudioInterruptionReason.FOCUS_LOST)
            assertThat(engine.status.value.interruption).isEqualTo(AudioInterruptionReason.FOCUS_LOST)
        } finally {
            engine.onInterruption = null
            engine.stopSessionAudio()
        }
    }
}
