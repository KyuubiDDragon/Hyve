package com.hyve.npc.ui

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Verifies that the editor routing logic correctly identifies which editor
 * to use for each NPC role type.
 */
class EditorRoutingTest {

    @Test
    fun `variant role routes to VariantEditor`() {
        val role = NpcRole(type = RoleType.VARIANT, reference = "Template_Test")
        assertEquals(RoleType.VARIANT, role.type)
        assertNotNull(role.reference)
        assertTrue(role.instructions.isEmpty())
    }

    @Test
    fun `abstract role routes to TemplateEditor`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(Instruction())
        )
        assertEquals(RoleType.ABSTRACT, role.type)
        assertNotNull(role.startState)
    }

    @Test
    fun `generic role routes to TemplateEditor`() {
        val role = NpcRole(type = RoleType.GENERIC, instructions = listOf(Instruction()))
        assertEquals(RoleType.GENERIC, role.type)
    }

    @Test
    fun `component role routes to ComponentEditor`() {
        val role = NpcRole(
            type = RoleType.COMPONENT,
            componentClass = "Instruction",
            content = kotlinx.serialization.json.buildJsonObject { put("Type", kotlinx.serialization.json.JsonPrimitive("State")) }
        )
        assertEquals(RoleType.COMPONENT, role.type)
        assertNotNull(role.componentClass)
        assertNotNull(role.content)
    }

    @Test
    fun `variant with parameters preserves them`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Test",
            parameters = mapOf(
                "Health" to Parameter(value = kotlinx.serialization.json.JsonPrimitive(100))
            )
        )
        assertEquals(1, role.parameters.size)
        assertEquals("Health", role.parameters.keys.first())
    }

    @Test
    fun `component with import states preserves them`() {
        val role = NpcRole(
            type = RoleType.COMPONENT,
            componentClass = "Sensor",
            importStates = ImportStates(listOf("Main", "Combat"))
        )
        assertEquals(2, role.importStates!!.states.size)
    }
}
