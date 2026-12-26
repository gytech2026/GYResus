package com.gytech.gyresus.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import com.gytech.gyresus.R
import com.gytech.gyresus.audio.AudioFocusState
import com.gytech.gyresus.audio.AudioInterruptionReason
import com.gytech.gyresus.audio.AudioNotice
import com.gytech.gyresus.audio.OutputRoute
import com.gytech.gyresus.data.AppLanguage
import com.gytech.gyresus.data.EmergencyRegion
import com.gytech.gyresus.protocol.EventDetailKeys
import com.gytech.gyresus.protocol.EventDetailValues
import com.gytech.gyresus.protocol.EventSource
import com.gytech.gyresus.protocol.EventValidationCode
import com.gytech.gyresus.protocol.PatientCategory
import com.gytech.gyresus.protocol.ResusEventType
import com.gytech.gyresus.protocol.SessionMode
import com.gytech.gyresus.protocol.TimingConfidence
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@StringRes
fun eventTypeRes(type: ResusEventType): Int = when (type) {
    ResusEventType.RESUSCITATION_STARTED -> R.string.event_type_RESUSCITATION_STARTED
    ResusEventType.CPR_STARTED -> R.string.event_type_CPR_STARTED
    ResusEventType.CPR_PAUSED -> R.string.event_type_CPR_PAUSED
    ResusEventType.CPR_RESUMED -> R.string.event_type_CPR_RESUMED
    ResusEventType.AED_ATTACHED -> R.string.event_type_AED_ATTACHED
    ResusEventType.AED_ANALYSIS_RECORDED -> R.string.event_type_AED_ANALYSIS_RECORDED
    ResusEventType.SHOCK_DELIVERED -> R.string.event_type_SHOCK_DELIVERED
    ResusEventType.MEDICATION_PREPARED -> R.string.event_type_MEDICATION_PREPARED
    ResusEventType.MEDICATION_ADMINISTERED -> R.string.event_type_MEDICATION_ADMINISTERED
    ResusEventType.ADVANCED_AIRWAY_ESTABLISHED -> R.string.event_type_ADVANCED_AIRWAY_ESTABLISHED
    ResusEventType.RHYTHM_ASSESSED -> R.string.event_type_RHYTHM_ASSESSED
    ResusEventType.ROSC -> R.string.event_type_ROSC
    ResusEventType.HANDOVER -> R.string.event_type_HANDOVER
    ResusEventType.RESUSCITATION_ENDED -> R.string.event_type_RESUSCITATION_ENDED
    ResusEventType.NOTE -> R.string.event_type_NOTE
    ResusEventType.CORRECTION -> R.string.event_type_CORRECTION
}

/** Maps versioned protocol keys (never localized text) to UI resources. */
@StringRes
fun protocolTextRes(key: String): Int = when (key) {
    "protocol_adult_title" -> R.string.protocol_adult_title
    "protocol_adult_summary" -> R.string.protocol_adult_summary
    "protocol_child_title" -> R.string.protocol_child_title
    "protocol_child_summary" -> R.string.protocol_child_summary
    "protocol_infant_title" -> R.string.protocol_infant_title
    "protocol_infant_summary" -> R.string.protocol_infant_summary
    "protocol_newborn_title" -> R.string.protocol_newborn_title
    "protocol_newborn_summary" -> R.string.protocol_newborn_summary
    "doc_only_title" -> R.string.doc_only_title
    "doc_only_summary" -> R.string.doc_only_summary
    "startup_safety" -> R.string.cue_startup_safety
    "training_intro" -> R.string.cue_training_intro
    "training_periodic" -> R.string.cue_training_periodic
    "recovered_announcement" -> R.string.cue_recovered_announcement
    "audio_resumed" -> R.string.cue_audio_resumed
    "cue_documentation_only" -> R.string.cue_documentation_only
    "cue_adult_assess" -> R.string.cue_adult_assess
    "cue_child_assess" -> R.string.cue_child_assess
    "cue_infant_assess" -> R.string.cue_infant_assess
    "cue_adult_compress" -> R.string.cue_adult_compress
    "cue_child_compress" -> R.string.cue_child_compress
    "cue_infant_compress" -> R.string.cue_infant_compress
    "cue_two_breaths" -> R.string.cue_two_breaths
    "cue_cpr_paused" -> R.string.cue_cpr_paused
    "cue_aed_check" -> R.string.cue_aed_check
    "cue_cycle_check" -> R.string.cue_cycle_check
    "cue_post_rosc" -> R.string.cue_post_rosc
    "cue_resume_compressions" -> R.string.cue_resume_compressions
    "cue_newborn_initial" -> R.string.cue_newborn_initial
    "cue_newborn_routine" -> R.string.cue_newborn_routine
    "cue_newborn_escalate" -> R.string.cue_newborn_escalate
    "next_begin_cpr" -> R.string.next_begin_cpr
    "next_two_breaths" -> R.string.next_two_breaths
    "next_resume_compressions" -> R.string.next_resume_compressions
    "next_end_session" -> R.string.next_end_session
    "next_assess_newborn" -> R.string.next_assess_newborn
    "next_record_actual_events" -> R.string.next_record_actual_events
    "action_begin_cpr" -> R.string.action_begin_cpr
    "action_pause_cpr" -> R.string.action_pause_cpr
    "action_resume_cpr" -> R.string.action_resume_cpr
    "action_aed_check" -> R.string.action_aed_check
    "action_rosc" -> R.string.action_rosc
    "action_newborn_stable" -> R.string.action_newborn_stable
    "action_newborn_escalate" -> R.string.action_newborn_escalate
    "boundary_adult" -> R.string.boundary_adult
    "boundary_child" -> R.string.boundary_child
    "boundary_infant" -> R.string.boundary_infant
    "boundary_newborn" -> R.string.boundary_newborn
    else -> R.string.generic_error
}

@StringRes
fun categoryRes(category: PatientCategory): Int = when (category) {
    PatientCategory.ADULT -> R.string.cat_ADULT
    PatientCategory.CHILD -> R.string.cat_CHILD
    PatientCategory.INFANT -> R.string.cat_INFANT
    PatientCategory.NEWBORN_AT_DELIVERY -> R.string.cat_NEWBORN_AT_DELIVERY
}

@StringRes
fun modeRes(mode: SessionMode): Int = when (mode) {
    SessionMode.BYSTANDER -> R.string.session_mode_BYSTANDER
    SessionMode.PROFESSIONAL -> R.string.session_mode_PROFESSIONAL
    SessionMode.TRAINING -> R.string.session_mode_TRAINING
}

@StringRes
fun regionRes(region: EmergencyRegion): Int = when (region) {
    EmergencyRegion.MALAYSIA -> R.string.region_MALAYSIA
    EmergencyRegion.SINGAPORE -> R.string.region_SINGAPORE
    EmergencyRegion.UNITED_KINGDOM -> R.string.region_UNITED_KINGDOM
    EmergencyRegion.EUROPEAN_UNION -> R.string.region_EUROPEAN_UNION
    EmergencyRegion.UNITED_STATES_CANADA -> R.string.region_UNITED_STATES_CANADA
    EmergencyRegion.AUSTRALIA -> R.string.region_AUSTRALIA
    EmergencyRegion.NEW_ZEALAND -> R.string.region_NEW_ZEALAND
}

@StringRes
fun languageNameRes(language: AppLanguage): Int = when (language) {
    AppLanguage.ENGLISH -> R.string.lang_en
    AppLanguage.MALAY -> R.string.lang_ms
    AppLanguage.CHINESE_SIMPLIFIED -> R.string.lang_zh
}

@StringRes
fun interruptionRes(reason: AudioInterruptionReason): Int = when (reason) {
    AudioInterruptionReason.FOCUS_LOST -> R.string.interruption_FOCUS_LOST
    AudioInterruptionReason.FOCUS_LOST_TRANSIENT -> R.string.interruption_FOCUS_LOST_TRANSIENT
    AudioInterruptionReason.BECAME_NOISY -> R.string.interruption_BECAME_NOISY
    AudioInterruptionReason.OUTPUT_CHANGED -> R.string.interruption_OUTPUT_CHANGED
    AudioInterruptionReason.AUDIO_FOCUS_DENIED -> R.string.interruption_AUDIO_FOCUS_DENIED
    AudioInterruptionReason.WAKE_LOCK_EXPIRED -> R.string.interruption_WAKE_LOCK_EXPIRED
    AudioInterruptionReason.SERVICE_STOPPED -> R.string.interruption_SERVICE_STOPPED
}

@StringRes
fun audioNoticeRes(notice: AudioNotice): Int = when (notice) {
    AudioNotice.VOICE_ASSET_MISSING -> R.string.audio_notice_VOICE_ASSET_MISSING
    AudioNotice.VOICE_PLAYBACK_FAILED -> R.string.audio_notice_VOICE_PLAYBACK_FAILED
}

@StringRes
fun routeRes(route: OutputRoute): Int = when (route) {
    OutputRoute.SPEAKER -> R.string.route_SPEAKER
    OutputRoute.WIRED_HEADSET -> R.string.route_WIRED_HEADSET
    OutputRoute.WIRED_HEADPHONES -> R.string.route_WIRED_HEADPHONES
    OutputRoute.BLUETOOTH_A2DP -> R.string.route_BLUETOOTH_A2DP
    OutputRoute.BLUETOOTH_SCO -> R.string.route_BLUETOOTH_SCO
    OutputRoute.BLE_HEADSET -> R.string.route_BLE_HEADSET
    OutputRoute.BLE_SPEAKER -> R.string.route_BLE_SPEAKER
    OutputRoute.USB_HEADSET -> R.string.route_USB_HEADSET
    OutputRoute.USB_DEVICE -> R.string.route_USB_DEVICE
    OutputRoute.HEARING_AID -> R.string.route_HEARING_AID
    OutputRoute.UNKNOWN -> R.string.route_UNKNOWN
}

@StringRes
fun focusRes(focus: AudioFocusState): Int = when (focus) {
    AudioFocusState.NONE -> R.string.focus_NONE
    AudioFocusState.GAINED -> R.string.focus_GAINED
    AudioFocusState.DUCKED -> R.string.focus_DUCKED
    AudioFocusState.LOST -> R.string.focus_LOST
    AudioFocusState.LOST_TRANSIENT -> R.string.focus_LOST_TRANSIENT
    AudioFocusState.DENIED -> R.string.focus_DENIED
}

@StringRes
fun timingConfidenceRes(confidence: TimingConfidence): Int = when (confidence) {
    TimingConfidence.MONOTONIC -> R.string.timing_confidence_MONOTONIC
    TimingConfidence.WALL_ESTIMATED_AFTER_REBOOT -> R.string.timing_confidence_WALL_ESTIMATED_AFTER_REBOOT
}

@StringRes
fun sourceRes(source: EventSource): Int = when (source) {
    EventSource.QUICK_SHORTCUT -> R.string.source_QUICK_SHORTCUT
    EventSource.DETAIL_FORM -> R.string.source_DETAIL_FORM
    EventSource.CORRECTION -> R.string.source_CORRECTION
}

fun formatDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

fun formatDateTime(epochMs: Long, locale: Locale = Locale.getDefault()): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(epochMs))

fun formatTime(epochMs: Long, locale: Locale = Locale.getDefault()): String =
    DateFormat.getTimeInstance(DateFormat.MEDIUM, locale).format(Date(epochMs))

fun percent(volume: Float): Int = (volume.coerceIn(0f, 1f) * 100).roundToInt()

fun localizedDetailLines(resources: Resources, type: ResusEventType, details: Map<String, String>): List<String> {
    val lines = mutableListOf<String>()
    fun add(label: Int, key: String) {
        val value = details[key]?.takeIf { it.isNotBlank() } ?: return
        lines += "${resources.getString(label)}: $value"
    }
    when (type) {
        ResusEventType.SHOCK_DELIVERED -> {
            val device = when (details[EventDetailKeys.DEVICE]) {
                EventDetailValues.DEVICE_AED -> resources.getString(R.string.event_device_aed)
                EventDetailValues.DEVICE_MANUAL -> resources.getString(R.string.event_device_manual)
                else -> "—"
            }
            lines += "${resources.getString(R.string.detail_device)}: $device"
            lines += if (details[EventDetailKeys.ENERGY_KNOWN] == EventDetailValues.TRUE) {
                resources.getString(R.string.detail_energy_value, details[EventDetailKeys.ENERGY_JOULES].orEmpty())
            } else {
                resources.getString(R.string.detail_energy_unknown)
            }
        }
        ResusEventType.AED_ANALYSIS_RECORDED -> {
            val result = when (details[EventDetailKeys.ANALYSIS_RESULT]) {
                EventDetailValues.ANALYSIS_SHOCK_ADVISED -> R.string.event_analysis_advised
                EventDetailValues.ANALYSIS_NON_SHOCKABLE -> R.string.event_analysis_nonshockable
                else -> R.string.event_analysis_unknown
            }
            lines += "${resources.getString(R.string.detail_analysis_result)}: ${resources.getString(result)}"
        }
        ResusEventType.MEDICATION_PREPARED, ResusEventType.MEDICATION_ADMINISTERED -> {
            add(R.string.detail_medication, EventDetailKeys.MEDICATION_NAME)
            add(R.string.detail_preparation, EventDetailKeys.PREPARATION)
            add(R.string.detail_concentration, EventDetailKeys.CONCENTRATION)
            add(R.string.detail_volume, EventDetailKeys.VOLUME_ML)
            val dose = details[EventDetailKeys.DOSE]?.takeIf { it.isNotBlank() }?.let { d ->
                val unit = details[EventDetailKeys.DOSE_UNIT].orEmpty()
                "$d $unit".trim()
            }
            if (dose != null) lines += "${resources.getString(R.string.detail_actual_dose)}: $dose"
            add(R.string.detail_route, EventDetailKeys.ROUTE)
        }
        ResusEventType.ADVANCED_AIRWAY_ESTABLISHED -> {
            val airway = when (details[EventDetailKeys.AIRWAY_TYPE]) {
                EventDetailValues.AIRWAY_ENDOTRACHEAL -> R.string.event_airway_endo
                EventDetailValues.AIRWAY_SUPRAGLOTTIC -> R.string.event_airway_sga
                EventDetailValues.AIRWAY_OTHER -> R.string.event_airway_other
                else -> null
            }
            if (airway != null) lines += "${resources.getString(R.string.detail_airway_type)}: ${resources.getString(airway)}"
            add(R.string.detail_airway_size, EventDetailKeys.AIRWAY_SIZE)
            add(R.string.detail_airway_confirmation, EventDetailKeys.AIRWAY_CONFIRMATION)
        }
        ResusEventType.RHYTHM_ASSESSED -> add(R.string.detail_rhythm, EventDetailKeys.RHYTHM)
        ResusEventType.RESUSCITATION_ENDED -> add(R.string.detail_end_reason, EventDetailKeys.END_REASON)
        ResusEventType.HANDOVER -> add(R.string.detail_handover_to, EventDetailKeys.HANDOVER_TO)
        else -> Unit
    }
    return lines
}

@StringRes
fun validationMessageRes(code: EventValidationCode): Int = when (code) {
    EventValidationCode.OCCURRENCE_TOO_FUTURE -> R.string.event_invalid_time_future
    EventValidationCode.OCCURRENCE_BEFORE_SESSION -> R.string.event_invalid_time_before
    EventValidationCode.NOTE_REQUIRED -> R.string.event_note_required
    EventValidationCode.TEXT_TOO_LONG -> R.string.event_text_too_long
    EventValidationCode.SHOCK_DEVICE_REQUIRED -> R.string.event_required_field
    EventValidationCode.SHOCK_ENERGY_FLAG_REQUIRED -> R.string.event_invalid_energy
    EventValidationCode.SHOCK_ENERGY_INVALID -> R.string.event_invalid_energy
    EventValidationCode.AED_ANALYSIS_RESULT_REQUIRED -> R.string.event_required_field
    EventValidationCode.MEDICATION_NAME_REQUIRED -> R.string.event_required_field
    EventValidationCode.NUMERIC_VALUE_INVALID -> R.string.event_invalid_number
    EventValidationCode.AIRWAY_TYPE_REQUIRED -> R.string.event_required_field
    EventValidationCode.RHYTHM_REQUIRED -> R.string.event_required_field
    EventValidationCode.END_REASON_REQUIRED -> R.string.event_invalid_end_reason
    EventValidationCode.CORRECTION_REASON_REQUIRED -> R.string.event_invalid_correction_reason
    EventValidationCode.CORRECTION_TARGET_INVALID,
    EventValidationCode.CORRECTION_TARGET_CORRECTION,
    EventValidationCode.CORRECTION_TYPE_NOT_ALLOWED,
    -> R.string.event_invalid_generic
}
