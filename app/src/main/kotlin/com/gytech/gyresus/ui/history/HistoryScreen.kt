package com.gytech.gyresus.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gytech.gyresus.AppViewModel
import com.gytech.gyresus.R
import com.gytech.gyresus.audio.GuidanceStatus
import com.gytech.gyresus.data.SessionRecord
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.RecordedEvent
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.protocol.SessionStatus
import com.gytech.gyresus.ui.categoryRes
import com.gytech.gyresus.ui.components.ChoiceChips
import com.gytech.gyresus.ui.components.GyButton
import com.gytech.gyresus.ui.components.GyButtonStyle
import com.gytech.gyresus.ui.components.GyCard
import com.gytech.gyresus.ui.formatDateTime
import com.gytech.gyresus.ui.formatDuration
import com.gytech.gyresus.ui.modeRes
import com.gytech.gyresus.ui.theme.GyBrandColors
import com.gytech.gyresus.ui.theme.LocalHighContrast
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine

private sealed interface HistoryLoad {
    data object Loading : HistoryLoad
    data class Loaded(
        val sessions: List<SessionRecord>,
        val eventsBySession: Map<String, List<RecordedEvent>>,
    ) : HistoryLoad
    data class Failed(val message: String) : HistoryLoad
}

@Composable
fun HistoryScreen(
    viewModel: AppViewModel,
    onOpenSession: (String) -> Unit,
) {
    val runtime = viewModel.runtime
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val highContrast = LocalHighContrast.current
    var reloadToken by remember { mutableIntStateOf(0) }
    val loadState by produceState<HistoryLoad>(initialValue = HistoryLoad.Loading, reloadToken) {
        combine(runtime.repository.observeSessions(), runtime.repository.observeAllEvents()) { sessions, events ->
            HistoryLoad.Loaded(sessions, events.groupBy { it.sessionId })
        }
            .catch { error -> value = HistoryLoad.Failed(error.message ?: error.javaClass.simpleName) }
            .collect { value = it }
    }
    var kindFilter by rememberSaveable { mutableStateOf(SessionKind.REAL.name) }
    var query by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf("ALL") }
    var modeFilter by rememberSaveable { mutableStateOf("ALL") }
    val kind = SessionKind.valueOf(kindFilter)

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
            Text(stringResource(R.string.history_title), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.brand), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        when (val state = loadState) {
            HistoryLoad.Loading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.history_loading))
                }
            }
            is HistoryLoad.Failed -> {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(R.string.history_error, state.message),
                            Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    GyButton(
                        text = stringResource(R.string.history_error_retry),
                        onClick = { reloadToken++ },
                        style = GyButtonStyle.SECONDARY,
                    )
                }
            }
            is HistoryLoad.Loaded -> {
                val allForKind = state.sessions.filter { it.kind == kind }
                val modeOptions = if (kind == SessionKind.TRAINING) listOf("ALL", SessionMode.TRAINING.name)
                else listOf("ALL", SessionMode.BYSTANDER.name, SessionMode.PROFESSIONAL.name)
                if (modeFilter !in modeOptions) modeFilter = "ALL"
                val needle = query.trim().lowercase()
                val filtered = allForKind.filter { session ->
                    val categoryOk = categoryFilter == "ALL" || session.category.name == categoryFilter
                    val modeOk = modeFilter == "ALL" || session.mode.name == modeFilter
                    val searchOk = needle.isEmpty() || matchesSearch(session, state.eventsBySession[session.id].orEmpty(), needle)
                    categoryOk && modeOk && searchOk
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        ChoiceChips(
                            options = listOf(SessionKind.REAL, SessionKind.TRAINING),
                            selected = kind,
                            label = {
                                stringResource(if (it == SessionKind.REAL) R.string.history_real_tab else R.string.history_training_tab)
                            },
                            onSelect = {
                                kindFilter = it.name
                                modeFilter = "ALL"
                            },
                        )
                    }
                    item {
                        Surface(
                            color = if (kind == SessionKind.TRAINING) GyBrandColors.TrainingBanner else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (kind == SessionKind.TRAINING) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(if (kind == SessionKind.TRAINING) R.string.history_training_notice else R.string.history_real_notice),
                                Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.history_search_clear))
                                    }
                                }
                            },
                            placeholder = { Text(stringResource(R.string.history_search_hint)) },
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterMenu(
                                label = stringResource(R.string.history_filter_category),
                                selected = categoryFilter,
                                options = listOf("ALL") + PatientCategory.values().map { it.name },
                                optionLabel = { value ->
                                    if (value == "ALL") stringResource(R.string.history_filter_all)
                                    else stringResource(categoryRes(PatientCategory.valueOf(value)))
                                },
                                onSelect = { categoryFilter = it },
                                modifier = Modifier.weight(1f),
                            )
                            FilterMenu(
                                label = stringResource(R.string.history_filter_mode),
                                selected = modeFilter,
                                options = modeOptions,
                                optionLabel = { value ->
                                    if (value == "ALL") stringResource(R.string.history_filter_all)
                                    else stringResource(modeRes(SessionMode.valueOf(value)))
                                },
                                onSelect = { modeFilter = it },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                stringResource(
                                    when {
                                        allForKind.isEmpty() && kind == SessionKind.TRAINING -> R.string.history_empty_training
                                        allForKind.isEmpty() -> R.string.history_empty_real
                                        else -> R.string.history_empty_filtered
                                    },
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { session ->
                            val active = uiState?.takeIf { it.session.id == session.id }
                            SessionCard(
                                session = session,
                                durationMs = active?.elapsedMs ?: session.recordedDurationMs,
                                activeGuidance = active != null,
                                locale = locale,
                                highContrast = highContrast,
                                onClick = { onOpenSession(session.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun matchesSearch(session: SessionRecord, events: List<RecordedEvent>, needle: String): Boolean {
    if (session.id.lowercase().contains(needle)) return true
    if (session.endReason?.lowercase()?.contains(needle) == true) return true
    if (session.endHandover?.lowercase()?.contains(needle) == true) return true
    if (session.category.name.lowercase().contains(needle) || session.mode.name.lowercase().contains(needle)) return true
    if (session.protocolId.lowercase().contains(needle) || session.protocolVersion.lowercase().contains(needle)) return true
    return events.any { event ->
        event.type.name.lowercase().contains(needle) ||
            event.notes.lowercase().contains(needle) ||
            event.details.values.any { it.lowercase().contains(needle) } ||
            event.correction?.reason?.lowercase()?.contains(needle) == true ||
            event.correction?.replacementNotes?.lowercase()?.contains(needle) == true ||
            event.correction?.replacementDetails?.values?.any { it.lowercase().contains(needle) } == true
    }
}

@Composable
private fun FilterMenu(
    label: String,
    selected: String,
    options: List<String>,
    optionLabel: @Composable (String) -> String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(optionLabel(selected), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun SessionCard(
    session: SessionRecord,
    durationMs: Long,
    activeGuidance: Boolean,
    locale: java.util.Locale,
    highContrast: Boolean,
    onClick: () -> Unit,
) {
    val training = session.kind == SessionKind.TRAINING
    GyCard(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = if (training) (if (highContrast) GyBrandColors.TrainingBannerHighContrast else GyBrandColors.TrainingBanner)
                else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (training) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(
                    stringResource(if (training) R.string.session_card_kind_training else R.string.session_card_kind_real),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(if (session.status == SessionStatus.ACTIVE) R.string.session_card_status_active else R.string.session_card_status_completed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(formatDateTime(session.startedAtEpochMs, locale), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(categoryRes(session.category)) + " · " + stringResource(modeRes(session.mode)),
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            stringResource(R.string.session_meta_duration) + ": " + formatDuration(durationMs) + if (activeGuidance) "  ●" else "",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        session.endReason?.takeIf { it.isNotBlank() }?.let { reason ->
            Spacer(Modifier.height(4.dp))
            Text(reason, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
        }
    }
}
