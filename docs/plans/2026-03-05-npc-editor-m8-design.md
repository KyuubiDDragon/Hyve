# NPC Editor Milestone 8 — State Flow Canvas Design

> **Date**: 2026-03-05
> **Status**: Approved
> **Module**: `plugins/hyve-npc/`
> **Scope**: StateGraph data model, StateGraphLayout, StateGraphPainter, StateFlowCanvas, canvas interactions, $NodeEditorMetadata persistence
> **Depends on**: Milestones 1–7 (domain model, compute expressions, editor state, IntelliJ shell, instruction tree UI, file-type editors & sidebars, right panels & validation)

## Context

Milestones 1–7 built the NPC editor's full instruction tree editing pipeline: domain model, JSON parser/serializer, compute expression system, type registry, editor state with undo/redo, IntelliJ shell, instruction tree UI with drag-drop and property panel, file-type editors (Variant/Template/Component), file tree sidebar, palette panel, and a validation engine with StatesPanel and IssuesPanel in the right sidebar.

The implicit state machine — states emerging from State sensor/action nodes — is currently visible only as a compact list in the StatesPanel. The original design calls for a canvas-based state flow graph as the hybrid differentiator: author behavior in the structured instruction tree, understand and navigate the state machine on a canvas graph.

Milestone 8 builds this canvas as a switchable center panel view alongside the existing instruction tree.

## Approach

**Precomputed graph model.** Build a `StateGraph` intermediate representation derived from `StateDiscoveryResult` + instruction tree scanning. The graph model owns nodes (with positions) and edges (with source instruction paths). Layout and rendering operate on this model, not on the raw NpcRole.

**Flow:** `NpcRole` → `StateDiscovery` → `StateGraphBuilder` → `StateGraph` (nodes + edges + groups) → `StateGraphLayout` (auto-layout for unsaved positions) → `StateGraphPainter` (Canvas rendering)

**Rendering:** Pure Compose Canvas with `DrawScope`. Nodes as rounded rectangles, edges as cubic beziers, text labels. Same pattern as hyve-ui's canvas painter. No external graph library.

**Position persistence:** State node positions stored in `$NodeEditorMetadata` inside the NPC JSON file. Positions travel with the file, matching the Electron app's approach.

## Graph Data Model

The intermediate representation between state discovery and canvas rendering.

### StateGraphNode

```kotlin
data class StateGraphNode(
    val name: String,               // "Idle", "Combat", "Combat.Chase"
    val parentGroup: String?,       // null for top-level, "Combat" for "Combat.Chase"
    val isStartState: Boolean,
    val isBusyState: Boolean,
    val hasGetter: Boolean,
    val hasSetter: Boolean,
    val position: Offset,           // Canvas position (from $NodeEditorMetadata or auto-layout)
    val issues: List<ValidationIssue>
)
```

### StateGraphEdge

```kotlin
data class StateGraphEdge(
    val fromState: String,          // Source state name
    val toState: String,            // Target state name
    val label: String,              // Triggering condition summary (e.g., "Mob (Range: 10)")
    val sourcePath: InstructionPath, // Instruction that produces this transition
    val isInternal: Boolean         // true if both states share same parent group
)
```

### StateGraph

```kotlin
data class StateGraph(
    val nodes: List<StateGraphNode>,
    val edges: List<StateGraphEdge>,
    val groups: Map<String, List<StateGraphNode>>  // Top-level name -> sub-states
)
```

### StateGraphBuilder

`StateGraphBuilder` takes `NpcRole` + `StateDiscoveryResult` + validation issues and produces a `StateGraph`. It scans the instruction tree to extract transition edges — each instruction that has a State sensor AND a State action produces an edge from the sensor state to the action state. The label summarizes the sensor condition.

**Sub-state grouping:** States with dot notation (e.g., `Combat.Chase`, `Combat.Default`) group under their prefix (`Combat`). The group node is a visual container — sub-states render inside it. Top-level states without sub-states are standalone nodes.

```kotlin
object StateGraphBuilder {
    fun build(
        role: NpcRole,
        discovery: StateDiscoveryResult,
        issues: List<ValidationIssue>,
        savedPositions: Map<String, Offset>
    ): StateGraph
}
```

## Layout Engine

`StateGraphLayout` computes positions for nodes that don't have saved positions in `$NodeEditorMetadata`.

### Auto-layout algorithm

Layered graph layout via BFS from the start state:

1. **Layer assignment:** Start state -> layer 0. BFS along edges, each state gets `layer = parent_layer + 1`. States unreachable from start get appended to the rightmost layer + 1.
2. **Vertical ordering within layer:** Sort by name, then group sub-states vertically under their parent group node.
3. **Positioning:** Layers spread horizontally (`X = layer * LAYER_SPACING`), nodes within a layer spread vertically (`Y = index * NODE_SPACING`). Group nodes expand their bounding box to contain sub-states.
4. **Constants:** `LAYER_SPACING = 280.dp`, `NODE_SPACING = 120.dp`, `GROUP_PADDING = 40.dp`.

### Mixed mode

If some nodes have saved positions (from `$NodeEditorMetadata`) and some don't, only the unsaved ones get auto-laid-out. This handles the case where a user repositioned some nodes, then a new state appears in the file.

### Re-layout trigger

Manual only — a "Re-layout" button in the canvas toolbar. Edits to the role rebuild the `StateGraph` but preserve existing positions.

```kotlin
object StateGraphLayout {
    fun layout(graph: StateGraph, savedPositions: Map<String, Offset>): Map<String, Offset>
}
```

Returns a complete position map (saved positions pass through, unsaved ones get computed). Pure function, no side effects.

## Canvas Rendering

`StateGraphPainter` draws the graph onto a Compose `Canvas` using `DrawScope`.

### Node rendering

- **Standalone nodes:** Rounded rectangles (~180x60dp). Header bar with state name. Background color from `HyveExtendedColors` — default slate, start state gets a green accent, busy state gets an orange accent.
- **Group nodes:** Larger rounded rectangles containing sub-state entries. Header bar with group name. Sub-states listed vertically inside as smaller rounded rects (~160x40dp).
- **Badges:** Small icons/text in the node corner — star for start state, lightning for busy, validation dot (red/yellow/green) matching the StatesPanel pattern.
- **Selection highlight:** Blue border (2dp) on the selected node, matching the instruction tree's selection style.
- **Hover highlight:** Subtle background lightening on hover.

### Edge rendering

- **Cubic bezier curves** between node connection points. Exit from right edge of source, enter left edge of target. Self-loops render as a curved arc above the node.
- **Arrowheads** at the target end (filled triangle, 8dp).
- **Labels** rendered at the bezier midpoint — sensor condition summary in `HyveTypography.caption`. Background pill for readability.
- **Color:** Edges inherit the source node's group color. Internal edges (within a group) are drawn dashed. Cross-group edges are solid.
- **Hover:** Edge thickens (1dp -> 2dp) and label becomes fully opaque on hover.

### Visibility toggles

Toolbar buttons with three modes:

- **All transitions** (default) — show every edge
- **Cross-group only** — hide internal edges within groups
- **Selected node only** — show edges connected to the selected node

### Draw order

Edges first (behind), then group backgrounds, then nodes (on top), then labels and badges. Selected elements draw last to appear on top.

```kotlin
class StateGraphPainter(
    private val colors: HyveExtendedColors,
    private val typography: TextMeasurer
) {
    fun draw(scope: DrawScope, graph: StateGraph, viewState: StateGraphViewState)
}
```

## Interactions & View State

### StateGraphViewState

Mutable Compose state holder for all canvas interaction state.

```kotlin
class StateGraphViewState {
    // Camera
    var zoom: Float                    // 0.25..3.0, default 1.0
    var panOffset: Offset              // Canvas translation

    // Selection
    var selectedNode: String?          // State name or null
    var hoveredNode: String?           // State name or null
    var hoveredEdge: StateGraphEdge?   // Edge or null

    // Drag
    var isDragging: Boolean
    var dragTarget: String?            // State being dragged
    var dragOffset: Offset             // Accumulated drag delta

    // Visibility
    var edgeFilter: EdgeFilter         // ALL, CROSS_GROUP, SELECTED_ONLY

    // Context menu
    var contextMenuNode: String?       // State name for open context menu
    var contextMenuPosition: Offset    // Screen position
}

enum class EdgeFilter { ALL, CROSS_GROUP, SELECTED_ONLY }
```

### Zoom and pan

- Scroll wheel zooms toward cursor position (transforms around pointer, not center)
- Middle-click drag OR background left-click drag pans the canvas
- Zoom clamped to 0.25x-3.0x
- Toolbar buttons: zoom in, zoom out, fit-to-view (computes bounding box and sets zoom/pan to show all nodes with padding)

### Click-to-navigate

- Click state node: `editorState.selectInstruction(findStateInstructionPath(name))` + switch center view back to Instruction View + expand tree to that path
- Click transition edge: same but navigates to `edge.sourcePath`
- Uses the existing `onNavigateToInstruction` callback pattern from StatesPanel/IssuesPanel

### Drag-to-reposition

- Pointer down on a node starts drag after 4dp movement threshold
- Drag updates `StateGraphViewState.dragOffset`, node renders at `position + dragOffset`
- On pointer up: compute final position, emit `SetNodePositionCommand(stateName, newPosition)` through `editorState.executeCommand()`. Writes into `$NodeEditorMetadata`, making it undo-able and marking the file dirty.
- Dragging a group node moves all its sub-states together (relative positions preserved)

### Right-click context menu

**On a state node:**
- "Go to Instructions" — same as click-to-navigate
- "Add Transition to..." — submenu with discovered state names as targets. Creates a new instruction with a State sensor for the source state + State action for the target. Uses `AddInstructionCommand`.
- "Rename State" — renames the state string across all sensors and actions that reference it. Uses a `CompositeCommand` wrapping multiple `ReplaceInstructionCommand`s via `RenameStateCommand`.

**On canvas background:**
- "Re-layout All" — recomputes all positions, discarding saved positions
- "Fit to View" — adjusts zoom/pan to show all nodes

### Hit-testing

Node hit-test checks if pointer is inside the node's bounding rect (accounting for zoom/pan transform). Edge hit-test checks distance from pointer to the bezier curve (threshold: 6dp). Nodes take priority over edges.

## View Toggle Integration

The view toggle applies only to ABSTRACT and GENERIC files via `TemplateEditor`. Variants have no states. Components are out of scope.

### View toggle UI

A segmented control in the `TemplateEditor` header, above the existing sub-tabs:

```
+-----------------------------------------------------+
| [Instructions]  [State Graph]                        |
+-----------------------------------------------------+
| [Instructions] [Interaction] [Death] [Transitions]   |  <- hidden when State Graph active
| [Motion Controllers] [Properties]                    |
+-----------------------------------------------------+
|                                                      |
|  (active view content)                               |
|                                                      |
+-----------------------------------------------------+
```

When "State Graph" is active, the sub-tab bar hides and the full center area becomes the `StateFlowCanvas`. The right sidebar remains visible — Properties/States/Issues still work (selection syncs both ways).

### View state

View mode lives in `TemplateEditor` as local Compose state. Not on `NpcEditorState` — the view mode is a UI concern, not document state. Switching views doesn't affect undo/redo or dirty state.

```kotlin
enum class CenterView { INSTRUCTIONS, STATE_GRAPH }
```

### StateFlowCanvas composable

```kotlin
@Composable
fun StateFlowCanvas(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    onNavigateToInstruction: (InstructionPath) -> Unit,
    onSwitchToInstructions: () -> Unit,
    modifier: Modifier
)
```

Internally:
1. Derives `StateGraph` from `role` + `discoveredStates` + `validationIssues` via `derivedStateOf`
2. Computes positions via `StateGraphLayout.layout()` with saved positions from `role.metadata.nodeEditorMetadata`
3. Holds a `StateGraphViewState` in `remember`
4. Renders via `Canvas { StateGraphPainter.draw(this, graph, viewState) }`
5. Handles pointer input for all interactions

### Canvas toolbar

Floating row at the top of the canvas:

```
[Zoom In] [Zoom Out] [Fit] | [All] [Cross-group] [Selected] | [Re-layout]
```

Small icon buttons. Visibility filter buttons are a toggle group (radio style).

### Navigation flow

Click state on canvas:
1. `onNavigateToInstruction(path)` fires -> selects instruction + expands tree
2. `onSwitchToInstructions()` fires -> switches `CenterView` back to `INSTRUCTIONS`
3. User sees the instruction tree scrolled to the relevant state sensor

The canvas is a navigation tool — explore the state machine visually, click to jump into the instruction tree for editing.

## $NodeEditorMetadata Model & Persistence

### Data model

```kotlin
data class NodeEditorMetadata(
    val statePositions: Map<String, SerializableOffset> = emptyMap()
)

data class SerializableOffset(
    val x: Float,
    val y: Float
)
```

### JSON representation

Stored in the `$NodeEditorMetadata` field of the NPC JSON file, PascalCase keys matching Hytale conventions:

```json
{
  "$NodeEditorMetadata": {
    "StatePositions": {
      "Idle": { "X": 100.0, "Y": 200.0 },
      "Combat": { "X": 380.0, "Y": 200.0 },
      "Combat.Chase": { "X": 380.0, "Y": 320.0 }
    }
  }
}
```

### Parsing and serialization

`NodeEditorMetadataParser` converts between `JsonElement` and `NodeEditorMetadata`. Called during role parsing (to extract saved positions) and during serialization (to write them back). The existing `EditorMetadata.nodeEditorMetadata: JsonElement?` field stays as-is for backward compatibility.

```kotlin
object NodeEditorMetadataParser {
    fun parse(json: JsonElement?): NodeEditorMetadata
    fun serialize(metadata: NodeEditorMetadata): JsonElement
}
```

### SetNodePositionCommand

```kotlin
class SetNodePositionCommand(
    private val stateName: String,
    private val newPosition: SerializableOffset
) : NpcEditCommand {
    override val affectedPath: InstructionPath? = null  // metadata change, not instruction
    override val mergeKey: String = "node-position:$stateName"
}
```

`affectedPath` is null, so `onRoleChanged` triggers a full validation pass — but metadata-only changes don't affect validation results, so this is effectively a no-op revalidation. Acceptable for the low frequency of drag operations.

Rapid drag events during a single gesture merge into one command via the `mergeKey`, matching the existing rapid property edit merge pattern.

### RenameStateCommand

Composite command that renames a state string across all sensors, actions, state transitions, busyStates, and startState in the role.

```kotlin
class RenameStateCommand(
    private val oldName: String,
    private val newName: String
) : NpcEditCommand {
    override val affectedPath: InstructionPath? = null  // global rename
}
```

## File Organization

### New files

```
ui/
├── canvas/
│   ├── StateFlowCanvas.kt          # Top-level composable, pointer input, toolbar
│   ├── StateGraphPainter.kt        # DrawScope rendering (nodes, edges, labels, badges)
│   └── StateGraphViewState.kt      # Zoom, pan, selection, hover, drag, edge filter
state/
├── StateGraphBuilder.kt            # NpcRole + discovery -> StateGraph
├── StateGraphLayout.kt             # BFS layered auto-layout
├── StateGraph.kt                   # Data classes: StateGraph, StateGraphNode, StateGraphEdge
├── NodeEditorMetadataParser.kt     # JsonElement <-> NodeEditorMetadata
├── SetNodePositionCommand.kt       # Drag persistence command
├── RenameStateCommand.kt           # Composite rename across all references
model/
├── NodeEditorMetadata.kt           # NodeEditorMetadata, SerializableOffset data classes
```

### Modified files

```
ui/editors/TemplateEditor.kt        # Add CenterView toggle, wire StateFlowCanvas
```

No changes to `NpcEditorContent.kt` or `NpcEditorState.kt` — the graph building is external and the view toggle is local to `TemplateEditor`.

## Testing Strategy

JUnit 4 for all tests (matching project conventions). `Files.createTempDirectory()` for temp dirs where needed.

### Unit tests

| Area | Coverage | Est. count |
|------|----------|------------|
| `StateGraphBuilder` | Edge extraction from sensor+action pairs, sub-state grouping, label generation, roles with no states, compound sensor edge extraction | ~10 |
| `StateGraphLayout` | BFS layering from start state, unreachable nodes, mixed saved/unsaved positions, group bounding boxes, empty graph, single-node graph | ~8 |
| `NodeEditorMetadataParser` | Parse from JSON, serialize to JSON, round-trip, missing field handling, empty positions, malformed input | ~6 |
| `SetNodePositionCommand` | Apply writes position, undo restores previous, merge key deduplication, group node drag | ~4 |
| `RenameStateCommand` | Renames across sensors, actions, state transitions, busyStates, startState, compound sensors | ~6 |
| `StateGraphViewState` | Zoom clamping, fit-to-view calculation, edge filter logic | ~5 |
| `StateGraphPainter` | Hit-testing: node at point, edge at point, background click, zoom-adjusted hit-test | ~6 |

### Integration tests

- Build graph from real fixture -> verify node/edge counts match expected states
- Full round-trip: parse role -> build graph -> drag node -> serialize -> re-parse -> positions preserved
- Navigate from canvas -> instruction tree path resolves correctly

**~45 tests total.**
