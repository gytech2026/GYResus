package com.gytech.gyresus.ui.prompter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gytech.gyresus.AppViewModel
import com.gytech.gyresus.R
import com.gytech.gyresus.audio.AudioNotice
import com.gytech.gyresus.audio.AudioStatus
import com.gytech.gyresus.audio.GuidanceStatus
import com.gytech.gyresus.audio.ResusRuntime
import com.gytech.gyresus.audio.SessionUiState
import com.gytech.gyresus.data.AppSettings
import com.gytech.gyresus.data.AppLanguage
import com.gytech.gyresus.data.ShortcutLayout
import com.gytech.gyresus.protocol.EventAudit
import com.gytech.gyresus.protocol.EventDraft
import com.gytech.gyresus.protocol.EventSource
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.ProtocolAction
import com.gytech.gyresus.protocol.ProtocolDefinition
import com.gytech.gyresus.protocol.ProtocolIntendedUse
import com.gytech.gyresus.protocol.ProtocolState
import com.gytech.gyresus.protocol.ProtocolStateKind
import com.gytech.gyresus.protocol.RecordedEvent
import com.gytech.gyresus.protocol.ResusEventType
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.ui.audioNoticeRes
import com.gytech.gyresus.ui.categoryRes
import com.gytech.gyresus.ui.components.GyButton
import com.gytech.gyresus.ui.components.GyButtonStyle
import com.gytech.gyresus.ui.components.GyCard
import com.gytech.gyresus.ui.components.SectionTitle
import com.gytech.gyresus.ui.components.StatusBanner
import com.gytech.gyresus.ui.eventTypeRes
import com.gytech.gyresus.ui.events.EventEditorSheet
import com.gytech.gyresus.ui.formatDateTime
import com.gytech.gyresus.ui.formatDuration
import com.gytech.gyresus.ui.formatTime
import com.gytech.gyresus.ui.interruptionRes
import com.gytech.gyresus.ui.protocolTextRes
import com.gytech.gyresus.ui.regionRes
import com.gytech.gyresus.ui.theme.GyBrandColors
import com.gytech.gyresus.ui.theme.LocalHighContrast
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.Locale

private val QUICK_TYPES = listOf(
    ResusEventType.RESUSCITATION_STARTED,
    ResusEventType.CPR_STARTED,
    ResusEventType.CPR_PAUSED,
    ResusEventType.CPR_RESUMED,
    ResusEventType.AED_ATTACHED,
    ResusEventType.SHOCK_DELIVERED,
    ResusEventType.MEDICATION_ADMINISTERED,
    ResusEventType.ROSC,
)

private val ONE_TAP_TYPES = setOf(
    ResusEventType.RESUSCITATION_STARTED,
    ResusEventType.CPR_STARTED,
    ResusEventType.CPR_PAUSED,
    ResusEventType.CPR_RESUMED,
    ResusEventType.AED_ATTACHED,
    ResusEventType.ROSC,
    ResusEventType.HANDOVER,
)

private val ALL_EVENT_TYPES = ResusEventType.values().filter { it != ResusEventType.CORRECTION }

private data class EditorRequest(
    val type: ResusEventType,
    val correctionTarget: RecordedEvent? = null,
    val initialOccurredAt: Long,
    val initialNotes: String = "",
    val initialDetails: Map<String, String> = emptyMap(),
    val prefillCorrectionReason: String? = null,
)

@Composable
private fun rememberSessionEvents(runtime: ResusRuntime, sessionId: String): List<RecordedEvent> {
    val state = produceState(initialValue = emptyList<RecordedEvent>(), sessionId) {
        runtime.repository.observeEvents(sessionId)
            .catch { error -> runtime.coordinator.reportStorageError(error) }
            .collect { value = it }
    }
    return state.value
}

@Composable
fun PrompterScreen(
    viewModel: AppViewModel,
    onMinimize: () -> Unit,
    onOpenTimeline: (String) -> Unit,
    onEnded: () -> Unit,
) {
    BackHandler(onBack = onMinimize)
    val activeState by viewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val settings = settingsState ?: AppSettings()
    val audioStatus by viewModel.runtime.audioEngine.status.collectAsStateWithLifecycle()
    val active = activeState
    if (active == null) {
        PrompterMissing(onMinimize)
        return
    }
    val runtime = viewModel.runtime
    val coordinator = runtime.coordinator
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = LocalConfiguration.current.locales[0]
    val highContrast = LocalHighContrast.current
    val definition = active.definition
    val state = definition.state(active.snapshot.protocolStateId) ?: definition.initialState()
    val documentOnly = definition.intendedUse == ProtocolIntendedUse.DOCUMENTATION_ONLY
    val training = active.isTraining
    val events = rememberSessionEvents(runtime, active.session.id)
    val projection = remember(events) { EventAudit.project(events) }
    val eventsByOriginalId = remember(projection) { projection.effective.associateBy { it.original.id } }
    val eventsById = remember(events) { events.associateBy { it.id } }
    val stateTransitions = state.transitions

    var editorRequest by remember { mutableStateOf<EditorRequest?>(null) }
    var allEventsOpen by remember { mutableStateOf(false) }
    var endDialogOpen by remember { mutableStateOf(false) }
    var lastQuickEvent by remember { mutableStateOf<RecordedEvent?>(null) }
    var transientMessage by remember { mutableStateOf<String?>(null) }
    val quickDetailsReason = stringResource(R.string.event_quick_details_reason)
    val quickHint = stringResource(R.string.quick_entry_hint)

    LaunchedEffect(transientMessage) {
        if (transientMessage != null) {
            delay(4_500L)
            transientMessage = null
        }
    }

    fun callEmergency() {
        try {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${settings.emergencyRegion.emergencyNumber}")))
        } catch (error: Exception) {
            transientMessage = context.getString(R.string.generic_error, error.message ?: "dialer unavailable")
        }
    }

    fun onEventTile(type: ResusEventType) {
        val now = runtime.wallClock.nowEpochMs()
        if (settings.quickEntry && type in ONE_TAP_TYPES) {
            scope.launch {
                try {
                    val saved = coordinator.recordEvent(
                        EventDraft(
                            type = type,
                            occurredAtEpochMs = now,
                            recordedAtEpochMs = now,
                            source = EventSource.QUICK_SHORTCUT,
                        ),
                    )
                    lastQuickEvent = saved
                    transientMessage = context.getString(R.string.event_recorded, context.getString(eventTypeRes(type)))
                } catch (_: Exception) {
                    // Validation/storage failure is surfaced by the editor or global storage strip.
                    editorRequest = EditorRequest(type = type, initialOccurredAt = now)
                }
            }
        } else {
            editorRequest = EditorRequest(type = type, initialOccurredAt = now)
        }
    }

    Column(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 34.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            when {
                training -> StatusBanner(
                    title = stringResource(R.string.prompter_training_label),
                    subtitle = stringResource(R.string.training_banner_sub),
                    background = if (highContrast) GyBrandColors.TrainingBannerHighContrast else GyBrandColors.TrainingBanner,
                )
                documentOnly -> StatusBanner(
                    title = stringResource(R.string.prompter_doc_label),
                    subtitle = stringResource(R.string.doc_banner_sub),
                    background = if (highContrast) GyBrandColors.DocBannerHighContrast else GyBrandColors.DocBanner,
                )
                else -> StatusBanner(
                    title = stringResource(R.string.prompter_real_label),
                    background = if (highContrast) GyBrandColors.RealBannerHighContrast else GyBrandColors.RealBanner,
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onMinimize,
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.minimize_label))
                    Spacer(Modifier.width(2.dp))
                    Text(stringResource(R.string.minimize_label), style = MaterialTheme.typography.labelMedium)
                }
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                ) {
                    Text(
                        stringResource(protocolTextRes(definition.titleKey)),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                    )
                    Text(
                        stringResource(categoryRes(active.session.category)) + " · " +
                            stringResource(com.gytech.gyresus.ui.modeRes(active.session.mode)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                GyButton(
                    text = stringResource(R.string.call_now, settings.emergencyRegion.emergencyNumber),
                    onClick = ::callEmergency,
                    icon = Icons.Filled.Phone,
                    style = GyButtonStyle.DANGER,
                )
            }
        }

        if (active.recoveredThisRun) {
            item { NoticeStrip(stringResource(R.string.timing_warning_recovered), info = true) }
        }
        if (active.snapshot.timingConfidence == com.gytech.gyresus.protocol.TimingConfidence.WALL_ESTIMATED_AFTER_REBOOT) {
            item { NoticeStrip(stringResource(R.string.timing_warning_reboot), info = false) }
        }
        if (!documentOnly && audioStatus.mediaVolumeMuted) {
            item { NoticeStrip(stringResource(R.string.muted_warning), info = false) }
        }
        val notificationGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!notificationGranted) {
            item { NoticeStrip(stringResource(R.string.notification_hidden_warning), info = false) }
        }
        audioStatus.notice?.let { notice ->
            if (!documentOnly) item { NoticeStrip(stringResource(audioNoticeRes(notice)), info = false) }
        }
        if (training) {
            item {
                Text(
                    stringResource(R.string.prompter_review_draft, definition.version),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        item {
            ActionCard(
                active = active,
                state = state,
                definition = definition,
                settings = settings,
                audioStatus = audioStatus,
                training = training,
                onAudioControl = {
                    if (active.guidanceStatus == GuidanceStatus.PLAYING) coordinator.pauseGuidanceByUser()
                    else coordinator.resumeGuidanceByUser()
                },
            )
        }

        if (!documentOnly && stateTransitions.isNotEmpty()) {
            item {
                GyCard {
                    SectionTitle(stringResource(R.string.state_action_label))
                    Text(
                        stringResource(R.string.state_action_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stateTransitions.forEach { transition ->
                            GyButton(
                                text = stringResource(protocolTextRes(transition.labelKey)),
                                onClick = { scope.launch { coordinator.performProtocolAction(transition.action) } },
                                modifier = Modifier.fillMaxWidth(),
                                style = if (transition.action == ProtocolAction.RESUME_CPR || transition.action == ProtocolAction.START_CPR) {
                                    GyButtonStyle.TONAL
                                } else {
                                    GyButtonStyle.SECONDARY
                                },
                            )
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { endDialogOpen = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Filled.StopCircle, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (training) R.string.end_training_button else R.string.end_session_button),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        item {
            SectionTitle(stringResource(R.string.record_actual_heading))
            Spacer(Modifier.height(3.dp))
            Text(stringResource(R.string.record_actual_sub), style = MaterialTheme.typography.bodyMedium)
            if (settings.quickEntry) {
                Spacer(Modifier.height(3.dp))
                Text(quickHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item {
            SectionTitle(stringResource(R.string.recent_events))
            Spacer(Modifier.height(4.dp))
            if (projection.effective.isEmpty()) {
                Text(stringResource(R.string.no_events_yet), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    projection.effective.takeLast(3).reversed().forEach { event ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    "${formatTime(event.occurredAtEpochMs, locale)} · ${stringResource(eventTypeRes(event.type))}" +
                                        if (event.wasCorrected) " · " + stringResource(R.string.event_corrected_badge, event.corrections.size) else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (event.notes.isNotBlank()) {
                                    Text(event.notes.take(140), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
        QuickRecordBar(
            quickTypes = QUICK_TYPES,
            lastQuickEvent = lastQuickEvent,
            transientMessage = transientMessage,
            onEventTile = ::onEventTile,
            onOpenAll = { allEventsOpen = true },
            onOpenTimeline = { onOpenTimeline(active.session.id) },
            onAddDetails = { saved ->
                editorRequest = EditorRequest(
                    type = saved.type,
                    correctionTarget = saved,
                    initialOccurredAt = saved.occurredAtEpochMs,
                    initialNotes = saved.notes,
                    initialDetails = saved.details,
                    prefillCorrectionReason = quickDetailsReason,
                )
            },
            onDismissQuick = { lastQuickEvent = null },
        )
    }

    editorRequest?.let { request ->
        EventEditorSheet(
            viewModel = viewModel,
            session = active.session,
            initialType = request.type,
            initialOccurredAt = request.initialOccurredAt,
            initialNotes = request.initialNotes,
            initialDetails = request.initialDetails,
            correctionTarget = request.correctionTarget,
            prefillCorrectionReason = request.prefillCorrectionReason,
            onDismiss = { editorRequest = null },
            onSaved = { saved ->
                editorRequest = null
                lastQuickEvent = null
                transientMessage = if (request.correctionTarget != null) {
                    context.getString(R.string.event_correction_saved)
                } else {
                    context.getString(R.string.event_recorded, context.getString(eventTypeRes(saved.type)))
                }
            },
        )
    }

    if (allEventsOpen) {
        AllEventsSheet(
            layout = settings.shortcutLayout,
            onDismiss = { allEventsOpen = false },
            onPick = { type ->
                allEventsOpen = false
                editorRequest = EditorRequest(type = type, initialOccurredAt = runtime.wallClock.nowEpochMs())
            },
        )
    }

    if (endDialogOpen) {
        EndSessionDialog(
            active = active,
            onDismiss = { endDialogOpen = false },
            onConfirm = { reason, handover, setError, setSaving ->
                scope.launch {
                    val result = coordinator.endActiveSession(reason, handover)
                    result.onSuccess {
                        endDialogOpen = false
                        onEnded()
                    }.onFailure { error ->
                        setSaving(false)
                        setError(context.getString(R.string.end_failed, error.message ?: error.javaClass.simpleName))
                    }
                }
            },
        )
    }
}

/**
 * Anchored recording controls. Keeping one-tap shortcuts outside the scrolling action area means
 * live prompt changes cannot shift the tiles under a rescuer's finger.
 */
@Composable
private fun QuickRecordBar(
    quickTypes: List<ResusEventType>,
    lastQuickEvent: RecordedEvent?,
    transientMessage: String?,
    onEventTile: (ResusEventType) -> Unit,
    onOpenAll: () -> Unit,
    onOpenTimeline: () -> Unit,
    onAddDetails: (RecordedEvent) -> Unit,
    onDismissQuick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (lastQuickEvent != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.event_recorded, stringResource(eventTypeRes(lastQuickEvent.type))),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onAddDetails(lastQuickEvent) }) {
                        Text(stringResource(R.string.add_details))
                    }
                    TextButton(onClick = onDismissQuick) {
                        Text(stringResource(R.string.dismiss))
                    }
                }
            } else if (transientMessage != null) {
                Text(
                    transientMessage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.record_actual_heading),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenAll) {
                    Text(stringResource(R.string.all_events), style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onOpenTimeline) {
                    Text(stringResource(R.string.tab_effective_timeline), style = MaterialTheme.typography.labelMedium)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickTypes.forEach { type ->
                    GyButton(
                        text = stringResource(eventTypeRes(type)),
                        onClick = { onEventTile(type) },
                        style = GyButtonStyle.TONAL,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrompterMissing(onMinimize: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.session_loading), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        GyButton(stringResource(R.string.back), onMinimize, style = GyButtonStyle.SECONDARY)
    }
}

@Composable
private fun NoticeStrip(text: String, info: Boolean) {
    val background = if (info) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
    val foreground = if (info) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
    Surface(
        color = background,
        contentColor = foreground,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(text, Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ActionCard(
    active: SessionUiState,
    state: ProtocolState,
    definition: ProtocolDefinition,
    settings: AppSettings,
    audioStatus: AudioStatus,
    training: Boolean,
    onAudioControl: () -> Unit,
) {
    val documentOnly = definition.intendedUse == ProtocolIntendedUse.DOCUMENTATION_ONLY
    val compact = settings.prompterLayout == com.gytech.gyresus.data.PrompterLayout.COMPACT
    val pulse = remember { Animatable(1f) }
    val playing = active.guidanceStatus == GuidanceStatus.PLAYING
    val bpm = state.metronomeBpm
    val beatEnabled = state.kind == ProtocolStateKind.COMPRESSIONS && playing && bpm != null
    LaunchedEffect(active.beatTick) {
        if (active.beatTick > 0 && beatEnabled) {
            pulse.snapTo(1.26f)
            pulse.animateTo(1f, animationSpec = tween(durationMillis = 260))
        } else {
            pulse.snapTo(1f)
        }
    }
    LaunchedEffect(playing, state.id) {
        if (!beatEnabled) pulse.snapTo(1f)
    }
    val currentPrompt = stringResource(protocolTextRes(state.promptKey))
    GyCard {
        Text(
            stringResource(R.string.now_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            currentPrompt,
            style = (if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
        )

        val nextLabel = state.nextStepLabelKey?.let { stringResource(protocolTextRes(it)) }
        if (settings.showNextStep && nextLabel != null && !documentOnly) {
            Spacer(Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(stringResource(R.string.next_label), style = MaterialTheme.typography.labelMedium)
                    Text(nextLabel, style = MaterialTheme.typography.titleLarge)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.elapsed_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatDuration(active.elapsedMs),
                    style = MaterialTheme.typography.headlineLarge.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.Black,
                )
                active.stateRemainingMs?.takeIf { it > 0 && !documentOnly }?.let { remaining ->
                    Text(
                        stringResource(R.string.step_remaining, formatDuration(remaining)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (state.kind == ProtocolStateKind.COMPRESSIONS && bpm != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .graphicsLayer {
                                scaleX = pulse.value
                                scaleY = pulse.value
                            }
                            .clip(CircleShape)
                            .semantics { contentDescription = "Compression pacing indicator" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            color = if (beatEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (beatEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = CircleShape,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(42.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.pace_label, bpm),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (state.kind == ProtocolStateKind.COMPRESSIONS && bpm != null) {
            Text(
                if (beatEnabled) stringResource(R.string.pace_disclaimer) else stringResource(R.string.beat_waiting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(10.dp))
        val statusText: String
        val statusIsError: Boolean
        when (active.guidanceStatus) {
            GuidanceStatus.PLAYING -> {
                statusText = stringResource(R.string.status_audio_playing)
                statusIsError = false
            }
            GuidanceStatus.PAUSED_BY_USER -> {
                statusText = stringResource(R.string.status_audio_paused_user)
                statusIsError = true
            }
            GuidanceStatus.INTERRUPTED -> {
                val reason = active.interruption ?: com.gytech.gyresus.audio.AudioInterruptionReason.SERVICE_STOPPED
                statusText = stringResource(R.string.status_audio_interrupted, stringResource(interruptionRes(reason)))
                statusIsError = true
            }
            GuidanceStatus.DOCUMENTATION_ONLY -> {
                statusText = stringResource(R.string.status_audio_doc)
                statusIsError = false
            }
            GuidanceStatus.STOPPED -> {
                statusText = stringResource(R.string.status_audio_waiting_voice)
                statusIsError = false
            }
        }
        Surface(
            color = if (statusIsError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (statusIsError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Assertive },
        ) {
            Text(statusText, Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }

        if (!documentOnly) {
            Spacer(Modifier.height(8.dp))
            if (active.canResumeGuidance) {
                Text(
                    stringResource(R.string.audio_resume_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
            }
            GyButton(
                text = stringResource(if (active.guidanceStatus == GuidanceStatus.PLAYING) R.string.pause_audio else R.string.resume_audio),
                onClick = onAudioControl,
                modifier = Modifier.fillMaxWidth(),
                icon = if (active.guidanceStatus == GuidanceStatus.PLAYING) androidx.compose.material.icons.Icons.Filled.GraphicEq
                else androidx.compose.material.icons.Icons.Filled.CheckCircle,
                style = if (active.canResumeGuidance) GyButtonStyle.PRIMARY else GyButtonStyle.SECONDARY,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllEventsSheet(
    layout: ShortcutLayout,
    onDismiss: () -> Unit,
    onPick: (ResusEventType) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 34.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.event_choose_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.record_actual_sub),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (layout == ShortcutLayout.GRID) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ALL_EVENT_TYPES.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { type ->
                                GyButton(
                                    text = stringResource(eventTypeRes(type)),
                                    onClick = { onPick(type) },
                                    modifier = Modifier.weight(1f),
                                    style = GyButtonStyle.TONAL,
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                ALL_EVENT_TYPES.forEach { type ->
                    GyButton(
                        text = stringResource(eventTypeRes(type)),
                        onClick = { onPick(type) },
                        modifier = Modifier.fillMaxWidth(),
                        style = GyButtonStyle.TONAL,
                    )
                }
            }
        }
    }
}

@Composable
private fun EndSessionDialog(
    active: SessionUiState,
    onDismiss: () -> Unit,
    onConfirm: (String, String, (String?) -> Unit, (Boolean) -> Unit) -> Unit,
) {
    val training = active.isTraining
    var reason by remember { mutableStateOf("") }
    var handover by remember { mutableStateOf("") }
    var confirmed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val reasonRequiredText = stringResource(R.string.end_reason_required)
    val confirmRequiredText = stringResource(R.string.end_confirm_required)
    val quickReasons = if (training) listOf(R.string.reason_training, R.string.reason_other)
    else listOf(R.string.reason_handover, R.string.reason_rosc, R.string.reason_clinical, R.string.reason_documentation, R.string.reason_other)
    Dialog(onDismissRequest = { if (!saving) onDismiss() }) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                if (training) {
                    StatusBanner(
                        stringResource(R.string.training_banner),
                        background = if (LocalHighContrast.current) GyBrandColors.TrainingBannerHighContrast else GyBrandColors.TrainingBanner,
                    )
                }
                Text(stringResource(R.string.end_dialog_title), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.end_dialog_body), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.end_reason_quickfill), style = MaterialTheme.typography.labelLarge)
                FlowReasons(
                    reasons = quickReasons,
                    onPick = { reason = it; error = null },
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; error = null },
                    label = { Text(stringResource(R.string.end_reason_label)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = handover,
                    onValueChange = { handover = it },
                    label = { Text(stringResource(R.string.end_handover_label)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = confirmed, onCheckedChange = { confirmed = it })
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.end_confirm_checkbox),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    GyButton(
                        text = stringResource(R.string.cancel),
                        onClick = onDismiss,
                        enabled = !saving,
                        modifier = Modifier.weight(1f),
                        style = GyButtonStyle.SECONDARY,
                    )
                    GyButton(
                        text = stringResource(if (training) R.string.end_training_confirm_button else R.string.end_confirm_button),
                        onClick = {
                            when {
                                reason.isBlank() -> error = reasonRequiredText
                                !confirmed -> error = confirmRequiredText
                                else -> {
                                    saving = true
                                    error = null
                                    onConfirm(reason.trim(), handover.trim(), { error = it }, { saving = it })
                                }
                            }
                        },
                        enabled = !saving,
                        modifier = Modifier.weight(1.5f),
                        style = GyButtonStyle.DANGER,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowReasons(reasons: List<Int>, onPick: (String) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        reasons.forEach { res ->
            val text = stringResource(res)
            FilterChip(
                selected = false,
                onClick = { onPick(text) },
                label = { Text(text) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}
