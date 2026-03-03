package com.hyve.npc.state

import com.hyve.common.undo.UndoManager
import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class NpcEditorStateTest {

    private fun makeRole() = NpcRole(
        type = RoleType.ABSTRACT,
        startState = ComputeValue.Literal("Idle"),
        instructions = listOf(
            Instruction(name = "inst0", sensor = Sensor.State(state = "Idle")),
            Instruction(name = "inst1", actions = listOf(Action.State(state = "Idle")))
        )
    )

    @Test
    fun `setRole initializes state and clears undo`() {
        val state = NpcEditorState()
        state.setRole(makeRole())

        assertNotNull(state.role.value)
        assertEquals("Idle", (state.role.value!!.startState as ComputeValue.Literal).value)
        assertFalse(state.isDirty.value)
        assertFalse(state.canUndo.value)
    }

    @Test
    fun `executeCommand updates role and enables undo`() {
        val state = NpcEditorState()
        state.setRole(makeRole())

        state.executeCommand(
            SetRoleFieldCommand("startState", state.role.value!!.startState,
                ComputeValue.Literal("Combat")) { r, v -> r.copy(startState = v) }
        )

        assertEquals(ComputeValue.Literal("Combat"), state.role.value!!.startState)
        assertTrue(state.isDirty.value)
        assertTrue(state.canUndo.value)
    }

    @Test
    fun `undo and redo cycle`() {
        val state = NpcEditorState()
        state.setRole(makeRole())

        state.executeCommand(
            SetRoleFieldCommand("startState", state.role.value!!.startState,
                ComputeValue.Literal("Combat")) { r, v -> r.copy(startState = v) }
        )

        state.undo()
        assertEquals(ComputeValue.Literal("Idle"), state.role.value!!.startState)
        assertTrue(state.canRedo.value)

        state.redo()
        assertEquals(ComputeValue.Literal("Combat"), state.role.value!!.startState)
    }

    @Test
    fun `markSaved clears dirty flag`() {
        val state = NpcEditorState()
        state.setRole(makeRole())

        state.executeCommand(
            SetRoleFieldCommand("startState", state.role.value!!.startState,
                ComputeValue.Literal("Combat")) { r, v -> r.copy(startState = v) }
        )
        assertTrue(state.isDirty.value)

        state.markSaved()
        assertFalse(state.isDirty.value)
    }

    @Test
    fun `selection tracking`() {
        val state = NpcEditorState()
        state.setRole(makeRole())

        assertNull(state.selectedPath.value)

        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        state.selectInstruction(path)
        assertEquals(path, state.selectedPath.value)

        state.selectInstruction(null)
        assertNull(state.selectedPath.value)
    }

    @Test
    fun `state discovery refreshes on role change`() {
        val state = NpcEditorState()
        state.setRole(makeRole())

        val states = state.discoveredStates.value
        assertTrue(states.any { it.name == "Idle" })
    }
}
