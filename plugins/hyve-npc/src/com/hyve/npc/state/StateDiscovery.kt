package com.hyve.npc.state

import com.hyve.npc.model.*

/** A single discovered implicit state in the NPC role. */
data class DiscoveredState(
    val name: String,
    val hasGetter: Boolean,
    val hasSetter: Boolean,
    val isStartState: Boolean,
    val isBusyState: Boolean
)

/** Result of scanning an NpcRole for implicit states. */
data class StateDiscoveryResult(
    val states: List<DiscoveredState>
)

/**
 * Scans an NpcRole's instruction tree to discover implicit states.
 *
 * States are implicit in Hytale NPC files — they emerge from:
 * - State sensors (getters): instructions conditioned on a state name
 * - State/ParentState actions (setters): instructions that transition to a state
 * - StateTransition entries
 * - StartState and BusyStates declarations
 */
object StateDiscovery {

    fun discover(role: NpcRole): StateDiscoveryResult {
        val getters = mutableSetOf<String>()
        val setters = mutableSetOf<String>()

        // Scan instructions
        for (inst in role.instructions) collectFromInstruction(inst, getters, setters)
        role.interactionInstruction?.let { collectFromInstruction(it, getters, setters) }
        role.deathInstruction?.let { collectFromInstruction(it, getters, setters) }

        // Scan state transitions
        for (transition in role.stateTransitions) {
            for (entry in transition.states) {
                getters.add(entry.from)
                setters.add(entry.to)
            }
            for (action in transition.actions) collectFromAction(action, setters)
        }

        // Gather start state
        val startStateName = when (val ss = role.startState) {
            is ComputeValue.Literal -> ss.value
            else -> null
        }

        // Build combined state set
        val allNames = (getters + setters).toMutableSet()
        startStateName?.let { allNames.add(it) }
        role.busyStates.forEach { allNames.add(it) }

        val states = allNames.sorted().map { name ->
            DiscoveredState(
                name = name,
                hasGetter = name in getters,
                hasSetter = name in setters,
                isStartState = name == startStateName,
                isBusyState = name in role.busyStates
            )
        }

        return StateDiscoveryResult(states)
    }

    private fun collectFromInstruction(inst: Instruction, getters: MutableSet<String>, setters: MutableSet<String>) {
        inst.sensor?.let { collectFromSensor(it, getters) }
        for (action in inst.actions) collectFromAction(action, setters)
        for (sub in inst.instructions) collectFromInstruction(sub, getters, setters)
    }

    private fun collectFromSensor(sensor: Sensor, getters: MutableSet<String>) {
        when (sensor) {
            is Sensor.State -> getters.add(sensor.state)
            is Sensor.And -> sensor.sensors.forEach { collectFromSensor(it, getters) }
            is Sensor.Or -> sensor.sensors.forEach { collectFromSensor(it, getters) }
            is Sensor.Not -> collectFromSensor(sensor.sensor, getters)
            else -> {}
        }
    }

    private fun collectFromAction(action: Action, setters: MutableSet<String>) {
        when (action) {
            is Action.State -> setters.add(action.state)
            is Action.ParentState -> setters.add(action.state)
            else -> {}
        }
    }
}
