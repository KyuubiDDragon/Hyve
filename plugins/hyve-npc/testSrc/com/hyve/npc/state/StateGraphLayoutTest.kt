package com.hyve.npc.state

import androidx.compose.ui.geometry.Offset
import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class StateGraphLayoutTest {

    private fun makeGraph(role: NpcRole, saved: Map<String, Offset> = emptyMap()): StateGraph {
        val discovery = StateDiscovery.discover(role)
        return StateGraphBuilder.build(role, discovery, emptyList(), saved)
    }

    @Test
    fun `empty graph returns empty positions`() {
        val result = StateGraphLayout.layout(StateGraph.EMPTY, emptyMap())
        assertTrue(result.isEmpty())
    }

    @Test
    fun `start state placed at layer 0`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat")))
            )
        )
        val graph = makeGraph(role)
        val positions = StateGraphLayout.layout(graph, emptyMap())

        val idlePos = positions["Idle"]!!
        val combatPos = positions["Combat"]!!
        // Start state should be to the left of Combat
        assertTrue(idlePos.x < combatPos.x)
    }

    @Test
    fun `BFS layers states by reachability`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("A"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("A"), actions = listOf(Action.State("B"))),
                Instruction(sensor = Sensor.State("B"), actions = listOf(Action.State("C"))),
                Instruction(sensor = Sensor.State("C"), actions = listOf(Action.State("A")))
            )
        )
        val graph = makeGraph(role)
        val positions = StateGraphLayout.layout(graph, emptyMap())

        // A (layer 0), B (layer 1), C (layer 2) — each further right
        assertTrue(positions["A"]!!.x < positions["B"]!!.x)
        assertTrue(positions["B"]!!.x < positions["C"]!!.x)
    }

    @Test
    fun `unreachable states placed after reachable ones`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Orphan"), actions = listOf(Action.State("Orphan")))
            )
        )
        val graph = makeGraph(role)
        val positions = StateGraphLayout.layout(graph, emptyMap())

        // Orphan should be at a layer beyond Combat
        assertTrue(positions["Orphan"]!!.x > positions["Combat"]!!.x)
    }

    @Test
    fun `saved positions passed through unchanged`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat")))
            )
        )
        val saved = mapOf("Idle" to Offset(999f, 888f))
        val graph = makeGraph(role, saved)
        val positions = StateGraphLayout.layout(graph, saved)

        assertEquals(999f, positions["Idle"]!!.x, 0.01f)
        assertEquals(888f, positions["Idle"]!!.y, 0.01f)
        // Combat should still get auto-laid-out
        assertNotNull(positions["Combat"])
    }

    @Test
    fun `sub-states positioned vertically within group`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Combat.Chase"))),
                Instruction(sensor = Sensor.State("Combat.Chase"), actions = listOf(Action.State("Combat.Default")))
            )
        )
        val graph = makeGraph(role)
        val positions = StateGraphLayout.layout(graph, emptyMap())

        // Combat.Chase and Combat.Default should share similar X but different Y
        val chasePos = positions["Combat.Chase"]!!
        val defaultPos = positions["Combat.Default"]!!
        assertEquals(chasePos.x, defaultPos.x, 0.01f)
        assertNotEquals(chasePos.y, defaultPos.y, 0.01f)
    }

    @Test
    fun `single node graph positions at origin area`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"))
            )
        )
        val graph = makeGraph(role)
        val positions = StateGraphLayout.layout(graph, emptyMap())

        assertNotNull(positions["Idle"])
    }

    @Test
    fun `all nodes get positions`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Sleep"))),
                Instruction(sensor = Sensor.State("Sleep"), actions = listOf(Action.State("Idle")))
            )
        )
        val graph = makeGraph(role)
        val positions = StateGraphLayout.layout(graph, emptyMap())

        assertEquals(3, positions.size)
        assertTrue(positions.containsKey("Idle"))
        assertTrue(positions.containsKey("Combat"))
        assertTrue(positions.containsKey("Sleep"))
    }
}
