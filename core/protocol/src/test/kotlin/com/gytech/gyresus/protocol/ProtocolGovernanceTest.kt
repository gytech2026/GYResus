package com.gytech.gyresus.protocol

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ProtocolGovernanceTest {
    @Test
    fun productionRegistry_isValidAndLocksEveryRealCategory() {
        val registry = ProtocolRegistry.Production
        assertThat(registry.registrationErrors()).isEmpty()
        assertThat(ProtocolValidator.validate(DocumentationProtocol.definition)).isEmpty()
        for (category in PatientCategory.values()) {
            val training = registry.trainingProtocol(category)
            assertThat(training).isNotNull()
            assertThat(training!!.intendedUse).isEqualTo(ProtocolIntendedUse.TRAINING_ONLY)
            assertThat(training.review.status).isEqualTo(ReviewStatus.UNREVIEWED_DRAFT)
            assertThat(training.review.reviewedBy).isNull()
            assertThat(ProtocolValidator.validate(training)).isEmpty()
            val decision = registry.realGuidanceDecision(category)
            assertThat(decision.allowed).isFalse()
            assertThat(decision.protocol).isNull()
            assertThat(decision.reason).isEqualTo(RealGuidanceReason.NO_APPROVED_PROTOCOL_IN_BUILD)
        }
        assertThat(registry.documentationProtocol()).isNotNull()
        assertThat(registry.approvals).isEmpty()
    }

    @Test
    fun approvedCandidate_requiresMatchingDigestBoundApproval() {
        val candidate = approvedCandidate()
        val digest = ProtocolValidator.contentDigest(candidate)
        val approval = approval(candidate, digest)
        assertThat(ProtocolValidator.validate(candidate)).isEmpty()
        assertThat(ProtocolValidator.isApprovedForRealUse(candidate, listOf(approval))).isTrue()

        val approvedRegistry = ProtocolRegistry(listOf(candidate), listOf(approval))
        val decision = approvedRegistry.realGuidanceDecision(PatientCategory.ADULT)
        assertThat(decision.allowed).isTrue()
        assertThat(decision.protocol?.id).isEqualTo(candidate.id)
        assertThat(decision.reason).isEqualTo(RealGuidanceReason.APPROVED_PROTOCOL)

        // Approval without a matching digest is not approval of the content.
        assertThat(ProtocolValidator.isApprovedForRealUse(candidate, listOf(approval.copy(contentDigest = "0".repeat(64))))).isFalse()
        assertThat(ProtocolValidator.isApprovedForRealUse(candidate, emptyList())).isFalse()
        val edited = candidate.copy(states = candidate.states.map { if (it.id == candidate.initialStateId) it.copy(promptKey = "changed_prompt") else it })
        assertThat(ProtocolValidator.contentDigest(edited)).isNotEqualTo(digest)
        assertThat(ProtocolValidator.isApprovedForRealUse(edited, listOf(approval))).isFalse()
        assertThat(ProtocolRegistry(listOf(edited), listOf(approval)).realGuidanceDecision(PatientCategory.ADULT).allowed).isFalse()
    }

    @Test
    fun reviewStatusAlone_cannotEnableTrainingOrDocumentationContent() {
        val fakeApproved = TrainingProtocols.adult.copy(
            review = ClinicalReview(
                status = ReviewStatus.APPROVED,
                reviewedBy = "not-a-real-reviewer",
                reviewedAt = "2026-12-26",
                approvalReference = "TEST-ONLY",
                notes = "test fixture",
            ),
        )
        assertThat(ProtocolValidator.validate(fakeApproved).joinToString()).contains("Training-only protocol may not carry an APPROVED")
        val approval = approval(fakeApproved.copy(intendedUse = ProtocolIntendedUse.REAL_GUIDANCE_CANDIDATE), ProtocolValidator.contentDigest(fakeApproved.copy(intendedUse = ProtocolIntendedUse.REAL_GUIDANCE_CANDIDATE)))
        assertThat(ProtocolValidator.isApprovedForRealUse(fakeApproved, listOf(approval))).isFalse()

        val doc = DocumentationProtocol.definition
        val docApproved = doc.copy(review = doc.review.copy(status = ReviewStatus.APPROVED))
        assertThat(ProtocolValidator.validate(docApproved).joinToString()).contains("cannot be APPROVED as guidance")
    }

    @Test
    fun newbornPathwayIsStructurallySeparateFromInfantCpr() {
        val newborn = TrainingProtocols.newborn
        assertThat(newborn.category).isEqualTo(PatientCategory.NEWBORN_AT_DELIVERY)
        assertThat(newborn.states.none { it.kind == ProtocolStateKind.COMPRESSIONS || it.kind == ProtocolStateKind.VENTILATION || it.metronomeBpm != null }).isTrue()
        assertThat(ProtocolValidator.validate(newborn)).isEmpty()

        val cprState = TrainingProtocols.adult.initialState().copy(id = "mixed_cpr", kind = ProtocolStateKind.COMPRESSIONS, metronomeBpm = 110, compressionsInRound = 30)
        val contaminated = newborn.copy(
            initialStateId = "mixed_cpr",
            states = newborn.states + cprState,
        )
        assertThat(ProtocolValidator.validate(contaminated).joinToString()).contains("must stay separate from infant CPR")
        assertThat(TrainingProtocols.infant.category).isEqualTo(PatientCategory.INFANT)
        assertThat(TrainingProtocols.infant.id).isNotEqualTo(newborn.id)
    }

    @Test
    fun documentationOnlyRejectsMetronomeTimersAndTransitions() {
        val doc = DocumentationProtocol.definition
        val bad = doc.copy(
            states = listOf(
                doc.initialState().copy(
                    autoAfterMs = 1_000,
                    autoTargetStateId = "doc_only",
                    metronomeBpm = 110,
                    transitions = listOf(ProtocolTransition(ProtocolAction.START_CPR, "doc_only", "action_begin_cpr")),
                ),
            ),
        )
        val errors = ProtocolValidator.validate(bad).joinToString(" | ")
        assertThat(errors).contains("Documentation-only definition must not contain prompts, timers, metronome or clinical transitions")
        assertThat(errors).contains("Only COMPRESSIONS states may enable the metronome")
    }

    @Test
    fun validatorRejectsBrokenGraphsAndOutOfBoundsPacing() {
        val adult = TrainingProtocols.adult
        val missingTarget = adult.copy(
            states = adult.states.map { if (it.id == adult.initialStateId) it.copy(transitions = listOf(ProtocolTransition(ProtocolAction.START_CPR, "missing", "action_begin_cpr"))) else it },
        )
        assertThat(ProtocolValidator.validate(missingTarget).joinToString()).contains("transition to missing state 'missing'")

        val tooFast = adult.copy(
            states = adult.states.map { if (it.kind == ProtocolStateKind.COMPRESSIONS) it.copy(metronomeBpm = 180) else it },
        )
        assertThat(ProtocolValidator.validate(tooFast).joinToString()).contains("between 100 and 120/min")

        val selfLoop = adult.copy(
            states = adult.states.map { if (it.id == adult.initialStateId) it.copy(autoAfterMs = 100, autoTargetStateId = it.id) else it },
        )
        assertThat(ProtocolValidator.validate(selfLoop).joinToString()).contains("loops directly to itself")

        val unreachable = adult.copy(states = adult.states + ProtocolState(id = "orphan", kind = ProtocolStateKind.POST_ROSC, promptKey = "cue_cpr_paused"))
        assertThat(ProtocolValidator.validate(unreachable).joinToString()).contains("Unreachable states: orphan")
    }

    private fun approvedCandidate(): ProtocolDefinition = TrainingProtocols.adult.copy(
        id = "test-only-approved-adult",
        version = "test-1",
        intendedUse = ProtocolIntendedUse.REAL_GUIDANCE_CANDIDATE,
        review = ClinicalReview(
            status = ReviewStatus.APPROVED,
            reviewedBy = "Synthetic Test Reviewer (not a real clinician)",
            reviewedAt = "2026-12-26",
            approvalReference = "UNIT-TEST-ONLY-APPROVAL",
            notes = "Test fixture only. This is not evidence of clinical review.",
        ),
    )

    private fun approval(definition: ProtocolDefinition, digest: String): ClinicalApproval = ClinicalApproval(
        protocolId = definition.id,
        protocolVersion = definition.version,
        contentDigest = digest,
        approvedBy = definition.review.reviewedBy.orEmpty(),
        approvedOn = definition.review.reviewedAt.orEmpty(),
        approvalReference = definition.review.approvalReference.orEmpty(),
        scope = "UNIT TEST FIXTURE ONLY",
    )
}

