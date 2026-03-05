package com.hyve.npc.state

import com.hyve.npc.descriptor.*
import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ValidationIntegrationTest {

    private lateinit var editorState: NpcEditorState

    @Before
    fun setup() {
        val registry = TypeRegistry.fromDescriptors(listOf(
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
        editorState = NpcEditorState(registry)
    }

    @Test
    fun `setRole triggers full validation`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Missing"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Idle")))
            )
        )
        editorState.setRole(role)
        val issues = editorState.validationIssues.value
        assertTrue("Expected validation issues after setRole", issues.isNotEmpty())
    }

    @Test
    fun `executeCommand triggers incremental validation`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Idle"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle")))
            )
        )
        editorState.setRole(role)
        val initialIssues = editorState.validationIssues.value.size

        // Replace second instruction with one that has an empty state sensor
        val path = InstructionPath(InstructionRoot.MAIN, listOf(1))
        val oldInst = role.instructions[1]
        val newInst = oldInst.copy(sensor = Sensor.State(""))
        editorState.executeCommand(ReplaceInstructionCommand(path, oldInst, newInst, "break it"))

        val newIssues = editorState.validationIssues.value.size
        assertTrue("Issues should increase after introducing error (was $initialIssues, now $newIssues)", newIssues > initialIssues)
    }

    @Test
    fun `affectedPath on ReplaceInstructionCommand returns the path`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(2))
        val cmd = ReplaceInstructionCommand(path, Instruction(), Instruction(), "test")
        assertEquals(path, cmd.affectedPath)
    }

    @Test
    fun `affectedPath on InsertInstructionCommand returns child path`() {
        val parentPath = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val cmd = InsertInstructionCommand(parentPath, 2, Instruction())
        assertEquals(parentPath.child(2), cmd.affectedPath)
    }

    @Test
    fun `affectedPath on SetRoleFieldCommand returns null`() {
        val cmd = SetRoleFieldCommand("startState", "old", "new") { role, v -> role }
        assertNull(cmd.affectedPath)
    }

    @Test
    fun `affectedPath on MoveInstructionCommand returns null`() {
        val from = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val to = InstructionPath(InstructionRoot.MAIN, emptyList())
        val cmd = MoveInstructionCommand(from, to, 2, Instruction())
        assertNull(cmd.affectedPath)
    }

    @Test
    fun `findStateInstructionPath returns path for known state`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle")),
                Instruction(sensor = Sensor.State("Combat"))
            )
        )
        editorState.setRole(role)
        val path = editorState.findStateInstructionPath("Combat")
        assertEquals(InstructionPath(InstructionRoot.MAIN, listOf(1)), path)
    }

    @Test
    fun `findStateInstructionPath returns null for unknown state`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(Instruction(sensor = Sensor.State("Idle")))
        )
        editorState.setRole(role)
        assertNull(editorState.findStateInstructionPath("NonExistent"))
    }
}
