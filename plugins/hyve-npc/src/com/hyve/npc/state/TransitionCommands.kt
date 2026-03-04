package com.hyve.npc.state

import com.hyve.npc.model.NpcRole
import com.hyve.npc.model.StateTransition

/** Append a state transition to the role. */
data class AddTransitionCommand(
    val transition: StateTransition
) : NpcEditCommand {
    override val description: String get() = "Add transition"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions + transition)
    override fun undo(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.dropLast(1))
}

/** Remove a state transition by index. */
data class RemoveTransitionCommand(
    val index: Int,
    val removedTransition: StateTransition
) : NpcEditCommand {
    override val description: String get() = "Remove transition"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.toMutableList().apply { removeAt(index) })
    override fun undo(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.toMutableList().apply { add(index, removedTransition) })
}

/** Replace a state transition at index. */
data class UpdateTransitionCommand(
    val index: Int,
    val oldTransition: StateTransition,
    val newTransition: StateTransition
) : NpcEditCommand {
    override val description: String get() = "Update transition"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.toMutableList().apply { set(index, newTransition) })
    override fun undo(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.toMutableList().apply { set(index, oldTransition) })
}
