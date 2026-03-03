package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class StateDiscoveryTest {

    @Test
    fun `discover states from sensor and action`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State(state = "Idle"),
                    actions = listOf(Action.State(state = "Combat"))
                ),
                Instruction(
                    sensor = Sensor.State(state = "Combat"),
                    actions = listOf(Action.State(state = "Idle"))
                )
            )
        )

        val result = StateDiscovery.discover(role)
        val names = result.states.map { it.name }.toSet()
        assertTrue(names.contains("Idle"))
        assertTrue(names.contains("Combat"))

        val idle = result.states.first { it.name == "Idle" }
        assertTrue(idle.hasGetter)
        assertTrue(idle.hasSetter)
    }

    @Test
    fun `detect orphan getter`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State(state = "Idle")),
                Instruction(sensor = Sensor.State(state = "Orphan"))
                // No action sets "Orphan"
            )
        )

        val result = StateDiscovery.discover(role)
        val orphan = result.states.first { it.name == "Orphan" }
        assertTrue(orphan.hasGetter)
        assertFalse(orphan.hasSetter)
    }

    @Test
    fun `detect unreachable setter`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State(state = "Idle"),
                    actions = listOf(Action.State(state = "Unreachable"))
                )
                // No sensor reads "Unreachable"
            )
        )

        val result = StateDiscovery.discover(role)
        val unreachable = result.states.first { it.name == "Unreachable" }
        assertFalse(unreachable.hasGetter)
        assertTrue(unreachable.hasSetter)
    }

    @Test
    fun `startState and busyStates flagged`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            busyStates = listOf("Combat"),
            instructions = listOf(
                Instruction(sensor = Sensor.State(state = "Idle")),
                Instruction(sensor = Sensor.State(state = "Combat"))
            )
        )

        val result = StateDiscovery.discover(role)
        assertTrue(result.states.first { it.name == "Idle" }.isStartState)
        assertTrue(result.states.first { it.name == "Combat" }.isBusyState)
        assertFalse(result.states.first { it.name == "Idle" }.isBusyState)
    }

    @Test
    fun `sub-states via dot notation`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State(state = "Chase")),
                Instruction(
                    sensor = Sensor.State(state = "Chase"),
                    instructions = listOf(
                        Instruction(sensor = Sensor.State(state = ".Default")),
                        Instruction(sensor = Sensor.State(state = ".Attack"))
                    )
                )
            )
        )

        val result = StateDiscovery.discover(role)
        // Sub-states show up with full qualified names
        val names = result.states.map { it.name }.toSet()
        assertTrue(names.contains("Chase"))
        assertTrue("Should find .Default sub-state", names.contains(".Default"))
        assertTrue("Should find .Attack sub-state", names.contains(".Attack"))
    }

    @Test
    fun `nested compound sensors discovered`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(
                    sensor = Sensor.And(
                        sensors = listOf(
                            Sensor.State(state = "Idle"),
                            Sensor.Generic("Mob", mapOf())
                        )
                    ),
                    actions = listOf(Action.State(state = "Combat"))
                )
            )
        )

        val result = StateDiscovery.discover(role)
        assertTrue(result.states.any { it.name == "Idle" && it.hasGetter })
        assertTrue(result.states.any { it.name == "Combat" && it.hasSetter })
    }

    @Test
    fun `parent state action discovered`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(
                    actions = listOf(Action.ParentState(state = "ReturnHome"))
                )
            )
        )

        val result = StateDiscovery.discover(role)
        assertTrue(result.states.any { it.name == "ReturnHome" && it.hasSetter })
    }

    @Test
    fun `state transitions discovered`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            stateTransitions = listOf(
                StateTransition(
                    states = listOf(StateTransitionEntry(from = "Idle", to = "Combat")),
                    actions = listOf(Action.State(state = "Combat.Chase"))
                )
            )
        )

        val result = StateDiscovery.discover(role)
        val names = result.states.map { it.name }.toSet()
        assertTrue(names.contains("Idle"))
        assertTrue(names.contains("Combat"))
        assertTrue(names.contains("Combat.Chase"))
    }
}
