package com.hyve.npc.descriptor

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class TypeRegistryTest {

    private lateinit var registry: TypeRegistry

    @Before
    fun setup() {
        val json = javaClass.classLoader.getResource("fixtures/descriptors-sample.json")?.readText()
            ?: throw IllegalStateException("Fixture not found")
        registry = TypeRegistry.fromJson(json)
    }

    @Test
    fun `getByName returns descriptor`() {
        val alarm = registry.getByName("Alarm")
        assertNotNull(alarm)
        assertEquals("Sensor", alarm!!.category)
    }

    @Test
    fun `getByName returns null for unknown`() {
        assertNull(registry.getByName("NonExistent"))
    }

    @Test
    fun `getByCategory returns all types in category`() {
        val sensors = registry.getByCategory("Sensor")
        assertTrue(sensors.size >= 2) // Alarm, State, OldSensor
    }

    @Test
    fun `getByCategory returns empty for unknown category`() {
        assertTrue(registry.getByCategory("FakeCategory").isEmpty())
    }

    @Test
    fun `categories returns all unique categories`() {
        val cats = registry.categories
        assertTrue(cats.contains("Sensor"))
        assertTrue(cats.contains("Action"))
        assertTrue(cats.contains("BodyMotion"))
        assertTrue(cats.contains("HeadMotion"))
    }

    @Test
    fun `allTypes returns all descriptors`() {
        assertEquals(8, registry.allTypes.size)
    }

    @Test
    fun `getActiveByCategory excludes deprecated`() {
        val sensors = registry.getActiveByCategory("Sensor")
        assertTrue(sensors.none { it.isDeprecated })
        assertTrue(sensors.any { it.name == "Alarm" })
    }

    @Test
    fun `getAttribute finds attribute on type`() {
        val attr = registry.getAttribute("Alarm", "Range")
        assertNotNull(attr)
        assertTrue(attr!!.computable)
    }

    @Test
    fun `getAttribute returns null for missing attr`() {
        assertNull(registry.getAttribute("Alarm", "NonExistent"))
    }

    @Test
    fun `isEmpty is false when loaded`() {
        assertFalse(registry.isEmpty)
        assertTrue(TypeRegistry.empty().isEmpty)
    }
}
