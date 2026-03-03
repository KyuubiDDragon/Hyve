package com.hyve.npc.descriptor

import org.junit.Assert.*
import org.junit.Test

class DescriptorLoaderTest {

    private fun loadSample(): List<TypeDescriptor> {
        val json = javaClass.classLoader.getResource("fixtures/descriptors-sample.json")?.readText()
            ?: throw IllegalStateException("Fixture not found")
        return DescriptorLoader.load(json)
    }

    @Test
    fun `loads all descriptors from sample`() {
        val descriptors = loadSample()
        assertEquals(8, descriptors.size)
    }

    @Test
    fun `parses name and category`() {
        val alarm = loadSample().first { it.name == "Alarm" }
        assertEquals("Sensor", alarm.category)
        assertEquals("Active", alarm.state)
    }

    @Test
    fun `parses attributes`() {
        val alarm = loadSample().first { it.name == "Alarm" }
        assertEquals(2, alarm.attributes.size)
        val range = alarm.attributes.first { it.name == "Range" }
        assertTrue(range.computable)
        assertTrue(range.isRequired)
        assertEquals("20.0", range.defaultValue)
    }

    @Test
    fun `parses DoubleRange validator`() {
        val alarm = loadSample().first { it.name == "Alarm" }
        val range = alarm.attributes.first { it.name == "Range" }
        val validator = range.validator as AttributeValidator.DoubleRange
        assertEquals(0.0, validator.lower, 0.0)
        assertEquals(100.0, validator.upper, 0.0)
    }

    @Test
    fun `parses StringNotEmpty validator`() {
        val state = loadSample().first { it.name == "State" }
        val stateAttr = state.attributes.first { it.name == "State" }
        assertTrue(stateAttr.validator is AttributeValidator.StringNotEmpty)
    }

    @Test
    fun `parses Enum validator`() {
        val attack = loadSample().first { it.name == "Attack" }
        val dmgType = attack.attributes.first { it.name == "DamageType" }
        val enumValidator = dmgType.validator as AttributeValidator.EnumValues
        assertEquals(4, enumValidator.values.size)
        assertTrue(enumValidator.values.contains("Physical"))
    }

    @Test
    fun `parses tags`() {
        val alarm = loadSample().first { it.name == "Alarm" }
        assertEquals(listOf("detection", "beacon"), alarm.tags)
    }

    @Test
    fun `parses flag descriptions`() {
        val attack = loadSample().first { it.name == "Attack" }
        val dmgType = attack.attributes.first { it.name == "DamageType" }
        assertEquals(2, dmgType.flagDescriptions.size)
    }
}
