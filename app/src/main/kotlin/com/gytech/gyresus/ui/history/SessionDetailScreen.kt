package com.gytech.gyresus.ui.history

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gytech.gyresus.AppViewModel
import com.gytech.gyresus.R
import com.gytech.gyresus.data.SessionDetail
import com.gytech.gyresus.data.SessionRecord
import com.gytech.gyresus.data.StorageException
import com.gytech.gyresus.protocol.EffectiveEvent
import com.gytech.gyresus.protocol.EventDetailKeys
import com.gytech.gyresus.protocol.RecordedEvent
import com.gytech.gyresus.protocol.ResusEventType
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionStatus
import com.gytech.gyresus.ui.categoryRes
import com.gytech.gyresus.ui.components.ChoiceChips
import com.gytech.gyresus.ui.components.GyButton
import com.gytech.gyresus.ui.components.GyButtonStyle
import com.gytech.gyresus.ui.components.GyCard
import com.gytech.gyresus.ui.components.InfoRow
import com.gytech.gyresus.ui.components.SectionTitle
import com.gytech.gyresus.ui.components.StatusBanner
import com.gytech.gyresus.ui.eventTypeRes
import com.gytech.gyresus.ui.events.EventEditorSheet
import com.gytech.gyresus.ui.formatDateTime
import com.gytech.gyresus.ui.formatDuration
import com.gytech.gyresus.ui.formatTime
import com.gytech.gyresus.ui.localizedDetailLines
import com.gytech.gyresus.ui.modeRes
import com.gytech.gyresus.ui.sourceRes
import com.gytech.gyresus.ui.theme.GyBrandColors
import com.gytech.gyresus.ui.theme.LocalHighContrast
import com.gytech.gyresus.ui.timingConfidenceRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private sealed interface DetailLoad {
    data object Loading : DetailLoad
    data class Loaded(val detail: SessionDetail) : DetailLoad
    data class Failed(val message: String) : DetailLoad
}

private enum class ExportFormat(val extension: String, val mime: String) {
    CSV("csv", "text/csv"),
    PDF("pdf", "application/pdf"),
}

private data class DetailEditorRequest(
    val target: RecordedEvent,
    val type: ResusEventType,
    val occurredAt: Long,
    val notes: String,
    val details: Map<String, String>,
)

@Composable
fun SessionDetailScreen(
    viewModel: AppViewModel,
    sessionId: String,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val runtime = viewModel.runtime
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = LocalConfiguration.current.locales[0]
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val showAuditDetails = settingsState?.showAuditDetails ?: false
    val highContrast = LocalHighContrast.current
    var reloadToken by remember { mutableIntStateOf(0) }
    var loadState by remember { mutableStateOf<DetailLoad>(DetailLoad.Loading) }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var editorRequest by remember { mutableStateOf<DetailEditorRequest?>(null) }
    var exportConfirmation by remember { mutableStateOf<ExportFormat?>(null) }
    var exportInProgress by remember { mutableStateOf(false) }
    var transientMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sessionId, reloadToken) {
        if (loadState !is DetailLoad.Loaded) loadState = DetailLoad.Loading
        loadState = try {
            val detail = withContext(Dispatchers.IO) {
                runtime.repository.getSessionDetail(sessionId, runtime.wallClock.nowEpochMs())
            }
            if (detail == null) DetailLoad.Failed("Session not found") else DetailLoad.Loaded(detail)
        } catch (error: StorageException) {
            runtime.coordinator.reportStorageError(error)
            DetailLoad.Failed(error.message ?: "Storage error")
        } catch (error: Exception) {
            DetailLoad.Failed(error.message ?: error.javaClass.simpleName)
        }
    }
    LaunchedEffect(transientMessage) {
        if (transientMessage != null) {
            delay(5_000L)
            transientMessage = null
        }
    }

    fun suggestedName(session: SessionRecord, format: ExportFormat): String {
        val prefix = if (session.isTraining) "GYResus-TRAINING" else "GYResus-record"
        return "$prefix-${session.id.take(8)}.${format.extension}"
    }

    fun beginWrite(format: ExportFormat, uri: android.net.Uri) {
        if (exportInProgress) return
        exportInProgress = true
        scope.launch {
            try {
                val detail = withContext(Dispatchers.IO) {
                    runtime.repository.getSessionDetail(sessionId, runtime.wallClock.nowEpochMs())
                }
                if (detail == null) {
                    transientMessage = context.getString(R.string.export_no_session)
                } else {
                    val result = when (format) {
                        ExportFormat.CSV -> runtime.exporter.writeCsv(listOf(detail), uri)
                        ExportFormat.PDF -> runtime.exporter.writePdf(listOf(detail), uri)
                    }
                    transientMessage = result.fold(
                        onSuccess = { context.getString(R.string.export_success) },
                        onFailure = { context.getString(R.string.export_failed, it.message ?: "unknown error") },
                    )
                }
            } catch (error: StorageException) {
                runtime.coordinator.reportStorageError(error)
                transientMessage = context.getString(R.string.export_failed, error.message ?: "storage error")
            } catch (error: Exception) {
                transientMessage = context.getString(R.string.export_failed, error.message ?: "unknown error")
            } finally {
                exportInProgress = false
            }
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.CSV.mime)) { uri ->
        if (uri != null) beginWrite(ExportFormat.CSV, uri) else exportInProgress = false
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.PDF.mime)) { uri ->
        if (uri != null) beginWrite(ExportFormat.PDF, uri) else exportInProgress = false
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Text(
                stringResource(R.string.session_detail_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        when (val state = loadState) {
            DetailLoad.Loading -> {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.session_loading))
                }
            }
            is DetailLoad.Failed -> {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            state.message,
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    GyButton(stringResource(R.string.history_error_retry), { reloadToken++ }, style = GyButtonStyle.SECONDARY)
                }
            }
            is DetailLoad.Loaded -> {
                val detail = state.detail
                val session = detail.session
                val training = session.kind == SessionKind.TRAINING
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        StatusBanner(
                            title = stringResource(if (training) R.string.session_detail_training_banner else R.string.session_detail_real_banner),
                            background = when {
                                training && highContrast -> GyBrandColors.TrainingBannerHighContrast
                                training -> GyBrandColors.TrainingBanner
                                highContrast -> GyBrandColors.RealBannerHighContrast
                                else -> GyBrandColors.RealBanner
                            },
                        )
                    }
                    if (session.status == SessionStatus.ACTIVE) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    stringResource(R.string.session_still_active_warning),
                                    Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    transientMessage?.let { message ->
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(message, Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    item {
                        GyCard {
                            SectionTitle(stringResource(R.string.session_meta_category) + " · " + stringResource(categoryRes(session.category)))
                            InfoRow(stringResource(R.string.session_meta_id), session.id)
                            InfoRow(stringResource(R.string.session_meta_started), formatDateTime(session.startedAtEpochMs, locale))
                            InfoRow(
                                stringResource(R.string.session_meta_ended),
                                session.endedAtEpochMs?.let { formatDateTime(it, locale) } ?: stringResource(R.string.session_not_ended),
                            )
                            InfoRow(stringResource(R.string.session_meta_duration), formatDuration(session.recordedDurationMs))
                            InfoRow(stringResource(R.string.session_meta_mode), stringResource(modeRes(session.mode)))
                            InfoRow(stringResource(R.string.session_meta_protocol), "${session.protocolId} @ ${session.protocolVersion}")
                            InfoRow(
                                stringResource(R.string.session_meta_timing),
                                stringResource(timingConfidenceRes(session.snapshot.timingConfidence)),
                            )
                            session.endReason?.let { InfoRow(stringResource(R.string.session_meta_end_reason), it) }
                            session.endHandover?.takeIf { it.isNotBlank() }?.let { InfoRow(stringResource(R.string.session_meta_handover), it) }
                        }
                    }
                    item {
                        val integrity = detail.integrity
                        val goodColor = MaterialTheme.colorScheme.primary
                        GyCard(
                            containerColor = if (integrity.valid) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (integrity.valid) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onErrorContainer,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (integrity.valid) "✓" else "!",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = if (integrity.valid) goodColor else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Black,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (integrity.valid) stringResource(R.string.integrity_verified, integrity.checkedEvents)
                                    else stringResource(R.string.integrity_failed),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            integrity.problems.forEach { problem ->
                                Text(
                                    stringResource(R.string.integrity_problem, problem),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.active_session_correction_enabled),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    item {
                        GyCard {
                            SectionTitle(stringResource(R.string.export_csv) + " / " + stringResource(R.string.export_pdf))
                            Text(
                                stringResource(R.string.export_confirm_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                GyButton(
                                    text = stringResource(R.string.export_csv),
                                    onClick = { exportConfirmation = ExportFormat.CSV },
                                    enabled = !exportInProgress,
                                    modifier = Modifier.weight(1f),
                                    style = GyButtonStyle.TONAL,
                                )
                                GyButton(
                                    text = stringResource(R.string.export_pdf),
                                    onClick = { exportConfirmation = ExportFormat.PDF },
                                    enabled = !exportInProgress,
                                    modifier = Modifier.weight(1f),
                                    style = GyButtonStyle.TONAL,
                                )
                            }
                            if (exportInProgress) {
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.export_preparing), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item {
                        ChoiceChips(
                            options = listOf(0, 1),
                            selected = selectedTab,
                            label = { stringResource(if (it == 0) R.string.tab_effective_timeline else R.string.tab_audit_trail) },
                            onSelect = { selectedTab = it },
                        )
                        if (selectedTab == 1) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.audit_trail_intro),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (selectedTab == 0) {
                        if (detail.projection.effective.isEmpty()) {
                            item {
                                Text(
                                    stringResource(R.string.timeline_empty),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            }
                        } else {
                            items(detail.projection.effective, key = { it.original.id }) { event ->
                                EffectiveEventCard(
                                    event = event,
                                    showAuditDetails = showAuditDetails,
                                    locale = locale,
                                    onCorrect = {
                                        editorRequest = DetailEditorRequest(
                                            target = event.original,
                                            type = event.type,
                                            occurredAt = event.occurredAtEpochMs,
                                            notes = event.notes,
                                            details = event.details,
                                        )
                                    },
                                )
                            }
                        }
                    } else {
                        if (detail.projection.raw.isEmpty()) {
                            item {
                                Text(
                                    stringResource(R.string.timeline_empty),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            }
                        } else {
                            items(detail.projection.raw, key = { it.id }) { event ->
                                AuditEventCard(
                                    event = event,
                                    showAuditDetails = showAuditDetails,
                                    locale = locale,
                                )
                            }
                        }
                    }
                }

                editorRequest?.let { request ->
                    EventEditorSheet(
                        viewModel = viewModel,
                        session = session,
                        initialType = request.type,
                        initialOccurredAt = request.occurredAt,
                        initialNotes = request.notes,
                        initialDetails = request.details,
                        correctionTarget = request.target,
                        onDismiss = { editorRequest = null },
                        onSaved = {
                            editorRequest = null
                            transientMessage = context.getString(R.string.event_correction_saved)
                            reloadToken++
                        },
                    )
                }
            }
        }
    }

    exportConfirmation?.let { format ->
        val loadedSession = (loadState as? DetailLoad.Loaded)?.detail?.session
        if (loadedSession != null) {
            AlertDialog(
                onDismissRequest = { exportConfirmation = null },
                title = { Text(stringResource(R.string.export_confirm_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (loadedSession.isTraining) {
                            Text(
                                stringResource(R.string.export_confirm_training_only),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Text(stringResource(R.string.export_confirm_body))
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        exportConfirmation = null
                        if (format == ExportFormat.CSV) csvLauncher.launch(suggestedName(loadedSession, format))
                        else pdfLauncher.launch(suggestedName(loadedSession, format))
                    }) {
                        Text(stringResource(R.string.export_confirm_continue))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { exportConfirmation = null }) { Text(stringResource(R.string.cancel)) }
                },
            )
        }
    }
}

@Composable
private fun EffectiveEventCard(
    event: EffectiveEvent,
    showAuditDetails: Boolean,
    locale: Locale,
    onCorrect: () -> Unit,
) {
    val resources = LocalContext.current.resources
    val highContrast = LocalHighContrast.current
    GyCard(
        containerColor = if (event.wasCorrected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surface,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatTime(event.occurredAtEpochMs, locale),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (event.wasCorrected) {
                Surface(
                    color = if (highContrast) GyBrandColors.TrainingBannerHighContrast else GyBrandColors.TrainingBanner,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        stringResource(R.string.event_corrected_badge, event.corrections.size),
                        Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        Text(
            stringResource(eventTypeRes(event.type)),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        localizedDetailLines(resources, event.type, event.details).forEach { line ->
            Text(line, style = MaterialTheme.typography.bodyLarge)
        }
        if (event.notes.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(event.notes, style = MaterialTheme.typography.bodyLarge)
        }
        if (event.wasCorrected) {
            if (event.occurredAtEpochMs != event.original.occurredAtEpochMs) {
                Text(
                    stringResource(
                        R.string.event_original_time,
                        formatDateTime(event.original.occurredAtEpochMs, locale),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            event.latestCorrection?.correction?.let { correction ->
                Text(
                    stringResource(R.string.event_latest_reason, correction.reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showAuditDetails) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.event_recorded_at, formatDateTime(event.original.recordedAtEpochMs, locale)) +
                    " · " + stringResource(R.string.event_source_label, stringResource(sourceRes(event.original.source))),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.event_hash, event.original.hash),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        GyButton(
            text = stringResource(R.string.correct_event),
            onClick = onCorrect,
            modifier = Modifier.fillMaxWidth(),
            style = GyButtonStyle.SECONDARY,
        )
    }
}

@Composable
private fun AuditEventCard(
    event: RecordedEvent,
    showAuditDetails: Boolean,
    locale: Locale,
) {
    val resources = LocalContext.current.resources
    val correction = event.correction
    GyCard(
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Text(
            "#${event.sequence} · ${formatTime(event.recordedAtEpochMs, locale)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(eventTypeRes(event.type)),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        if (event.type == ResusEventType.CORRECTION && correction != null) {
            Text(
                stringResource(R.string.event_correction_of, correction.correctedEventId.take(8)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "${stringResource(R.string.detail_correction_reason)}: ${correction.reason}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "${stringResource(R.string.detail_replacement_type)}: ${stringResource(eventTypeRes(correction.replacementType))}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "${stringResource(R.string.detail_replacement_occurrence)}: ${formatDateTime(correction.replacementOccurredAtEpochMs, locale)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            localizedDetailLines(resources, correction.replacementType, correction.replacementDetails).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
            if (correction.replacementNotes.isNotBlank()) {
                Text(
                    "${stringResource(R.string.detail_replacement_notes)}: ${correction.replacementNotes}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            Text(
                "${stringResource(R.string.event_occurred_label)}: ${formatDateTime(event.occurredAtEpochMs, locale)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            localizedDetailLines(resources, event.type, event.details).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
            if (event.notes.isNotBlank()) Text(event.notes, style = MaterialTheme.typography.bodyMedium)
        }
        if (showAuditDetails) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.event_source_label, stringResource(sourceRes(event.source))) +
                    " · " + stringResource(R.string.event_recorded_at, formatDateTime(event.recordedAtEpochMs, locale)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.event_hash, event.hash),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
