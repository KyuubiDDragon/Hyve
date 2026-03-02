package com.hyve.npc.parser

import com.hyve.npc.model.*
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test

/**
 * Verifies parse -> serialize -> parse produces equivalent domain models.
 * This is the core invariant: no data loss through the round-trip.
 */
class RoundTripTest {

    private val parser = NpcJsonParser()
    private val serializer = NpcJsonSerializer()

    private fun loadFixture(name: String): String {
        return javaClass.classLoader.getResource("fixtures/$name")?.readText()
            ?: throw IllegalStateException("Fixture not found: $name")
    }

    private fun assertRoundTrip(fixtureName: String) {
        val original = loadFixture(fixtureName)
        val parsed1 = parser.parse(original)
        val serialized = serializer.serialize(parsed1)
        val parsed2 = parser.parse(serialized)

        assertEquals("Round-trip failed for $fixtureName: type", parsed1.type, parsed2.type)
        assertEquals("Round-trip failed for $fixtureName: reference", parsed1.reference, parsed2.reference)
        assertEquals("Round-trip failed for $fixtureName: parameters count",
            parsed1.parameters.size, parsed2.parameters.size)
        assertEquals("Round-trip failed for $fixtureName: instructions count",
            parsed1.instructions.size, parsed2.instructions.size)
        assertEquals("Round-trip failed for $fixtureName: componentClass",
            parsed1.componentClass, parsed2.componentClass)
        assertEquals("Round-trip failed for $fixtureName: motionControllers count",
            parsed1.motionControllerList.size, parsed2.motionControllerList.size)

        // Deep equality
        assertEquals("Round-trip domain model mismatch for $fixtureName", parsed1, parsed2)
    }

    @Test
    fun `round-trip simple variant`() = assertRoundTrip("variant-simple.json")

    @Test
    fun `round-trip complex variant`() = assertRoundTrip("variant-complex.json")

    @Test
    fun `round-trip abstract template`() = assertRoundTrip("template-abstract.json")

    @Test
    fun `round-trip sensor component`() = assertRoundTrip("component-sensor.json")

    @Test
    fun `round-trip instruction component`() = assertRoundTrip("component-instruction.json")

    @Test
    fun `serialize then parse produces valid JSON`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            busyStates = listOf("Combat"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State(state = "Idle"),
                    actions = listOf(Action.State(state = "Combat")),
                    instructions = listOf(
                        Instruction(
                            sensor = Sensor.Generic(type = "Mob", properties = mapOf(
                                "Range" to JsonPrimitive(10)
                            )),
                            bodyMotion = BodyMotion.Generic(type = "Seek")
                        )
                    )
                )
            ),
            parameters = mapOf(
                "ViewRange" to Parameter(
                    value = JsonPrimitive(20),
                    description = "How far the NPC can see"
                )
            ),
            metadata = EditorMetadata(comment = "Test template")
        )

        val json = serializer.serialize(role)
        val parsed = parser.parse(json)

        assertEquals(role.type, parsed.type)
        assertEquals(role.instructions.size, parsed.instructions.size)
        assertEquals(role.parameters.size, parsed.parameters.size)
        assertEquals(role, parsed)
    }
}
