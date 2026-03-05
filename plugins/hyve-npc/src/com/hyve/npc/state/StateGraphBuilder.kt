package com.hyve.npc.state

import androidx.compose.ui.geometry.Offset
import com.hyve.npc.model.*

/**
 * Builds a StateGraph from an NpcRole by scanning the instruction tree for
 * state transitions (instructions with State sensor + State action pairs).
 */
object StateGraphBuilder {

    fun build(
        role: NpcRole,
        discovery: StateDiscoveryResult,
        issues: List<ValidationIssue>,
        savedPositions: Map<String, Offset>
    ): StateGraph {
        if (discovery.states.isEmpty()) return StateGraph.EMPTY

        val edges = mutableListOf<StateGraphEdge>()

        // Extract edges from main instructions
        role.instructions.forEachIndexed { i, inst ->
            val path = InstructionPath(InstructionRoot.MAIN, listOf(i))
            collectEdges(inst, path, edges)
        }
        // Extract from interaction instruction
        role.interactionInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.INTERACTION, emptyList())
            collectEdges(inst, path, edges)
        }
        // Extract from death instruction
        role.deathInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.DEATH, emptyList())
            collectEdges(inst, path, edges)
        }

        // Build nodes
        val nodes = discovery.states.map { state ->
            val parentGroup = if (state.name.contains('.')) state.name.substringBefore('.') else null
            StateGraphNode(
                name = state.name,
                parentGroup = parentGroup,
                isStartState = state.isStartState,
                isBusyState = state.isBusyState,
                hasGetter = state.hasGetter,
                hasSetter = state.hasSetter,
                position = savedPositions[state.name] ?: Offset.Zero,
                issues = issues.filter { it.stateName == state.name }
            )
        }

        // Build groups (sub-states clustered under parent)
        val groups = nodes
            .filter { it.parentGroup != null }
            .groupBy { it.parentGroup!! }

        return StateGraph(nodes = nodes, edges = edges, groups = groups)
    }

    private fun collectEdges(
        inst: Instruction,
        path: InstructionPath,
        edges: MutableList<StateGraphEdge>
    ) {
        val sensorStates = extractSensorStates(inst.sensor)
        val actionStates = extractActionStates(inst.actions)

        if (sensorStates.isNotEmpty() && actionStates.isNotEmpty()) {
            val label = formatSensorLabel(inst.sensor)
            for (from in sensorStates) {
                for (to in actionStates) {
                    edges.add(StateGraphEdge(
                        fromState = from,
                        toState = to,
                        label = label,
                        sourcePath = path,
                        isInternal = sameGroup(from, to)
                    ))
                }
            }
        }

        // Recurse into nested instructions
        inst.instructions.forEachIndexed { i, child ->
            collectEdges(child, path.child(i), edges)
        }
    }

    private fun extractSensorStates(sensor: Sensor?): List<String> = when (sensor) {
        is Sensor.State -> listOf(sensor.state)
        is Sensor.And -> sensor.sensors.flatMap { extractSensorStates(it) }
        is Sensor.Or -> sensor.sensors.flatMap { extractSensorStates(it) }
        is Sensor.Not -> extractSensorStates(sensor.sensor)
        else -> emptyList()
    }

    private fun extractActionStates(actions: List<Action>): List<String> =
        actions.mapNotNull { action ->
            when (action) {
                is Action.State -> action.state
                is Action.ParentState -> action.state
                else -> null
            }
        }

    private fun formatSensorLabel(sensor: Sensor?): String = when (sensor) {
        is Sensor.State -> "State \"${sensor.state}\""
        is Sensor.And -> "And (${sensor.sensors.size})"
        is Sensor.Or -> "Or (${sensor.sensors.size})"
        is Sensor.Not -> "Not"
        is Sensor.Generic -> sensor.type
        is Sensor.Reference -> "Ref: ${sensor.reference}"
        null -> ""
    }

    private fun sameGroup(a: String, b: String): Boolean {
        val groupA = if (a.contains('.')) a.substringBefore('.') else null
        val groupB = if (b.contains('.')) b.substringBefore('.') else null
        return groupA != null && groupA == groupB
    }
}
