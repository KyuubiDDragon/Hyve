package com.hyve.npc.state

import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.NpcRole

/**
 * Centralized validation engine aggregating schema, structural, and compute
 * expression validation. Maintains a path-keyed issue map for incremental
 * re-validation.
 */
class ValidationEngine(private val typeRegistry: TypeRegistry) {

    private val issueMap = mutableMapOf<InstructionPath?, MutableList<ValidationIssue>>()

    /** Run full validation on an entire role. Clears all previous issues. */
    fun validateFull(role: NpcRole): List<ValidationIssue> {
        issueMap.clear()

        val availableParams = role.parameters.keys

        // Schema validation
        val schemaIssues = SchemaValidator.validateAll(role, typeRegistry)
        addIssues(schemaIssues)

        // Structural validation (state machine + instruction completeness)
        val structuralIssues = StructuralValidator.validate(role)
        addIssues(structuralIssues)

        // Compute expression validation
        val computeIssues = ComputeExpressionValidator.validateAll(role, availableParams)
        addIssues(computeIssues)

        return allIssues()
    }

    /**
     * Incremental validation after an edit at [changedPath].
     *
     * Removes issues for the changed subtree, re-validates that subtree's
     * schema + compute checks, and re-runs full structural validation
     * (state machine checks are global).
     */
    fun validateIncremental(role: NpcRole, changedPath: InstructionPath): List<ValidationIssue> {
        val availableParams = role.parameters.keys

        // Remove issues for the changed path and all descendants
        val keysToRemove = issueMap.keys.filter { key ->
            key != null && isDescendantOrSelf(key, changedPath)
        }
        for (key in keysToRemove) {
            issueMap.remove(key)
        }

        // Re-validate changed subtree (schema + compute)
        val changedInst = NpcTreeOps.get(role, changedPath)
        if (changedInst != null) {
            val schemaIssues = SchemaValidator.validate(changedInst, changedPath, typeRegistry)
            addIssues(schemaIssues)
            val computeIssues = ComputeExpressionValidator.validate(changedInst, changedPath, availableParams)
            addIssues(computeIssues)
        }

        // Re-run full structural validation (state checks are global)
        issueMap.entries.removeIf { (_, issues) ->
            issues.removeIf { it.category == IssueCategory.STRUCTURAL }
            issues.isEmpty()
        }
        val structuralIssues = StructuralValidator.validate(role)
        addIssues(structuralIssues)

        return allIssues()
    }

    /** All current issues, sorted by severity then path. */
    fun allIssues(): List<ValidationIssue> {
        return issueMap.values.flatten().sortedWith(
            compareBy<ValidationIssue> { it.severity }
                .thenBy { it.path?.root?.ordinal ?: Int.MAX_VALUE }
                .thenBy { it.path?.indices?.firstOrNull() ?: Int.MAX_VALUE }
        )
    }

    /** Issues at a specific instruction path. */
    fun issuesForPath(path: InstructionPath): List<ValidationIssue> {
        return issueMap[path] ?: emptyList()
    }

    /** Issues related to a specific state name. */
    fun issuesForState(stateName: String): List<ValidationIssue> {
        return issueMap.values.flatten().filter { it.stateName == stateName }
    }

    fun errorCount(): Int = issueMap.values.flatten().count { it.severity == IssueSeverity.ERROR }

    fun warningCount(): Int = issueMap.values.flatten().count { it.severity == IssueSeverity.WARNING }

    private fun addIssues(issues: List<ValidationIssue>) {
        for (issue in issues) {
            issueMap.getOrPut(issue.path) { mutableListOf() }.add(issue)
        }
    }

    private fun isDescendantOrSelf(candidate: InstructionPath, ancestor: InstructionPath): Boolean {
        if (candidate.root != ancestor.root) return false
        if (candidate.indices.size < ancestor.indices.size) return false
        return candidate.indices.subList(0, ancestor.indices.size) == ancestor.indices
    }
}
