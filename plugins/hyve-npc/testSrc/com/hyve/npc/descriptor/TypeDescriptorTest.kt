package com.hyve.npc.descriptor

import org.junit.Assert.*
import org.junit.Test

class TypeDescriptorTest {

    @Test
    fun `TypeDescriptor holds all fields`() {
        val desc = TypeDescriptor(
            name = "Alarm",
            category = "Sensor",
            state = "Active",
            shortDescription = "Detects alarms",
            longDescription = "Full description here",
            attributes = listOf(
                AttributeDescriptor(
                    name = "Range",
                    type = "Double",
                    required = "REQUIRED",
                    computable = true,
                    shortDescription = "Detection range",
                    defaultValue = "10.0"
                )
            ),
            tags = listOf("detection")
        )
        assertEquals("Alarm", desc.name)
        assertEquals("Sensor", desc.category)
        assertEquals(1, desc.attributes.size)
        assertEquals("Range", desc.attributes[0].name)
        assertTrue(desc.attributes[0].computable)
    }

    @Test
    fun `AttributeDescriptor validator can be null`() {
        val attr = AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED")
        assertNull(attr.validator)
        assertNull(attr.defaultValue)
    }

    @Test
    fun `AttributeValidator types`() {
        val validators: List<AttributeValidator> = listOf(
            AttributeValidator.StringNotEmpty,
            AttributeValidator.IntRange(lower = 0, upper = 100, relationLower = "GreaterEqual", relationUpper = "LessEqual"),
            AttributeValidator.DoubleRange(lower = 0.0, upper = 1.0, relationLower = "Greater", relationUpper = "Less"),
            AttributeValidator.EnumValues(values = listOf("A", "B", "C")),
            AttributeValidator.Other(type = "Custom", raw = emptyMap())
        )
        assertEquals(5, validators.size)
    }

    @Test
    fun `DescriptorCategory constants`() {
        assertTrue(DescriptorCategory.SENSOR.isNotEmpty())
        assertTrue(DescriptorCategory.ACTION.isNotEmpty())
        assertTrue(DescriptorCategory.BODY_MOTION.isNotEmpty())
        assertTrue(DescriptorCategory.HEAD_MOTION.isNotEmpty())
    }

    @Test
    fun `TypeDescriptor deprecated flag`() {
        val deprecated = TypeDescriptor(name = "OldSensor", category = "Sensor", state = "Deprecated")
        assertTrue(deprecated.isDeprecated)
        val active = TypeDescriptor(name = "NewSensor", category = "Sensor", state = "Active")
        assertFalse(active.isDeprecated)
    }

    @Test
    fun `AttributeDescriptor flag descriptions`() {
        val attr = AttributeDescriptor(
            name = "Flags",
            type = "Int",
            required = "OPTIONAL",
            flagDescriptions = listOf(FlagDescription("Aggressive", "Attacks on sight"))
        )
        assertEquals(1, attr.flagDescriptions.size)
        assertEquals("Aggressive", attr.flagDescriptions[0].value)
    }
}
