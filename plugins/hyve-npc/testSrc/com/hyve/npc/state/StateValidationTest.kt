package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class StateValidationTest {

    @Test
    fun `valid role produces no issues`() {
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

        val issues = StateValidation.validate(role)
        assertTrue("Valid role should have no issues: $issues", issues.isEmpty())
    }

    @Test
    fun `orphan getter flagged`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State(state = "Idle")),
                Instruction(sensor = Sensor.State(state = "Orphan"))
            )
        )

        val issues = StateValidation.validate(role)
        assertTrue(issues.any { it is StateIssue.OrphanGetter && it.stateName == "Orphan" })
    }

    @Test
    fun `unreachable setter flagged`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State(state = "Idle"),
                    actions = listOf(Action.State(state = "Ghost"))
                )
            )
        )

        val issues = StateValidation.validate(role)
        assertTrue(issues.any { it is StateIssue.UnreachableSetter && it.stateName == "Ghost" })
    }

    @Test
    fun `undefined start state flagged`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("MissingState"),
            instructions = listOf(
                Instruction(sensor = Sensor.State(state = "Idle"))
            )
        )

        val issues = StateValidation.validate(role)
        assertTrue(issues.any { it is StateIssue.UndefinedStartState })
    }

    @Test
    fun `undefined busy state flagged`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            busyStates = listOf("Combat", "NonExistent"),
            instructions = listOf(
                Instruction(sensor = Sensor.State(state = "Idle")),
                Instruction(sensor = Sensor.State(state = "Combat"))
            )
        )

        val issues = StateValidation.validate(role)
        assertTrue(issues.any { it is StateIssue.UndefinedBusyState && it.stateName == "NonExistent" })
        // Combat exists as a getter, so it should NOT be flagged
        assertFalse(issues.any { it is StateIssue.UndefinedBusyState && it.stateName == "Combat" })
    }

    @Test
    fun `start state as getter not flagged as orphan`() {
        // StartState "Idle" has a getter but no setter — not an orphan because it is the start state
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

        val issues = StateValidation.validate(role)
        assertFalse(issues.any { it is StateIssue.OrphanGetter && it.stateName == "Idle" })
    }
}
