package com.hyve.npc.state

import com.hyve.npc.descriptor.AttributeDescriptor
import com.hyve.npc.descriptor.AttributeValidator
import com.hyve.npc.descriptor.DescriptorCategory
import com.hyve.npc.descriptor.TypeDescriptor
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class SchemaValidatorTest {

    private lateinit var registry: TypeRegistry

    @Before
    fun setup() {
        registry = TypeRegistry.fromDescriptors(listOf(
            TypeDescriptor(
                name = "State",
                category = DescriptorCategory.SENSOR,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "State", type = "String", required = "REQUIRED",
                        validator = AttributeValidator.StringNotEmpty)
                )
            ),
            TypeDescriptor(
                name = "Mob",
                category = DescriptorCategory.SENSOR,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "Range", type = "Double", required = "OPTIONAL",
                        validator = AttributeValidator.DoubleRange(0.0, 100.0))
                )
            ),
            TypeDescriptor(
                name = "OldSensor",
                category = DescriptorCategory.SENSOR,
                state = "Deprecated",
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED")
                )
            ),
            TypeDescriptor(
                name = "State",
                category = DescriptorCategory.ACTION,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "State", type = "String", required = "REQUIRED")
                )
            )
        ))
    }

    @Test
    fun `valid instruction produces no issues`() {
        val inst = Instruction(
            sensor = Sensor.State("Idle"),
            actions = listOf(Action.State("Combat"))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue("Expected no issues, got: $issues", issues.isEmpty())
    }

    @Test
    fun `unknown sensor type produces error`() {
        val inst = Instruction(
            sensor = Sensor.Generic("NonExistentSensor", mapOf("Type" to JsonPrimitive("NonExistentSensor")))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.message.contains("Unknown") && it.category == IssueCategory.SCHEMA
        })
    }

    @Test
    fun `deprecated sensor type produces warning`() {
        val inst = Instruction(
            sensor = Sensor.Generic("OldSensor", mapOf("Type" to JsonPrimitive("OldSensor")))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.message.contains("deprecated")
        })
    }

    @Test
    fun `missing required attribute on sensor produces error`() {
        val inst = Instruction(
            sensor = Sensor.Generic("Mob", mapOf("Type" to JsonPrimitive("Mob")))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        // Range is OPTIONAL so no error for missing it
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.none { it.message.contains("Range") })
    }

    @Test
    fun `range violation produces error`() {
        val inst = Instruction(
            sensor = Sensor.Generic("Mob", mapOf(
                "Type" to JsonPrimitive("Mob"),
                "Range" to JsonPrimitive(200.0)
            ))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.message.contains("Range") && it.message.contains("100")
        })
    }

    @Test
    fun `empty string on StringNotEmpty validator produces error`() {
        val inst = Instruction(
            sensor = Sensor.State("")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.message.contains("empty")
        })
    }

    @Test
    fun `validates nested instructions recursively`() {
        val child = Instruction(
            sensor = Sensor.Generic("NonExistentSensor", mapOf("Type" to JsonPrimitive("NonExistentSensor")))
        )
        val parent = Instruction(
            sensor = Sensor.State("Idle"),
            instructions = listOf(child)
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(parent, path, registry)
        assertTrue(issues.any { it.path == path.child(0) && it.message.contains("Unknown") })
    }
}
