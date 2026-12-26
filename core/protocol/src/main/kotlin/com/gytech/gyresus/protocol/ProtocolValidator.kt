package com.gytech.gyresus.protocol

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

object ProtocolValidator {
    private val digestJson = Json {
        encodeDefaults = true
        explicitNulls = true
        classDiscriminator = "type"
    }

    /**
     * Digest binds an approval to the exact clinical prompt/transition content. Review metadata is
     * excluded so that adding a sign-off does not change the content digest.
     */
    fun contentDigest(definition: ProtocolDefinition): String {
        val contentOnly = definition.copy(
            review = ClinicalReview(status = ReviewStatus.UNREVIEWED_DRAFT, notes = ""),
        )
        val canonical = digestJson.encodeToString(contentOnly)
        return MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun validate(definition: ProtocolDefinition): List<String> {
        val errors = mutableListOf<String>()
        fun blank(value: String?) = value.isNullOrBlank()

        if (blank(definition.id)) errors += "Protocol id is blank"
        if (blank(definition.version)) errors += "Protocol version is blank"
        if (blank(definition.titleKey)) errors += "Title key is blank"
        if (blank(definition.summaryKey)) errors += "Summary key is blank"
        if (blank(definition.changeLog)) errors += "Change log is blank"
        if (blank(definition.review.notes)) errors += "Review notes must state the governance status"

        when (definition.intendedUse) {
            ProtocolIntendedUse.REAL_GUIDANCE_CANDIDATE -> {
                if (definition.category == null) errors += "Real candidate must name a patient category"
                if (blank(definition.guidelineId) || blank(definition.guidelineName) ||
                    blank(definition.guidelineVersion) || blank(definition.guidelinePublishedOn) ||
                    blank(definition.guidelineUrl)
                ) errors += "Real candidate must carry guideline identity and source URL"
                if (definition.sourceIds.isEmpty()) errors += "Real candidate must map to at least one guideline source"
                if (definition.review.status == ReviewStatus.NOT_APPLICABLE) {
                    errors += "Real candidate cannot have NOT_APPLICABLE review status"
                }
            }
            ProtocolIntendedUse.TRAINING_ONLY -> {
                if (definition.category == null) errors += "Training protocol must name a patient category"
                if (definition.review.status == ReviewStatus.APPROVED) {
                    errors += "Training-only protocol may not carry an APPROVED real-use review"
                }
                if (definition.sourceIds.isEmpty()) errors += "Training protocol must map to at least one source"
            }
            ProtocolIntendedUse.DOCUMENTATION_ONLY -> {
                if (definition.review.status == ReviewStatus.APPROVED) {
                    errors += "Documentation-only recorder is not a clinical protocol and cannot be APPROVED as guidance"
                }
            }
        }

        val states = definition.states
        if (states.isEmpty()) {
            errors += "Protocol has no states"
            return errors
        }
        val ids = states.map { it.id }
        if (ids.distinct().size != ids.size) errors += "Protocol state ids must be unique"
        val byId = states.associateBy { it.id }
        if (definition.initialStateId !in byId) errors += "Initial state does not exist"

        var terminalCount = 0
        for (state in states) {
            if (blank(state.id)) errors += "State id is blank"
            if (blank(state.promptKey)) errors += "State '${state.id}' has no prompt key"
            val transitions = state.transitions
            if (transitions.map { it.action }.distinct().size != transitions.size) {
                errors += "State '${state.id}' defines an action more than once"
            }
            for (transition in transitions) {
                if (transition.targetStateId !in byId) {
                    errors += "State '${state.id}' has a transition to missing state '${transition.targetStateId}'"
                }
                if (blank(transition.labelKey)) errors += "State '${state.id}' has an action without a label key"
            }
            if (state.autoAfterMs != null) {
                if (state.autoAfterMs <= 0) errors += "State '${state.id}' has a non-positive automatic duration"
                val target = state.autoTargetStateId
                if (target == null || target !in byId) {
                    errors += "State '${state.id}' has a timed transition without a valid target"
                } else if (target == state.id) {
                    errors += "State '${state.id}' loops directly to itself on a timer"
                }
            } else {
                if (state.autoTargetStateId != null) {
                    errors += "State '${state.id}' has an automatic target without a duration"
                }
                terminalCount++
            }

            if (state.kind == ProtocolStateKind.COMPRESSIONS) {
                val bpm = state.metronomeBpm
                if (bpm == null || bpm !in 100..120) {
                    errors += "Compression state '${state.id}' must use a reviewed pacing rate between 100 and 120/min"
                }
                val count = state.compressionsInRound
                if (count == null || count !in 1..100) {
                    errors += "Compression state '${state.id}' must define 1..100 compressions per round"
                }
            } else if (state.metronomeBpm != null) {
                errors += "Only COMPRESSIONS states may enable the metronome (state '${state.id}')"
            }
            if (state.kind != ProtocolStateKind.COMPRESSIONS && state.compressionsInRound != null) {
                errors += "Only COMPRESSIONS states may define compressionsInRound (state '${state.id}')"
            }
        }
        if (terminalCount == 0) errors += "Protocol requires at least one state that waits for a human decision"

        if (definition.category == PatientCategory.NEWBORN_AT_DELIVERY) {
            if (states.any { it.kind == ProtocolStateKind.COMPRESSIONS || it.kind == ProtocolStateKind.VENTILATION || it.metronomeBpm != null }) {
                errors += "Newborn-at-delivery pathway must stay separate from infant CPR compression/ventilation states"
            }
        }
        if (definition.intendedUse == ProtocolIntendedUse.DOCUMENTATION_ONLY) {
            if (states.any { it.metronomeBpm != null || it.autoAfterMs != null || it.transitions.isNotEmpty() }) {
                errors += "Documentation-only definition must not contain prompts, timers, metronome or clinical transitions"
            }
        }

        // Reachability across automatic and human-triggered transitions.
        val initial = byId[definition.initialStateId]
        if (initial != null) {
            val reachable = mutableSetOf<String>()
            val queue = ArrayDeque<String>()
            queue += initial.id
            while (queue.isNotEmpty()) {
                val current = queue.removeFirst()
                if (!reachable.add(current)) continue
                val state = byId[current] ?: continue
                state.autoTargetStateId?.let { queue += it }
                state.transitions.forEach { queue += it.targetStateId }
            }
            val unreachable = ids.filterNot { it in reachable }
            if (unreachable.isNotEmpty()) errors += "Unreachable states: ${unreachable.joinToString()}"
        }

        // A timed cycle must contain at least one human-triggered or timed stop condition; direct
        // self-loops were rejected above. This bounded simulation catches longer automatic loops
        // that can never reach a waiting state.
        if (errors.isEmpty()) {
            val initialWalk = byId[definition.initialStateId]
            if (initialWalk != null && initialWalk.autoAfterMs != null) {
                var current: ProtocolState? = initialWalk
                val seen = mutableSetOf<String>()
                while (current?.autoAfterMs != null && current.transitions.isEmpty()) {
                    if (!seen.add(current.id)) break
                    current = current.autoTargetStateId?.let(byId::get)
                }
                if (current != null && current.autoAfterMs != null && current.transitions.isEmpty() && current.id in seen) {
                    errors += "Timed loop from initial state has no human decision point"
                }
            }
        }
        return errors
    }

    fun isApprovedForRealUse(
        definition: ProtocolDefinition,
        approvals: List<ClinicalApproval>,
    ): Boolean {
        if (validate(definition).isNotEmpty()) return false
        if (definition.intendedUse != ProtocolIntendedUse.REAL_GUIDANCE_CANDIDATE) return false
        val review = definition.review
        if (review.status != ReviewStatus.APPROVED) return false
        if (review.reviewedBy.isNullOrBlank() || review.reviewedAt.isNullOrBlank() || review.approvalReference.isNullOrBlank()) {
            return false
        }
        val digest = contentDigest(definition)
        return approvals.any { approval ->
            approval.protocolId == definition.id &&
                approval.protocolVersion == definition.version &&
                approval.contentDigest == digest &&
                approval.approvedBy == review.reviewedBy &&
                approval.approvalReference == review.approvalReference &&
                approval.approvedOn == review.reviewedAt &&
                approval.scope.isNotBlank() &&
                approval.approvedBy.isNotBlank() &&
                approval.signoffGuard()
        }
    }

    // Explicit helper keeps malformed blank-only sign-offs from passing.
    private fun ClinicalApproval.signoffGuard(): Boolean = approvalReference.length >= 3 && approvedOn.isNotBlank()
}
