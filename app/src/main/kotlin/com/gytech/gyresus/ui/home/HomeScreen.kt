package com.gytech.gyresus.ui.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gytech.gyresus.AppViewModel
import com.gytech.gyresus.BuildConfig
import com.gytech.gyresus.R
import com.gytech.gyresus.audio.GuidanceStatus
import com.gytech.gyresus.data.AppSettings
import com.gytech.gyresus.data.RecoveryBehavior
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.ProtocolIntendedUse
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.ui.categoryRes
import com.gytech.gyresus.ui.components.ChoiceChips
import com.gytech.gyresus.ui.components.EmergencyCallButton
import com.gytech.gyresus.ui.components.GyButton
import com.gytech.gyresus.ui.components.GyButtonStyle
import com.gytech.gyresus.ui.components.GyCard
import com.gytech.gyresus.ui.components.SectionTitle
import com.gytech.gyresus.ui.components.TrainingBanner
import com.gytech.gyresus.ui.formatDuration
import com.gytech.gyresus.ui.modeRes
import com.gytech.gyresus.ui.protocolTextRes
import com.gytech.gyresus.ui.regionRes
import com.gytech.gyresus.ui.theme.GyBrandColors
import com.gytech.gyresus.ui.theme.LocalHighContrast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    viewModel: AppViewModel,
    onOpenPrompter: () -> Unit,
    onOpenSession: (String) -> Unit,
    onEnterTrainingHome: () -> Unit,
    onExitTraining: () -> Unit,
) {
    val context = LocalContext.current
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val settings = settingsState ?: AppSettings()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recovery by viewModel.recovery.collectAsStateWithLifecycle()
    val trainingArmed by viewModel.trainingArmed.collectAsStateWithLifecycle()
    val runtime = viewModel.runtime
    val coordinator = runtime.coordinator
    val scope = rememberCoroutineScope()
    var category by rememberSaveable { mutableStateOf(PatientCategory.ADULT) }
    var gatedDialog by remember { mutableStateOf(false) }
    var trainingConfirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingStart by remember { mutableStateOf<(() -> Unit)?>(null) }
    val highContrast = LocalHighContrast.current

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val action = pendingStart
        pendingStart = null
        action?.invoke()
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(9_000L)
            message = null
        }
    }
    LaunchedEffect(Unit) {
        coordinator.refreshRecoveryCandidate()
    }

    fun callEmergency() {
        try {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${settings.emergencyRegion.emergencyNumber}")))
        } catch (error: Exception) {
            message = context.getString(R.string.generic_error, error.message ?: "dialer unavailable")
        }
    }

    fun withNotificationPermission(block: () -> Unit) {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingStart = block
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            block()
        }
    }

    fun startSession(kind: SessionKind, mode: SessionMode, definitionId: String, version: String) {
        val definition = runtime.registry.definition(definitionId, version)
        if (definition == null) {
            message = context.getString(R.string.start_failed, "protocol not found")
            return
        }
        withNotificationPermission {
            scope.launch {
                val created = coordinator.createSession(kind, mode, category, definition)
                val session = created.getOrElse { error ->
                    message = context.getString(R.string.start_failed, error.message ?: "storage error")
                    return@launch
                }
                val started = coordinator.startGuidance(session.id, recovery = false)
                if (started.isSuccess) {
                    onOpenPrompter()
                } else {
                    coordinator.refreshRecoveryCandidate()
                    message = context.getString(R.string.start_failed, started.exceptionOrNull()?.message ?: "foreground service unavailable")
                }
            }
        }
    }

    fun startRealPreference() {
        if (settings.preferredMode == SessionMode.PROFESSIONAL) {
            val doc = runtime.registry.documentationProtocol()
            if (doc != null) startSession(SessionKind.REAL, SessionMode.PROFESSIONAL, doc.id, doc.version)
        } else {
            val decision = runtime.registry.realGuidanceDecision(category)
            val approved = decision.protocol
            if (approved != null) {
                startSession(SessionKind.REAL, SessionMode.BYSTANDER, approved.id, approved.version)
            } else {
                gatedDialog = true
            }
        }
    }

    fun startTraining() {
        if (!trainingArmed) {
            trainingConfirm = true
            return
        }
        val definition = runtime.registry.trainingProtocol(category)
        if (definition == null) {
            message = context.getString(R.string.start_failed, "no valid training protocol for category")
            return
        }
        startSession(SessionKind.TRAINING, SessionMode.TRAINING, definition.id, definition.version)
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(
                        stringResource(R.string.brand),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(R.string.home_title),
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Text(
                        stringResource(R.string.version_preview, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                GyCard(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Warning, contentDescription = null)
                        Spacer(Modifier.width(9.dp))
                        Text(
                            stringResource(R.string.preview_banner),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (uiState != null) {
                val active = uiState!!
                item {
                    GyCard(
                        containerColor = if (active.isTraining) GyBrandColors.TrainingBanner else GyBrandColors.DocBanner,
                        contentColor = Color.White,
                    ) {
                        SectionTitle(
                            text = stringResource(
                                if (active.isTraining) R.string.active_session_training else R.string.active_session_real,
                            ),
                            modifier = Modifier,
                            color = Color.White,
                        )
                        Text(
                            stringResource(R.string.active_elapsed, formatDuration(active.elapsedMs)),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                        )
                        if (active.guidanceStatus == GuidanceStatus.INTERRUPTED || active.guidanceStatus == GuidanceStatus.PAUSED_BY_USER) {
                            Text(
                                stringResource(R.string.status_audio_paused_user),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        GyButton(
                            text = stringResource(R.string.active_session_return),
                            onClick = onOpenPrompter,
                            modifier = Modifier.fillMaxWidth(),
                            icon = Icons.Filled.ArrowForward,
                            style = GyButtonStyle.TONAL,
                        )
                    }
                }
            }

            if (recovery != null && uiState == null) {
                val candidate = recovery!!
                item {
                    GyCard(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        SectionTitle(stringResource(R.string.recovery_title))
                        val categoryName = stringResource(categoryRes(candidate.session.category))
                        val modeLabel = stringResource(modeRes(candidate.session.mode))
                        val timing = stringResource(
                            if (candidate.estimatedAfterReboot) R.string.recovery_timing_wall else R.string.recovery_timing_monotonic,
                        )
                        Text(
                            stringResource(
                                R.string.recovery_body,
                                "$categoryName · $modeLabel",
                                formatDuration(candidate.elapsedMs),
                                timing,
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        if (candidate.session.isTraining) {
                            Spacer(Modifier.height(8.dp))
                            TrainingBanner()
                        }
                        Spacer(Modifier.height(8.dp))
                        val resumeLabel = stringResource(R.string.recovery_resume)
                        val reviewLabel = stringResource(R.string.recovery_review)
                        fun resume() {
                            withNotificationPermission {
                                val result = coordinator.startGuidance(candidate.session.id, recovery = true)
                                if (result.isSuccess) {
                                    onOpenPrompter()
                                } else {
                                    message = context.getString(R.string.start_failed, result.exceptionOrNull()?.message ?: "")
                                }
                            }
                        }
                        if (settings.recoveryBehavior == RecoveryBehavior.REVIEW_FIRST) {
                            GyButton(reviewLabel, { onOpenSession(candidate.session.id) }, Modifier.fillMaxWidth(), style = GyButtonStyle.PRIMARY)
                            Spacer(Modifier.height(8.dp))
                            GyButton(resumeLabel, ::resume, Modifier.fillMaxWidth(), style = GyButtonStyle.SECONDARY)
                        } else {
                            GyButton(resumeLabel, ::resume, Modifier.fillMaxWidth(), icon = Icons.Filled.PlayArrow, style = GyButtonStyle.PRIMARY)
                            Spacer(Modifier.height(8.dp))
                            GyButton(reviewLabel, { onOpenSession(candidate.session.id) }, Modifier.fillMaxWidth(), style = GyButtonStyle.SECONDARY)
                        }
                    }
                }
            }

            if (trainingArmed) {
                item {
                    TrainingBanner(subtitle = stringResource(R.string.training_banner_sub))
                }
                item {
                    GyCard(containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.School, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            SectionTitle(stringResource(R.string.training_active_title))
                        }
                        Text(stringResource(R.string.training_active_body), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(8.dp))
                        GyButton(
                            text = stringResource(R.string.exit_training),
                            onClick = onExitTraining,
                            modifier = Modifier.fillMaxWidth(),
                            style = GyButtonStyle.SECONDARY,
                        )
                    }
                }
            }

            item {
                EmergencyCallCard(
                    emergencyNumber = settings.emergencyRegion.emergencyNumber,
                    regionLabel = stringResource(regionRes(settings.emergencyRegion)),
                    onCall = ::callEmergency,
                )
            }

            if (!trainingArmed) {
                item {
                    GyCard {
                        SectionTitle(stringResource(R.string.preference_title))
                        Spacer(Modifier.height(4.dp))
                        ChoiceChips(
                            options = listOf(SessionMode.BYSTANDER, SessionMode.PROFESSIONAL),
                            selected = settings.preferredMode,
                            label = { stringResource(if (it == SessionMode.BYSTANDER) R.string.pref_bystander else R.string.pref_professional) },
                            onSelect = { mode ->
                                scope.launch { runtime.settingsRepository.setPreferredMode(mode) }
                            },
                        )
                        Text(
                            stringResource(
                                if (settings.preferredMode == SessionMode.BYSTANDER) R.string.pref_bystander_desc
                                else R.string.pref_professional_desc,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.settings_mode_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                GyCard {
                    SectionTitle(stringResource(R.string.clinical_gate_title))
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.clinical_gate_body), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.protocol_status_locked) + " · " + stringResource(R.string.review_chip),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            item {
                GyCard {
                    SectionTitle(stringResource(R.string.category_title))
                    Spacer(Modifier.height(4.dp))
                    ChoiceChips(
                        options = PatientCategory.values().toList(),
                        selected = category,
                        label = { stringResource(categoryRes(it)) },
                        onSelect = { category = it },
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(protocolTextRes("boundary_" + category.name.lowercase().removeSuffix("_at_delivery"))),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (uiState == null) {
                item {
                    val buttonText: String
                    val buttonStyle: GyButtonStyle
                    val onClick: () -> Unit
                    when {
                        trainingArmed -> {
                            buttonText = stringResource(R.string.start_training_button)
                            buttonStyle = GyButtonStyle.SUCCESS
                            onClick = ::startTraining
                        }
                        settings.preferredMode == SessionMode.PROFESSIONAL -> {
                            buttonText = stringResource(R.string.start_doc_button)
                            buttonStyle = GyButtonStyle.PRIMARY
                            onClick = ::startRealPreference
                        }
                        else -> {
                            buttonText = stringResource(R.string.start_button)
                            buttonStyle = GyButtonStyle.PRIMARY
                            onClick = ::startRealPreference
                        }
                    }
                    GyButton(
                        text = buttonText,
                        onClick = onClick,
                        modifier = Modifier.fillMaxWidth(),
                        icon = if (trainingArmed) Icons.Filled.School else Icons.Filled.PlayArrow,
                        style = buttonStyle,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.start_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (!trainingArmed) {
                item {
                    GyCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                        SectionTitle(stringResource(R.string.training_entry_title))
                        Text(stringResource(R.string.training_entry_subtitle), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        GyButton(
                            text = stringResource(R.string.training_entry_button),
                            onClick = { trainingConfirm = true },
                            modifier = Modifier.fillMaxWidth(),
                            icon = Icons.Filled.School,
                            style = GyButtonStyle.SECONDARY,
                        )
                    }
                }
            }

            if (uiState == null && recovery == null) {
                item {
                    val def = runtime.registry.trainingProtocol(category)
                    if (def != null) {
                        Text(
                            stringResource(protocolTextRes(def.summaryKey)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (message != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(message.orEmpty(), Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    if (gatedDialog) {
        Dialog(onDismissRequest = { gatedDialog = false }) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 6.dp,
            ) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(stringResource(R.string.start_locked_dialog_title), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        stringResource(R.string.start_locked_dialog_body, settings.emergencyRegion.emergencyNumber),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    GyButton(
                        text = stringResource(R.string.dialog_call, settings.emergencyRegion.emergencyNumber),
                        onClick = { gatedDialog = false; callEmergency() },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.Phone,
                        style = GyButtonStyle.DANGER,
                    )
                    GyButton(
                        text = stringResource(R.string.dialog_enter_training),
                        onClick = { gatedDialog = false; trainingConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.School,
                        style = GyButtonStyle.TONAL,
                    )
                    TextButton(onClick = { gatedDialog = false }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.dialog_not_now))
                    }
                }
            }
        }
    }

    if (trainingConfirm) {
        AlertDialog(
            onDismissRequest = { trainingConfirm = false },
            title = { Text(stringResource(R.string.training_confirm_title)) },
            text = { Text(stringResource(R.string.training_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        trainingConfirm = false
                        onEnterTrainingHome()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (highContrast) GyBrandColors.TrainingBannerHighContrast else GyBrandColors.TrainingBanner,
                        contentColor = Color.White,
                    ),
                ) { Text(stringResource(R.string.training_confirm_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { trainingConfirm = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun EmergencyCallCard(
    emergencyNumber: String,
    regionLabel: String,
    onCall: () -> Unit,
) {
    GyCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Phone, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(8.dp))
            SectionTitle(stringResource(R.string.emergency_call_title))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.emergency_call_subtitle, emergencyNumber, regionLabel),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        EmergencyCallButton(
            emergencyNumber = emergencyNumber,
            label = stringResource(R.string.call_now, emergencyNumber),
            onClick = onCall,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.call_now_desc, emergencyNumber),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
