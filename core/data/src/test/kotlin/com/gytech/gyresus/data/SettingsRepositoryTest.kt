package com.gytech.gyresus.data

import com.google.common.truth.Truth.assertThat
import com.gytech.gyresus.protocol.SessionMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsRepositoryTest {
    @Test
    fun defaultsUpdatesLimitsAndIndependentLanguagesPersist() = runBlocking {
        val repository = SettingsRepository(RuntimeEnvironment.getApplication())
        val defaults = repository.settings.first()
        assertThat(defaults.preferredMode).isEqualTo(SessionMode.BYSTANDER)
        assertThat(defaults.themeMode).isEqualTo(ThemeMode.SYSTEM)
        assertThat(defaults.uiLanguage).isEqualTo(AppLanguage.ENGLISH)
        assertThat(defaults.voiceLanguage).isEqualTo(AppLanguage.ENGLISH)
        assertThat(defaults.emergencyRegion.emergencyNumber).isEqualTo("999")
        assertThat(defaults.startupAudio).isTrue()
        assertThat(defaults.quickEntry).isTrue()
        assertThat(defaults.keepScreenOn).isFalse()

        repository.setPreferredMode(SessionMode.TRAINING) // unsafe/transient choice is never persisted
        repository.setPreferredMode(SessionMode.PROFESSIONAL)
        repository.setThemeMode(ThemeMode.DARK)
        repository.setButtonSize(ButtonSize.LARGE)
        repository.setFontSize(FontSize.EXTRA_LARGE)
        repository.setHighContrast(true)
        repository.setKeepScreenOn(true)
        repository.setPrompterLayout(PrompterLayout.COMPACT)
        repository.setShowNextStep(false)
        repository.setUiLanguage(AppLanguage.MALAY)
        repository.setVoiceLanguage(AppLanguage.CHINESE_SIMPLIFIED)
        repository.setMetronomeVolume(2.5f)
        repository.setVoiceVolume(-3f)
        repository.setAlertVolume(0.4f)
        repository.setVoiceRepetition(9)
        repository.setSpeechSpeed(0.91f)
        repository.setHapticBeat(false)
        repository.setStartupAudio(false)
        repository.setEmergencyRegion(EmergencyRegion.SINGAPORE)
        repository.setRecoveryBehavior(RecoveryBehavior.REVIEW_FIRST)
        repository.setShortcutLayout(ShortcutLayout.COMPACT_LIST)
        repository.setQuickEntry(false)
        repository.setShowAuditDetails(true)

        repository.setVoiceRepetition(2)
        repository.setSpeechSpeed(1.2f)
        repository.setMetronomeVolume(0.35f)
        repository.setVoiceVolume(0.6f)
        val updated = repository.settings.first {
            it.uiLanguage == AppLanguage.MALAY &&
                it.voiceLanguage == AppLanguage.CHINESE_SIMPLIFIED &&
                it.voiceRepetition == 2 &&
                kotlin.math.abs(it.speechSpeed - 1.2f) < 0.001f &&
                kotlin.math.abs(it.metronomeVolume - 0.35f) < 0.001f
        }
        assertThat(updated.preferredMode).isEqualTo(SessionMode.PROFESSIONAL)
        assertThat(updated.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(updated.buttonSize).isEqualTo(ButtonSize.LARGE)
        assertThat(updated.fontSize).isEqualTo(FontSize.EXTRA_LARGE)
        assertThat(updated.highContrast).isTrue()
        assertThat(updated.keepScreenOn).isTrue()
        assertThat(updated.prompterLayout).isEqualTo(PrompterLayout.COMPACT)
        assertThat(updated.showNextStep).isFalse()
        assertThat(updated.voiceVolume).isWithin(0.0001f).of(0.6f)
        assertThat(updated.alertVolume).isWithin(0.0001f).of(0.4f)
        assertThat(updated.hapticBeat).isFalse()
        assertThat(updated.startupAudio).isFalse()
        assertThat(updated.emergencyRegion).isEqualTo(EmergencyRegion.SINGAPORE)
        assertThat(updated.recoveryBehavior).isEqualTo(RecoveryBehavior.REVIEW_FIRST)
        assertThat(updated.shortcutLayout).isEqualTo(ShortcutLayout.COMPACT_LIST)
        assertThat(updated.quickEntry).isFalse()
        assertThat(updated.showAuditDetails).isTrue()

        // The two languages are separate keys and cannot overwrite one another.
        repository.setUiLanguage(AppLanguage.ENGLISH)
        val afterUiOnly = repository.settings.first { it.uiLanguage == AppLanguage.ENGLISH }
        assertThat(afterUiOnly.voiceLanguage).isEqualTo(AppLanguage.CHINESE_SIMPLIFIED)

        // Invalid speed snaps to the reviewed runtime limit rather than being stored arbitrarily.
        repository.setSpeechSpeed(9.9f)
        assertThat(repository.settings.first { kotlin.math.abs(it.speechSpeed - 1.0f) < 0.001f }.speechSpeed)
            .isWithin(0.0001f).of(1.0f)
    }

}
