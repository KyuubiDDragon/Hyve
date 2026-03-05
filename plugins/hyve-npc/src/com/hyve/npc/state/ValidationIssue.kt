package com.hyve.npc.state

enum class IssueSeverity { ERROR, WARNING }

enum class IssueCategory { SCHEMA, STRUCTURAL, COMPUTE }

/**
 * A single validation issue found in an NPC role file.
 *
 * Issues are keyed by a stable [id] for deduplication. The [path] locates
 * the issue in the instruction tree (null for role-level issues).
 */
data class ValidationIssue(
    val id: String,
    val severity: IssueSeverity,
    val category: IssueCategory,
    val message: String,
    val path: InstructionPath?,
    val attributeName: String? = null,
    val stateName: String? = null
)
