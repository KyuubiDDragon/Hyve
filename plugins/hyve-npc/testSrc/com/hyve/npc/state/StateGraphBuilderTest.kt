package com.hyve.npc.state

import androidx.compose.ui.geometry.Offset
import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class StateGraphBuilderTest {

    @Test
    fun `empty role produces empty graph`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())
        assertTrue(graph.nodes.isEmpty())
        assertTrue(graph.edges.isEmpty())
    }

    @Test
    fun `simple two-state role produces nodes and edges`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle")))
            )
        )
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())

        assertEquals(2, graph.nodes.size)
        assertTrue(graph.nodes.any { it.name == "Idle" && it.isStartState })
        assertTrue(graph.nodes.any { it.name == "Combat" && !it.isStartState })

        assertEquals(2, graph.edges.size)
        assertTrue(graph.edges.any { it.fromState == "Idle" && it.toState == "Combat" })
        assertTrue(graph.edges.any { it.fromState == "Combat" && it.toState == "Idle" })
    }

    @Test
    fun `sub-states grouped under parent`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Combat.Chase"))),
                Instruction(sensor = Sensor.State("Combat.Chase"), actions = listOf(Action.State("Combat.Default"))),
                Instruction(sensor = Sensor.State("Combat.Default"), actions = listOf(Action.State("Idle")))
            )
        )
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())

        // Combat.Chase and Combat.Default should be grouped under "Combat"
        assertTrue(graph.groups.containsKey("Combat"))
        val combatChildren = graph.groups["Combat"]!!
        assertEquals(2, combatChildren.size)
        assertTrue(combatChildren.any { it.name == "Combat.Chase" })
        assertTrue(combatChildren.any { it.name == "Combat.Default" })

        // Sub-state nodes should have parentGroup set
        val chase = graph.nodeByName("Combat.Chase")!!
        assertEquals("Combat", chase.parentGroup)
    }

    @Test
    fun `edge label derived from sensor type`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat")))
            )
        )
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())

        val edge = graph.edges.first()
        assertEquals("Idle", edge.fromState)
        assertEquals("Combat", edge.toState)
        assertEquals(InstructionPath(InstructionRoot.MAIN, listOf(0)), edge.sourcePath)
    }

    @Test
    fun `internal edge when both states share same parent group`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("Combat.Chase"), actions = listOf(Action.State("Combat.Default")))
            )
        )
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())

        val edge = graph.edges.first()
        assertTrue(edge.isInternal)
    }

    @Test
    fun `cross-group edge when states have different parents`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat")))
            )
        )
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())

        val edge = graph.edges.first()
        assertFalse(edge.isInternal)
    }

    @Test
    fun `saved positions applied to nodes`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat")))
            )
        )
        val discovery = StateDiscovery.discover(role)
        val saved = mapOf("Idle" to Offset(50f, 75f))
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), saved)

        val idle = graph.nodeByName("Idle")!!
        assertEquals(50f, idle.position.x, 0.01f)
        assertEquals(75f, idle.position.y, 0.01f)
    }

    @Test
    fun `issues attached to relevant state nodes`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat")))
            )
        )
        val discovery = StateDiscovery.discover(role)
        val issues = listOf(
            ValidationIssue("i1", IssueSeverity.ERROR, IssueCategory.STRUCTURAL, "Orphan getter", null, stateName = "Combat")
        )
        val graph = StateGraphBuilder.build(role, discovery, issues, emptyMap())

        val combat = graph.nodeByName("Combat")!!
        assertEquals(1, combat.issues.size)
        assertEquals("i1", combat.issues[0].id)

        val idle = graph.nodeByName("Idle")!!
        assertTrue(idle.issues.isEmpty())
    }

    @Test
    fun `compound And sensor extracts state from nested sensors`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(
                    sensor = Sensor.And(listOf(Sensor.State("Idle"), Sensor.Generic("Mob", mapOf()))),
                    actions = listOf(Action.State("Combat"))
                )
            )
        )
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())

        assertTrue(graph.edges.any { it.fromState == "Idle" && it.toState == "Combat" })
    }

    @Test
    fun `multiple actions produce multiple edges from same source`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Combat"), Action.State("Sleep"))
                )
            )
        )
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())

        assertEquals(2, graph.edges.count { it.fromState == "Idle" })
        assertTrue(graph.edges.any { it.fromState == "Idle" && it.toState == "Combat" })
        assertTrue(graph.edges.any { it.fromState == "Idle" && it.toState == "Sleep" })
    }
}
