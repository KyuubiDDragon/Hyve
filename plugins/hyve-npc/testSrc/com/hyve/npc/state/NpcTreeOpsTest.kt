package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class NpcTreeOpsTest {

    private val leaf0 = Instruction(name = "leaf0")
    private val leaf1 = Instruction(name = "leaf1")
    private val nested = Instruction(name = "parent", instructions = listOf(leaf0, leaf1))
    private val role = NpcRole(
        type = RoleType.ABSTRACT,
        instructions = listOf(
            Instruction(name = "first"),
            nested,
            Instruction(name = "third")
        ),
        interactionInstruction = Instruction(
            name = "interact",
            instructions = listOf(Instruction(name = "interact-child"))
        )
    )

    // --- get ---

    @Test
    fun `get instruction at main root`() {
        val inst = NpcTreeOps.get(role, InstructionPath(InstructionRoot.MAIN, listOf(1)))
        assertNotNull(inst)
        assertEquals("parent", inst!!.name)
    }

    @Test
    fun `get nested instruction`() {
        val inst = NpcTreeOps.get(role, InstructionPath(InstructionRoot.MAIN, listOf(1, 0)))
        assertNotNull(inst)
        assertEquals("leaf0", inst!!.name)
    }

    @Test
    fun `get interaction root`() {
        val inst = NpcTreeOps.get(role, InstructionPath(InstructionRoot.INTERACTION, emptyList()))
        assertNotNull(inst)
        assertEquals("interact", inst!!.name)
    }

    @Test
    fun `get returns null for invalid index`() {
        assertNull(NpcTreeOps.get(role, InstructionPath(InstructionRoot.MAIN, listOf(99))))
    }

    // --- replace ---

    @Test
    fun `replace instruction at path`() {
        val replacement = Instruction(name = "replaced")
        val newRole = NpcTreeOps.replace(role, InstructionPath(InstructionRoot.MAIN, listOf(1, 0)), replacement)
        assertEquals("replaced", newRole.instructions[1].instructions[0].name)
        // Original unchanged
        assertEquals("leaf0", role.instructions[1].instructions[0].name)
    }

    // --- insertChild ---

    @Test
    fun `insert child into main root list`() {
        val newInst = Instruction(name = "inserted")
        val newRole = NpcTreeOps.insertChild(role, InstructionPath(InstructionRoot.MAIN, emptyList()), 1, newInst)
        assertEquals(4, newRole.instructions.size)
        assertEquals("inserted", newRole.instructions[1].name)
        assertEquals("parent", newRole.instructions[2].name)
    }

    @Test
    fun `insert child into nested list`() {
        val newInst = Instruction(name = "inserted")
        val newRole = NpcTreeOps.insertChild(role, InstructionPath(InstructionRoot.MAIN, listOf(1)), 1, newInst)
        assertEquals(3, newRole.instructions[1].instructions.size)
        assertEquals("inserted", newRole.instructions[1].instructions[1].name)
    }

    // --- remove ---

    @Test
    fun `remove instruction from main list`() {
        val (newRole, removed) = NpcTreeOps.remove(role, InstructionPath(InstructionRoot.MAIN, listOf(1)))
        assertEquals(2, newRole.instructions.size)
        assertEquals("parent", removed.name)
        assertEquals("third", newRole.instructions[1].name)
    }
}
