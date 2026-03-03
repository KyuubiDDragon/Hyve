package com.hyve.npc.state

import com.hyve.npc.model.*
import com.hyve.npc.parser.NpcJsonParser
import org.junit.Assert.*
import org.junit.Test

class StateIntegrationTest {

    private val parser = NpcJsonParser()

    private fun loadFixture(name: String): String {
        return javaClass.classLoader.getResource("fixtures/$name")?.readText()
            ?: throw IllegalStateException("Fixture not found: $name")
    }

    @Test
    fun `state discovery on real template fixture`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        val result = StateDiscovery.discover(role)

        // template-abstract.json has StartState = "Idle" and states: Idle, Chase, Converge, etc.
        assertTrue(result.states.any { it.name == "Idle" && it.isStartState })
        assertTrue(result.states.any { it.name == "Chase" && it.hasGetter })
        assertTrue("Should discover multiple states", result.states.size >= 5)
    }

    @Test
    fun `full editing workflow with undo redo`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        val state = NpcEditorState()
        state.setRole(role)

        // Add a new instruction
        val newInst = Instruction(name = "test-instruction", sensor = Sensor.State(state = "TestState"))
        state.executeCommand(
            InsertInstructionCommand(
                parentPath = InstructionPath(InstructionRoot.MAIN, emptyList()),
                index = 0,
                instruction = newInst
            )
        )

        assertEquals("test-instruction", state.role.value!!.instructions[0].name)
        assertTrue(state.isDirty.value)

        // State discovery should pick up new state
        assertTrue(state.discoveredStates.value.any { it.name == "TestState" })

        // Undo
        state.undo()
        assertNotEquals("test-instruction", state.role.value!!.instructions[0].name)
        assertFalse(state.discoveredStates.value.any { it.name == "TestState" })

        // Redo
        state.redo()
        assertEquals("test-instruction", state.role.value!!.instructions[0].name)
    }

    @Test
    fun `clipboard copy paste instruction`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        val state = NpcEditorState()
        state.setRole(role)

        // Copy first instruction
        val firstInst = role.instructions[0]
        state.clipboard.copy(ClipboardContent.InstructionContent(firstInst))

        assertTrue(state.clipboard.canPaste(ClipboardContentType.INSTRUCTION))

        // Paste at end
        val pasted = (state.clipboard.paste() as ClipboardContent.InstructionContent).instruction
        state.executeCommand(
            InsertInstructionCommand(
                parentPath = InstructionPath(InstructionRoot.MAIN, emptyList()),
                index = state.role.value!!.instructions.size,
                instruction = pasted
            )
        )

        val last = state.role.value!!.instructions.last()
        assertEquals(firstInst.sensor, last.sensor)
    }

    @Test
    fun `tree ops preserve immutability across edits`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        val originalCount = role.instructions.size

        // Replace an instruction
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val oldInst = NpcTreeOps.get(role, path)!!
        val newInst = oldInst.copy(name = "modified")
        val modified = NpcTreeOps.replace(role, path, newInst)

        // Original unchanged
        assertEquals(originalCount, role.instructions.size)
        assertNull(role.instructions[0].name)  // Original has no name
        assertEquals("modified", modified.instructions[0].name)
    }
}
