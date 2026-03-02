package com.hyve.npc.model

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class SensorTest {

    @Test
    fun `state sensor has state name`() {
        val sensor = Sensor.State(
            state = "Combat",
            properties = emptyMap()
        )
        assertEquals("State", sensor.type)
        assertEquals("Combat", sensor.state)
    }

    @Test
    fun `compound and sensor wraps child sensors`() {
        val child1 = Sensor.State(state = "Idle")
        val child2 = Sensor.Generic(type = "Mob", properties = mapOf(
            "Range" to JsonPrimitive(10)
        ))
        val and = Sensor.And(sensors = listOf(child1, child2))
        assertEquals("And", and.type)
        assertEquals(2, and.sensors.size)
    }

    @Test
    fun `compound not sensor wraps single sensor`() {
        val inner = Sensor.State(state = "Combat")
        val not = Sensor.Not(sensor = inner)
        assertEquals("Not", not.type)
        assertEquals("Combat", (not.sensor as Sensor.State).state)
    }

    @Test
    fun `generic sensor preserves type and properties`() {
        val sensor = Sensor.Generic(
            type = "Beacon",
            properties = mapOf(
                "BeaconName" to JsonPrimitive("alert"),
                "Range" to JsonPrimitive(20)
            )
        )
        assertEquals("Beacon", sensor.type)
        assertEquals(2, sensor.properties.size)
    }

    @Test
    fun `sensor with filters`() {
        val filter = SensorFilter(
            type = "LineOfSight",
            properties = mapOf("Enabled" to JsonPrimitive(true))
        )
        val sensor = Sensor.Generic(
            type = "Mob",
            properties = mapOf("Range" to JsonPrimitive(10)),
            filters = listOf(filter)
        )
        assertEquals(1, sensor.filters.size)
        assertEquals("LineOfSight", sensor.filters[0].type)
    }

    @Test
    fun `sensor with reference`() {
        val sensor = Sensor.Reference(
            reference = "Component_Sensor_Night",
            modify = mapOf("Period" to buildJsonArray { add(20); add(4) })
        )
        assertEquals("Component_Sensor_Night", sensor.reference)
    }

    @Test
    fun `sensor with compute-based enabled flag`() {
        val sensor = Sensor.Generic(
            type = "Mob",
            properties = mapOf("Range" to JsonPrimitive(10)),
            enabled = ComputeValue.Compute("!StayAtPost")
        )
        assertTrue(sensor.enabled.isCompute)
    }
}
