package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class InstructionCommandTest {

    private val role = NpcRole(
        type = RoleType.ABSTRACT,
        instructions = listOf(
            Instruction(name = "inst0"),
            Instruction(name = "inst1"),
            Instruction(name = "inst2")
        )
    )

    @Test
    fun `insert instruction at index`() {
        val newInst = Instruction(name = "inserted")
        val cmd = InsertInstructionCommand(
            parentPath = InstructionPath(InstructionRoot.MAIN, emptyList()),
            index = 1,
            instruction = newInst
        )

        val result = cmd.execute(role)!!
        assertEquals(4, result.instructions.size)
        assertEquals("inserted", result.instructions[1].name)

        val undone = cmd.undo(result)!!
        assertEquals(3, undone.instructions.size)
        assertEquals("inst1", undone.instructions[1].name)
    }

    @Test
    fun `remove instruction captures and restores`() {
        val cmd = RemoveInstructionCommand(
            path = InstructionPath(InstructionRoot.MAIN, listOf(1)),
            removedInstruction = role.instructions[1]
        )

        val result = cmd.execute(role)!!
        assertEquals(2, result.instructions.size)
        assertEquals("inst2", result.instructions[1].name)

        val undone = cmd.undo(result)!!
        assertEquals(3, undone.instructions.size)
        assertEquals("inst1", undone.instructions[1].name)
    }

    @Test
    fun `move instruction reorders`() {
        val cmd = MoveInstructionCommand(
            fromPath = InstructionPath(InstructionRoot.MAIN, listOf(0)),
            toParentPath = InstructionPath(InstructionRoot.MAIN, emptyList()),
            toIndex = 2,
            movedInstruction = role.instructions[0]
        )

        val result = cmd.execute(role)!!
        assertEquals("inst1", result.instructions[0].name)
        assertEquals("inst0", result.instructions[2].name)

        val undone = cmd.undo(result)!!
        assertEquals("inst0", undone.instructions[0].name)
    }

    @Test
    fun `move instruction adjusts index when moving down in same list`() {
        // Moving index 0 to index 2 in same list: after removal, target shifts to 1
        val cmd = MoveInstructionCommand(
            fromPath = InstructionPath(InstructionRoot.MAIN, listOf(0)),
            toParentPath = InstructionPath(InstructionRoot.MAIN, emptyList()),
            toIndex = 2,
            movedInstruction = role.instructions[0]
        )
        val result = cmd.execute(role)!!
        assertEquals(3, result.instructions.size)
        assertEquals("inst1", result.instructions[0].name)
        assertEquals("inst2", result.instructions[1].name)
        assertEquals("inst0", result.instructions[2].name)
    }

    @Test
    fun `insert into nested instruction list`() {
        val nested = role.copy(
            instructions = listOf(
                Instruction(name = "parent", instructions = listOf(Instruction(name = "child0")))
            )
        )
        val cmd = InsertInstructionCommand(
            parentPath = InstructionPath(InstructionRoot.MAIN, listOf(0)),
            index = 0,
            instruction = Instruction(name = "newChild")
        )

        val result = cmd.execute(nested)!!
        assertEquals(2, result.instructions[0].instructions.size)
        assertEquals("newChild", result.instructions[0].instructions[0].name)
    }
}
