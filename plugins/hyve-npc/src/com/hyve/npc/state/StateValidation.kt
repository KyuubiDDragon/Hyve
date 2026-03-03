package com.hyve.npc.state

import com.hyve.npc.model.ComputeValue
import com.hyve.npc.model.NpcRole

/** A state-related validation issue. */
sealed class StateIssue {
    /** A state has a getter (sensor) but no setter (action) and is not the start state. */
    data class OrphanGetter(val stateName: String) : StateIssue()

    /** A state has a setter (action) but no getter (sensor). */
    data class UnreachableSetter(val stateName: String) : StateIssue()

    /** The declared StartState is not found in any State sensor. */
    data class UndefinedStartState(val stateName: String) : StateIssue()

    /** A BusyState name is not found in any State sensor or action. */
    data class UndefinedBusyState(val stateName: String) : StateIssue()
}

/**
 * Validates the implicit state machine discovered from an NpcRole.
 * Checks for orphan getters, unreachable setters, and undefined start/busy states.
 */
object StateValidation {

    fun validate(role: NpcRole): List<StateIssue> {
        val result = StateDiscovery.discover(role)
        val issues = mutableListOf<StateIssue>()

        val startStateName = when (val ss = role.startState) {
            is ComputeValue.Literal -> ss.value
            else -> null
        }

        for (state in result.states) {
            // Orphan getter: has getter, no setter, not the start state
            if (state.hasGetter && !state.hasSetter && state.name != startStateName) {
                issues.add(StateIssue.OrphanGetter(state.name))
            }
            // Unreachable setter: has setter, no getter
            if (state.hasSetter && !state.hasGetter) {
                issues.add(StateIssue.UnreachableSetter(state.name))
            }
        }

        // Undefined start state
        if (startStateName != null) {
            val startState = result.states.firstOrNull { it.name == startStateName }
            if (startState == null || !startState.hasGetter) {
                issues.add(StateIssue.UndefinedStartState(startStateName))
            }
        }

        // Undefined busy states
        val knownStates = result.states.map { it.name }.toSet()
        for (busyState in role.busyStates) {
            if (busyState !in knownStates ||
                result.states.first { it.name == busyState }.let { !it.hasGetter && !it.hasSetter }) {
                issues.add(StateIssue.UndefinedBusyState(busyState))
            }
        }

        return issues
    }
}
