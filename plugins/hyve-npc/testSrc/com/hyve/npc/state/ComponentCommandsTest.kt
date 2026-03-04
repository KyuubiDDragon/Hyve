package com.hyve.npc.state

import com.hyve.npc.model.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ComponentCommandsTest {

    private fun componentRole() = NpcRole(
        type = RoleType.COMPONENT,
        componentClass = "Instruction",
        content = buildJsonObject {
            put("Continue", true)
            put("Actions", buildJsonArray {
                add(buildJsonObject { put("Type", "Timeout") })
            })
        }
    )

    @Test
    fun `set component class changes class and clears content`() {
        val role = componentRole()
        val cmd = SetComponentClassCommand("Instruction", "Sensor", role.content)
        val result = cmd.execute(role)!!
        assertEquals("Sensor", result.componentClass)
        assertNull(result.content)
    }

    @Test
    fun `set component class undo restores old class and content`() {
        val role = componentRole()
        val cmd = SetComponentClassCommand("Instruction", "Sensor", role.content)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals("Instruction", undone.componentClass)
        assertNotNull(undone.content)
        assertTrue(undone.content!!.containsKey("Continue"))
    }

    @Test
    fun `set component content replaces content`() {
        val role = componentRole()
        val newContent = buildJsonObject { put("Type", "State"); put("State", "Idle") }
        val cmd = SetComponentContentCommand(role.content, newContent)
        val result = cmd.execute(role)!!
        assertEquals("State", result.content!!["Type"]!!.jsonPrimitive.content)
    }

    @Test
    fun `set component content undo restores old content`() {
        val role = componentRole()
        val newContent = buildJsonObject { put("Type", "State") }
        val cmd = SetComponentContentCommand(role.content, newContent)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertTrue(undone.content!!.containsKey("Continue"))
    }
}
