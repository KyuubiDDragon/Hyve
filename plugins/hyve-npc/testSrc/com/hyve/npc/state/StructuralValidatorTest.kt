package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class StructuralValidatorTest {

    @Test
    fun `valid role produces no structural issues`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Combat"))
                ),
                Instruction(
                    sensor = Sensor.State("Combat"),
                    actions = listOf(Action.State("Idle"))
                )
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue("Expected no issues, got: $issues", issues.isEmpty())
    }

    @Test
    fun `orphan getter produces warning`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Combat"))
                ),
                Instruction(
                    sensor = Sensor.State("Combat"),
                    actions = listOf(Action.State("Idle"))
                ),
                Instruction(sensor = Sensor.State("Orphan"))
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.stateName == "Orphan" &&
            it.category == IssueCategory.STRUCTURAL
        })
    }

    @Test
    fun `unreachable setter produces warning`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Unreachable"))
                )
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.stateName == "Unreachable"
        })
    }

    @Test
    fun `undefined start state produces error`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Missing"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Combat"))
                )
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.stateName == "Missing"
        })
    }

    @Test
    fun `undefined busy state produces error`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            busyStates = listOf("NonExistent"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Idle"))
                )
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.stateName == "NonExistent"
        })
    }

    @Test
    fun `empty instruction produces warning`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(Instruction())
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.message.contains("empty") &&
            it.path == InstructionPath(InstructionRoot.MAIN, listOf(0))
        })
    }

    @Test
    fun `instruction with only a sensor is not empty`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(Instruction(sensor = Sensor.State("Idle")))
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.none { it.message.contains("empty") })
    }

    @Test
    fun `instruction with only nested instructions is not empty`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(instructions = listOf(Instruction(sensor = Sensor.State("Idle"))))
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.none {
            it.message.contains("empty") && it.path == InstructionPath(InstructionRoot.MAIN, listOf(0))
        })
    }
}
