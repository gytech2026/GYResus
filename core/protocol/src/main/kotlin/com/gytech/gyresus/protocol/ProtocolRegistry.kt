package com.gytech.gyresus.protocol

enum class RealGuidanceReason {
    APPROVED_PROTOCOL,
    NO_APPROVED_PROTOCOL_IN_BUILD,
    INVALID_PROTOCOL,
}

data class RealGuidanceDecision(
    val allowed: Boolean,
    val protocol: ProtocolDefinition?,
    val reason: RealGuidanceReason,
)

/**
 * Content registry and release gate. The production registry contains training-only packs and
 * documentation-only mode, and an EMPTY approval list.
 */
class ProtocolRegistry(
    val definitions: List<ProtocolDefinition>,
    val approvals: List<ClinicalApproval> = emptyList(),
    val guidelines: List<GuidelineSource> = TrainingProtocols.sources,
) {
    private val validator = ProtocolValidator

    fun trainingProtocol(category: PatientCategory): ProtocolDefinition? =
        definitions.firstOrNull {
            it.category == category && it.intendedUse == ProtocolIntendedUse.TRAINING_ONLY
        }

    fun documentationProtocol(): ProtocolDefinition? =
        definitions.firstOrNull { it.intendedUse == ProtocolIntendedUse.DOCUMENTATION_ONLY }

    fun definition(id: String, version: String): ProtocolDefinition? =
        definitions.firstOrNull { it.id == id && it.version == version }

    fun registrationErrors(): Map<String, List<String>> =
        definitions.associate { "${it.id}@${it.version}" to validator.validate(it) }
            .filterValues { it.isNotEmpty() }

    fun trainingCandidates(): List<ProtocolDefinition> =
        definitions.filter {
            it.intendedUse == ProtocolIntendedUse.TRAINING_ONLY && validator.validate(it).isEmpty()
        }

    /**
     * Real-world guidance remains locked unless BOTH the protocol carries an APPROVED review and a
     * matching, digest-bound ClinicalApproval exists in this registry.
     */
    fun realGuidanceDecision(category: PatientCategory): RealGuidanceDecision {
        val candidates = definitions.filter {
            it.category == category &&
                it.intendedUse == ProtocolIntendedUse.REAL_GUIDANCE_CANDIDATE
        }
        if (candidates.isEmpty()) {
            return RealGuidanceDecision(false, null, RealGuidanceReason.NO_APPROVED_PROTOCOL_IN_BUILD)
        }
        val approved = candidates.firstOrNull { validator.isApprovedForRealUse(it, approvals) }
        if (approved != null) {
            return RealGuidanceDecision(true, approved, RealGuidanceReason.APPROVED_PROTOCOL)
        }
        val invalid = candidates.any { validator.validate(it).isNotEmpty() }
        return RealGuidanceDecision(
            allowed = false,
            protocol = null,
            reason = if (invalid) RealGuidanceReason.INVALID_PROTOCOL else RealGuidanceReason.NO_APPROVED_PROTOCOL_IN_BUILD,
        )
    }

    fun isUsableForTraining(definition: ProtocolDefinition): Boolean =
        validator.validate(definition).isEmpty() &&
            definition.intendedUse in setOf(ProtocolIntendedUse.TRAINING_ONLY, ProtocolIntendedUse.DOCUMENTATION_ONLY)

    companion object {
        val Production: ProtocolRegistry by lazy {
            ProtocolRegistry(
                definitions = TrainingProtocols.cprAndNewborn + DocumentationProtocol.definition,
                approvals = emptyList(),
            )
        }
    }
}

