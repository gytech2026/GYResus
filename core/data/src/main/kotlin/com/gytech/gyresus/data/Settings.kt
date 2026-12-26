package com.gytech.gyresus.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gytech.gyresus.protocol.SessionMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class ButtonSize { COMPACT, STANDARD, LARGE }
enum class FontSize { STANDARD, LARGE, EXTRA_LARGE }
enum class PrompterLayout { STANDARD, COMPACT }
enum class RecoveryBehavior { ASK_EACH_LAUNCH, REVIEW_FIRST }
enum class ShortcutLayout { GRID, COMPACT_LIST }

enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    MALAY("ms"),
    CHINESE_SIMPLIFIED("zh-CN"),
}

enum class EmergencyRegion(val emergencyNumber: String) {
    MALAYSIA("999"),
    SINGAPORE("995"),
    UNITED_KINGDOM("999"),
    EUROPEAN_UNION("112"),
    UNITED_STATES_CANADA("911"),
    AUSTRALIA("000"),
    NEW_ZEALAND("111"),
}

data class AppSettings(
    val preferredMode: SessionMode = SessionMode.BYSTANDER,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val buttonSize: ButtonSize = ButtonSize.STANDARD,
    val fontSize: FontSize = FontSize.STANDARD,
    val highContrast: Boolean = false,
    val keepScreenOn: Boolean = false,
    val prompterLayout: PrompterLayout = PrompterLayout.STANDARD,
    val showNextStep: Boolean = true,
    val uiLanguage: AppLanguage = AppLanguage.ENGLISH,
    val voiceLanguage: AppLanguage = AppLanguage.ENGLISH,
    val metronomeVolume: Float = 0.75f,
    val voiceVolume: Float = 1.0f,
    val alertVolume: Float = 0.9f,
    val voiceRepetition: Int = 1,
    val speechSpeed: Float = 1.0f,
    val hapticBeat: Boolean = true,
    val startupAudio: Boolean = true,
    val emergencyRegion: EmergencyRegion = EmergencyRegion.MALAYSIA,
    val recoveryBehavior: RecoveryBehavior = RecoveryBehavior.ASK_EACH_LAUNCH,
    val shortcutLayout: ShortcutLayout = ShortcutLayout.GRID,
    val quickEntry: Boolean = true,
    val showAuditDetails: Boolean = false,
)

val SUPPORTED_SPEECH_SPEEDS = listOf(0.8f, 0.9f, 1.0f, 1.1f, 1.2f)
val SUPPORTED_VOICE_REPETITIONS = listOf(1, 2)

private val Context.gyResusSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "gyresus_settings")

/**
 * DataStore-backed preferences. Unknown or invalid persisted values fall back to safe defaults.
 */
class SettingsRepository(private val context: Context) {
    private object Keys {
        val preferredMode = stringPreferencesKey("preferred_mode")
        val themeMode = stringPreferencesKey("theme_mode")
        val buttonSize = stringPreferencesKey("button_size")
        val fontSize = stringPreferencesKey("font_size")
        val highContrast = booleanPreferencesKey("high_contrast")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
        val prompterLayout = stringPreferencesKey("prompter_layout")
        val showNextStep = booleanPreferencesKey("show_next_step")
        val uiLanguage = stringPreferencesKey("ui_language")
        val voiceLanguage = stringPreferencesKey("voice_language")
        val metronomeVolume = floatPreferencesKey("metronome_volume")
        val voiceVolume = floatPreferencesKey("voice_volume")
        val alertVolume = floatPreferencesKey("alert_volume")
        val voiceRepetition = intPreferencesKey("voice_repetition")
        val speechSpeed = floatPreferencesKey("speech_speed")
        val hapticBeat = booleanPreferencesKey("haptic_beat")
        val startupAudio = booleanPreferencesKey("startup_audio")
        val emergencyRegion = stringPreferencesKey("emergency_region")
        val recoveryBehavior = stringPreferencesKey("recovery_behavior")
        val shortcutLayout = stringPreferencesKey("shortcut_layout")
        val quickEntry = booleanPreferencesKey("quick_entry")
        val showAuditDetails = booleanPreferencesKey("show_audit_details")
    }

    val settings: Flow<AppSettings> = context.gyResusSettingsStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map(::toSettings)

    private fun toSettings(preferences: Preferences): AppSettings {
        val defaults = AppSettings()
        fun <T : Enum<T>> enumValue(name: String?, values: Array<T>, default: T): T =
            values.firstOrNull { it.name == name } ?: default
        return AppSettings(
            preferredMode = enumValue(preferences[Keys.preferredMode], SessionMode.values(), defaults.preferredMode)
                .let { if (it == SessionMode.TRAINING) SessionMode.BYSTANDER else it },
            themeMode = enumValue(preferences[Keys.themeMode], ThemeMode.values(), defaults.themeMode),
            buttonSize = enumValue(preferences[Keys.buttonSize], ButtonSize.values(), defaults.buttonSize),
            fontSize = enumValue(preferences[Keys.fontSize], FontSize.values(), defaults.fontSize),
            highContrast = preferences[Keys.highContrast] ?: defaults.highContrast,
            keepScreenOn = preferences[Keys.keepScreenOn] ?: defaults.keepScreenOn,
            prompterLayout = enumValue(preferences[Keys.prompterLayout], PrompterLayout.values(), defaults.prompterLayout),
            showNextStep = preferences[Keys.showNextStep] ?: defaults.showNextStep,
            uiLanguage = enumValue(preferences[Keys.uiLanguage], AppLanguage.values(), defaults.uiLanguage),
            voiceLanguage = enumValue(preferences[Keys.voiceLanguage], AppLanguage.values(), defaults.voiceLanguage),
            metronomeVolume = (preferences[Keys.metronomeVolume] ?: defaults.metronomeVolume).coerceIn(0f, 1f),
            voiceVolume = (preferences[Keys.voiceVolume] ?: defaults.voiceVolume).coerceIn(0f, 1f),
            alertVolume = (preferences[Keys.alertVolume] ?: defaults.alertVolume).coerceIn(0f, 1f),
            voiceRepetition = (preferences[Keys.voiceRepetition] ?: defaults.voiceRepetition)
                .let { if (it in SUPPORTED_VOICE_REPETITIONS) it else defaults.voiceRepetition },
            speechSpeed = (preferences[Keys.speechSpeed] ?: defaults.speechSpeed)
                .let { stored -> SUPPORTED_SPEECH_SPEEDS.firstOrNull { kotlin.math.abs(it - stored) < 0.001f } ?: defaults.speechSpeed },
            hapticBeat = preferences[Keys.hapticBeat] ?: defaults.hapticBeat,
            startupAudio = preferences[Keys.startupAudio] ?: defaults.startupAudio,
            emergencyRegion = enumValue(preferences[Keys.emergencyRegion], EmergencyRegion.values(), defaults.emergencyRegion),
            recoveryBehavior = enumValue(preferences[Keys.recoveryBehavior], RecoveryBehavior.values(), defaults.recoveryBehavior),
            shortcutLayout = enumValue(preferences[Keys.shortcutLayout], ShortcutLayout.values(), defaults.shortcutLayout),
            quickEntry = preferences[Keys.quickEntry] ?: defaults.quickEntry,
            showAuditDetails = preferences[Keys.showAuditDetails] ?: defaults.showAuditDetails,
        )
    }

    suspend fun setPreferredMode(value: SessionMode) {
        val safe = if (value == SessionMode.TRAINING) SessionMode.BYSTANDER else value
        edit { it[Keys.preferredMode] = safe.name }
    }

    suspend fun setThemeMode(value: ThemeMode) = edit { it[Keys.themeMode] = value.name }
    suspend fun setButtonSize(value: ButtonSize) = edit { it[Keys.buttonSize] = value.name }
    suspend fun setFontSize(value: FontSize) = edit { it[Keys.fontSize] = value.name }
    suspend fun setHighContrast(value: Boolean) = edit { it[Keys.highContrast] = value }
    suspend fun setKeepScreenOn(value: Boolean) = edit { it[Keys.keepScreenOn] = value }
    suspend fun setPrompterLayout(value: PrompterLayout) = edit { it[Keys.prompterLayout] = value.name }
    suspend fun setShowNextStep(value: Boolean) = edit { it[Keys.showNextStep] = value }
    suspend fun setUiLanguage(value: AppLanguage) = edit { it[Keys.uiLanguage] = value.name }
    suspend fun setVoiceLanguage(value: AppLanguage) = edit { it[Keys.voiceLanguage] = value.name }
    suspend fun setMetronomeVolume(value: Float) = edit { it[Keys.metronomeVolume] = value.coerceIn(0f, 1f) }
    suspend fun setVoiceVolume(value: Float) = edit { it[Keys.voiceVolume] = value.coerceIn(0f, 1f) }
    suspend fun setAlertVolume(value: Float) = edit { it[Keys.alertVolume] = value.coerceIn(0f, 1f) }
    suspend fun setVoiceRepetition(value: Int) =
        edit { it[Keys.voiceRepetition] = if (value in SUPPORTED_VOICE_REPETITIONS) value else 1 }
    suspend fun setSpeechSpeed(value: Float) =
        edit { it[Keys.speechSpeed] = SUPPORTED_SPEECH_SPEEDS.firstOrNull { speed -> kotlin.math.abs(speed - value) < 0.001f } ?: 1.0f }
    suspend fun setHapticBeat(value: Boolean) = edit { it[Keys.hapticBeat] = value }
    suspend fun setStartupAudio(value: Boolean) = edit { it[Keys.startupAudio] = value }
    suspend fun setEmergencyRegion(value: EmergencyRegion) = edit { it[Keys.emergencyRegion] = value.name }
    suspend fun setRecoveryBehavior(value: RecoveryBehavior) = edit { it[Keys.recoveryBehavior] = value.name }
    suspend fun setShortcutLayout(value: ShortcutLayout) = edit { it[Keys.shortcutLayout] = value.name }
    suspend fun setQuickEntry(value: Boolean) = edit { it[Keys.quickEntry] = value }
    suspend fun setShowAuditDetails(value: Boolean) = edit { it[Keys.showAuditDetails] = value }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.gyResusSettingsStore.edit(block)
    }
}

