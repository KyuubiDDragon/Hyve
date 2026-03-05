package com.hyve.npc.state

import com.hyve.npc.descriptor.*
import com.hyve.npc.model.*
import com.hyve.npc.parser.NpcJsonParser
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class M7IntegrationTest {

    private lateinit var registry: TypeRegistry
    private val parser = NpcJsonParser()

    @Before
    fun setup() {
        val json = javaClass.classLoader.getResource("fixtures/descriptors-sample.json")?.readText()
            ?: throw IllegalStateException("Fixture not found")
        registry = TypeRegistry.fromJson(json)
    }

    @Test
    fun `full validation on real fixture file`() {
        val json = javaClass.classLoader.getResource("fixtures/template-abstract.json")?.readText()
            ?: throw IllegalStateException("Fixture not found")
        val role = parser.parse(json)
        val engine = ValidationEngine(registry)
        val issues = engine.validateFull(role)
        // Real fixture should parse and validate without crashing
        assertNotNull(issues)
    }

    @Test
    fun `editor state validation lifecycle`() {
        val editorState = NpcEditorState(registry)
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle")))
            )
        )

        // setRole triggers validation
        editorState.setRole(role)
        val initialIssues = editorState.validationIssues.value

        // Edit triggers incremental validation
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val oldInst = role.instructions[0]
        val newInst = oldInst.copy(enabled = ComputeValue.Compute("bad syntax >"))
        editorState.executeCommand(ReplaceInstructionCommand(path, oldInst, newInst, "break compute"))

        val afterEditIssues = editorState.validationIssues.value
        assertTrue("Should have compute issue after edit",
            afterEditIssues.any { it.category == IssueCategory.COMPUTE })

        // Undo restores clean state
        editorState.undo()
        val afterUndoIssues = editorState.validationIssues.value
        assertTrue("Should have no compute issues after undo",
            afterUndoIssues.none { it.category == IssueCategory.COMPUTE })
    }

    @Test
    fun `states panel logic with discovered states and issues`() {
        val editorState = NpcEditorState(registry)
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            busyStates = listOf("Combat"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle"))),
                Instruction(sensor = Sensor.State("Combat.Chase"), actions = listOf(Action.State("Combat")))
            )
        )
        editorState.setRole(role)

        val states = editorState.discoveredStates.value
        assertTrue(states.any { it.name == "Idle" && it.isStartState })
        assertTrue(states.any { it.name == "Combat" && it.isBusyState })
        assertTrue(states.any { it.name == "Combat.Chase" })

        // Navigate to a state
        val path = editorState.findStateInstructionPath("Combat")
        assertNotNull(path)
        assertEquals(InstructionPath(InstructionRoot.MAIN, listOf(1)), path)
    }
}
