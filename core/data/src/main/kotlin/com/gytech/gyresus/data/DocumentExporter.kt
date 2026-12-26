package com.gytech.gyresus.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream

/** Writes exports only to the URI returned by Android's document picker. */
class DocumentExporter(private val context: Context) {
    suspend fun writeCsv(
        sessions: List<SessionDetail>,
        uri: Uri,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(uri, "w")
                ?: error("The selected document could not be opened for writing")
            stream.use { output ->
                output.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                output.write(CsvExport.format(sessions).toByteArray(Charsets.UTF_8))
                output.flush()
            }
        }
    }

    suspend fun writePdf(
        sessions: List<SessionDetail>,
        uri: Uri,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(uri, "w")
                ?: error("The selected document could not be opened for writing")
            stream.use { output -> writePdfTo(sessions, output) }
        }
    }

    private fun writePdfTo(sessions: List<SessionDetail>, output: OutputStream) {
        PdfExporter().write(sessions, output)
    }
}

