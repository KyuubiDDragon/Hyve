package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class ComputeExpressionValidatorTest {

    private val params = setOf("Health", "MaxHealth")

    @Test
    fun `instruction with no compute values produces no issues`() {
        val inst = Instruction(sensor = Sensor.State("Idle"))
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.isEmpty())
    }

    @Test
    fun `valid compute expression produces no issues`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("Health > 0")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue("Expected no issues, got: $issues", issues.isEmpty())
    }

    @Test
    fun `syntax error in compute expression produces error`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("Health >")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.category == IssueCategory.COMPUTE
        })
    }

    @Test
    fun `unknown identifier produces warning`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("UnknownVar > 0")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.message.contains("Unknown")
        })
    }

    @Test
    fun `arity mismatch produces error`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("max(Health)")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.message.contains("expects")
        })
    }

    @Test
    fun `validates sensor enabled compute field`() {
        val inst = Instruction(
            sensor = Sensor.Generic("Mob", enabled = ComputeValue.Compute("BadSyntax +"))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.any { it.category == IssueCategory.COMPUTE })
    }

    @Test
    fun `validates nested instructions`() {
        val child = Instruction(enabled = ComputeValue.Compute("Health >"))
        val parent = Instruction(instructions = listOf(child))
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(parent, path, params)
        assertTrue(issues.any { it.path == path.child(0) })
    }

    @Test
    fun `validateAll checks all instruction roots`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(Instruction(enabled = ComputeValue.Compute("x >"))),
            interactionInstruction = Instruction(enabled = ComputeValue.Compute("y >")),
            deathInstruction = Instruction(enabled = ComputeValue.Compute("z >"))
        )
        val issues = ComputeExpressionValidator.validateAll(role, params)
        assertEquals(3, issues.size)
        assertTrue(issues.any { it.path?.root == InstructionRoot.MAIN })
        assertTrue(issues.any { it.path?.root == InstructionRoot.INTERACTION })
        assertTrue(issues.any { it.path?.root == InstructionRoot.DEATH })
    }
}
