package com.gytech.gyresus.protocol

/**
 * Non-clinical, documentation-only recorder protocol. It has no timed prompts, no metronome and
 * no state transitions. It exists so professional event recording can be previewed without
 * exposing unreviewed real-time guidance.
 */
object DocumentationProtocol {
    const val ID = "gyresus-documentation-only"
    const val VERSION = "0.1.0"

    val definition: ProtocolDefinition = ProtocolDefinition(
        id = ID,
        version = VERSION,
        titleKey = "doc_only_title",
        summaryKey = "doc_only_summary",
        category = null,
        guidelineId = "none",
        guidelineName = "Not a clinical protocol — documentation-only recorder",
        guidelineVersion = "not applicable",
        guidelinePublishedOn = "not applicable",
        guidelineUrl = "",
        sourceIds = emptyList(),
        boundaryTextKey = null,
        intendedUse = ProtocolIntendedUse.DOCUMENTATION_ONLY,
        review = ClinicalReview(
            status = ReviewStatus.NOT_APPLICABLE,
            notes = "No clinical guidance, prompts, timers, targets or recommendations are produced by this definition.",
        ),
        initialStateId = "doc_only",
        states = listOf(
            ProtocolState(
                id = "doc_only",
                kind = ProtocolStateKind.DOCUMENTATION_ONLY,
                promptKey = "cue_documentation_only",
                nextStepLabelKey = "next_record_actual_events",
            ),
        ),
        changeLog = "0.1.0 — documentation-only recorder definition.",
    )
}

