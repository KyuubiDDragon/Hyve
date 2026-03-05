package com.hyve.npc.state

import androidx.compose.ui.geometry.Offset

/**
 * A node in the state flow graph representing a discovered implicit state.
 */
data class StateGraphNode(
    val name: String,
    val parentGroup: String?,
    val isStartState: Boolean,
    val isBusyState: Boolean,
    val hasGetter: Boolean,
    val hasSetter: Boolean,
    val position: Offset,
    val issues: List<ValidationIssue>
)

/**
 * A directed edge representing a state transition.
 * Extracted from instructions that have a State sensor AND a State action.
 */
data class StateGraphEdge(
    val fromState: String,
    val toState: String,
    val label: String,
    val sourcePath: InstructionPath,
    val isInternal: Boolean
)

/**
 * The complete state flow graph, precomputed from an NpcRole.
 * Nodes are positioned, edges carry source instruction paths,
 * groups cluster sub-states under their parent.
 */
data class StateGraph(
    val nodes: List<StateGraphNode>,
    val edges: List<StateGraphEdge>,
    val groups: Map<String, List<StateGraphNode>>
) {
    companion object {
        val EMPTY = StateGraph(emptyList(), emptyList(), emptyMap())
    }

    fun nodeByName(name: String): StateGraphNode? = nodes.firstOrNull { it.name == name }
}
