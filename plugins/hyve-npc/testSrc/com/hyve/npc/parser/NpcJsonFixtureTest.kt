package com.hyve.npc.parser

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests against real Hytale NPC role files to validate parser handles production data.
 */
class NpcJsonFixtureTest {

    private val parser = NpcJsonParser()

    private fun loadFixture(name: String): String {
        return javaClass.classLoader.getResource("fixtures/$name")?.readText()
            ?: throw IllegalStateException("Fixture not found: $name")
    }

    @Test
    fun `parse real variant - Squirrel`() {
        val role = parser.parse(loadFixture("variant-simple.json"))
        assertEquals(RoleType.VARIANT, role.type)
        assertNotNull(role.reference)
        assertTrue(role.modify.isNotEmpty())
        assertTrue(role.parameters.isNotEmpty())
    }

    @Test
    fun `parse real variant - Trork Hunter`() {
        val role = parser.parse(loadFixture("variant-complex.json"))
        assertEquals(RoleType.VARIANT, role.type)
        assertNotNull(role.reference)
        assertTrue(role.modify.containsKey("Weapons"))
        assertTrue(role.modify.containsKey("_InteractionVars"))
    }

    @Test
    fun `parse real abstract template - Trork Melee`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        assertEquals(RoleType.ABSTRACT, role.type)
        assertTrue(role.instructions.isNotEmpty())
        assertTrue(role.parameters.isNotEmpty())
        assertTrue(role.motionControllerList.isNotEmpty())
        // Top-level instructions are state-grouping containers; sensors are in nested children
        val hasNestedSensor = role.instructions.any { outer ->
            outer.instructions.any { it.sensor != null }
        }
        assertTrue("Template should have nested instructions with sensors", hasNestedSensor)
    }

    @Test
    fun `parse real sensor component`() {
        val role = parser.parse(loadFixture("component-sensor.json"))
        assertEquals(RoleType.COMPONENT, role.type)
        assertEquals("Sensor", role.componentClass)
        assertNotNull(role.content)
    }

    @Test
    fun `parse real instruction component`() {
        val role = parser.parse(loadFixture("component-instruction.json"))
        assertEquals(RoleType.COMPONENT, role.type)
        assertEquals("Instruction", role.componentClass)
        assertNotNull(role.importStates)
    }

    @Test
    fun `all fixture files parse without exception`() {
        val fixtures = listOf(
            "variant-simple.json",
            "variant-complex.json",
            "template-abstract.json",
            "component-sensor.json",
            "component-instruction.json"
        )
        for (fixture in fixtures) {
            try {
                parser.parse(loadFixture(fixture))
            } catch (e: Exception) {
                fail("Failed to parse fixture $fixture: ${e.message}")
            }
        }
    }
}
