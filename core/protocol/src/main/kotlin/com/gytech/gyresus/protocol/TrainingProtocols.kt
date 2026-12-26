package com.gytech.gyresus.protocol

import kotlin.math.roundToLong

/**
 * v0.1 training-only abstractions of the 2025 AHA guidance. They have NOT been clinically
 * reviewed and are never eligible for real-time guidance, even if someone edits their metadata.
 * The production registry contains no approvals.
 */
object TrainingProtocols {
    const val ACCESS_DATE = "2026-12-26"
    const val GUIDELINE_VERSION = "2025"
    const val PUBLISHED_ON = "2025-10-21"

    const val SOURCE_ADULT_BLS = "aha2025-adult-bls"
    const val SOURCE_PEDIATRIC_BLS = "aha2025-pediatric-bls"
    const val SOURCE_NEONATAL = "aha2025-neonatal"
    const val SOURCE_ADULT_ALS = "aha2025-adult-als"
    const val SOURCE_PEDIATRIC_ALS = "aha2025-pediatric-als"

    const val BPM = 110
    const val COMPRESSIONS_PER_ROUND = 30
    const val ROUNDS_PER_CHECK = 5
    const val VENTILATION_WINDOW_MS = 6_000L
    const val CHECK_WINDOW_MS = 10_000L
    val COMPRESSION_WINDOW_MS: Long =
        ((COMPRESSIONS_PER_ROUND * 60_000.0) / BPM).roundToLong()
    const val PROTOCOL_VERSION = "0.1.0-training-draft.1"

    val sources: List<GuidelineSource> = listOf(
        GuidelineSource(
            id = SOURCE_ADULT_BLS,
            organization = "American Heart Association",
            title = "Part 7: Adult Basic Life Support: 2025 American Heart Association Guidelines for Cardiopulmonary Resuscitation and Emergency Cardiovascular Care",
            url = "https://doi.org/10.1161/CIR.0000000000001369",
            publicationDate = PUBLISHED_ON,
            section = "Adult BLS: recognition, emergency activation, high-quality CPR components, AED use, team switching",
            accessedDate = ACCESS_DATE,
            population = "Adults and adolescents after the onset of puberty",
        ),
        GuidelineSource(
            id = SOURCE_PEDIATRIC_BLS,
            organization = "American Heart Association / American Academy of Pediatrics",
            title = "Part 6: Pediatric Basic Life Support: 2025 American Heart Association and American Academy of Pediatrics Guidelines for Cardiopulmonary Resuscitation and Emergency Cardiovascular Care",
            url = "https://doi.org/10.1161/CIR.0000000000001370",
            publicationDate = PUBLISHED_ON,
            section = "Pediatric BLS: child and infant recognition, compression technique, ventilation, AED use",
            accessedDate = ACCESS_DATE,
            population = "Infants and children (newborn at delivery excluded from infant cardiac arrest pathway)",
        ),
        GuidelineSource(
            id = SOURCE_NEONATAL,
            organization = "American Heart Association / American Academy of Pediatrics",
            title = "Part 5: Neonatal Resuscitation: 2025 American Heart Association and American Academy of Pediatrics Guidelines for Cardiopulmonary Resuscitation and Emergency Cardiovascular Care",
            url = "https://doi.org/10.1161/CIR.0000000000001367",
            publicationDate = PUBLISHED_ON,
            section = "Neonatal Resuscitation: initial steps; cord management; routine transition and escalation",
            accessedDate = ACCESS_DATE,
            population = "Newborn infants at delivery",
        ),
        GuidelineSource(
            id = SOURCE_ADULT_ALS,
            organization = "American Heart Association",
            title = "Part 9: Adult Advanced Life Support: 2025 American Heart Association Guidelines for Cardiopulmonary Resuscitation and Emergency Cardiovascular Care",
            url = "https://cpr.heart.org/en/resuscitation-science/cpr-and-ecc-guidelines/adult-advanced-life-support",
            publicationDate = PUBLISHED_ON,
            section = "Adult ALS context only — no drug, energy or shock decision is automated by this training pack",
            accessedDate = ACCESS_DATE,
            population = "Adults with cardiac arrest",
        ),
        GuidelineSource(
            id = SOURCE_PEDIATRIC_ALS,
            organization = "American Heart Association / American Academy of Pediatrics",
            title = "Part 8: Pediatric Advanced Life Support: 2025 American Heart Association and American Academy of Pediatrics Guidelines for Cardiopulmonary Resuscitation and Emergency Cardiovascular Care",
            url = "https://cpr.heart.org/en/resuscitation-science/cpr-and-ecc-guidelines/pediatric-advanced-life-support",
            publicationDate = PUBLISHED_ON,
            section = "Pediatric ALS context only — this pack does not automate medications, energy or advanced airways",
            accessedDate = ACCESS_DATE,
            population = "Infants and children with cardiac arrest",
        ),
    )

    private val trainingReview = ClinicalReview(
        status = ReviewStatus.UNREVIEWED_DRAFT,
        notes = "Training abstraction written for this repository. No qualified clinical reviewer has approved it. Not for real-world guidance.",
    )

    private fun cprStates(prefix: String, compressionCue: String): List<ProtocolState> {
        val states = mutableListOf<ProtocolState>()
        for (round in 1..ROUNDS_PER_CHECK) {
            states += ProtocolState(
                id = "${prefix}_compress_$round",
                kind = ProtocolStateKind.COMPRESSIONS,
                promptKey = compressionCue,
                nextStepLabelKey = "next_two_breaths",
                autoAfterMs = COMPRESSION_WINDOW_MS,
                autoTargetStateId = "${prefix}_breathe_$round",
                transitions = listOf(
                    ProtocolTransition(ProtocolAction.PAUSE_CPR, "${prefix}_paused", "action_pause_cpr", "cue_cpr_paused"),
                    ProtocolTransition(ProtocolAction.AED_CHECK, "${prefix}_aed", "action_aed_check", "cue_aed_check"),
                    ProtocolTransition(ProtocolAction.ROSC_RECORDED, "${prefix}_rosc", "action_rosc", "cue_post_rosc"),
                ),
                metronomeBpm = BPM,
                compressionsInRound = COMPRESSIONS_PER_ROUND,
            )
            states += ProtocolState(
                id = "${prefix}_breathe_$round",
                kind = ProtocolStateKind.VENTILATION,
                promptKey = "cue_two_breaths",
                nextStepLabelKey = "next_resume_compressions",
                autoAfterMs = VENTILATION_WINDOW_MS,
                autoTargetStateId = if (round == ROUNDS_PER_CHECK) "${prefix}_cycle_check" else "${prefix}_compress_${round + 1}",
            )
        }
        states += ProtocolState(
            id = "${prefix}_cycle_check",
            kind = ProtocolStateKind.RHYTHM_CHECK,
            promptKey = "cue_cycle_check",
            nextStepLabelKey = "next_resume_compressions",
            autoAfterMs = CHECK_WINDOW_MS,
            autoTargetStateId = "${prefix}_compress_1",
            transitions = listOf(
                ProtocolTransition(ProtocolAction.RESUME_CPR, "${prefix}_compress_1", "action_resume_cpr", "cue_resume_compressions"),
            ),
        )
        states += ProtocolState(
            id = "${prefix}_paused",
            kind = ProtocolStateKind.CPR_PAUSED,
            promptKey = "cue_cpr_paused",
            nextStepLabelKey = "next_resume_compressions",
            transitions = listOf(
                ProtocolTransition(ProtocolAction.RESUME_CPR, "${prefix}_compress_1", "action_resume_cpr", "cue_resume_compressions"),
            ),
        )
        states += ProtocolState(
            id = "${prefix}_aed",
            kind = ProtocolStateKind.AED_CHECK,
            promptKey = "cue_aed_check",
            nextStepLabelKey = "next_resume_compressions",
            autoAfterMs = CHECK_WINDOW_MS,
            autoTargetStateId = "${prefix}_compress_1",
            transitions = listOf(
                ProtocolTransition(ProtocolAction.RESUME_CPR, "${prefix}_compress_1", "action_resume_cpr", "cue_resume_compressions"),
            ),
        )
        states += ProtocolState(
            id = "${prefix}_rosc",
            kind = ProtocolStateKind.POST_ROSC,
            promptKey = "cue_post_rosc",
            nextStepLabelKey = "next_end_session",
        )
        return states
    }

    private fun cprProtocol(
        category: PatientCategory,
        prefix: String,
        titleKey: String,
        summaryKey: String,
        boundaryTextKey: String,
        compressionCue: String,
        primarySourceId: String,
        extraSourceIds: List<String> = emptyList(),
    ): ProtocolDefinition {
        val assess = ProtocolState(
            id = "${prefix}_assess",
            kind = ProtocolStateKind.ASSESSMENT,
            promptKey = "cue_${prefix}_assess",
            nextStepLabelKey = "next_begin_cpr",
            transitions = listOf(
                ProtocolTransition(ProtocolAction.START_CPR, "${prefix}_compress_1", "action_begin_cpr", compressionCue),
            ),
        )
        return ProtocolDefinition(
            id = "gyresus-training-$prefix-aha2025",
            version = PROTOCOL_VERSION,
            titleKey = titleKey,
            summaryKey = summaryKey,
            category = category,
            guidelineId = "aha-2025-cpr-ecc",
            guidelineName = "AHA 2025 CPR & ECC Guidelines — GYResus training abstraction (draft)",
            guidelineVersion = GUIDELINE_VERSION,
            guidelinePublishedOn = PUBLISHED_ON,
            guidelineUrl = "https://cpr.heart.org/en/resuscitation-science/cpr-and-ecc-guidelines",
            sourceIds = listOf(primarySourceId) + extraSourceIds,
            boundaryTextKey = boundaryTextKey,
            intendedUse = ProtocolIntendedUse.TRAINING_ONLY,
            review = trainingReview,
            initialStateId = assess.id,
            states = listOf(assess) + cprStates(prefix, compressionCue),
            changeLog = "0.1.0-training-draft.1 — initial training-only abstraction; unreviewed.",
        )
    }

    val adult: ProtocolDefinition = cprProtocol(
        category = PatientCategory.ADULT,
        prefix = "adult",
        titleKey = "protocol_adult_title",
        summaryKey = "protocol_adult_summary",
        boundaryTextKey = "boundary_adult",
        compressionCue = "cue_adult_compress",
        primarySourceId = SOURCE_ADULT_BLS,
        extraSourceIds = listOf(SOURCE_ADULT_ALS),
    )

    val child: ProtocolDefinition = cprProtocol(
        category = PatientCategory.CHILD,
        prefix = "child",
        titleKey = "protocol_child_title",
        summaryKey = "protocol_child_summary",
        boundaryTextKey = "boundary_child",
        compressionCue = "cue_child_compress",
        primarySourceId = SOURCE_PEDIATRIC_BLS,
        extraSourceIds = listOf(SOURCE_PEDIATRIC_ALS),
    )

    val infant: ProtocolDefinition = cprProtocol(
        category = PatientCategory.INFANT,
        prefix = "infant",
        titleKey = "protocol_infant_title",
        summaryKey = "protocol_infant_summary",
        boundaryTextKey = "boundary_infant",
        compressionCue = "cue_infant_compress",
        primarySourceId = SOURCE_PEDIATRIC_BLS,
        extraSourceIds = listOf(SOURCE_PEDIATRIC_ALS),
    )

    val newborn: ProtocolDefinition = ProtocolDefinition(
        id = "gyresus-training-newborn-aha2025",
        version = PROTOCOL_VERSION,
        titleKey = "protocol_newborn_title",
        summaryKey = "protocol_newborn_summary",
        category = PatientCategory.NEWBORN_AT_DELIVERY,
        guidelineId = "aha-2025-cpr-ecc",
        guidelineName = "AHA 2025 CPR & ECC Guidelines — GYResus training abstraction (draft)",
        guidelineVersion = GUIDELINE_VERSION,
        guidelinePublishedOn = PUBLISHED_ON,
        guidelineUrl = "https://cpr.heart.org/en/resuscitation-science/cpr-and-ecc-guidelines",
        sourceIds = listOf(SOURCE_NEONATAL),
        boundaryTextKey = "boundary_newborn",
        intendedUse = ProtocolIntendedUse.TRAINING_ONLY,
        review = trainingReview,
        initialStateId = "newborn_initial",
        states = listOf(
            ProtocolState(
                id = "newborn_initial",
                kind = ProtocolStateKind.NEWBORN_INITIAL,
                promptKey = "cue_newborn_initial",
                nextStepLabelKey = "next_assess_newborn",
                transitions = listOf(
                    ProtocolTransition(ProtocolAction.STABLE_NEWBORN, "newborn_routine", "action_newborn_stable", "cue_newborn_routine"),
                    ProtocolTransition(ProtocolAction.NEEDS_NEONATAL_TEAM, "newborn_escalate", "action_newborn_escalate", "cue_newborn_escalate"),
                ),
            ),
            ProtocolState(
                id = "newborn_routine",
                kind = ProtocolStateKind.NEWBORN_ROUTINE,
                promptKey = "cue_newborn_routine",
                nextStepLabelKey = "next_end_session",
            ),
            ProtocolState(
                id = "newborn_escalate",
                kind = ProtocolStateKind.NEWBORN_ESCALATE,
                promptKey = "cue_newborn_escalate",
                nextStepLabelKey = "next_end_session",
            ),
        ),
        changeLog = "0.1.0-training-draft.1 — initial-steps-only training abstraction; deliberately separate from infant CPR; unreviewed.",
    )

    val cprAndNewborn: List<ProtocolDefinition> = listOf(adult, child, infant, newborn)

    fun forCategory(category: PatientCategory): ProtocolDefinition =
        cprAndNewborn.first { it.category == category }
}
