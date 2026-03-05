package com.hyve.npc.state

import com.hyve.npc.descriptor.*
import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ValidationEngineTest {

    private lateinit var engine: ValidationEngine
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
                name = "State",
                category = DescriptorCategory.ACTION,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "State", type = "String", required = "REQUIRED")
                )
            )
        ))
        engine = ValidationEngine(registry)
    }

    @Test
    fun `validateFull finds schema and structural issues`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Missing"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("")),
                Instruction()
            )
        )
        val issues = engine.validateFull(role)
        assertTrue("Expected schema issue for empty state", issues.any { it.category == IssueCategory.SCHEMA })
        assertTrue("Expected structural issue", issues.any { it.category == IssueCategory.STRUCTURAL })
    }

    @Test
    fun `validateFull finds compute issues`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(enabled = ComputeValue.Compute("bad syntax >"))
            )
        )
        val issues = engine.validateFull(role)
        assertTrue(issues.any { it.category == IssueCategory.COMPUTE })
    }

    @Test
    fun `allIssues returns full list after validation`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Idle")))
            )
        )
        engine.validateFull(role)
        val issues = engine.allIssues()
        assertTrue("Clean role should have no issues", issues.isEmpty())
    }

    @Test
    fun `validateIncremental re-validates changed subtree`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Idle"))),
                Instruction(sensor = Sensor.State(""))
            )
        )
        engine.validateFull(role)
        val initialCount = engine.allIssues().size

        // Fix the second instruction
        val fixedRole = role.copy(
            instructions = listOf(
                role.instructions[0],
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle")))
            )
        )
        val changedPath = InstructionPath(InstructionRoot.MAIN, listOf(1))
        engine.validateIncremental(fixedRole, changedPath)
        val newCount = engine.allIssues().size
        assertTrue("Fixing an issue should reduce count (was $initialCount, now $newCount)", newCount < initialCount)
    }

    @Test
    fun `errorCount and warningCount`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Missing"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle")),
                Instruction()
            )
        )
        engine.validateFull(role)
        assertTrue(engine.errorCount() > 0 || engine.warningCount() > 0)
    }

    @Test
    fun `issuesForPath returns only issues at that path`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle")),
                Instruction(sensor = Sensor.State(""))
            )
        )
        engine.validateFull(role)
        val path1 = InstructionPath(InstructionRoot.MAIN, listOf(1))
        val pathIssues = engine.issuesForPath(path1)
        assertTrue(pathIssues.all { it.path == path1 })
    }
}
