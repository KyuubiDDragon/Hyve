package com.hyve.npc.state

import com.hyve.npc.compute.ComputeValidator
import com.hyve.npc.model.*

/**
 * Walks the instruction tree and validates all ComputeValue.Compute fields
 * using the existing ComputeValidator.
 */
object ComputeExpressionValidator {

    /**
     * Validate compute expressions in an instruction and its descendants.
     */
    fun validate(
        instruction: Instruction,
        path: InstructionPath,
        availableParameters: Set<String>
    ): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        validateInstruction(instruction, path, availableParameters, issues)
        return issues
    }

    /**
     * Validate all compute expressions across an entire role.
     */
    fun validateAll(role: NpcRole, availableParameters: Set<String>): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        role.instructions.forEachIndexed { i, inst ->
            validateInstruction(inst, InstructionPath(InstructionRoot.MAIN, listOf(i)), availableParameters, issues)
        }
        role.interactionInstruction?.let {
            validateInstruction(it, InstructionPath(InstructionRoot.INTERACTION, emptyList()), availableParameters, issues)
        }
        role.deathInstruction?.let {
            validateInstruction(it, InstructionPath(InstructionRoot.DEATH, emptyList()), availableParameters, issues)
        }
        return issues
    }

    private fun validateInstruction(
        inst: Instruction,
        path: InstructionPath,
        params: Set<String>,
        issues: MutableList<ValidationIssue>
    ) {
        // Check instruction-level compute fields
        validateComputeValue(inst.enabled, "enabled", path, params, issues)

        // Check sensor enabled field
        inst.sensor?.let { sensor ->
            if (sensor.enabled.isCompute) {
                validateComputeValue(sensor.enabled, "sensor.enabled", path, params, issues)
            }
        }

        // Recurse into nested instructions
        inst.instructions.forEachIndexed { i, child ->
            validateInstruction(child, path.child(i), params, issues)
        }
    }

    private fun validateComputeValue(
        value: ComputeValue<*>,
        fieldName: String,
        path: InstructionPath,
        params: Set<String>,
        issues: MutableList<ValidationIssue>
    ) {
        if (value !is ComputeValue.Compute) return
        val result = ComputeValidator.validate(value.expression, params)
        if (!result.valid) {
            for (error in result.errors) {
                val severity = if (error.startsWith("Unknown identifier"))
                    IssueSeverity.WARNING else IssueSeverity.ERROR
                issues.add(ValidationIssue(
                    id = "compute:${path}:$fieldName:${error.hashCode()}",
                    severity = severity,
                    category = IssueCategory.COMPUTE,
                    message = error,
                    path = path,
                    attributeName = fieldName
                ))
            }
        }
    }
}
