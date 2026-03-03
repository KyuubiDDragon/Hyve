package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class NpcEditCommandTest {

    private val role = NpcRole(
        type = RoleType.ABSTRACT,
        instructions = listOf(
            Instruction(name = "inst0", sensor = Sensor.State(state = "Idle")),
            Instruction(name = "inst1")
        )
    )

    @Test
    fun `replace instruction execute and undo`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val oldInst = role.instructions[0]
        val newInst = oldInst.copy(sensor = Sensor.State(state = "Combat"))
        val cmd = ReplaceInstructionCommand(path, oldInst, newInst, "Change sensor to Combat")

        val result = cmd.execute(role)!!
        assertEquals("Combat", (result.instructions[0].sensor as Sensor.State).state)

        val undone = cmd.undo(result)!!
        assertEquals("Idle", (undone.instructions[0].sensor as Sensor.State).state)
    }

    @Test
    fun `replace instruction merge coalesces consecutive edits`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val original = role.instructions[0]
        val edit1 = original.copy(name = "edit1")
        val edit2 = original.copy(name = "edit2")

        val cmd1 = ReplaceInstructionCommand(path, original, edit1, "Edit 1")
        val cmd2 = ReplaceInstructionCommand(path, edit1, edit2, "Edit 2")

        assertTrue(cmd1.canMergeWith(cmd2))
        val merged = cmd1.mergeWith(cmd2)!!
        assertNotNull(merged)

        // Merged command goes from original -> edit2
        val result = merged.execute(role)!!
        assertEquals("edit2", result.instructions[0].name)
        val undone = merged.undo(result)!!
        assertEquals("inst0", undone.instructions[0].name)
    }

    @Test
    fun `replace instruction no merge on different paths`() {
        val cmd1 = ReplaceInstructionCommand(
            InstructionPath(InstructionRoot.MAIN, listOf(0)),
            role.instructions[0], role.instructions[0].copy(name = "a"), "A"
        )
        val cmd2 = ReplaceInstructionCommand(
            InstructionPath(InstructionRoot.MAIN, listOf(1)),
            role.instructions[1], role.instructions[1].copy(name = "b"), "B"
        )
        assertFalse(cmd1.canMergeWith(cmd2))
    }

    @Test
    fun `set role field command execute and undo`() {
        val cmd = SetRoleFieldCommand(
            fieldName = "startState",
            oldValue = role.startState,
            newValue = ComputeValue.Literal("Combat"),
            setter = { r, v -> r.copy(startState = v) }
        )
        val result = cmd.execute(role)!!
        assertEquals(ComputeValue.Literal("Combat"), result.startState)
        val undone = cmd.undo(result)!!
        assertNull(undone.startState)
    }
}
