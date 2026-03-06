package com.hyve.npc.state

import androidx.compose.ui.geometry.Offset
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.parser.NpcJsonParser
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class M8IntegrationTest {

    private lateinit var registry: TypeRegistry
    private val parser = NpcJsonParser()

    @Before
    fun setup() {
        val json = javaClass.classLoader.getResource("fixtures/descriptors-sample.json")?.readText()
            ?: throw IllegalStateException("Fixture not found")
        registry = TypeRegistry.fromJson(json)
    }

    @Test
    fun `build graph from real fixture`() {
        val json = javaClass.classLoader.getResource("fixtures/template-abstract.json")?.readText()
            ?: throw IllegalStateException("Fixture not found")
        val role = parser.parse(json)
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())

        // Real fixture should produce a valid graph with states and edges
        assertTrue("Graph should have nodes", graph.nodes.isNotEmpty())
        // Every edge should reference nodes that exist
        for (edge in graph.edges) {
            assertNotNull("Edge from '${edge.fromState}' has no node", graph.nodeByName(edge.fromState))
            assertNotNull("Edge to '${edge.toState}' has no node", graph.nodeByName(edge.toState))
        }
    }

    @Test
    fun `layout assigns positions to all nodes`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle"))),
                Instruction(sensor = Sensor.State("Combat.Chase"), actions = listOf(Action.State("Combat")))
            )
        )
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), emptyMap())
        val positions = StateGraphLayout.layout(graph, emptyMap())

        for (node in graph.nodes) {
            assertTrue("Node '${node.name}' missing position", positions.containsKey(node.name))
        }
    }

    @Test
    fun `position round-trip through NodeEditorMetadata`() {
        // Save positions
        val metadata = NodeEditorMetadata(
            statePositions = mapOf(
                "Idle" to SerializableOffset(100f, 200f),
                "Combat" to SerializableOffset(380f, 200f)
            )
        )
        val json = NodeEditorMetadataParser.serialize(metadata)

        // Parse back
        val parsed = NodeEditorMetadataParser.parse(json)
        assertEquals(metadata, parsed)

        // Use in graph builder
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            metadata = EditorMetadata(nodeEditorMetadata = json),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat")))
            )
        )
        val savedPositions = parsed.statePositions.mapValues { (_, o) -> Offset(o.x, o.y) }
        val discovery = StateDiscovery.discover(role)
        val graph = StateGraphBuilder.build(role, discovery, emptyList(), savedPositions)

        val idle = graph.nodeByName("Idle")!!
        assertEquals(100f, idle.position.x, 0.01f)
        assertEquals(200f, idle.position.y, 0.01f)
    }

    @Test
    fun `SetNodePositionCommand persists and round-trips`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val cmd = SetNodePositionCommand("Idle", SerializableOffset(150f, 250f))
        val updated = cmd.execute(role)!!

        // Position should be readable
        val metadata = NodeEditorMetadataParser.parse(updated.metadata.nodeEditorMetadata)
        assertEquals(150f, metadata.statePositions["Idle"]!!.x, 0.01f)

        // Undo should restore
        val restored = cmd.undo(updated)!!
        val restoredMetadata = NodeEditorMetadataParser.parse(restored.metadata.nodeEditorMetadata)
        assertFalse(restoredMetadata.statePositions.containsKey("Idle"))
    }

    @Test
    fun `RenameStateCommand updates graph after rediscovery`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle")))
            )
        )
        val cmd = RenameStateCommand("Combat", "Battle")
        val renamed = cmd.execute(role)!!

        val discovery = StateDiscovery.discover(renamed)
        assertTrue(discovery.states.any { it.name == "Battle" })
        assertFalse(discovery.states.any { it.name == "Combat" })

        val graph = StateGraphBuilder.build(renamed, discovery, emptyList(), emptyMap())
        assertNotNull(graph.nodeByName("Battle"))
        assertNull(graph.nodeByName("Combat"))
        assertTrue(graph.edges.any { it.toState == "Battle" })
    }

    @Test
    fun `editor state lifecycle with canvas commands`() {
        val editorState = NpcEditorState(registry)
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle")))
            )
        )
        editorState.setRole(role)

        // Move a node
        editorState.executeCommand(SetNodePositionCommand("Idle", SerializableOffset(100f, 200f)))
        assertTrue(editorState.isDirty.value)

        // Undo should clear dirty
        editorState.undo()
        // After undo, the role should not have the position
        val metadata = NodeEditorMetadataParser.parse(editorState.role.value!!.metadata.nodeEditorMetadata)
        assertFalse(metadata.statePositions.containsKey("Idle"))
    }
}
