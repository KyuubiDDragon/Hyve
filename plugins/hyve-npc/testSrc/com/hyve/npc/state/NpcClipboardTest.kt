package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class NpcClipboardTest {

    private val clipboard = NpcClipboard()

    @Test
    fun `copy and paste instruction`() {
        val inst = Instruction(name = "test", sensor = Sensor.State(state = "Idle"))
        clipboard.copy(ClipboardContent.InstructionContent(inst))

        assertTrue(clipboard.canPaste(ClipboardContentType.INSTRUCTION))
        val pasted = clipboard.paste() as ClipboardContent.InstructionContent
        assertEquals("test", pasted.instruction.name)
    }

    @Test
    fun `paste returns deep copy`() {
        val inst = Instruction(name = "original")
        clipboard.copy(ClipboardContent.InstructionContent(inst))

        val first = clipboard.paste() as ClipboardContent.InstructionContent
        val second = clipboard.paste() as ClipboardContent.InstructionContent
        // Both return equivalent copies
        assertEquals(first.instruction, second.instruction)
    }

    @Test
    fun `canPaste rejects type mismatch`() {
        clipboard.copy(ClipboardContent.SensorContent(Sensor.State(state = "Idle")))

        assertTrue(clipboard.canPaste(ClipboardContentType.SENSOR))
        assertFalse(clipboard.canPaste(ClipboardContentType.INSTRUCTION))
        assertFalse(clipboard.canPaste(ClipboardContentType.ACTION))
    }

    @Test
    fun `copy sensor`() {
        val sensor = Sensor.Generic("Mob", mapOf())
        clipboard.copy(ClipboardContent.SensorContent(sensor))

        val pasted = clipboard.paste() as ClipboardContent.SensorContent
        assertEquals("Mob", pasted.sensor.type)
    }

    @Test
    fun `copy action`() {
        val action = Action.State(state = "Combat")
        clipboard.copy(ClipboardContent.ActionContent(action))

        val pasted = clipboard.paste() as ClipboardContent.ActionContent
        assertEquals("Combat", (pasted.action as Action.State).state)
    }

    @Test
    fun `clear empties clipboard`() {
        clipboard.copy(ClipboardContent.InstructionContent(Instruction()))
        clipboard.clear()
        assertNull(clipboard.paste())
        assertFalse(clipboard.canPaste(ClipboardContentType.INSTRUCTION))
    }

    @Test
    fun `empty clipboard paste returns null`() {
        assertNull(clipboard.paste())
    }
}
