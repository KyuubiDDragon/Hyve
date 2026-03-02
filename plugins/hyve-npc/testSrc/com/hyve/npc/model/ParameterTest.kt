package com.hyve.npc.model

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ParameterTest {

    @Test
    fun `parameter with string value`() {
        val param = Parameter(
            value = JsonPrimitive("server.npcRoles.Squirrel.name"),
            description = "Translation key for NPC name display"
        )
        assertEquals("server.npcRoles.Squirrel.name", param.value?.jsonPrimitive?.content)
        assertEquals("Translation key for NPC name display", param.description)
        assertNull(param.typeHint)
        assertFalse(param.private)
    }

    @Test
    fun `parameter with array value`() {
        val param = Parameter(
            value = buildJsonArray {
                add(18)
                add(6)
            },
            description = "The time period"
        )
        assertTrue(param.value is JsonArray)
        assertEquals(2, param.value?.jsonArray?.size)
    }

    @Test
    fun `parameter with all optional fields`() {
        val param = Parameter(
            value = JsonPrimitive(10),
            description = "View range",
            typeHint = "Number",
            private = true,
            validate = JsonPrimitive("range(1, 100)"),
            confine = JsonPrimitive(true)
        )
        assertEquals("Number", param.typeHint)
        assertTrue(param.private)
        assertNotNull(param.validate)
        assertNotNull(param.confine)
    }

    @Test
    fun `import states parameter`() {
        val states = ImportStates(listOf("Main", "Combat"))
        assertEquals(2, states.states.size)
        assertEquals("Main", states.states[0])
    }
}
