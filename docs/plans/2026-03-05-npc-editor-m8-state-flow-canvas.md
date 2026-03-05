# NPC Editor M8: State Flow Canvas — Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Build a canvas-based state flow graph as a switchable center panel view for Abstract/Generic NPC files, with full interactivity: click-to-navigate, drag-to-reposition, zoom/pan, right-click context menus, and transition visibility toggles.

**Architecture:** Precomputed `StateGraph` intermediate representation derived from `StateDiscovery` + instruction tree scanning. `StateGraphLayout` auto-positions via BFS from start state. `StateGraphPainter` renders onto Compose Canvas. Positions persist in `$NodeEditorMetadata` JSON fields. View toggle lives in `TemplateEditor` as local Compose state.

**Tech Stack:** Kotlin, Compose Desktop (Canvas/DrawScope), Jewel, JUnit 4

**Design doc:** `docs/plans/2026-03-05-npc-editor-m8-design.md`

---

## Task 1: NodeEditorMetadata Model & Parser

Typed model for `$NodeEditorMetadata` positions, replacing the raw `JsonElement?` on `EditorMetadata`.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/NodeEditorMetadata.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/NodeEditorMetadataParser.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/NodeEditorMetadataParserTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.NodeEditorMetadata
import com.hyve.npc.model.SerializableOffset
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class NodeEditorMetadataParserTest {

    @Test
    fun `parse null returns empty metadata`() {
        val result = NodeEditorMetadataParser.parse(null)
        assertTrue(result.statePositions.isEmpty())
    }

    @Test
    fun `parse valid JSON extracts positions`() {
        val json = buildJsonObject {
            putJsonObject("StatePositions") {
                putJsonObject("Idle") {
                    put("X", 100.0)
                    put("Y", 200.0)
                }
                putJsonObject("Combat") {
                    put("X", 380.0)
                    put("Y", 200.0)
                }
            }
        }
        val result = NodeEditorMetadataParser.parse(json)
        assertEquals(2, result.statePositions.size)
        assertEquals(100f, result.statePositions["Idle"]!!.x, 0.01f)
        assertEquals(200f, result.statePositions["Idle"]!!.y, 0.01f)
        assertEquals(380f, result.statePositions["Combat"]!!.x, 0.01f)
    }

    @Test
    fun `serialize produces PascalCase JSON`() {
        val metadata = NodeEditorMetadata(
            statePositions = mapOf(
                "Idle" to SerializableOffset(100f, 200f),
                "Combat" to SerializableOffset(380f, 200f)
            )
        )
        val json = NodeEditorMetadataParser.serialize(metadata)
        val obj = json.jsonObject
        val positions = obj["StatePositions"]!!.jsonObject
        assertEquals(100.0, positions["Idle"]!!.jsonObject["X"]!!.jsonPrimitive.double, 0.01)
        assertEquals(200.0, positions["Idle"]!!.jsonObject["Y"]!!.jsonPrimitive.double, 0.01)
    }

    @Test
    fun `round-trip preserves positions`() {
        val original = NodeEditorMetadata(
            statePositions = mapOf(
                "Idle" to SerializableOffset(100f, 200f),
                "Combat.Chase" to SerializableOffset(380f, 320f)
            )
        )
        val json = NodeEditorMetadataParser.serialize(original)
        val parsed = NodeEditorMetadataParser.parse(json)
        assertEquals(original, parsed)
    }

    @Test
    fun `parse malformed JSON returns empty metadata`() {
        val json = JsonPrimitive("not an object")
        val result = NodeEditorMetadataParser.parse(json)
        assertTrue(result.statePositions.isEmpty())
    }

    @Test
    fun `parse JSON missing StatePositions returns empty`() {
        val json = buildJsonObject { put("Other", "stuff") }
        val result = NodeEditorMetadataParser.parse(json)
        assertTrue(result.statePositions.isEmpty())
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.NodeEditorMetadataParserTest"`
Expected: FAIL — classes do not exist

**Step 3: Write the data model**

```kotlin
// plugins/hyve-npc/src/com/hyve/npc/model/NodeEditorMetadata.kt
package com.hyve.npc.model

/**
 * Typed representation of $NodeEditorMetadata.StatePositions from NPC JSON files.
 * Stores canvas positions for state graph nodes.
 */
data class NodeEditorMetadata(
    val statePositions: Map<String, SerializableOffset> = emptyMap()
)

data class SerializableOffset(
    val x: Float,
    val y: Float
)
```

**Step 4: Write the parser**

```kotlin
// plugins/hyve-npc/src/com/hyve/npc/state/NodeEditorMetadataParser.kt
package com.hyve.npc.state

import com.hyve.npc.model.NodeEditorMetadata
import com.hyve.npc.model.SerializableOffset
import kotlinx.serialization.json.*

/**
 * Converts between the raw JsonElement stored in EditorMetadata.nodeEditorMetadata
 * and the typed NodeEditorMetadata model. PascalCase keys match Hytale conventions.
 */
object NodeEditorMetadataParser {

    fun parse(json: JsonElement?): NodeEditorMetadata {
        if (json == null || json !is JsonObject) return NodeEditorMetadata()
        val positionsObj = json["StatePositions"]
        if (positionsObj == null || positionsObj !is JsonObject) return NodeEditorMetadata()

        val positions = mutableMapOf<String, SerializableOffset>()
        for ((name, value) in positionsObj) {
            if (value !is JsonObject) continue
            val x = value["X"]?.jsonPrimitive?.floatOrNull ?: continue
            val y = value["Y"]?.jsonPrimitive?.floatOrNull ?: continue
            positions[name] = SerializableOffset(x, y)
        }
        return NodeEditorMetadata(statePositions = positions)
    }

    fun serialize(metadata: NodeEditorMetadata): JsonElement {
        return buildJsonObject {
            putJsonObject("StatePositions") {
                for ((name, offset) in metadata.statePositions) {
                    putJsonObject(name) {
                        put("X", offset.x.toDouble())
                        put("Y", offset.y.toDouble())
                    }
                }
            }
        }
    }
}
```

**Step 5: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.NodeEditorMetadataParserTest"`
Expected: PASS (6 tests)

**Step 6: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/model/NodeEditorMetadata.kt \
        plugins/hyve-npc/src/com/hyve/npc/state/NodeEditorMetadataParser.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/NodeEditorMetadataParserTest.kt
git commit -m "feat(npc): NodeEditorMetadata model and parser for state graph positions"
```

---

## Task 2: StateGraph Data Model

Pure data classes for the graph intermediate representation. No behavior to test — just data containers.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/StateGraph.kt`

**Step 1: Write the data model**

```kotlin
package com.hyve.npc.state

import androidx.compose.ui.geometry.Offset

/**
 * A node in the state flow graph representing a discovered implicit state.
 */
data class StateGraphNode(
    val name: String,
    val parentGroup: String?,
    val isStartState: Boolean,
    val isBusyState: Boolean,
    val hasGetter: Boolean,
    val hasSetter: Boolean,
    val position: Offset,
    val issues: List<ValidationIssue>
)

/**
 * A directed edge representing a state transition.
 * Extracted from instructions that have a State sensor AND a State action.
 */
data class StateGraphEdge(
    val fromState: String,
    val toState: String,
    val label: String,
    val sourcePath: InstructionPath,
    val isInternal: Boolean
)

/**
 * The complete state flow graph, precomputed from an NpcRole.
 * Nodes are positioned, edges carry source instruction paths,
 * groups cluster sub-states under their parent.
 */
data class StateGraph(
    val nodes: List<StateGraphNode>,
    val edges: List<StateGraphEdge>,
    val groups: Map<String, List<StateGraphNode>>
) {
    companion object {
        val EMPTY = StateGraph(emptyList(), emptyList(), emptyMap())
    }

    fun nodeByName(name: String): StateGraphNode? = nodes.firstOrNull { it.name == name }
}
```

**Step 2: Verify it compiles**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/StateGraph.kt
git commit -m "feat(npc): StateGraph data model for state flow canvas"
```

---

## Task 3: StateGraphBuilder

Transforms `NpcRole` + `StateDiscoveryResult` + validation issues into a `StateGraph`. The key logic: scanning instruction trees to extract transition edges.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/StateGraphBuilder.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/StateGraphBuilderTest.kt`

**Step 1: Write the failing tests**

```kotlin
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
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.StateGraphBuilderTest"`
Expected: FAIL — `StateGraphBuilder` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

import androidx.compose.ui.geometry.Offset
import com.hyve.npc.model.*

/**
 * Builds a StateGraph from an NpcRole by scanning the instruction tree for
 * state transitions (instructions with State sensor + State action pairs).
 */
object StateGraphBuilder {

    fun build(
        role: NpcRole,
        discovery: StateDiscoveryResult,
        issues: List<ValidationIssue>,
        savedPositions: Map<String, Offset>
    ): StateGraph {
        if (discovery.states.isEmpty()) return StateGraph.EMPTY

        val edges = mutableListOf<StateGraphEdge>()

        // Extract edges from main instructions
        role.instructions.forEachIndexed { i, inst ->
            val path = InstructionPath(InstructionRoot.MAIN, listOf(i))
            collectEdges(inst, path, edges)
        }
        // Extract from interaction instruction
        role.interactionInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.INTERACTION, emptyList())
            collectEdges(inst, path, edges)
        }
        // Extract from death instruction
        role.deathInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.DEATH, emptyList())
            collectEdges(inst, path, edges)
        }

        // Build nodes
        val nodes = discovery.states.map { state ->
            val parentGroup = if (state.name.contains('.')) state.name.substringBefore('.') else null
            StateGraphNode(
                name = state.name,
                parentGroup = parentGroup,
                isStartState = state.isStartState,
                isBusyState = state.isBusyState,
                hasGetter = state.hasGetter,
                hasSetter = state.hasSetter,
                position = savedPositions[state.name] ?: Offset.Zero,
                issues = issues.filter { it.stateName == state.name }
            )
        }

        // Build groups (sub-states clustered under parent)
        val groups = nodes
            .filter { it.parentGroup != null }
            .groupBy { it.parentGroup!! }

        return StateGraph(nodes = nodes, edges = edges, groups = groups)
    }

    private fun collectEdges(
        inst: Instruction,
        path: InstructionPath,
        edges: MutableList<StateGraphEdge>
    ) {
        val sensorStates = extractSensorStates(inst.sensor)
        val actionStates = extractActionStates(inst.actions)

        if (sensorStates.isNotEmpty() && actionStates.isNotEmpty()) {
            val label = formatSensorLabel(inst.sensor)
            for (from in sensorStates) {
                for (to in actionStates) {
                    edges.add(StateGraphEdge(
                        fromState = from,
                        toState = to,
                        label = label,
                        sourcePath = path,
                        isInternal = sameGroup(from, to)
                    ))
                }
            }
        }

        // Recurse into nested instructions
        inst.instructions.forEachIndexed { i, child ->
            collectEdges(child, path.child(i), edges)
        }
    }

    private fun extractSensorStates(sensor: Sensor?): List<String> = when (sensor) {
        is Sensor.State -> listOf(sensor.state)
        is Sensor.And -> sensor.sensors.flatMap { extractSensorStates(it) }
        is Sensor.Or -> sensor.sensors.flatMap { extractSensorStates(it) }
        is Sensor.Not -> extractSensorStates(sensor.sensor)
        else -> emptyList()
    }

    private fun extractActionStates(actions: List<Action>): List<String> =
        actions.mapNotNull { action ->
            when (action) {
                is Action.State -> action.state
                is Action.ParentState -> action.state
                else -> null
            }
        }

    private fun formatSensorLabel(sensor: Sensor?): String = when (sensor) {
        is Sensor.State -> "State \"${sensor.state}\""
        is Sensor.And -> "And (${sensor.sensors.size})"
        is Sensor.Or -> "Or (${sensor.sensors.size})"
        is Sensor.Not -> "Not"
        is Sensor.Generic -> sensor.type
        is Sensor.Reference -> "Ref: ${sensor.reference}"
        null -> ""
    }

    private fun sameGroup(a: String, b: String): Boolean {
        val groupA = if (a.contains('.')) a.substringBefore('.') else null
        val groupB = if (b.contains('.')) b.substringBefore('.') else null
        return groupA != null && groupA == groupB
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.StateGraphBuilderTest"`
Expected: PASS (10 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/StateGraphBuilder.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/StateGraphBuilderTest.kt
git commit -m "feat(npc): StateGraphBuilder extracts transition edges from instruction tree"
```

---

## Task 4: StateGraphLayout

BFS layered auto-layout algorithm. Pure function from graph + saved positions to complete position map.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/StateGraphLayout.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/StateGraphLayoutTest.kt`

**Step 1: Write the failing tests**

```kotlin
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
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.StateGraphLayoutTest"`
Expected: FAIL — `StateGraphLayout` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

import androidx.compose.ui.geometry.Offset

/**
 * Computes canvas positions for state graph nodes via BFS layered layout.
 *
 * Start state at layer 0, each reachable state one layer further.
 * Unreachable states appended to the rightmost layer + 1.
 * Sub-states positioned vertically within their parent group.
 */
object StateGraphLayout {

    private const val LAYER_SPACING = 280f
    private const val NODE_SPACING = 120f
    private const val INITIAL_X = 60f
    private const val INITIAL_Y = 60f

    fun layout(graph: StateGraph, savedPositions: Map<String, Offset>): Map<String, Offset> {
        if (graph.nodes.isEmpty()) return emptyMap()

        val result = mutableMapOf<String, Offset>()

        // Pass through saved positions
        for (node in graph.nodes) {
            val saved = savedPositions[node.name]
            if (saved != null && saved != Offset.Zero) {
                result[node.name] = saved
            }
        }

        // Find nodes that need auto-layout
        val needsLayout = graph.nodes.filter { it.name !in result }
        if (needsLayout.isEmpty()) return result

        // BFS from start state to assign layers
        val layers = assignLayers(graph)

        // Position nodes by layer
        val layerGroups = needsLayout.groupBy { layers[it.name] ?: Int.MAX_VALUE }
        val sortedLayers = layerGroups.keys.sorted()

        for (layer in sortedLayers) {
            val nodesInLayer = layerGroups[layer] ?: continue
            // Sort: top-level states first, then sub-states grouped under parent
            val sorted = nodesInLayer.sortedWith(
                compareBy<StateGraphNode> { it.parentGroup ?: "" }
                    .thenBy { it.name }
            )
            val x = INITIAL_X + layer * LAYER_SPACING
            sorted.forEachIndexed { i, node ->
                val y = INITIAL_Y + i * NODE_SPACING
                result[node.name] = Offset(x, y)
            }
        }

        return result
    }

    private fun assignLayers(graph: StateGraph): Map<String, Int> {
        val layers = mutableMapOf<String, Int>()

        // Find start state
        val startNode = graph.nodes.firstOrNull { it.isStartState }
        if (startNode == null) {
            // No start state — assign layers sequentially by name
            graph.nodes.sortedBy { it.name }.forEachIndexed { i, node ->
                layers[node.name] = i
            }
            return layers
        }

        // BFS from start state
        val queue = ArrayDeque<String>()
        queue.add(startNode.name)
        layers[startNode.name] = 0

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val currentLayer = layers[current]!!
            val neighbors = graph.edges
                .filter { it.fromState == current }
                .map { it.toState }
                .distinct()

            for (neighbor in neighbors) {
                if (neighbor !in layers) {
                    layers[neighbor] = currentLayer + 1
                    queue.add(neighbor)
                }
            }
        }

        // Assign unreachable nodes to max layer + 1
        val maxLayer = layers.values.maxOrNull() ?: 0
        for (node in graph.nodes) {
            if (node.name !in layers) {
                layers[node.name] = maxLayer + 1
            }
        }

        return layers
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.StateGraphLayoutTest"`
Expected: PASS (8 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/StateGraphLayout.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/StateGraphLayoutTest.kt
git commit -m "feat(npc): StateGraphLayout with BFS layered auto-layout"
```

---

## Task 5: SetNodePositionCommand & RenameStateCommand

Commands for canvas interactions — drag repositioning and state renaming.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/SetNodePositionCommand.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/RenameStateCommand.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/CanvasCommandsTest.kt`

**Step 1: Write the failing tests**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class CanvasCommandsTest {

    // --- SetNodePositionCommand ---

    @Test
    fun `set node position writes to metadata`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val cmd = SetNodePositionCommand("Idle", SerializableOffset(100f, 200f))
        val result = cmd.execute(role)

        val metadata = NodeEditorMetadataParser.parse(result.metadata.nodeEditorMetadata)
        assertEquals(100f, metadata.statePositions["Idle"]!!.x, 0.01f)
        assertEquals(200f, metadata.statePositions["Idle"]!!.y, 0.01f)
    }

    @Test
    fun `set node position undo restores previous`() {
        // Start with Idle at (50, 75)
        val initial = NodeEditorMetadata(
            statePositions = mapOf("Idle" to SerializableOffset(50f, 75f))
        )
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            metadata = EditorMetadata(nodeEditorMetadata = NodeEditorMetadataParser.serialize(initial))
        )
        val cmd = SetNodePositionCommand("Idle", SerializableOffset(100f, 200f))

        val after = cmd.execute(role)
        val restored = cmd.undo(after)

        val metadata = NodeEditorMetadataParser.parse(restored.metadata.nodeEditorMetadata)
        assertEquals(50f, metadata.statePositions["Idle"]!!.x, 0.01f)
        assertEquals(75f, metadata.statePositions["Idle"]!!.y, 0.01f)
    }

    @Test
    fun `set node position preserves other positions`() {
        val initial = NodeEditorMetadata(
            statePositions = mapOf("Combat" to SerializableOffset(300f, 400f))
        )
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            metadata = EditorMetadata(nodeEditorMetadata = NodeEditorMetadataParser.serialize(initial))
        )
        val cmd = SetNodePositionCommand("Idle", SerializableOffset(100f, 200f))
        val result = cmd.execute(role)

        val metadata = NodeEditorMetadataParser.parse(result.metadata.nodeEditorMetadata)
        assertEquals(2, metadata.statePositions.size)
        assertEquals(300f, metadata.statePositions["Combat"]!!.x, 0.01f)
    }

    @Test
    fun `set node position merge key includes state name`() {
        val cmd = SetNodePositionCommand("Idle", SerializableOffset(100f, 200f))
        assertEquals("node-position:Idle", cmd.mergeKey)
    }

    // --- RenameStateCommand ---

    @Test
    fun `rename state in State sensor`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("OldName"), actions = listOf(Action.State("Other")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)

        val sensor = result.instructions[0].sensor as Sensor.State
        assertEquals("NewName", sensor.state)
    }

    @Test
    fun `rename state in State action`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("Other"), actions = listOf(Action.State("OldName")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)

        val action = result.instructions[0].actions[0] as Action.State
        assertEquals("NewName", action.state)
    }

    @Test
    fun `rename state in ParentState action`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(actions = listOf(Action.ParentState("OldName")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)

        val action = result.instructions[0].actions[0] as Action.ParentState
        assertEquals("NewName", action.state)
    }

    @Test
    fun `rename state in startState`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("OldName")
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)

        assertEquals("NewName", (result.startState as ComputeValue.Literal).value)
    }

    @Test
    fun `rename state in busyStates`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            busyStates = listOf("OldName", "Other")
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)

        assertEquals(listOf("NewName", "Other"), result.busyStates)
    }

    @Test
    fun `rename state in state transitions`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            stateTransitions = listOf(
                StateTransition(states = listOf(StateTransitionEntry("OldName", "Other")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)

        assertEquals("NewName", result.stateTransitions[0].states[0].from)
    }

    @Test
    fun `rename state in compound And sensor`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.And(listOf(
                    Sensor.State("OldName"),
                    Sensor.Generic("Mob", emptyMap())
                )))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)

        val and = result.instructions[0].sensor as Sensor.And
        val state = and.sensors[0] as Sensor.State
        assertEquals("NewName", state.state)
    }

    @Test
    fun `rename state undo restores original name`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("OldName"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("OldName"), actions = listOf(Action.State("OldName")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val after = cmd.execute(role)
        val restored = cmd.undo(after)

        assertEquals("OldName", (restored.startState as ComputeValue.Literal).value)
        assertEquals("OldName", (restored.instructions[0].sensor as Sensor.State).state)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.CanvasCommandsTest"`
Expected: FAIL — classes do not exist

**Step 3: Write SetNodePositionCommand**

```kotlin
package com.hyve.npc.state

import com.hyve.common.undo.UndoableCommand
import com.hyve.npc.model.EditorMetadata
import com.hyve.npc.model.NpcRole
import com.hyve.npc.model.SerializableOffset

/**
 * Updates the $NodeEditorMetadata position for a state node on the canvas.
 * Merge support coalesces rapid drag events during a single gesture.
 */
class SetNodePositionCommand(
    val stateName: String,
    val newPosition: SerializableOffset
) : NpcEditCommand {

    override val description: String get() = "Move state node '$stateName'"
    override val affectedPath: InstructionPath? get() = null
    val mergeKey: String get() = "node-position:$stateName"

    private var previousPosition: SerializableOffset? = null

    override fun execute(state: NpcRole): NpcRole {
        val current = NodeEditorMetadataParser.parse(state.metadata.nodeEditorMetadata)
        previousPosition = current.statePositions[stateName]
        val updated = current.copy(
            statePositions = current.statePositions + (stateName to newPosition)
        )
        return state.copy(
            metadata = state.metadata.copy(
                nodeEditorMetadata = NodeEditorMetadataParser.serialize(updated)
            )
        )
    }

    override fun undo(state: NpcRole): NpcRole {
        val current = NodeEditorMetadataParser.parse(state.metadata.nodeEditorMetadata)
        val restored = if (previousPosition != null) {
            current.copy(statePositions = current.statePositions + (stateName to previousPosition!!))
        } else {
            current.copy(statePositions = current.statePositions - stateName)
        }
        return state.copy(
            metadata = state.metadata.copy(
                nodeEditorMetadata = NodeEditorMetadataParser.serialize(restored)
            )
        )
    }

    override fun canMergeWith(other: UndoableCommand<NpcRole>): Boolean =
        other is SetNodePositionCommand && other.stateName == stateName

    override fun mergeWith(other: UndoableCommand<NpcRole>): UndoableCommand<NpcRole>? {
        if (other !is SetNodePositionCommand || other.stateName != stateName) return null
        val merged = SetNodePositionCommand(stateName, other.newPosition)
        merged.previousPosition = this.previousPosition
        return merged
    }
}
```

**Step 4: Write RenameStateCommand**

```kotlin
package com.hyve.npc.state

import com.hyve.common.undo.UndoableCommand
import com.hyve.npc.model.*

/**
 * Renames a state across all sensors, actions, state transitions, startState,
 * and busyStates in the NPC role. Undo reverses by renaming back.
 */
class RenameStateCommand(
    val oldName: String,
    val newName: String
) : NpcEditCommand {

    override val description: String get() = "Rename state '$oldName' to '$newName'"
    override val affectedPath: InstructionPath? get() = null

    override fun execute(state: NpcRole): NpcRole = renameInRole(state, oldName, newName)

    override fun undo(state: NpcRole): NpcRole = renameInRole(state, newName, oldName)

    private fun renameInRole(role: NpcRole, from: String, to: String): NpcRole {
        return role.copy(
            startState = renameInCompute(role.startState, from, to),
            busyStates = role.busyStates.map { if (it == from) to else it },
            instructions = role.instructions.map { renameInInstruction(it, from, to) },
            interactionInstruction = role.interactionInstruction?.let { renameInInstruction(it, from, to) },
            deathInstruction = role.deathInstruction?.let { renameInInstruction(it, from, to) },
            stateTransitions = role.stateTransitions.map { renameInTransition(it, from, to) }
        )
    }

    private fun renameInInstruction(inst: Instruction, from: String, to: String): Instruction {
        return inst.copy(
            sensor = inst.sensor?.let { renameInSensor(it, from, to) },
            actions = inst.actions.map { renameInAction(it, from, to) },
            instructions = inst.instructions.map { renameInInstruction(it, from, to) }
        )
    }

    private fun renameInSensor(sensor: Sensor, from: String, to: String): Sensor = when (sensor) {
        is Sensor.State -> if (sensor.state == from) sensor.copy(state = to) else sensor
        is Sensor.And -> sensor.copy(sensors = sensor.sensors.map { renameInSensor(it, from, to) })
        is Sensor.Or -> sensor.copy(sensors = sensor.sensors.map { renameInSensor(it, from, to) })
        is Sensor.Not -> sensor.copy(sensor = renameInSensor(sensor.sensor, from, to))
        else -> sensor
    }

    private fun renameInAction(action: Action, from: String, to: String): Action = when (action) {
        is Action.State -> if (action.state == from) action.copy(state = to) else action
        is Action.ParentState -> if (action.state == from) action.copy(state = to) else action
        else -> action
    }

    private fun renameInTransition(transition: StateTransition, from: String, to: String): StateTransition {
        return transition.copy(
            states = transition.states.map { entry ->
                entry.copy(
                    from = if (entry.from == from) to else entry.from,
                    to = if (entry.to == from) to else entry.to
                )
            },
            actions = transition.actions.map { renameInAction(it, from, to) }
        )
    }

    private fun renameInCompute(value: ComputeValue<String>?, from: String, to: String): ComputeValue<String>? {
        if (value == null) return null
        return when (value) {
            is ComputeValue.Literal -> if (value.value == from) ComputeValue.Literal(to) else value
            is ComputeValue.Compute -> value
        }
    }
}
```

**Step 5: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.CanvasCommandsTest"`
Expected: PASS (13 tests)

**Step 6: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/SetNodePositionCommand.kt \
        plugins/hyve-npc/src/com/hyve/npc/state/RenameStateCommand.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/CanvasCommandsTest.kt
git commit -m "feat(npc): SetNodePositionCommand and RenameStateCommand for canvas interactions"
```

---

## Task 6: StateGraphViewState & Hit-Testing

View state for canvas interactions + pure hit-testing logic (testable without Compose rendering).

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/canvas/StateGraphViewState.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/ui/canvas/StateGraphViewStateTest.kt`

**Step 1: Write the failing tests**

```kotlin
package com.hyve.npc.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.hyve.npc.state.*
import org.junit.Assert.*
import org.junit.Test

class StateGraphViewStateTest {

    @Test
    fun `zoom clamps to minimum`() {
        val state = StateGraphViewState()
        state.applyZoom(0.1f, Offset.Zero)
        assertEquals(StateGraphViewState.MIN_ZOOM, state.zoom, 0.01f)
    }

    @Test
    fun `zoom clamps to maximum`() {
        val state = StateGraphViewState()
        state.applyZoom(5.0f, Offset.Zero)
        assertEquals(StateGraphViewState.MAX_ZOOM, state.zoom, 0.01f)
    }

    @Test
    fun `fit to view computes correct zoom and pan`() {
        val state = StateGraphViewState()
        val bounds = Rect(100f, 100f, 500f, 400f) // 400x300 content
        state.fitToView(bounds, canvasWidth = 800f, canvasHeight = 600f)

        // Content is 400x300, canvas is 800x600
        // Zoom should fit content with padding
        assertTrue(state.zoom > 0.5f)
        assertTrue(state.zoom <= 2.0f)
    }

    @Test
    fun `fit to view empty bounds resets to default`() {
        val state = StateGraphViewState()
        state.zoom = 2.5f
        state.fitToView(Rect.Zero, canvasWidth = 800f, canvasHeight = 600f)

        assertEquals(1.0f, state.zoom, 0.01f)
        assertEquals(Offset.Zero, state.panOffset)
    }

    @Test
    fun `node hit test finds node at point`() {
        val node = StateGraphNode(
            name = "Idle", parentGroup = null,
            isStartState = true, isBusyState = false,
            hasGetter = true, hasSetter = true,
            position = Offset(100f, 100f),
            issues = emptyList()
        )
        val result = StateGraphHitTest.nodeAtPoint(
            point = Offset(150f, 120f),
            nodes = listOf(node),
            zoom = 1.0f,
            panOffset = Offset.Zero
        )
        assertEquals("Idle", result?.name)
    }

    @Test
    fun `node hit test misses when outside bounds`() {
        val node = StateGraphNode(
            name = "Idle", parentGroup = null,
            isStartState = true, isBusyState = false,
            hasGetter = true, hasSetter = true,
            position = Offset(100f, 100f),
            issues = emptyList()
        )
        val result = StateGraphHitTest.nodeAtPoint(
            point = Offset(500f, 500f),
            nodes = listOf(node),
            zoom = 1.0f,
            panOffset = Offset.Zero
        )
        assertNull(result)
    }

    @Test
    fun `node hit test accounts for zoom and pan`() {
        val node = StateGraphNode(
            name = "Idle", parentGroup = null,
            isStartState = true, isBusyState = false,
            hasGetter = true, hasSetter = true,
            position = Offset(100f, 100f),
            issues = emptyList()
        )
        // At 2x zoom with pan (50, 50), the node renders at (100*2+50, 100*2+50) = (250, 250)
        val result = StateGraphHitTest.nodeAtPoint(
            point = Offset(300f, 270f),
            nodes = listOf(node),
            zoom = 2.0f,
            panOffset = Offset(50f, 50f)
        )
        assertEquals("Idle", result?.name)
    }

    @Test
    fun `edge filter ALL returns all edges`() {
        val edges = listOf(
            makeEdge("A", "B", isInternal = false),
            makeEdge("C.X", "C.Y", isInternal = true)
        )
        val filtered = StateGraphViewState.filterEdges(edges, EdgeFilter.ALL, null)
        assertEquals(2, filtered.size)
    }

    @Test
    fun `edge filter CROSS_GROUP hides internal edges`() {
        val edges = listOf(
            makeEdge("A", "B", isInternal = false),
            makeEdge("C.X", "C.Y", isInternal = true)
        )
        val filtered = StateGraphViewState.filterEdges(edges, EdgeFilter.CROSS_GROUP, null)
        assertEquals(1, filtered.size)
        assertFalse(filtered[0].isInternal)
    }

    @Test
    fun `edge filter SELECTED_ONLY shows edges for selected node`() {
        val edges = listOf(
            makeEdge("A", "B", isInternal = false),
            makeEdge("B", "C", isInternal = false),
            makeEdge("C", "A", isInternal = false)
        )
        val filtered = StateGraphViewState.filterEdges(edges, EdgeFilter.SELECTED_ONLY, "B")
        assertEquals(2, filtered.size)
        assertTrue(filtered.all { it.fromState == "B" || it.toState == "B" })
    }

    private fun makeEdge(from: String, to: String, isInternal: Boolean) = StateGraphEdge(
        fromState = from,
        toState = to,
        label = "$from -> $to",
        sourcePath = InstructionPath(InstructionRoot.MAIN, listOf(0)),
        isInternal = isInternal
    )
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.ui.canvas.StateGraphViewStateTest"`
Expected: FAIL — classes do not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.ui.canvas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.hyve.npc.state.StateGraphEdge
import com.hyve.npc.state.StateGraphNode

enum class EdgeFilter { ALL, CROSS_GROUP, SELECTED_ONLY }

/**
 * Mutable state holder for all canvas interaction state.
 * Zoom, pan, selection, hover, drag, edge filter, context menu.
 */
class StateGraphViewState {

    var zoom: Float by mutableStateOf(1.0f)
    var panOffset: Offset by mutableStateOf(Offset.Zero)

    var selectedNode: String? by mutableStateOf(null)
    var hoveredNode: String? by mutableStateOf(null)
    var hoveredEdge: StateGraphEdge? by mutableStateOf(null)

    var isDragging: Boolean by mutableStateOf(false)
    var dragTarget: String? by mutableStateOf(null)
    var dragOffset: Offset by mutableStateOf(Offset.Zero)

    var edgeFilter: EdgeFilter by mutableStateOf(EdgeFilter.ALL)

    var contextMenuNode: String? by mutableStateOf(null)
    var contextMenuPosition: Offset by mutableStateOf(Offset.Zero)

    fun applyZoom(newZoom: Float, focusPoint: Offset) {
        val clamped = newZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (clamped == zoom) return
        // Adjust pan to keep the focus point stable
        val scale = clamped / zoom
        panOffset = focusPoint - (focusPoint - panOffset) * scale
        zoom = clamped
    }

    fun fitToView(bounds: Rect, canvasWidth: Float, canvasHeight: Float) {
        if (bounds == Rect.Zero || bounds.width <= 0f || bounds.height <= 0f) {
            zoom = 1.0f
            panOffset = Offset.Zero
            return
        }

        val padding = 80f
        val scaleX = (canvasWidth - padding * 2) / bounds.width
        val scaleY = (canvasHeight - padding * 2) / bounds.height
        val fitZoom = minOf(scaleX, scaleY).coerceIn(MIN_ZOOM, MAX_ZOOM)

        val centerX = (canvasWidth - bounds.width * fitZoom) / 2f - bounds.left * fitZoom
        val centerY = (canvasHeight - bounds.height * fitZoom) / 2f - bounds.top * fitZoom

        zoom = fitZoom
        panOffset = Offset(centerX, centerY)
    }

    companion object {
        const val MIN_ZOOM = 0.25f
        const val MAX_ZOOM = 3.0f

        fun filterEdges(
            edges: List<StateGraphEdge>,
            filter: EdgeFilter,
            selectedNode: String?
        ): List<StateGraphEdge> = when (filter) {
            EdgeFilter.ALL -> edges
            EdgeFilter.CROSS_GROUP -> edges.filter { !it.isInternal }
            EdgeFilter.SELECTED_ONLY -> {
                if (selectedNode == null) edges
                else edges.filter { it.fromState == selectedNode || it.toState == selectedNode }
            }
        }
    }
}

/** Pure hit-testing logic, separated from rendering for testability. */
object StateGraphHitTest {

    /** Standard node dimensions. */
    const val NODE_WIDTH = 180f
    const val NODE_HEIGHT = 60f

    fun nodeAtPoint(
        point: Offset,
        nodes: List<StateGraphNode>,
        zoom: Float,
        panOffset: Offset
    ): StateGraphNode? {
        // Transform screen point to canvas coordinates
        val canvasPoint = (point - panOffset) / zoom

        return nodes.lastOrNull { node ->
            val rect = Rect(
                node.position.x,
                node.position.y,
                node.position.x + NODE_WIDTH,
                node.position.y + NODE_HEIGHT
            )
            rect.contains(canvasPoint)
        }
    }

    fun edgeAtPoint(
        point: Offset,
        edges: List<StateGraphEdge>,
        nodePositions: Map<String, Offset>,
        zoom: Float,
        panOffset: Offset,
        threshold: Float = 6f
    ): StateGraphEdge? {
        val canvasPoint = (point - panOffset) / zoom

        return edges.firstOrNull { edge ->
            val from = nodePositions[edge.fromState] ?: return@firstOrNull false
            val to = nodePositions[edge.toState] ?: return@firstOrNull false

            // Approximate: check distance from point to line segment between node centers
            val start = Offset(from.x + NODE_WIDTH, from.y + NODE_HEIGHT / 2)
            val end = Offset(to.x, to.y + NODE_HEIGHT / 2)
            distanceToSegment(canvasPoint, start, end) < threshold / zoom
        }
    }

    private fun distanceToSegment(point: Offset, a: Offset, b: Offset): Float {
        val ab = b - a
        val ap = point - a
        val lengthSq = ab.x * ab.x + ab.y * ab.y
        if (lengthSq == 0f) return distance(point, a)

        val t = ((ap.x * ab.x + ap.y * ab.y) / lengthSq).coerceIn(0f, 1f)
        val projection = Offset(a.x + t * ab.x, a.y + t * ab.y)
        return distance(point, projection)
    }

    private fun distance(a: Offset, b: Offset): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.ui.canvas.StateGraphViewStateTest"`
Expected: PASS (11 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/canvas/StateGraphViewState.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/ui/canvas/StateGraphViewStateTest.kt
git commit -m "feat(npc): StateGraphViewState with zoom/pan/filter and hit-testing"
```

---

## Task 7: StateGraphPainter

Canvas rendering. Draws nodes, edges, labels, badges, selection, and hover highlights. This is Compose DrawScope code — testing focuses on hit-testing (already in Task 6) and visual correctness is verified manually.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/canvas/StateGraphPainter.kt`

**Step 1: Write the painter**

```kotlin
package com.hyve.npc.ui.canvas

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import com.hyve.npc.state.*
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the state flow graph onto a Compose Canvas.
 *
 * Draw order: edges -> group backgrounds -> nodes -> labels -> badges.
 * Selected elements draw last to appear on top.
 */
class StateGraphPainter(
    private val textMeasurer: TextMeasurer,
    private val nodeColor: Color,
    private val startNodeColor: Color,
    private val busyNodeColor: Color,
    private val edgeColor: Color,
    private val textColor: Color,
    private val selectedColor: Color,
    private val hoverColor: Color,
    private val errorColor: Color,
    private val warningColor: Color,
    private val successColor: Color,
    private val surfaceColor: Color,
    private val groupBgColor: Color
) {

    fun draw(scope: DrawScope, graph: StateGraph, viewState: StateGraphViewState) {
        with(scope) {
            // Apply camera transform
            drawContext.transform.translate(viewState.panOffset.x, viewState.panOffset.y)
            drawContext.transform.scale(viewState.zoom, viewState.zoom)

            // 1. Draw edges
            val visibleEdges = StateGraphViewState.filterEdges(
                graph.edges, viewState.edgeFilter, viewState.selectedNode
            )
            val positions = graph.nodes.associate { it.name to resolvePosition(it, viewState) }
            for (edge in visibleEdges) {
                val isHovered = viewState.hoveredEdge == edge
                drawEdge(edge, positions, isHovered)
            }

            // 2. Draw group backgrounds
            for ((groupName, children) in graph.groups) {
                drawGroupBackground(groupName, children, viewState)
            }

            // 3. Draw nodes
            for (node in graph.nodes) {
                val isSelected = node.name == viewState.selectedNode
                val isHovered = node.name == viewState.hoveredNode
                val isDragging = node.name == viewState.dragTarget
                drawNode(node, viewState, isSelected, isHovered, isDragging)
            }

            // Reset transform
            drawContext.transform.scale(1f / viewState.zoom, 1f / viewState.zoom)
            drawContext.transform.translate(-viewState.panOffset.x, -viewState.panOffset.y)
        }
    }

    /** Compute the bounding rect of all nodes for fit-to-view. */
    fun computeBounds(graph: StateGraph, viewState: StateGraphViewState): Rect {
        if (graph.nodes.isEmpty()) return Rect.Zero
        val positions = graph.nodes.map { resolvePosition(it, viewState) }
        val minX = positions.minOf { it.x }
        val minY = positions.minOf { it.y }
        val maxX = positions.maxOf { it.x + StateGraphHitTest.NODE_WIDTH }
        val maxY = positions.maxOf { it.y + StateGraphHitTest.NODE_HEIGHT }
        return Rect(minX, minY, maxX, maxY)
    }

    private fun resolvePosition(node: StateGraphNode, viewState: StateGraphViewState): Offset {
        if (viewState.isDragging && node.name == viewState.dragTarget) {
            return node.position + viewState.dragOffset
        }
        return node.position
    }

    private fun DrawScope.drawNode(
        node: StateGraphNode,
        viewState: StateGraphViewState,
        isSelected: Boolean,
        isHovered: Boolean,
        isDragging: Boolean
    ) {
        val pos = resolvePosition(node, viewState)
        val width = StateGraphHitTest.NODE_WIDTH
        val height = StateGraphHitTest.NODE_HEIGHT

        // Background
        val bgColor = when {
            node.isStartState -> startNodeColor
            node.isBusyState -> busyNodeColor
            else -> nodeColor
        }
        val alpha = if (isDragging) 0.8f else 1.0f

        drawRoundRect(
            color = if (isHovered) hoverColor else bgColor,
            topLeft = pos,
            size = Size(width, height),
            cornerRadius = CornerRadius(8f, 8f),
            alpha = alpha
        )

        // Selection border
        if (isSelected) {
            drawRoundRect(
                color = selectedColor,
                topLeft = pos,
                size = Size(width, height),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(width = 2f)
            )
        }

        // Name label
        val nameLayout = textMeasurer.measure(
            text = node.name,
            style = TextStyle(color = textColor, fontSize = 13.sp)
        )
        drawText(
            textLayoutResult = nameLayout,
            topLeft = Offset(
                pos.x + (width - nameLayout.size.width) / 2,
                pos.y + (height - nameLayout.size.height) / 2
            )
        )

        // Badges (top-right corner)
        var badgeX = pos.x + width - 16f
        if (node.isStartState) {
            val starLayout = textMeasurer.measure("\u2605", TextStyle(fontSize = 10.sp, color = warningColor))
            drawText(starLayout, topLeft = Offset(badgeX, pos.y + 4f))
            badgeX -= 14f
        }
        if (node.isBusyState) {
            val boltLayout = textMeasurer.measure("\u26A1", TextStyle(fontSize = 10.sp, color = warningColor))
            drawText(boltLayout, topLeft = Offset(badgeX, pos.y + 4f))
            badgeX -= 14f
        }

        // Validation dot
        val validationColor = when {
            node.issues.any { it.severity == IssueSeverity.ERROR } -> errorColor
            node.issues.any { it.severity == IssueSeverity.WARNING } -> warningColor
            else -> successColor
        }
        drawCircle(
            color = validationColor,
            radius = 4f,
            center = Offset(pos.x + width - 8f, pos.y + height - 8f)
        )
    }

    private fun DrawScope.drawEdge(
        edge: StateGraphEdge,
        positions: Map<String, Offset>,
        isHovered: Boolean
    ) {
        val fromPos = positions[edge.fromState] ?: return
        val toPos = positions[edge.toState] ?: return

        val nodeWidth = StateGraphHitTest.NODE_WIDTH
        val nodeHeight = StateGraphHitTest.NODE_HEIGHT

        val start = Offset(fromPos.x + nodeWidth, fromPos.y + nodeHeight / 2)
        val end = Offset(toPos.x, toPos.y + nodeHeight / 2)

        // Cubic bezier control points
        val dx = (end.x - start.x) * 0.4f
        val cp1 = Offset(start.x + dx, start.y)
        val cp2 = Offset(end.x - dx, end.y)

        val path = Path().apply {
            moveTo(start.x, start.y)
            cubicTo(cp1.x, cp1.y, cp2.x, cp2.y, end.x, end.y)
        }

        val strokeWidth = if (isHovered) 2.5f else 1.5f
        val pathEffect = if (edge.isInternal) PathEffect.dashPathEffect(floatArrayOf(8f, 4f)) else null

        drawPath(
            path = path,
            color = edgeColor,
            style = Stroke(width = strokeWidth, pathEffect = pathEffect)
        )

        // Arrowhead
        drawArrowhead(end, cp2, edgeColor)

        // Label at midpoint
        val mid = Offset((start.x + end.x) / 2, (start.y + end.y) / 2)
        val labelLayout = textMeasurer.measure(
            edge.label,
            TextStyle(color = textColor, fontSize = 10.sp)
        )
        val pillRect = Rect(
            mid.x - labelLayout.size.width / 2f - 4f,
            mid.y - labelLayout.size.height / 2f - 2f,
            mid.x + labelLayout.size.width / 2f + 4f,
            mid.y + labelLayout.size.height / 2f + 2f
        )
        drawRoundRect(
            color = surfaceColor,
            topLeft = Offset(pillRect.left, pillRect.top),
            size = Size(pillRect.width, pillRect.height),
            cornerRadius = CornerRadius(4f, 4f),
            alpha = if (isHovered) 1f else 0.85f
        )
        drawText(
            textLayoutResult = labelLayout,
            topLeft = Offset(mid.x - labelLayout.size.width / 2f, mid.y - labelLayout.size.height / 2f)
        )
    }

    private fun DrawScope.drawArrowhead(tip: Offset, control: Offset, color: Color) {
        val angle = atan2(tip.y - control.y, tip.x - control.x)
        val arrowSize = 8f
        val a1 = angle + Math.toRadians(150.0).toFloat()
        val a2 = angle - Math.toRadians(150.0).toFloat()
        val p1 = Offset(tip.x + arrowSize * cos(a1), tip.y + arrowSize * sin(a1))
        val p2 = Offset(tip.x + arrowSize * cos(a2), tip.y + arrowSize * sin(a2))
        val arrowPath = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            close()
        }
        drawPath(arrowPath, color = color)
    }

    private fun DrawScope.drawGroupBackground(
        groupName: String,
        children: List<StateGraphNode>,
        viewState: StateGraphViewState
    ) {
        if (children.isEmpty()) return
        val positions = children.map { resolvePosition(it, viewState) }
        val padding = 20f
        val minX = positions.minOf { it.x } - padding
        val minY = positions.minOf { it.y } - padding - 24f // extra for header
        val maxX = positions.maxOf { it.x + StateGraphHitTest.NODE_WIDTH } + padding
        val maxY = positions.maxOf { it.y + StateGraphHitTest.NODE_HEIGHT } + padding

        drawRoundRect(
            color = groupBgColor,
            topLeft = Offset(minX, minY),
            size = Size(maxX - minX, maxY - minY),
            cornerRadius = CornerRadius(12f, 12f)
        )

        val headerLayout = textMeasurer.measure(
            groupName,
            TextStyle(color = textColor, fontSize = 11.sp)
        )
        drawText(headerLayout, topLeft = Offset(minX + padding, minY + 6f))
    }
}
```

**Step 2: Verify it compiles**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/canvas/StateGraphPainter.kt
git commit -m "feat(npc): StateGraphPainter renders state graph onto Compose Canvas"
```

---

## Task 8: StateFlowCanvas Composable

Top-level canvas composable that wires graph building, layout, rendering, and all pointer interactions.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/canvas/StateFlowCanvas.kt`

**Step 1: Write the composable**

```kotlin
package com.hyve.npc.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.state.*
import org.jetbrains.jewel.ui.component.Text

/**
 * Full-width canvas showing the implicit state machine as a navigable node graph.
 * Switchable center panel view alongside the instruction tree in TemplateEditor.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun StateFlowCanvas(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    onNavigateToInstruction: (InstructionPath) -> Unit,
    onSwitchToInstructions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val discoveredStates by editorState.discoveredStates
    val issues by editorState.validationIssues

    val viewState = remember { StateGraphViewState() }
    val textMeasurer = rememberTextMeasurer()

    val painter = remember(colors) {
        StateGraphPainter(
            textMeasurer = textMeasurer,
            nodeColor = colors.midnight,
            startNodeColor = colors.success.copy(alpha = 0.3f),
            busyNodeColor = colors.warning.copy(alpha = 0.3f),
            edgeColor = colors.textSecondary,
            textColor = colors.textPrimary,
            selectedColor = colors.accent,
            hoverColor = colors.slate,
            errorColor = colors.error,
            warningColor = colors.warning,
            successColor = colors.success,
            surfaceColor = colors.deepNight,
            groupBgColor = colors.midnight.copy(alpha = 0.5f)
        )
    }

    // Derive graph from role
    val discovery = remember(discoveredStates) { StateDiscoveryResult(discoveredStates) }
    val savedPositions = remember(role.metadata.nodeEditorMetadata) {
        val meta = NodeEditorMetadataParser.parse(role.metadata.nodeEditorMetadata)
        meta.statePositions.mapValues { (_, offset) -> Offset(offset.x, offset.y) }
    }

    val graph = remember(role, discoveredStates, issues, savedPositions) {
        val disc = StateDiscovery.discover(role)
        StateGraphBuilder.build(role, disc, issues, savedPositions)
    }

    // Auto-layout for unsaved positions
    val positions = remember(graph, savedPositions) {
        StateGraphLayout.layout(graph, savedPositions)
    }

    // Apply layout positions to graph nodes
    val layoutGraph = remember(graph, positions) {
        graph.copy(nodes = graph.nodes.map { node ->
            val pos = positions[node.name] ?: node.position
            node.copy(position = pos)
        })
    }

    Column(modifier = modifier.fillMaxSize().background(colors.deepNight)) {
        // Toolbar
        CanvasToolbar(
            viewState = viewState,
            onFitToView = {
                val bounds = painter.computeBounds(layoutGraph, viewState)
                // Will be called with actual canvas size from Canvas
                viewState.fitToView(bounds, 800f, 600f) // placeholder, refined in Canvas
            },
            onRelayout = {
                // Trigger full re-layout by clearing saved positions
                val allPositions = StateGraphLayout.layout(layoutGraph, emptyMap())
                for ((name, pos) in allPositions) {
                    editorState.executeCommand(
                        SetNodePositionCommand(name, SerializableOffset(pos.x, pos.y))
                    )
                }
            }
        )

        // Canvas
        Box(modifier = Modifier.fillMaxSize()) {
            var canvasSize by remember { mutableStateOf(Pair(800f, 600f)) }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(layoutGraph) {
                        detectTapGestures(
                            onTap = { offset ->
                                // Hit-test nodes first, then edges
                                val node = StateGraphHitTest.nodeAtPoint(
                                    offset, layoutGraph.nodes, viewState.zoom, viewState.panOffset
                                )
                                if (node != null) {
                                    viewState.selectedNode = node.name
                                    val path = editorState.findStateInstructionPath(node.name)
                                    if (path != null) {
                                        onNavigateToInstruction(path)
                                        onSwitchToInstructions()
                                    }
                                    return@detectTapGestures
                                }

                                val nodePositions = layoutGraph.nodes.associate { it.name to it.position }
                                val visibleEdges = StateGraphViewState.filterEdges(
                                    layoutGraph.edges, viewState.edgeFilter, viewState.selectedNode
                                )
                                val edge = StateGraphHitTest.edgeAtPoint(
                                    offset, visibleEdges, nodePositions,
                                    viewState.zoom, viewState.panOffset
                                )
                                if (edge != null) {
                                    onNavigateToInstruction(edge.sourcePath)
                                    onSwitchToInstructions()
                                    return@detectTapGestures
                                }

                                // Background click — deselect
                                viewState.selectedNode = null
                            }
                        )
                    }
                    .pointerInput(layoutGraph) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val node = StateGraphHitTest.nodeAtPoint(
                                    offset, layoutGraph.nodes, viewState.zoom, viewState.panOffset
                                )
                                if (node != null) {
                                    viewState.isDragging = true
                                    viewState.dragTarget = node.name
                                    viewState.dragOffset = Offset.Zero
                                } else {
                                    // Background drag = pan
                                    viewState.isDragging = false
                                    viewState.dragTarget = null
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (viewState.dragTarget != null) {
                                    viewState.dragOffset += dragAmount / viewState.zoom
                                } else {
                                    viewState.panOffset += dragAmount
                                }
                            },
                            onDragEnd = {
                                val target = viewState.dragTarget
                                if (target != null && viewState.dragOffset != Offset.Zero) {
                                    val node = layoutGraph.nodeByName(target)
                                    if (node != null) {
                                        val newPos = node.position + viewState.dragOffset
                                        editorState.executeCommand(
                                            SetNodePositionCommand(target, SerializableOffset(newPos.x, newPos.y))
                                        )
                                    }
                                }
                                viewState.isDragging = false
                                viewState.dragTarget = null
                                viewState.dragOffset = Offset.Zero
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Scroll -> {
                                        val scrollDelta = event.changes.firstOrNull()?.scrollDelta ?: continue
                                        val position = event.changes.firstOrNull()?.position ?: continue
                                        val zoomFactor = if (scrollDelta.y > 0) 0.9f else 1.1f
                                        viewState.applyZoom(viewState.zoom * zoomFactor, position)
                                        event.changes.forEach { it.consume() }
                                    }
                                    PointerEventType.Move -> {
                                        val position = event.changes.firstOrNull()?.position ?: continue
                                        viewState.hoveredNode = StateGraphHitTest.nodeAtPoint(
                                            position, layoutGraph.nodes, viewState.zoom, viewState.panOffset
                                        )?.name
                                        if (viewState.hoveredNode == null) {
                                            val nodePositions = layoutGraph.nodes.associate { it.name to it.position }
                                            val visibleEdges = StateGraphViewState.filterEdges(
                                                layoutGraph.edges, viewState.edgeFilter, viewState.selectedNode
                                            )
                                            viewState.hoveredEdge = StateGraphHitTest.edgeAtPoint(
                                                position, visibleEdges, nodePositions,
                                                viewState.zoom, viewState.panOffset
                                            )
                                        } else {
                                            viewState.hoveredEdge = null
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                canvasSize = Pair(size.width, size.height)
                painter.draw(this, layoutGraph, viewState)
            }

            // Empty state overlay
            if (layoutGraph.nodes.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No states discovered",
                        style = HyveTypography.placeholder,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun CanvasToolbar(
    viewState: StateGraphViewState,
    onFitToView: () -> Unit,
    onRelayout: () -> Unit
) {
    val colors = HyveThemeColors.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.midnight)
            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Zoom controls
        ToolbarButton("+") { viewState.applyZoom(viewState.zoom * 1.2f, Offset.Zero) }
        ToolbarButton("\u2212") { viewState.applyZoom(viewState.zoom * 0.8f, Offset.Zero) }
        ToolbarButton("Fit", onClick = onFitToView)

        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(1.dp).height(16.dp).background(colors.slate))
        Spacer(Modifier.width(8.dp))

        // Edge filter toggle group
        for (filter in EdgeFilter.entries) {
            val label = when (filter) {
                EdgeFilter.ALL -> "All"
                EdgeFilter.CROSS_GROUP -> "Cross"
                EdgeFilter.SELECTED_ONLY -> "Selected"
            }
            val isActive = viewState.edgeFilter == filter
            Text(
                text = label,
                style = HyveTypography.caption,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = if (isActive) colors.accent else colors.textSecondary,
                modifier = Modifier
                    .clickable { viewState.edgeFilter = filter }
                    .background(if (isActive) colors.deepNight else colors.midnight)
                    .padding(horizontal = HyveSpacing.xs, vertical = 2.dp)
            )
        }

        Spacer(Modifier.weight(1f))

        // Re-layout button
        ToolbarButton("Re-layout", onClick = onRelayout)
    }
}

@Composable
private fun ToolbarButton(label: String, onClick: () -> Unit) {
    val colors = HyveThemeColors.colors
    Text(
        text = label,
        style = HyveTypography.caption,
        color = colors.textSecondary,
        modifier = Modifier
            .clickable(onClick = onClick)
            .background(colors.deepNight)
            .padding(horizontal = HyveSpacing.xs, vertical = 2.dp)
    )
}
```

**Step 2: Verify it compiles**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/canvas/StateFlowCanvas.kt
git commit -m "feat(npc): StateFlowCanvas composable with zoom/pan/drag/click interactions"
```

---

## Task 9: TemplateEditor View Toggle Integration

Wire the `StateFlowCanvas` into `TemplateEditor` with a view toggle segmented control.

**Files:**
- Modify: `plugins/hyve-npc/src/com/hyve/npc/ui/editors/TemplateEditor.kt`

**Step 1: Add CenterView enum and view toggle**

Add above the `TemplateTab` enum:

```kotlin
enum class CenterView { INSTRUCTIONS, STATE_GRAPH }
```

Modify the `TemplateEditor` composable to add a view toggle row above the tab bar and wire `StateFlowCanvas`:

Replace the `Column(modifier = modifier.fillMaxSize())` body with:

```kotlin
@Composable
fun TemplateEditor(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    treeState: InstructionTreeState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var activeTab by remember { mutableStateOf(TemplateTab.INSTRUCTIONS) }
    var centerView by remember { mutableStateOf(CenterView.INSTRUCTIONS) }
    val selectedPath by editorState.selectedPath
    val discoveredStates by editorState.discoveredStates
    val availableParameters = remember(role) { role.parameters.keys }

    Column(modifier = modifier.fillMaxSize()) {
        // View toggle (Instructions vs State Graph)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.midnight)
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (view in CenterView.entries) {
                val label = when (view) {
                    CenterView.INSTRUCTIONS -> "\uD83D\uDCCB Instructions"
                    CenterView.STATE_GRAPH -> "\u25C7 State Graph"
                }
                val isActive = view == centerView
                Text(
                    text = label,
                    style = HyveTypography.caption,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) colors.textPrimary else colors.textSecondary,
                    modifier = Modifier
                        .clickable { centerView = view }
                        .background(if (isActive) colors.deepNight else colors.midnight)
                        .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.xs)
                )
            }
        }

        when (centerView) {
            CenterView.STATE_GRAPH -> {
                StateFlowCanvas(
                    role = role,
                    editorState = editorState,
                    typeRegistry = typeRegistry,
                    onNavigateToInstruction = { path ->
                        editorState.selectInstruction(path)
                        treeState.expandTo(path)
                    },
                    onSwitchToInstructions = { centerView = CenterView.INSTRUCTIONS },
                    modifier = Modifier.fillMaxSize()
                )
            }
            CenterView.INSTRUCTIONS -> {
                // Existing tab bar + tab content
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.deepNight)
                        .padding(horizontal = HyveSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // ... existing tab bar code (unchanged from current TemplateEditor)
                }
                // ... existing tab content (unchanged)
            }
        }
    }
}
```

The full modification preserves ALL existing tab bar and tab content code inside the `CenterView.INSTRUCTIONS` branch. The `CenterView.STATE_GRAPH` branch renders `StateFlowCanvas`. The view toggle row is always visible above both views.

Add import:
```kotlin
import com.hyve.npc.ui.canvas.StateFlowCanvas
```

**Step 2: Verify it compiles**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/editors/TemplateEditor.kt
git commit -m "feat(npc): add State Graph view toggle to TemplateEditor"
```

---

## Task 10: Integration Tests

End-to-end tests verifying graph building from real fixtures, round-trip position persistence, and navigation flow.

**Files:**
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/M8IntegrationTest.kt`

**Step 1: Write the integration tests**

```kotlin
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
        val metadata = com.hyve.npc.model.NodeEditorMetadata(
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
        val updated = cmd.execute(role)

        // Position should be readable
        val metadata = NodeEditorMetadataParser.parse(updated.metadata.nodeEditorMetadata)
        assertEquals(150f, metadata.statePositions["Idle"]!!.x, 0.01f)

        // Undo should restore
        val restored = cmd.undo(updated)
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
        val renamed = cmd.execute(role)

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
```

**Step 2: Run tests**

Run: `./gradlew test --tests "com.hyve.npc.state.M8IntegrationTest"`
Expected: PASS (6 tests)

**Step 3: Commit**

```bash
git add plugins/hyve-npc/testSrc/com/hyve/npc/state/M8IntegrationTest.kt
git commit -m "test(npc): M8 integration tests for state flow canvas lifecycle"
```

---

## Summary

| Task | Component | Tests |
|------|-----------|-------|
| 1 | NodeEditorMetadata model + parser | 6 |
| 2 | StateGraph data model | 0 (data classes) |
| 3 | StateGraphBuilder | 10 |
| 4 | StateGraphLayout | 8 |
| 5 | SetNodePositionCommand + RenameStateCommand | 13 |
| 6 | StateGraphViewState + hit-testing | 11 |
| 7 | StateGraphPainter | 0 (visual, manual verification) |
| 8 | StateFlowCanvas composable | 0 (composition, manual verification) |
| 9 | TemplateEditor view toggle | 0 (UI wiring) |
| 10 | Integration tests | 6 |
| **Total** | | **~54 tests** |
