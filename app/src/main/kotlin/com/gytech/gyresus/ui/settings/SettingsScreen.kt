package com.gytech.gyresus.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gytech.gyresus.AppViewModel
import com.gytech.gyresus.BuildConfig
import com.gytech.gyresus.R
import com.gytech.gyresus.audio.AudioFocusState
import com.gytech.gyresus.audio.ResusForegroundService
import com.gytech.gyresus.audio.VoiceResources
import com.gytech.gyresus.data.AppLanguage
import com.gytech.gyresus.data.AppSettings
import com.gytech.gyresus.data.ButtonSize
import com.gytech.gyresus.data.CipherKeyStatus
import com.gytech.gyresus.data.EmergencyRegion
import com.gytech.gyresus.data.FontSize
import com.gytech.gyresus.data.PrompterLayout
import com.gytech.gyresus.data.RecoveryBehavior
import com.gytech.gyresus.data.ShortcutLayout
import com.gytech.gyresus.data.StorageException
import com.gytech.gyresus.data.ThemeMode
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.ProtocolIntendedUse
import com.gytech.gyresus.protocol.ProtocolRegistry
import com.gytech.gyresus.protocol.ProtocolStateKind
import com.gytech.gyresus.protocol.ProtocolValidator
import com.gytech.gyresus.protocol.SessionKind
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.ui.categoryRes
import com.gytech.gyresus.ui.components.ChoiceChips
import com.gytech.gyresus.ui.components.GyButton
import com.gytech.gyresus.ui.components.GyButtonStyle
import com.gytech.gyresus.ui.components.SectionTitle
import com.gytech.gyresus.ui.focusRes
import com.gytech.gyresus.ui.formatDuration
import com.gytech.gyresus.ui.languageNameRes
import com.gytech.gyresus.ui.percent
import com.gytech.gyresus.ui.protocolTextRes
import com.gytech.gyresus.ui.regionRes
import com.gytech.gyresus.ui.routeRes
import com.gytech.gyresus.ui.theme.GyBrandColors
import com.gytech.gyresus.ui.theme.LocalHighContrast
import com.gytech.gyresus.ui.theme.LocalGySizes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class SettingsSectionInfo(
    val id: String,
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    val icon: ImageVector,
)

private enum class SettingsExportFormat(val extension: String, val mime: String) {
    CSV("csv", "text/csv"),
    PDF("pdf", "application/pdf"),
}

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    onTrainingConfirmed: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val runtime = viewModel.runtime
    val repository = runtime.settingsRepository
    val coordinator = runtime.coordinator
    val audioEngine = runtime.audioEngine
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = viewModel.settings.collectAsStateWithLifecycle().value ?: AppSettings()
    val active by viewModel.uiState.collectAsStateWithLifecycle()
    val keyStatus by viewModel.keyStatus.collectAsStateWithLifecycle()
    val databaseCheck by viewModel.databaseCheck.collectAsStateWithLifecycle()
    val audioStatus by audioEngine.status.collectAsStateWithLifecycle()
    val highContrast = LocalHighContrast.current
    val expanded = remember {
        mutableStateMapOf<String, Boolean>().apply { put("general", true) }
    }
    var transientMessage by remember { mutableStateOf<String?>(null) }
    var trainingConfirm by remember { mutableStateOf(false) }
    var noticesOpen by remember { mutableStateOf(false) }
    var exportConfirmation by remember { mutableStateOf<SettingsExportFormat?>(null) }
    var exportInProgress by remember { mutableStateOf(false) }
    var previewingMetronome by remember { mutableStateOf(false) }
    var pendingLockTest by remember { mutableStateOf(false) }

    var localMetronome by remember(settings.metronomeVolume) { mutableStateOf(settings.metronomeVolume) }
    var localVoice by remember(settings.voiceVolume) { mutableStateOf(settings.voiceVolume) }
    var localAlert by remember(settings.alertVolume) { mutableStateOf(settings.alertVolume) }
    var localSpeed by remember(settings.speechSpeed) { mutableStateOf(settings.speechSpeed) }

    val notificationHiddenText = stringResource(R.string.notification_hidden_warning)
    val metronomeVolumeLabel = stringResource(R.string.metronome_volume)
    val voiceVolumeLabel = stringResource(R.string.voice_volume)
    val alertVolumeLabel = stringResource(R.string.alert_volume)
    val speechSpeedLabel = stringResource(R.string.speech_speed)
    val previewsDisabled = active != null
    val activeBlockedPreviewText = stringResource(R.string.previews_disabled_active)

    fun showMessage(text: String) {
        transientMessage = text
    }
    LaunchedEffect(transientMessage) {
        if (transientMessage != null) {
            delay(7_000L)
            transientMessage = null
        }
    }
    LaunchedEffect(Unit) {
        viewModel.refreshKeyStatus()
        while (true) {
            audioEngine.refreshOutputStatus()
            delay(1_000L)
        }
    }

    fun startLockTestNow() {
        if (active != null) {
            showMessage(activeBlockedPreviewText)
            return
        }
        try {
            ResusForegroundService.startLockScreenTest(context)
            showMessage(context.getString(R.string.lock_test_started))
        } catch (error: Exception) {
            showMessage(context.getString(R.string.lock_test_failed, error.message ?: "foreground service unavailable"))
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val wasPending = pendingLockTest
        pendingLockTest = false
        if (wasPending) {
            if (granted) startLockTestNow() else showMessage(notificationHiddenText)
        }
    }
    fun requestLockTest() {
        if (active != null) {
            showMessage(activeBlockedPreviewText)
            return
        }
        val needs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needs) {
            pendingLockTest = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startLockTestNow()
        }
    }

    fun beginExportAll(format: SettingsExportFormat, uri: Uri) {
        if (exportInProgress) return
        exportInProgress = true
        scope.launch {
            try {
                val now = runtime.wallClock.nowEpochMs()
                val details = withContext(Dispatchers.IO) {
                    val sessions = runtime.repository.getAllSessions()
                    sessions.mapNotNull { session -> runtime.repository.getSessionDetail(session.id, now) }
                }
                val result = when (format) {
                    SettingsExportFormat.CSV -> runtime.exporter.writeCsv(details, uri)
                    SettingsExportFormat.PDF -> runtime.exporter.writePdf(details, uri)
                }
                showMessage(
                    result.fold(
                        onSuccess = { context.getString(R.string.export_success) },
                        onFailure = { context.getString(R.string.export_failed, it.message ?: "unknown error") },
                    ),
                )
            } catch (error: StorageException) {
                coordinator.reportStorageError(error)
                showMessage(context.getString(R.string.export_failed, error.message ?: "storage error"))
            } catch (error: Exception) {
                showMessage(context.getString(R.string.export_failed, error.message ?: "unknown error"))
            } finally {
                exportInProgress = false
            }
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(SettingsExportFormat.CSV.mime)) { uri ->
        if (uri != null) beginExportAll(SettingsExportFormat.CSV, uri) else exportInProgress = false
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(SettingsExportFormat.PDF.mime)) { uri ->
        if (uri != null) beginExportAll(SettingsExportFormat.PDF, uri) else exportInProgress = false
    }

    fun openUri(uri: Uri, action: String = Intent.ACTION_VIEW) {
        try {
            context.startActivity(Intent(action, uri))
        } catch (error: Exception) {
            showMessage(context.getString(R.string.generic_error, error.message ?: "no handler"))
        }
    }

    val sections = remember {
        listOf(
            SettingsSectionInfo("general", R.string.settings_general, R.string.settings_general_sub, Icons.Filled.Settings),
            SettingsSectionInfo("appearance", R.string.settings_appearance, R.string.settings_appearance_sub, Icons.Filled.Palette),
            SettingsSectionInfo("language", R.string.settings_language, R.string.settings_language_sub, Icons.Filled.Language),
            SettingsSectionInfo("audio", R.string.settings_audio, R.string.settings_audio_sub, Icons.Filled.VolumeUp),
            SettingsSectionInfo("clinical", R.string.settings_clinical, R.string.settings_clinical_sub, Icons.Filled.MedicalServices),
            SettingsSectionInfo("events", R.string.settings_events, R.string.settings_events_sub, Icons.Filled.Edit),
            SettingsSectionInfo("privacy", R.string.settings_privacy, R.string.settings_privacy_sub, Icons.Filled.Lock),
            SettingsSectionInfo("about", R.string.settings_about, R.string.settings_about_sub, Icons.Filled.Info),
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 34.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
                Text(stringResource(R.string.brand), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        if (transientMessage != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(transientMessage.orEmpty(), Modifier.padding(11.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(sections, key = { it.id }) { section ->
            val isExpanded = expanded[section.id] == true
            SettingsSection(
                section = section,
                expanded = isExpanded,
                onToggle = { expanded[section.id] = !isExpanded },
            ) {
                when (section.id) {
                    "general" -> {
                        SubHeading(stringResource(R.string.preference_title))
                        ChoiceChips(
                            options = listOf(SessionMode.BYSTANDER, SessionMode.PROFESSIONAL),
                            selected = settings.preferredMode,
                            label = { stringResource(if (it == SessionMode.BYSTANDER) R.string.pref_bystander else R.string.pref_professional) },
                            onSelect = { mode -> scope.launch { repository.setPreferredMode(mode) } },
                        )
                        Paragraph(stringResource(R.string.settings_mode_help))
                        Spacer(Modifier.height(6.dp))
                        SubHeading(stringResource(R.string.training_entry_title))
                        Paragraph(stringResource(R.string.training_entry_subtitle))
                        GyButton(
                            text = stringResource(R.string.training_entry_button),
                            onClick = { trainingConfirm = true },
                            modifier = Modifier.fillMaxWidth(),
                            style = GyButtonStyle.TONAL,
                        )
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.emergency_region))
                        SettingsDropdown(
                            label = stringResource(R.string.emergency_region),
                            selected = settings.emergencyRegion,
                            items = EmergencyRegion.values().toList(),
                            itemLabel = { "${stringResource(regionRes(it))} · ${it.emergencyNumber}" },
                            onSelect = { region -> scope.launch { repository.setEmergencyRegion(region) } },
                        )
                        Paragraph(stringResource(R.string.emergency_number_preview, settings.emergencyRegion.emergencyNumber))
                        Spacer(Modifier.height(6.dp))
                        SwitchSetting(
                            title = stringResource(R.string.startup_audio),
                            description = stringResource(R.string.startup_audio_desc),
                            checked = settings.startupAudio,
                            onCheckedChange = { scope.launch { repository.setStartupAudio(it) } },
                        )
                        GyButton(
                            text = stringResource(R.string.startup_sound_test),
                            onClick = { if (previewsDisabled) showMessage(activeBlockedPreviewText) else viewModel.playStartupPromptNow() },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !previewsDisabled,
                            style = GyButtonStyle.SECONDARY,
                        )
                        if (previewsDisabled) Paragraph(activeBlockedPreviewText)
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.recovery_behavior))
                        ChoiceChips(
                            options = listOf(RecoveryBehavior.ASK_EACH_LAUNCH, RecoveryBehavior.REVIEW_FIRST),
                            selected = settings.recoveryBehavior,
                            label = { stringResource(if (it == RecoveryBehavior.ASK_EACH_LAUNCH) R.string.recovery_ask else R.string.recovery_review_first) },
                            onSelect = { value -> scope.launch { repository.setRecoveryBehavior(value) } },
                        )
                        Paragraph(stringResource(R.string.recovery_behavior_desc))
                    }

                    "appearance" -> {
                        SubHeading(stringResource(R.string.theme))
                        ChoiceChips(
                            options = ThemeMode.values().toList(),
                            selected = settings.themeMode,
                            label = {
                                stringResource(
                                    when (it) {
                                        ThemeMode.SYSTEM -> R.string.theme_SYSTEM
                                        ThemeMode.LIGHT -> R.string.theme_LIGHT
                                        ThemeMode.DARK -> R.string.theme_DARK
                                    },
                                )
                            },
                            onSelect = { scope.launch { repository.setThemeMode(it) } },
                        )
                        SubHeading(stringResource(R.string.button_size))
                        ChoiceChips(
                            options = ButtonSize.values().toList(),
                            selected = settings.buttonSize,
                            label = {
                                stringResource(
                                    when (it) {
                                        ButtonSize.COMPACT -> R.string.size_COMPACT
                                        ButtonSize.STANDARD -> R.string.size_STANDARD
                                        ButtonSize.LARGE -> R.string.size_LARGE
                                    },
                                )
                            },
                            onSelect = { scope.launch { repository.setButtonSize(it) } },
                        )
                        SubHeading(stringResource(R.string.font_size))
                        ChoiceChips(
                            options = FontSize.values().toList(),
                            selected = settings.fontSize,
                            label = {
                                stringResource(
                                    when (it) {
                                        FontSize.STANDARD -> R.string.font_STANDARD
                                        FontSize.LARGE -> R.string.font_LARGE
                                        FontSize.EXTRA_LARGE -> R.string.font_EXTRA_LARGE
                                    },
                                )
                            },
                            onSelect = { scope.launch { repository.setFontSize(it) } },
                        )
                        SwitchSetting(
                            title = stringResource(R.string.high_contrast),
                            description = stringResource(R.string.high_contrast_desc),
                            checked = settings.highContrast,
                            onCheckedChange = { scope.launch { repository.setHighContrast(it) } },
                        )
                        SwitchSetting(
                            title = stringResource(R.string.screen_on),
                            description = stringResource(R.string.screen_on_desc),
                            checked = settings.keepScreenOn,
                            onCheckedChange = { scope.launch { repository.setKeepScreenOn(it) } },
                        )
                        SubHeading(stringResource(R.string.prompter_layout))
                        ChoiceChips(
                            options = PrompterLayout.values().toList(),
                            selected = settings.prompterLayout,
                            label = { stringResource(if (it == PrompterLayout.STANDARD) R.string.layout_STANDARD else R.string.layout_COMPACT) },
                            onSelect = { scope.launch { repository.setPrompterLayout(it) } },
                        )
                        SwitchSetting(
                            title = stringResource(R.string.show_next),
                            checked = settings.showNextStep,
                            onCheckedChange = { scope.launch { repository.setShowNextStep(it) } },
                        )
                    }

                    "language" -> {
                        Paragraph(stringResource(R.string.language_independent))
                        SubHeading(stringResource(R.string.ui_language))
                        ChoiceChips(
                            options = AppLanguage.values().toList(),
                            selected = settings.uiLanguage,
                            label = { stringResource(languageNameRes(it)) },
                            onSelect = { language -> scope.launch { repository.setUiLanguage(language) } },
                        )
                        Spacer(Modifier.height(6.dp))
                        SubHeading(stringResource(R.string.voice_language))
                        ChoiceChips(
                            options = AppLanguage.values().toList(),
                            selected = settings.voiceLanguage,
                            label = { stringResource(languageNameRes(it)) },
                            onSelect = { language -> scope.launch { repository.setVoiceLanguage(language) } },
                        )
                        Spacer(Modifier.height(8.dp))
                        Paragraph(stringResource(R.string.translation_review_all))
                        AppLanguage.values().forEach { language ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(stringResource(languageNameRes(language)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${stringResource(R.string.translation_status_label)}: " +
                                            stringResource(if (language == AppLanguage.ENGLISH) R.string.translation_status_en else R.string.translation_status_other),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    val available = viewModel.voicePackAvailable(language.tag)
                                    Text(
                                        "${stringResource(R.string.offline_audio_label)}: " +
                                            stringResource(if (available) R.string.offline_audio_available else R.string.offline_audio_incomplete),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }

                    "audio" -> {
                        Text(
                            if (previewsDisabled) activeBlockedPreviewText else stringResource(R.string.lock_test_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SubHeading(stringResource(R.string.metronome_volume) + " · " + stringResource(R.string.volume_percent, percent(localMetronome)))
                        Slider(
                            value = localMetronome,
                            onValueChange = { localMetronome = it },
                            onValueChangeFinished = { scope.launch { repository.setMetronomeVolume(localMetronome) } },
                            valueRange = 0f..1f,
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = metronomeVolumeLabel },
                        )
                        SubHeading(stringResource(R.string.voice_volume) + " · " + stringResource(R.string.volume_percent, percent(localVoice)))
                        Slider(
                            value = localVoice,
                            onValueChange = { localVoice = it },
                            onValueChangeFinished = { scope.launch { repository.setVoiceVolume(localVoice) } },
                            valueRange = 0f..1f,
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = voiceVolumeLabel },
                        )
                        SubHeading(stringResource(R.string.alert_volume) + " · " + stringResource(R.string.volume_percent, percent(localAlert)))
                        Slider(
                            value = localAlert,
                            onValueChange = { localAlert = it },
                            onValueChangeFinished = { scope.launch { repository.setAlertVolume(localAlert) } },
                            valueRange = 0f..1f,
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = alertVolumeLabel },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            GyButton(
                                text = stringResource(R.string.preview_voice),
                                onClick = { audioEngine.applySettings(settings); audioEngine.playVoicePreview("startup_safety") },
                                enabled = !previewsDisabled,
                                modifier = Modifier.weight(1f),
                                style = GyButtonStyle.TONAL,
                            )
                            GyButton(
                                text = stringResource(R.string.preview_metronome),
                                onClick = {
                                    if (!previewsDisabled && !previewingMetronome) {
                                        previewingMetronome = true
                                        audioEngine.applySettings(settings)
                                        scope.launch {
                                            try {
                                                repeat(10) {
                                                    audioEngine.playTick()
                                                    delay(60_000L / 110L)
                                                }
                                            } finally {
                                                previewingMetronome = false
                                            }
                                        }
                                    }
                                },
                                enabled = !previewsDisabled && !previewingMetronome,
                                modifier = Modifier.weight(1f),
                                style = GyButtonStyle.TONAL,
                            )
                        }
                        if (previewsDisabled) Paragraph(activeBlockedPreviewText)
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.voice_repetition))
                        ChoiceChips(
                            options = listOf(1, 2),
                            selected = settings.voiceRepetition,
                            label = { stringResource(if (it == 1) R.string.repetition_once else R.string.repetition_twice) },
                            onSelect = { value -> scope.launch { repository.setVoiceRepetition(value) } },
                        )
                        SubHeading(stringResource(R.string.speech_speed) + " · " + stringResource(R.string.speech_speed_value, String.format(Locale.US, "%.1f", localSpeed)))
                        Slider(
                            value = localSpeed,
                            onValueChange = { localSpeed = it },
                            onValueChangeFinished = { scope.launch { repository.setSpeechSpeed(localSpeed) } },
                            valueRange = 0.8f..1.2f,
                            steps = 3,
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = speechSpeedLabel },
                        )
                        SwitchSetting(
                            title = stringResource(R.string.haptic_feedback),
                            description = stringResource(R.string.haptic_feedback_desc),
                            checked = settings.hapticBeat,
                            onCheckedChange = { scope.launch { repository.setHapticBeat(it) } },
                        )
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.audio_output_status))
                        GyButton(
                            text = stringResource(R.string.refresh_audio_status),
                            onClick = { audioEngine.refreshOutputStatus() },
                            modifier = Modifier.fillMaxWidth(),
                            style = GyButtonStyle.SECONDARY,
                        )
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(stringResource(R.string.output_route, stringResource(routeRes(audioStatus.outputRoute))), style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.media_volume, audioStatus.mediaVolumeLevel, audioStatus.mediaVolumeMax), style = MaterialTheme.typography.bodyMedium)
                                if (audioStatus.mediaVolumeMuted) {
                                    Text(stringResource(R.string.muted_warning), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                                Text(stringResource(R.string.audio_focus_label, stringResource(focusRes(audioStatus.focusState))), style = MaterialTheme.typography.bodyMedium)
                                audioStatus.notice?.let { notice ->
                                    Text(
                                        stringResource(
                                            if (notice == com.gytech.gyresus.audio.AudioNotice.VOICE_ASSET_MISSING) R.string.audio_notice_VOICE_ASSET_MISSING
                                            else R.string.audio_notice_VOICE_PLAYBACK_FAILED,
                                        ),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.lock_test_button))
                        Paragraph(stringResource(R.string.lock_test_desc))
                        GyButton(
                            text = stringResource(R.string.lock_test_button),
                            onClick = ::requestLockTest,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !previewsDisabled,
                            style = GyButtonStyle.TONAL,
                        )
                    }

                    "clinical" -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(R.string.settings_clinical_intro),
                                Modifier.padding(11.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        SubHeading(stringResource(R.string.clinical_guideline_name))
                        Paragraph(stringResource(R.string.clinical_guideline_version, com.gytech.gyresus.protocol.TrainingProtocols.PROTOCOL_VERSION))
                        Paragraph(stringResource(R.string.clinical_guideline_source))
                        Paragraph(stringResource(R.string.clinical_guideline_review), error = true)
                        Paragraph(stringResource(R.string.clinical_guideline_date))
                        Paragraph(stringResource(R.string.clinical_no_override))
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.category_status_title))
                        PatientCategory.values().forEach { category ->
                            val definition = runtime.registry.trainingProtocol(category)
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(stringResource(categoryRes(category)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    definition?.boundaryTextKey?.let { stringResource(protocolTextRes(it)) }.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    stringResource(R.string.session_card_kind_training) + " · " + stringResource(R.string.review_chip) +
                                        " · " + stringResource(R.string.protocol_status_locked),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        SubHeading(stringResource(R.string.professional_mode_title))
                        Paragraph(stringResource(R.string.professional_config))
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.protocol_catalog_title))
                        runtime.registry.definitions.forEach { definition ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(stringResource(protocolTextRes(definition.titleKey)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${definition.id} @ ${definition.version}", style = MaterialTheme.typography.bodySmall)
                                val status = when (definition.intendedUse) {
                                    ProtocolIntendedUse.TRAINING_ONLY ->
                                        stringResource(R.string.session_card_kind_training) + " · " + stringResource(R.string.review_chip) +
                                            " · " + stringResource(R.string.protocol_status_locked)
                                    ProtocolIntendedUse.DOCUMENTATION_ONLY ->
                                        stringResource(R.string.session_card_kind_real) + " · " + stringResource(R.string.doc_only_title)
                                    ProtocolIntendedUse.REAL_GUIDANCE_CANDIDATE ->
                                        stringResource(R.string.review_chip)
                                }
                                Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val errors = ProtocolValidator.validate(definition)
                                if (errors.isNotEmpty()) {
                                    Text("INVALID: ${errors.joinToString("; ")}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    "events" -> {
                        SubHeading(stringResource(R.string.shortcut_layout))
                        ChoiceChips(
                            options = ShortcutLayout.values().toList(),
                            selected = settings.shortcutLayout,
                            label = { stringResource(if (it == ShortcutLayout.GRID) R.string.shortcut_GRID else R.string.shortcut_COMPACT_LIST) },
                            onSelect = { scope.launch { repository.setShortcutLayout(it) } },
                        )
                        SwitchSetting(
                            title = stringResource(R.string.quick_entry),
                            description = stringResource(R.string.quick_entry_desc),
                            checked = settings.quickEntry,
                            onCheckedChange = { scope.launch { repository.setQuickEntry(it) } },
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text(stringResource(R.string.correction_info), style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(stringResource(R.string.no_automatic_delete), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        SubHeading(stringResource(R.string.timeline_display))
                        SwitchSetting(
                            title = stringResource(R.string.show_audit_details),
                            checked = settings.showAuditDetails,
                            onCheckedChange = { scope.launch { repository.setShowAuditDetails(it) } },
                        )
                    }

                    "privacy" -> {
                        SubHeading(stringResource(R.string.export_history_title))
                        Paragraph(stringResource(R.string.export_history_desc))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            GyButton(
                                text = stringResource(R.string.export_all_csv),
                                onClick = { exportConfirmation = SettingsExportFormat.CSV },
                                enabled = !exportInProgress,
                                modifier = Modifier.weight(1f),
                                style = GyButtonStyle.TONAL,
                            )
                            GyButton(
                                text = stringResource(R.string.export_all_pdf),
                                onClick = { exportConfirmation = SettingsExportFormat.PDF },
                                enabled = !exportInProgress,
                                modifier = Modifier.weight(1f),
                                style = GyButtonStyle.TONAL,
                            )
                        }
                        GyButton(
                            text = stringResource(R.string.history_title),
                            onClick = onOpenHistory,
                            modifier = Modifier.fillMaxWidth(),
                            style = GyButtonStyle.SECONDARY,
                        )
                        if (exportInProgress) Paragraph(stringResource(R.string.export_preparing))
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.backup_status_title))
                        Paragraph(stringResource(R.string.backup_status))
                        val keyStatusText = when (val status = keyStatus) {
                            null -> stringResource(R.string.keystore_checking)
                            is CipherKeyStatus -> if (status.ready) {
                                stringResource(if (status.hardwareBacked == true) R.string.keystore_ready_hw else R.string.keystore_ready_unknown)
                            } else {
                                stringResource(R.string.keystore_unavailable, status.description)
                            }
                        }
                        Text(
                            stringResource(R.string.keystore_status, keyStatusText),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (keyStatus?.ready == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                        GyButton(
                            text = stringResource(R.string.refresh_audio_status),
                            onClick = { viewModel.refreshKeyStatus() },
                            modifier = Modifier.fillMaxWidth(),
                            style = GyButtonStyle.SECONDARY,
                        )
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.retention_title))
                        Paragraph(stringResource(R.string.retention_body))
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.local_privacy_title))
                        Paragraph(stringResource(R.string.local_privacy_body))
                        GyButton(
                            text = stringResource(R.string.open_system_settings),
                            onClick = {
                                openUri(Uri.parse("package:${context.packageName}"), Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            style = GyButtonStyle.SECONDARY,
                        )
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.db_integrity_check))
                        val check = databaseCheck
                        Text(
                            when {
                                check == null -> stringResource(R.string.db_checking)
                                check.ok -> stringResource(R.string.db_ok)
                                else -> stringResource(R.string.db_failed, check.detail)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (check?.ok == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                        GyButton(
                            text = stringResource(R.string.db_integrity_check),
                            onClick = { viewModel.runDatabaseIntegrityCheck() },
                            modifier = Modifier.fillMaxWidth(),
                            style = GyButtonStyle.SECONDARY,
                        )
                    }

                    "about" -> {
                        SubHeading(stringResource(R.string.brand))
                        Paragraph(stringResource(R.string.version_label, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
                        Spacer(Modifier.height(6.dp))
                        SubHeading(stringResource(R.string.repo_label))
                        if (BuildConfig.REPOSITORY_URL.isBlank()) {
                            Paragraph(stringResource(R.string.not_published))
                        } else {
                            Paragraph(BuildConfig.REPOSITORY_URL)
                            GyButton(
                                text = stringResource(R.string.open_link),
                                onClick = { openUri(Uri.parse(BuildConfig.REPOSITORY_URL)) },
                                modifier = Modifier.fillMaxWidth(),
                                style = GyButtonStyle.SECONDARY,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        SubHeading(stringResource(R.string.release_label))
                        if (BuildConfig.RELEASE_URL.isBlank()) {
                            Paragraph(stringResource(R.string.not_published))
                        } else {
                            Paragraph(BuildConfig.RELEASE_URL)
                            GyButton(
                                text = stringResource(R.string.open_link),
                                onClick = { openUri(Uri.parse(BuildConfig.RELEASE_URL)) },
                                modifier = Modifier.fillMaxWidth(),
                                style = GyButtonStyle.SECONDARY,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        SubHeading(stringResource(R.string.license_label))
                        Paragraph(stringResource(R.string.license_summary))
                        GyButton(
                            text = stringResource(R.string.third_party_notices),
                            onClick = { noticesOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                            style = GyButtonStyle.SECONDARY,
                        )
                        Spacer(Modifier.height(8.dp))
                        AboutBlock(R.string.medical_limitations_title, R.string.medical_limitations_body)
                        AboutBlock(R.string.clinical_status_title, R.string.clinical_status_body, error = true)
                        AboutBlock(R.string.guideline_refs_title, R.string.guideline_refs_body)
                        AboutBlock(R.string.changelog_title, R.string.changelog_body)
                        AboutBlock(R.string.privacy_policy_title, R.string.privacy_policy_body)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.review_chip) + " · " + stringResource(R.string.protocol_status_locked),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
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
                        onTrainingConfirmed()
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

    if (noticesOpen) {
        AlertDialog(
            onDismissRequest = { noticesOpen = false },
            title = { Text(stringResource(R.string.licenses_dialog_title)) },
            text = { Text(stringResource(R.string.licenses_dialog_body)) },
            confirmButton = { TextButton(onClick = { noticesOpen = false }) { Text(stringResource(R.string.close)) } },
        )
    }

    exportConfirmation?.let { format ->
        AlertDialog(
            onDismissRequest = { exportConfirmation = null },
            title = { Text(stringResource(R.string.export_confirm_title)) },
            text = { Text(stringResource(R.string.export_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirmation = null
                    if (format == SettingsExportFormat.CSV) csvLauncher.launch("GYResus-history.csv")
                    else pdfLauncher.launch("GYResus-history.pdf")
                }) { Text(stringResource(R.string.export_confirm_continue)) }
            },
            dismissButton = { TextButton(onClick = { exportConfirmation = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SettingsSection(
    section: SettingsSectionInfo,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val expandedState = stringResource(if (expanded) R.string.expanded else R.string.collapsed)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(
            if (LocalHighContrast.current) 2.dp else 1.dp,
            if (LocalHighContrast.current) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics {
                        stateDescription = expandedState
                    }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(section.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(section.title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(section.subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun SubHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp).semantics { heading() },
    )
}

@Composable
private fun Paragraph(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AboutBlock(@StringRes title: Int, @StringRes body: Int, error: Boolean = false) {
    Column(Modifier.padding(bottom = 8.dp)) {
        SubHeading(stringResource(title))
        Paragraph(stringResource(body), error)
    }
}

@Composable
private fun SwitchSetting(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    description: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun <T> SettingsDropdown(
    label: String,
    selected: T,
    items: List<T>,
    itemLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(itemLabel(selected), style = MaterialTheme.typography.bodyLarge)
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(itemLabel(item)) },
                    onClick = {
                        open = false
                        onSelect(item)
                    },
                )
            }
        }
    }
}
