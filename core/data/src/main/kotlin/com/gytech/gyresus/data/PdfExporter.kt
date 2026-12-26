package com.gytech.gyresus.data

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.gytech.gyresus.protocol.RecordedEvent
import com.gytech.gyresus.protocol.ResusEventType
import java.io.OutputStream

/**
 * Dependency-free, paginated A4 PDF export. Exports are intentionally generated in English so
 * their labels are stable across UI/voice locales. User-entered Unicode text is preserved.
 */
class PdfExporter {
    private val document = PdfDocument()
    private lateinit var writer: Writer

    fun write(details: List<SessionDetail>, output: OutputStream) {
        try {
            writer = Writer(document)
            for ((index, detail) in details.withIndex()) {
                if (index > 0) writer.newPage(header = false)
                renderSession(detail)
            }
            if (details.isEmpty()) {
                writer.newPage(header = true)
                writer.drawText("GYResus export", writer.title)
                writer.drawText("No sessions matched this export.", writer.body)
            }
            writer.finish()
            document.writeTo(output)
        } finally {
            document.close()
        }
    }

    private fun renderSession(detail: SessionDetail) {
        val session = detail.session
        val training = session.kind == com.gytech.gyresus.protocol.SessionKind.TRAINING
        writer.newPage(header = false)
        writer.banner(
            text = if (training) "TRAINING SIMULATION — NOT A REAL CLINICAL RECORD"
            else "REAL RECORD — CONFIDENTIAL CLINICAL DATA",
            background = if (training) Color.rgb(158, 55, 0) else Color.rgb(145, 20, 20),
        )
        writer.drawText(if (training) "GYResus training simulation report" else "GYResus resuscitation record", writer.title)
        writer.keyValue("Record class", ExportText.recordClass(session.kind))
        writer.keyValue("Session ID", session.id)
        writer.keyValue("Patient category", session.category.name.lowercase().replaceFirstChar { it.uppercase() })
        writer.keyValue("Session mode", if (training) "Training (synthetic record)" else session.mode.name.lowercase().replaceFirstChar { it.uppercase() })
        writer.keyValue("Protocol", "${session.protocolId} @ ${session.protocolVersion}")
        writer.keyValue("Started (UTC)", ExportText.timestamp(session.startedAtEpochMs))
        writer.keyValue("Ended (UTC)", session.endedAtEpochMs?.let(ExportText::timestamp) ?: "Not ended")
        writer.keyValue("Recorded duration", ExportText.duration(session.recordedDurationMs))
        writer.keyValue("Timing confidence", session.snapshot.timingConfidence.name)
        writer.keyValue("End reason", session.endReason ?: "Not recorded")
        if (!session.endHandover.isNullOrBlank()) writer.keyValue("Handover notes", session.endHandover)
        writer.space(4)
        if (detail.integrity.valid) {
            writer.drawText(
                "Audit integrity: chain and encrypted payloads verified (${detail.integrity.checkedEvents} events).",
                writer.okPaint,
            )
        } else {
            writer.drawText("AUDIT INTEGRITY WARNING — review before relying on this export.", writer.warningPaint)
            detail.integrity.problems.forEach { writer.drawText("• $it", writer.warningPaint) }
        }
        writer.space(6)
        writer.sectionTitle("Effective timeline (after appended corrections)")
        val effective = detail.projection.effective
        if (effective.isEmpty()) {
            writer.drawText("No manual events were recorded.", writer.muted)
        } else {
            for (event in effective) {
                writer.ensureSpace(42f)
                val line = "${ExportText.timestampShort(event.occurredAtEpochMs)} · ${ExportText.eventType(event.type)}" +
                    if (event.wasCorrected) "  [corrected ×${event.corrections.size}]" else ""
                writer.drawText(line, writer.heading)
                if (event.occurredAtEpochMs != event.original.occurredAtEpochMs) {
                    writer.drawText("Original occurrence: ${ExportText.timestamp(event.original.occurredAtEpochMs)} (preserved in audit trail)", writer.muted)
                }
                ExportText.detailLines(event.type, event.details).forEach { writer.drawText("• $it", writer.body) }
                if (event.notes.isNotBlank()) writer.drawWrapped("Notes: ${event.notes}", writer.body, indent = 8f)
                if (event.wasCorrected) {
                    event.latestCorrection?.correction?.let {
                        writer.drawWrapped("Latest correction reason: ${it.reason}", writer.muted, indent = 8f)
                    }
                }
                writer.space(4)
            }
        }
        writer.space(8)
        writer.sectionTitle("Append-only audit trail")
        if (detail.projection.raw.isEmpty()) {
            writer.drawText("No event rows.", writer.muted)
        } else {
            for (event in detail.projection.raw) {
                writer.ensureSpace(30f)
                writer.drawText("#${event.sequence} · recorded ${ExportText.timestamp(event.recordedAtEpochMs)} · ${event.type.name}", writer.smallHeading)
                writer.drawWrapped("id ${event.id} · source ${event.source.name} · sha256 ${event.hash}", writer.monoSmall, indent = 8f)
                val correction = event.correction
                if (event.type == ResusEventType.CORRECTION && correction != null) {
                    ExportText.correctionLines(correction).forEach { writer.drawWrapped("• $it", writer.body, indent = 8f) }
                }
                writer.space(3)
            }
        }
        writer.space(8)
        writer.drawText("This document contains local-record data. Export files are plaintext; store and share them securely.", writer.muted)
        writer.finishPageIfOpen()
    }

    private class Writer(private val document: PdfDocument) {
        val title = textPaint(16f, bold = true, color = Color.rgb(12, 35, 45))
        val heading = textPaint(10.5f, bold = true, color = Color.rgb(12, 35, 45))
        val smallHeading = textPaint(9.5f, bold = true, color = Color.rgb(34, 51, 59))
        val body = textPaint(9.5f)
        val muted = textPaint(8.8f, color = Color.rgb(77, 88, 94))
        val warningPaint = textPaint(9.5f, bold = true, color = Color.rgb(160, 25, 25))
        val okPaint = textPaint(9.5f, bold = true, color = Color.rgb(10, 100, 72))
        val monoSmall = textPaint(7.2f, color = Color.rgb(77, 88, 94), mono = true)
        private val bannerPaint = textPaint(11f, bold = true, color = Color.WHITE)
        private val footerPaint = textPaint(7.5f, color = Color.rgb(100, 110, 115))

        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = 0f
        private var pageNumber = 0
        var active = false
            private set

        private val pageWidth = 595
        private val pageHeight = 842
        private val margin = 38f
        private val contentWidth = pageWidth - margin * 2
        private val contentBottom = pageHeight - 46f

        fun newPage(header: Boolean) {
            finishPageIfOpen()
            pageNumber++
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val created = document.startPage(pageInfo)
            page = created
            canvas = created.canvas
            created.canvas.drawColor(Color.WHITE)
            y = margin
            active = true
            if (header) {
                drawText("GYResus · GYTech | Digital Services Solutions", muted)
                space(8)
            }
        }

        fun ensureSpace(height: Float) {
            if (!active || y + height > contentBottom) newPage(header = false)
        }

        fun space(height: Number) {
            y += height.toFloat()
        }

        fun finishPageIfOpen() {
            val current = page ?: return
            val c = canvas ?: return
            c.drawText("GYResus export · Page $pageNumber", margin, pageHeight - 24f, footerPaint)
            current.canvas.drawLine(margin, pageHeight - 36f, pageWidth - margin, pageHeight - 36f, footerPaint)
            document.finishPage(current)
            page = null
            canvas = null
            active = false
        }

        fun finish() {
            finishPageIfOpen()
        }

        fun banner(text: String, background: Int) {
            ensureSpace(28f)
            val c = canvas ?: return
            c.drawRoundRect(margin, y, pageWidth - margin, y + 25f, 4f, 4f, Paint().apply { color = background })
            c.drawText(text, margin + 8f, y + 17f, bannerPaint)
            y += 34f
        }

        fun sectionTitle(text: String) {
            ensureSpace(26f)
            if (y > margin + 12f) y += 4f
            drawText(text, heading)
            val c = canvas ?: return
            c.drawLine(margin, y - 1f, pageWidth - margin, y - 1f, Paint().apply { color = Color.rgb(205, 213, 217); strokeWidth = 0.6f })
            y += 5f
        }

        fun keyValue(key: String, value: String) {
            val labelWidth = 112f
            val paint = muted
            drawLabelAndValue(key, value, labelWidth, paint, body)
        }

        fun drawText(text: String, paint: Paint) {
            drawWrapped(text, paint, indent = 0f, leadingOverride = null)
        }

        fun drawWrapped(text: String, paint: Paint, indent: Float, leadingOverride: Float? = null) {
            val leading = leadingOverride ?: (paint.textSize + 3.2f)
            val width = contentWidth - indent
            for (paragraph in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
                if (paragraph.isEmpty()) {
                    y += leading * 0.6f
                    continue
                }
                var remaining = paragraph
                while (remaining.isNotEmpty()) {
                    ensureSpace(leading)
                    val c = canvas ?: return
                    val measured = paint.breakText(remaining, true, width, null).coerceAtLeast(1)
                    var take = measured.coerceAtMost(remaining.length)
                    if (take < remaining.length && take > 1 && remaining[take - 1].isHighSurrogate()) take--
                    c.drawText(remaining.substring(0, take), margin + indent, y + paint.textSize, paint)
                    remaining = remaining.substring(take)
                    y += leading
                }
            }
        }

        private fun drawLabelAndValue(key: String, value: String, labelWidth: Float, labelPaint: Paint, valuePaint: Paint) {
            val leading = (valuePaint.textSize + 3f).coerceAtLeast(labelPaint.textSize + 3f)
            val safeValue = value.ifBlank { "—" }
            val valueWidth = contentWidth - labelWidth
            val valueLines = wrapLines(safeValue, valuePaint, valueWidth)
            for ((index, line) in valueLines.withIndex()) {
                ensureSpace(leading)
                val c = canvas ?: return
                if (index == 0) c.drawText(key, margin, y + labelPaint.textSize, labelPaint)
                c.drawText(line, margin + labelWidth, y + valuePaint.textSize, valuePaint)
                y += leading
            }
        }

        private fun wrapLines(text: String, paint: Paint, width: Float): List<String> {
            val result = mutableListOf<String>()
            for (paragraph in text.replace("\r\n", "\n").split('\n')) {
                if (paragraph.isEmpty()) {
                    result += ""
                    continue
                }
                var remaining = paragraph
                while (remaining.isNotEmpty()) {
                    var count = paint.breakText(remaining, true, width, null).coerceAtLeast(1).coerceAtMost(remaining.length)
                    if (count < remaining.length && count > 1 && remaining[count - 1].isHighSurrogate()) count--
                    result += remaining.substring(0, count)
                    remaining = remaining.substring(count)
                }
            }
            return result.ifEmpty { listOf("") }
        }

        private fun textPaint(
            size: Float,
            bold: Boolean = false,
            color: Int = Color.rgb(28, 38, 43),
            mono: Boolean = false,
        ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (mono) Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            else Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
    }
}
