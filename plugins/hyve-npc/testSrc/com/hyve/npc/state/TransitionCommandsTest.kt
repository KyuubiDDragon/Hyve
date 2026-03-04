package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class TransitionCommandsTest {

    private fun baseRole() = NpcRole(
        type = RoleType.ABSTRACT,
        stateTransitions = listOf(
            StateTransition(
                states = listOf(StateTransitionEntry("Idle", "Combat")),
                actions = listOf(Action.State(state = "Combat"))
            )
        )
    )

    @Test
    fun `add transition appends to list`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val transition = StateTransition(
            states = listOf(StateTransitionEntry("Idle", "Combat"))
        )
        val cmd = AddTransitionCommand(transition)
        val result = cmd.execute(role)!!
        assertEquals(1, result.stateTransitions.size)
        assertEquals("Idle", result.stateTransitions[0].states[0].from)
    }

    @Test
    fun `add transition undo removes appended`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val transition = StateTransition(
            states = listOf(StateTransitionEntry("Idle", "Combat"))
        )
        val cmd = AddTransitionCommand(transition)
        val added = cmd.execute(role)!!
        val undone = cmd.undo(added)!!
        assertTrue(undone.stateTransitions.isEmpty())
    }

    @Test
    fun `remove transition by index`() {
        val role = baseRole()
        val removed = role.stateTransitions[0]
        val cmd = RemoveTransitionCommand(0, removed)
        val result = cmd.execute(role)!!
        assertTrue(result.stateTransitions.isEmpty())
    }

    @Test
    fun `remove transition undo restores at index`() {
        val role = baseRole()
        val removed = role.stateTransitions[0]
        val cmd = RemoveTransitionCommand(0, removed)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals(1, undone.stateTransitions.size)
        assertEquals("Idle", undone.stateTransitions[0].states[0].from)
    }

    @Test
    fun `update transition replaces at index`() {
        val role = baseRole()
        val oldTransition = role.stateTransitions[0]
        val newTransition = oldTransition.copy(
            states = listOf(StateTransitionEntry("Sleep", "Idle"))
        )
        val cmd = UpdateTransitionCommand(0, oldTransition, newTransition)
        val result = cmd.execute(role)!!
        assertEquals("Sleep", result.stateTransitions[0].states[0].from)
    }

    @Test
    fun `update transition undo restores original`() {
        val role = baseRole()
        val oldTransition = role.stateTransitions[0]
        val newTransition = oldTransition.copy(
            states = listOf(StateTransitionEntry("Sleep", "Idle"))
        )
        val cmd = UpdateTransitionCommand(0, oldTransition, newTransition)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals("Idle", undone.stateTransitions[0].states[0].from)
    }
}
