package com.hyve.npc.state

import com.hyve.npc.model.*

/**
 * Validates the structural integrity of an NPC role's instruction tree.
 *
 * Checks state machine connectivity (orphan getters, unreachable setters,
 * undefined start/busy states) and instruction completeness (empty instructions).
 * Subsumes the original StateValidation logic.
 */
object StructuralValidator {

    fun validate(role: NpcRole): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        validateStateMachine(role, issues)
        validateInstructionCompleteness(role, issues)
        return issues
    }

    private fun validateStateMachine(role: NpcRole, issues: MutableList<ValidationIssue>) {
        val result = StateDiscovery.discover(role)
        val startStateName = when (val ss = role.startState) {
            is ComputeValue.Literal -> ss.value
            else -> null
        }

        for (state in result.states) {
            if (state.hasGetter && !state.hasSetter && state.name != startStateName) {
                issues.add(ValidationIssue(
                    id = "structural:orphan-getter:${state.name}",
                    severity = IssueSeverity.WARNING,
                    category = IssueCategory.STRUCTURAL,
                    message = "State \"${state.name}\" has sensor but no setter",
                    path = null,
                    stateName = state.name
                ))
            }
            if (state.hasSetter && !state.hasGetter) {
                issues.add(ValidationIssue(
                    id = "structural:unreachable-setter:${state.name}",
                    severity = IssueSeverity.WARNING,
                    category = IssueCategory.STRUCTURAL,
                    message = "State \"${state.name}\" has setter but no sensor",
                    path = null,
                    stateName = state.name
                ))
            }
        }

        if (startStateName != null) {
            val startState = result.states.firstOrNull { it.name == startStateName }
            if (startState == null || !startState.hasGetter) {
                issues.add(ValidationIssue(
                    id = "structural:undefined-start-state:$startStateName",
                    severity = IssueSeverity.ERROR,
                    category = IssueCategory.STRUCTURAL,
                    message = "Start state \"$startStateName\" not found in any State sensor",
                    path = null,
                    stateName = startStateName
                ))
            }
        }

        val knownStates = result.states.map { it.name }.toSet()
        for (busyState in role.busyStates) {
            if (busyState !in knownStates ||
                result.states.first { it.name == busyState }.let { !it.hasGetter && !it.hasSetter }) {
                issues.add(ValidationIssue(
                    id = "structural:undefined-busy-state:$busyState",
                    severity = IssueSeverity.ERROR,
                    category = IssueCategory.STRUCTURAL,
                    message = "Busy state \"$busyState\" not found in discovered states",
                    path = null,
                    stateName = busyState
                ))
            }
        }
    }

    private fun validateInstructionCompleteness(role: NpcRole, issues: MutableList<ValidationIssue>) {
        role.instructions.forEachIndexed { i, inst ->
            checkEmpty(inst, InstructionPath(InstructionRoot.MAIN, listOf(i)), issues)
        }
        role.interactionInstruction?.let {
            checkEmpty(it, InstructionPath(InstructionRoot.INTERACTION, emptyList()), issues)
        }
        role.deathInstruction?.let {
            checkEmpty(it, InstructionPath(InstructionRoot.DEATH, emptyList()), issues)
        }
    }

    private fun checkEmpty(inst: Instruction, path: InstructionPath, issues: MutableList<ValidationIssue>) {
        val hasContent = inst.sensor != null ||
            inst.actions.isNotEmpty() ||
            inst.reference != null ||
            inst.instructions.isNotEmpty() ||
            inst.bodyMotion != null ||
            inst.headMotion != null
        if (!hasContent) {
            issues.add(ValidationIssue(
                id = "structural:empty-instruction:$path",
                severity = IssueSeverity.WARNING,
                category = IssueCategory.STRUCTURAL,
                message = "Instruction is empty — has no sensor, actions, reference, or children",
                path = path
            ))
        }
        inst.instructions.forEachIndexed { i, child ->
            checkEmpty(child, path.child(i), issues)
        }
    }
}
