package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class CompositeCommandTest {

    private val role = NpcRole(
        type = RoleType.ABSTRACT,
        startState = ComputeValue.Literal("Idle"),
        instructions = listOf(
            Instruction(name = "inst0"),
            Instruction(name = "inst1"),
            Instruction(name = "inst2")
        )
    )

    @Test
    fun `composite executes all commands in order`() {
        val cmd = CompositeCommand(
            description = "Move and rename",
            commands = listOf(
                RemoveInstructionCommand(
                    InstructionPath(InstructionRoot.MAIN, listOf(0)),
                    role.instructions[0]
                ),
                SetRoleFieldCommand("startState", role.startState,
                    ComputeValue.Literal("Combat")) { r, v -> r.copy(startState = v) }
            )
        )

        val result = cmd.execute(role)!!
        assertEquals(2, result.instructions.size)
        assertEquals(ComputeValue.Literal("Combat"), result.startState)
    }

    @Test
    fun `composite undo reverses all commands`() {
        val cmd = CompositeCommand(
            description = "Move and rename",
            commands = listOf(
                RemoveInstructionCommand(
                    InstructionPath(InstructionRoot.MAIN, listOf(0)),
                    role.instructions[0]
                ),
                SetRoleFieldCommand("startState", role.startState,
                    ComputeValue.Literal("Combat")) { r, v -> r.copy(startState = v) }
            )
        )

        val executed = cmd.execute(role)!!
        val undone = cmd.undo(executed)!!
        assertEquals(3, undone.instructions.size)
        assertEquals(ComputeValue.Literal("Idle"), undone.startState)
    }

    @Test
    fun `empty composite returns state unchanged`() {
        val cmd = CompositeCommand("no-op", emptyList())
        val result = cmd.execute(role)
        assertEquals(role, result)
    }

    @Test
    fun `composite does not support merge`() {
        val cmd1 = CompositeCommand("a", emptyList())
        val cmd2 = CompositeCommand("b", emptyList())
        assertFalse(cmd1.canMergeWith(cmd2))
    }
}
