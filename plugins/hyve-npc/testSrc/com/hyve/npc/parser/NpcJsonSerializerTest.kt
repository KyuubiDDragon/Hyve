package com.hyve.npc.parser

import com.hyve.npc.model.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class NpcJsonSerializerTest {

    private val serializer = NpcJsonSerializer()

    @Test
    fun `serialize simple variant`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Test",
            modify = mapOf("Appearance" to JsonPrimitive("Squirrel")),
            parameters = mapOf(
                "Name" to Parameter(
                    value = JsonPrimitive("test"),
                    description = "The name"
                )
            )
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"Type\": \"Variant\""))
        assertTrue(json.contains("\"Reference\": \"Template_Test\""))
        assertTrue(json.contains("\"Appearance\": \"Squirrel\""))
        assertTrue(json.contains("\"Parameters\""))
    }

    @Test
    fun `Type appears before Reference in output`() {
        val role = NpcRole(type = RoleType.VARIANT, reference = "Template_Test")
        val json = serializer.serialize(role)
        val typeIdx = json.indexOf("\"Type\"")
        val refIdx = json.indexOf("\"Reference\"")
        assertTrue("Type should appear before Reference", typeIdx < refIdx)
    }

    @Test
    fun `serialize preserves editor metadata with dollar prefix`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Test",
            metadata = EditorMetadata(comment = "Main variant", author = "dev")
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"\$Comment\": \"Main variant\""))
        assertTrue(json.contains("\"\$Author\": \"dev\""))
    }

    @Test
    fun `serialize preserves unknown extra fields`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Test",
            extra = mapOf("CustomField" to JsonPrimitive("preserved"))
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"CustomField\": \"preserved\""))
    }

    @Test
    fun `serialize instruction with sensor and actions`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State(state = "Idle"),
                    actions = listOf(Action.State(state = "Combat")),
                    continueEval = true
                )
            )
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"Sensor\""))
        assertTrue(json.contains("\"State\": \"Idle\""))
        assertTrue(json.contains("\"Actions\""))
        assertTrue(json.contains("\"Continue\": true"))
    }

    @Test
    fun `serialize compact arrays for simple values`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            busyStates = listOf("Combat", "Flee")
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("[\"Combat\", \"Flee\"]"))
    }

    @Test
    fun `serialize omits false boolean flags`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State(state = "Idle")
                )
            )
        )
        val json = serializer.serialize(role)
        assertFalse(json.contains("\"Continue\""))
        assertFalse(json.contains("\"TreeMode\""))
    }

    @Test
    fun `serialize component with class and content`() {
        val role = NpcRole(
            type = RoleType.COMPONENT,
            componentClass = "Sensor",
            interfaceName = "Hytale.Component.Sensor.Time",
            content = buildJsonObject {
                put("Type", "Time")
                put("CheckDay", true)
            }
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"Class\": \"Sensor\""))
        assertTrue(json.contains("\"Interface\": \"Hytale.Component.Sensor.Time\""))
        assertTrue(json.contains("\"Content\""))
    }
}
