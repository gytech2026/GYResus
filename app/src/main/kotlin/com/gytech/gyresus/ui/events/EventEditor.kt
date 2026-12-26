package com.gytech.gyresus.ui.events

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gytech.gyresus.AppViewModel
import com.gytech.gyresus.R
import com.gytech.gyresus.data.EventValidationException
import com.gytech.gyresus.data.SessionRecord
import com.gytech.gyresus.protocol.CorrectionDraft
import com.gytech.gyresus.protocol.EventDetailKeys
import com.gytech.gyresus.protocol.EventDetailValues
import com.gytech.gyresus.protocol.EventDraft
import com.gytech.gyresus.protocol.EventSource
import com.gytech.gyresus.protocol.EventValidationIssue
import com.gytech.gyresus.protocol.RecordedEvent
import com.gytech.gyresus.protocol.ResusEventType
import com.gytech.gyresus.ui.components.GyButton
import com.gytech.gyresus.ui.components.GyButtonStyle
import com.gytech.gyresus.ui.eventTypeRes
import com.gytech.gyresus.ui.formatDateTime
import com.gytech.gyresus.ui.validationMessageRes
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * Create an actual-event entry, or append a linked correction when [correctionTarget] is supplied.
 * No field here contains a suggested dose, energy or treatment recommendation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditorSheet(
    viewModel: AppViewModel,
    session: SessionRecord,
    initialType: ResusEventType,
    initialOccurredAt: Long,
    initialNotes: String = "",
    initialDetails: Map<String, String> = emptyMap(),
    correctionTarget: RecordedEvent? = null,
    prefillCorrectionReason: String? = null,
    onDismiss: () -> Unit,
    onSaved: (RecordedEvent) -> Unit,
) {
    val runtime = viewModel.runtime
    val coordinator = runtime.coordinator
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val correctMode = correctionTarget != null

    var type by remember(initialType, correctionTarget?.id) { mutableStateOf(initialType) }
    var occurredAt by remember(initialOccurredAt, correctionTarget?.id) { mutableStateOf(initialOccurredAt) }
    var notes by remember(initialNotes, correctionTarget?.id) { mutableStateOf(initialNotes) }
    var details by remember(initialDetails, correctionTarget?.id) {
        mutableStateOf(initialDetails.filterValues { it.isNotBlank() })
    }
    var correctionReason by remember(prefillCorrectionReason, correctionTarget?.id) {
        mutableStateOf(prefillCorrectionReason.orEmpty())
    }
    var issues by remember { mutableStateOf<List<EventValidationIssue>>(emptyList()) }
    var saving by remember { mutableStateOf(false) }
    var generalError by remember { mutableStateOf<String?>(null) }
    var typeMenuOpen by remember { mutableStateOf(false) }

    fun hasError(field: String): Boolean = issues.any { it.field == field }
    fun putDetail(key: String, value: String) {
        details = details.toMutableMap().apply { this[key] = value }
        issues = issues.filterNot { it.field == key }
    }
    fun removeDetail(key: String) {
        details = details.toMutableMap().apply { remove(key) }
        issues = issues.filterNot { it.field == key }
    }
    fun submit() {
        if (saving) return
        saving = true
        generalError = null
        scope.launch {
            val now = runtime.wallClock.nowEpochMs()
            val cleaned = details.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
            try {
                val saved = if (correctionTarget != null) {
                    if (correctionReason.isBlank()) {
                        issues = listOf(
                            EventValidationIssue(
                                "correctionReason",
                                com.gytech.gyresus.protocol.EventValidationCode.CORRECTION_REASON_REQUIRED,
                            ),
                        )
                        saving = false
                        return@launch
                    }
                    coordinator.recordCorrection(
                        CorrectionDraft(
                            correctedEventId = correctionTarget.id,
                            reason = correctionReason.trim(),
                            replacementType = type,
                            replacementOccurredAtEpochMs = occurredAt,
                            replacementNotes = notes.trim(),
                            replacementDetails = cleaned,
                            recordedAtEpochMs = now,
                        ),
                    )
                } else {
                    coordinator.recordEvent(
                        EventDraft(
                            type = type,
                            occurredAtEpochMs = occurredAt,
                            recordedAtEpochMs = now,
                            notes = notes.trim(),
                            details = cleaned,
                            source = EventSource.DETAIL_FORM,
                        ),
                    )
                }
                saving = false
                onSaved(saved)
            } catch (error: EventValidationException) {
                issues = error.issues
                saving = false
            } catch (error: Exception) {
                generalError = context.getString(R.string.event_storage_failed)
                saving = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Text(
                if (correctMode) stringResource(R.string.event_correct_title)
                else stringResource(R.string.event_detail_title, stringResource(eventTypeRes(type))),
                style = MaterialTheme.typography.headlineSmall,
            )
            if (correctMode) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(R.string.event_correction_preserves),
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Text(stringResource(R.string.event_type_label), style = MaterialTheme.typography.labelLarge)
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { typeMenuOpen = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Text(
                        stringResource(eventTypeRes(type)),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(
                    expanded = typeMenuOpen,
                    onDismissRequest = { typeMenuOpen = false },
                    modifier = Modifier.heightIn(max = 520.dp),
                ) {
                    ResusEventType.values().filter { it != ResusEventType.CORRECTION }.forEach { candidate ->
                        DropdownMenuItem(
                            text = { Text(stringResource(eventTypeRes(candidate))) },
                            onClick = {
                                typeMenuOpen = false
                                if (candidate != type) {
                                    type = candidate
                                    details = emptyMap()
                                    issues = emptyList()
                                }
                            },
                        )
                    }
                }
            }

            EventTypeFields(
                type = type,
                details = details,
                hasError = ::hasError,
                putDetail = ::putDetail,
                removeDetail = ::removeDetail,
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it; issues = issues.filterNot { issue -> issue.field == "notes" } },
                label = { Text(stringResource(if (type == ResusEventType.NOTE) R.string.event_note_hint else R.string.event_note_hint)) },
                isError = hasError("notes"),
                minLines = if (type == ResusEventType.NOTE) 3 else 1,
                modifier = Modifier.fillMaxWidth(),
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "${stringResource(R.string.event_occurred_label)}: ${formatDateTime(occurredAt, locale)}",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    TextButton(onClick = {
                        openOccurrencePicker(context, occurredAt) { picked ->
                            occurredAt = picked
                            issues = issues.filterNot {
                                it.code == com.gytech.gyresus.protocol.EventValidationCode.OCCURRENCE_TOO_FUTURE ||
                                    it.code == com.gytech.gyresus.protocol.EventValidationCode.OCCURRENCE_BEFORE_SESSION
                            }
                        }
                    }) {
                        Text(stringResource(R.string.event_edit_time))
                    }
                }
            }

            if (correctMode) {
                OutlinedTextField(
                    value = correctionReason,
                    onValueChange = {
                        correctionReason = it
                        issues = issues.filterNot { issue -> issue.field == "correctionReason" }
                    },
                    label = { Text(stringResource(R.string.event_correction_reason)) },
                    isError = hasError("correctionReason"),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    stringResource(R.string.event_entry_time_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (issues.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(10.dp)) {
                        issues.distinct().forEach { issue ->
                            Text(
                                "• " + stringResource(validationMessageRes(issue.code)),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            generalError?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GyButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    enabled = !saving,
                    style = GyButtonStyle.SECONDARY,
                )
                GyButton(
                    text = stringResource(if (correctMode) R.string.event_save_correction else R.string.event_save),
                    onClick = ::submit,
                    modifier = Modifier.weight(1.5f),
                    enabled = !saving,
                    style = GyButtonStyle.PRIMARY,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StringChoiceRow(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    isError: Boolean,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEach { (value, text) ->
                FilterChip(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    label = { Text(text) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

@Composable
private fun EventTypeFields(
    type: ResusEventType,
    details: Map<String, String>,
    hasError: (String) -> Boolean,
    putDetail: (String, String) -> Unit,
    removeDetail: (String) -> Unit,
) {
    when (type) {
        ResusEventType.SHOCK_DELIVERED -> {
            StringChoiceRow(
                label = stringResource(R.string.event_shock_device),
                options = listOf(
                    EventDetailValues.DEVICE_AED to stringResource(R.string.event_device_aed),
                    EventDetailValues.DEVICE_MANUAL to stringResource(R.string.event_device_manual),
                ),
                selected = details[EventDetailKeys.DEVICE].orEmpty(),
                onSelect = { putDetail(EventDetailKeys.DEVICE, it) },
                isError = hasError(EventDetailKeys.DEVICE),
            )
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(
                            if (details[EventDetailKeys.ENERGY_KNOWN] == EventDetailValues.TRUE) R.string.event_energy_known
                            else R.string.event_energy_unknown,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Switch(
                    checked = details[EventDetailKeys.ENERGY_KNOWN] == EventDetailValues.TRUE,
                    onCheckedChange = { known ->
                        if (known) {
                            putDetail(EventDetailKeys.ENERGY_KNOWN, EventDetailValues.TRUE)
                        } else {
                            putDetail(EventDetailKeys.ENERGY_KNOWN, EventDetailValues.FALSE)
                            removeDetail(EventDetailKeys.ENERGY_JOULES)
                        }
                    },
                )
            }
            if (details[EventDetailKeys.ENERGY_KNOWN] == EventDetailValues.TRUE) {
                OutlinedTextField(
                    value = details[EventDetailKeys.ENERGY_JOULES].orEmpty(),
                    onValueChange = { putDetail(EventDetailKeys.ENERGY_JOULES, it) },
                    label = { Text(stringResource(R.string.event_energy_label)) },
                    supportingText = { Text(stringResource(R.string.event_energy_help)) },
                    isError = hasError(EventDetailKeys.ENERGY_JOULES),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    stringResource(R.string.event_energy_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ResusEventType.AED_ANALYSIS_RECORDED -> {
            StringChoiceRow(
                label = stringResource(R.string.event_aed_analysis),
                options = listOf(
                    EventDetailValues.ANALYSIS_SHOCK_ADVISED to stringResource(R.string.event_analysis_advised),
                    EventDetailValues.ANALYSIS_NON_SHOCKABLE to stringResource(R.string.event_analysis_nonshockable),
                    EventDetailValues.ANALYSIS_UNKNOWN to stringResource(R.string.event_analysis_unknown),
                ),
                selected = details[EventDetailKeys.ANALYSIS_RESULT].orEmpty(),
                onSelect = { putDetail(EventDetailKeys.ANALYSIS_RESULT, it) },
                isError = hasError(EventDetailKeys.ANALYSIS_RESULT),
            )
        }
        ResusEventType.MEDICATION_PREPARED, ResusEventType.MEDICATION_ADMINISTERED -> {
            Text(
                stringResource(R.string.event_med_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EventTextField(
                key = EventDetailKeys.MEDICATION_NAME,
                label = stringResource(R.string.event_med_name),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
            )
            EventTextField(
                key = EventDetailKeys.PREPARATION,
                label = stringResource(R.string.event_med_prep),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
            )
            EventTextField(
                key = EventDetailKeys.CONCENTRATION,
                label = stringResource(R.string.event_med_concentration),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
            )
            EventTextField(
                key = EventDetailKeys.VOLUME_ML,
                label = stringResource(R.string.event_med_volume),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
                numeric = true,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EventTextField(
                    key = EventDetailKeys.DOSE,
                    label = stringResource(R.string.event_med_dose),
                    details = details,
                    hasError = hasError,
                    putDetail = putDetail,
                    numeric = true,
                    modifier = Modifier.weight(1f),
                )
                EventTextField(
                    key = EventDetailKeys.DOSE_UNIT,
                    label = stringResource(R.string.event_med_unit),
                    details = details,
                    hasError = hasError,
                    putDetail = putDetail,
                    modifier = Modifier.weight(1f),
                )
            }
            EventTextField(
                key = EventDetailKeys.ROUTE,
                label = stringResource(R.string.event_med_route),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
            )
        }
        ResusEventType.ADVANCED_AIRWAY_ESTABLISHED -> {
            StringChoiceRow(
                label = stringResource(R.string.event_airway_type),
                options = listOf(
                    EventDetailValues.AIRWAY_ENDOTRACHEAL to stringResource(R.string.event_airway_endo),
                    EventDetailValues.AIRWAY_SUPRAGLOTTIC to stringResource(R.string.event_airway_sga),
                    EventDetailValues.AIRWAY_OTHER to stringResource(R.string.event_airway_other),
                ),
                selected = details[EventDetailKeys.AIRWAY_TYPE].orEmpty(),
                onSelect = { putDetail(EventDetailKeys.AIRWAY_TYPE, it) },
                isError = hasError(EventDetailKeys.AIRWAY_TYPE),
            )
            EventTextField(
                key = EventDetailKeys.AIRWAY_SIZE,
                label = stringResource(R.string.event_airway_size),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
            )
            EventTextField(
                key = EventDetailKeys.AIRWAY_CONFIRMATION,
                label = stringResource(R.string.event_airway_confirmation),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
            )
        }
        ResusEventType.RHYTHM_ASSESSED -> {
            Text(
                stringResource(R.string.event_rhythm_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EventTextField(
                key = EventDetailKeys.RHYTHM,
                label = stringResource(R.string.event_rhythm),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
            )
        }
        ResusEventType.RESUSCITATION_ENDED -> {
            EventTextField(
                key = EventDetailKeys.END_REASON,
                label = stringResource(R.string.event_end_reason),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
            )
        }
        ResusEventType.HANDOVER -> {
            EventTextField(
                key = EventDetailKeys.HANDOVER_TO,
                label = stringResource(R.string.event_handover_to),
                details = details,
                hasError = hasError,
                putDetail = putDetail,
            )
        }
        else -> Unit
    }
}

@Composable
private fun EventTextField(
    key: String,
    label: String,
    details: Map<String, String>,
    hasError: (String) -> Boolean,
    putDetail: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
) {
    OutlinedTextField(
        value = details[key].orEmpty(),
        onValueChange = { putDetail(key, it) },
        label = { Text(label) },
        isError = hasError(key),
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
    )
}

private fun openOccurrencePicker(context: Context, initialEpochMs: Long, onPicked: (Long) -> Unit) {
    val initial = Calendar.getInstance().apply { timeInMillis = initialEpochMs }
    DatePickerDialog(
        context,
        { _, year, month, day ->
            val picked = Calendar.getInstance().apply {
                timeInMillis = initialEpochMs
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
            }
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    picked.set(Calendar.HOUR_OF_DAY, hour)
                    picked.set(Calendar.MINUTE, minute)
                    picked.set(Calendar.SECOND, 0)
                    picked.set(Calendar.MILLISECOND, 0)
                    onPicked(picked.timeInMillis)
                },
                initial.get(Calendar.HOUR_OF_DAY),
                initial.get(Calendar.MINUTE),
                DateFormat.is24HourFormat(context),
            ).show()
        },
        initial.get(Calendar.YEAR),
        initial.get(Calendar.MONTH),
        initial.get(Calendar.DAY_OF_MONTH),
    ).show()
}

