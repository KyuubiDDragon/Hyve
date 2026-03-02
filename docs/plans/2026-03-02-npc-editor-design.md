# NPC Visual Editor — Design Document

> **Date**: 2026-03-02
> **Status**: Approved
> **Module**: `plugins/hyve-npc/`
> **Scope**: Full parity with Hytale's Electron NPC Visual Editor + hybrid state flow canvas + text/visual split view

## Context

Hytale released an early prototype NPC Visual Editor as a standalone Electron app (React 18 + Zustand + dnd-kit). It is self-described as "temporary, contracted work" that will be superseded by official modding tools in the Asset Editor. The editor provides a structured UI for building NPC behavior templates without hand-writing JSON.

This design integrates equivalent functionality into Hyve as a Compose/Jewel editor within IntelliJ, adding a canvas-based state flow graph and text/visual split editing that the Electron app lacks.

### Reference Analysis

The Electron app was extracted and fully analyzed. Key findings:

- **Stack**: React 18, Zustand (single store), @dnd-kit, Electron with NSIS installer
- **~40 React components** covering: instruction tree editor, variant/template/component editors, compute expression system with tokenizer + parser + autocomplete, validation panel, state discovery, file tree, palette, properties panel
- **Data model**: Priority-ordered instruction list (NOT a flat state machine). Each instruction has Sensor (condition), Actions (effects), BodyMotion, HeadMotion, nested Instructions. States are implicit — discovered by scanning for State sensor/action nodes.
- **Type registry**: Loaded from `npc_descriptors.json` (183 types across 6 categories). Provides attribute definitions, validators, defaults, documentation, deprecation state.
- **IPC**: 26 request/response channels + 2 push channels. Sandboxed filesystem via path allowlisting. ZIP extraction for asset archives.

## Approach: Hybrid Structured Editor + Canvas State Graph

The NPC behavior model is a hierarchical instruction tree evaluated top-to-bottom. A structured tree editor is the natural visual representation — this is what the Electron app does and it works well for instruction authoring.

However, the implicit state machine (states emerging from sensor/action nodes) is poorly served by the Electron app's flat list. A canvas-based node graph is the right visualization for state flow.

**The hybrid**: Author behavior in the structured instruction tree. Understand and navigate the state machine on a canvas graph. Clicking between them is seamless.

### What we're NOT doing

- **Pure 1:1 translation** — would produce a worse version of something that already exists
- **Pure node graph** — fights the data model (priority-ordered list, not a graph). Deep nesting becomes unreadable on canvas. The Electron team explored this space and chose structured for good reason.
- **IDE integration features** (go-to-definition, find-usages, refactor/rename across files) — future work, not in this design

## Module Structure

New dedicated plugin module `plugins/hyve-npc/`, following the pattern of `hyve-ui/`.

```
plugins/hyve-npc/
├── build.gradle.kts
├── resources/META-INF/
│   └── plugin.xml
├── src/com/hyve/npc/
│   ├── model/                # Domain model (pure Kotlin, no IntelliJ deps)
│   │   ├── NpcRole.kt        # Top-level: Type, Parameters, Instructions, etc.
│   │   ├── Instruction.kt    # Sensor, Actions, BodyMotion, HeadMotion, nested Instructions
│   │   ├── Sensor.kt         # Sealed hierarchy: StateSensor, MobSensor, CompoundSensor, etc.
│   │   ├── Action.kt         # StateAction, NothingAction, etc.
│   │   ├── Motion.kt         # BodyMotion, HeadMotion types
│   │   ├── ComputeValue.kt   # Literal<T> | Compute(expression) polymorphism
│   │   ├── Parameter.kt      # Value, Description, TypeHint, Private, Validate, Confine
│   │   └── Reference.kt      # Component references with Modify overrides
│   ├── descriptor/           # npc_descriptors.json loading
│   │   ├── TypeRegistry.kt
│   │   ├── TypeDescriptor.kt
│   │   └── DescriptorLoader.kt
│   ├── parser/               # JSON <-> domain model
│   │   ├── NpcJsonParser.kt
│   │   └── NpcJsonSerializer.kt
│   ├── editor/               # IntelliJ integration
│   │   ├── NpcEditorProvider.kt
│   │   ├── NpcVisualEditor.kt
│   │   └── NpcEditorContent.kt
│   ├── state/                # Editor state management
│   │   ├── NpcEditorState.kt
│   │   ├── UndoRedoManager.kt
│   │   └── Clipboard.kt
│   ├── tree/                 # Instruction tree editor (center panel)
│   │   ├── InstructionTree.kt
│   │   ├── InstructionNode.kt
│   │   ├── SensorEditor.kt
│   │   ├── ActionListEditor.kt
│   │   ├── MotionEditor.kt
│   │   └── PropertyEditor.kt
│   ├── compute/              # Compute expression system
│   │   ├── ComputeTokenizer.kt
│   │   ├── ComputeParser.kt
│   │   ├── ComputeValidator.kt
│   │   └── ComputeAutocomplete.kt
│   ├── sidebar/              # Left sidebar
│   │   ├── FileTree.kt
│   │   └── PalettePanel.kt
│   ├── panels/               # Right sidebar panels
│   │   ├── PropertiesPanel.kt
│   │   ├── StatesPanel.kt
│   │   ├── StateFlowCanvas.kt
│   │   └── IssuesPanel.kt
│   └── canvas/               # State flow graph rendering
│       ├── StateGraphState.kt
│       ├── StateGraphPainter.kt
│       └── StateGraphLayout.kt
├── testSrc/
```

### Domain Model

Mirrors the verified Hytale data structure. Key design choices:

- **Immutable data classes** with copy-on-write (matching hyve-ui's UIElement pattern)
- **`ComputeValue<T>`** sealed class: `Literal(value: T)` or `Compute(expression: String)` — any field that supports compute expressions uses this wrapper
- **Instruction nodes carry editor metadata** via `$`-prefixed fields (stripped on export): `$Comment`, `$NodeId`, `$NodeEditorMetadata` for state graph positions
- **Sealed class hierarchies** for Sensor, Action, BodyMotion, HeadMotion types — exhaustive `when` matching at compile time
- **Unknown fields preserved** in a `Map<String, JsonElement>` catch-all on each model object for lossless round-trip

## Editor Layout

### Three-Panel Layout

```
┌──────────────────────────────────────────────────────────────────┐
│  Toolbar: [Tab1 *] [Tab2] [Tab3]              [Undo] [Redo] [G] │
├────────────┬─────────────────────────────┬───────────────────────┤
│            │                             │ [Properties] [Palette] │
│  File Tree │   Center Editor Area        │ [States] [Issues]     │
│            │                             │───────────────────────│
│  - Roles/  │  ┌─ Editor Tabs ──────────┐ │                       │
│    ├ Bear   │  │[Instructions][Interact]│ │  (active right panel) │
│    ├ Trork  │  │[Death][Transitions]    │ │                       │
│    └ Sheep  │  │[Motion][Properties]    │ │                       │
│            │  └────────────────────────┘ │                       │
│  - Groups/ │                             │                       │
│            │  [Instruction View]         │                       │
│  Palette   │  [State Graph View]         │                       │
│  (toggle)  │                             │                       │
│            │                             │                       │
├────────────┴─────────────────────────────┴───────────────────────┤
│  Breadcrumbs: Root > Instructions[2] > Instructions[0]           │
└──────────────────────────────────────────────────────────────────┘
```

### Left Sidebar

- **File Tree**: Browse `Server/NPC/Roles/` directory. Context menu: new file (variant/abstract/component/generic), rename, delete, duplicate, show in explorer. Drag-drop between directories.
- **Palette** (toggleable below file tree): Searchable catalog of all sensor/action/motion types from `npc_descriptors.json`, grouped by category. Click or drag to insert into instruction tree.

### Center Panel

Two switchable views:

**Instruction View** (default) — routes based on file type:
- **Variant files** -> `VariantEditor`: Reference picker, Modify overrides panel, parameters
- **Abstract/Generic files** -> `TemplateEditor` with sub-tabs: Instructions, Interaction, Death, Transitions, Motion Controllers, Properties
- **Component files** -> `ComponentEditor`: Routes by Class (Instruction, Sensor, ActionList, etc.)

**State Graph View** — full-width canvas showing the implicit state machine (see State Flow Canvas section below).

### Right Sidebar (tabbed panels)

- **Properties** — Parameters for the active file with full editing (add/remove/rename/reorder, value editing, TypeHint, Private flag)
- **Palette** — Same type catalog as left sidebar (alternative placement)
- **States** — Compact list of auto-discovered states with validation status. Companion to the full canvas graph.
- **Issues** — Validation errors and warnings, clickable navigation to offending instruction

### Breadcrumb Bar

Bottom bar showing navigation path when drilled into nested instructions. Click any segment to jump back up the tree.

### TextEditorWithPreview

The `NpcEditorProvider` wraps the visual editor alongside IntelliJ's built-in JSON text editor. Three modes: text-only, split, visual-only. Default to visual-only (matching hyve-ui).

## State Flow Canvas

The hybrid differentiator. A first-class center panel view that renders the implicit state machine as a navigable node graph.

### What it shows

The canvas auto-discovers states by scanning for:
- **Sensor nodes** with `Type: "State"` — state entry points (getters)
- **Action nodes** with `Type: "State"` — state transitions (setters)
- **Sub-states** via dot notation (`Combat.Default`, `Combat.Chase`)

### State nodes

- **Group nodes** for top-level states (Idle, Combat, Sleep) — rounded rectangles with colored headers
- **Sub-state entries** listed inside the group node
- **Badges**: StartState marker, BusyState marker, validation issue indicator
- Draggable, positions persisted in `$NodeEditorMetadata`

### Transition edges

- Cubic bezier curves between state nodes
- Labels showing the triggering condition (sensor type + key properties)
- Color-coded by source group
- Toggle visibility: all transitions, cross-group only, internal only

### Interactions

- **Click state node** -> switches to Instruction View and scrolls to that state's sensor
- **Click transition edge** -> scrolls to the specific instruction producing that transition
- **Drag nodes** -> reposition, auto-saves layout to `$NodeEditorMetadata`
- **Zoom/pan** -> scroll to zoom, drag background to pan
- **Right-click node** -> context menu: Go to Instructions, Add Transition, Rename State

### Auto-layout

On first open (no saved positions), run a layered graph layout:
- StartState at the left
- States ordered by reachability (BFS from start)
- Sub-states grouped vertically within their parent
- Subsequent opens restore saved positions

## Instruction Tree Editor

The center panel's primary view. A structured tree rendered as a `LazyColumn` with nested indentation and inline editing.

### Instruction node anatomy

```
┌─ # ─────────────────────────────────────────────────┐
│ > [2]  Sensor: State = "Combat"          [=] [.] [x]│
│─────────────────────────────────────────────────────│
│   Actions: SetState -> "Combat.Chase"               │
│   BodyMotion: Walk (Speed: 3.0)                     │
│   Flags: Continue, TreeMode                         │
│   ┌─ # ─────────────────────────────────────────┐   │
│   │ > [0]  Sensor: Mob (Range: 10)    [=] [.] [x]│  │
│   │─────────────────────────────────────────────│   │
│   │   Actions: Attack                           │   │
│   └─────────────────────────────────────────────┘   │
└─────────────────────────────────────────────────────┘

# = category color bar (blue=sensor, red=action, green=body, purple=head, yellow=ref)
> = collapse toggle
[2] = instruction index in parent list
[=] = drag handle
[.] = context menu (copy, paste, duplicate, wrap in TreeMode, etc.)
[x] = remove
```

### Category color bars

Left border stripe indicating primary function:
- **Blue** — has a Sensor
- **Red** — has Actions (no sensor = unconditional)
- **Green** — has BodyMotion
- **Purple** — has HeadMotion
- **Yellow** — is a Reference to a component

### Inline editing

Click any property value to edit inline. `PropertyEditor` dispatches by type:
- **Enum fields** (sensor/action/motion type) -> dropdown with type registry filtering
- **String fields** -> text input
- **Number fields** -> number input with optional range constraints from descriptor
- **Boolean fields** -> checkbox
- **Compute-capable fields** -> toggle between literal input and ComputeInput
- **Reference fields** -> autocomplete picker from live file index
- **State fields** -> dropdown from auto-discovered states
- **Array fields** -> add/remove list with per-item editors
- **Compound sensors** (And/Or/Not) -> nested sensor editors

### Sub-blocks

Each instruction has collapsible sub-blocks:
- **Sensor** — type selector + property editor. Compound sensors show nested editors. Filters as sub-list.
- **Actions** — ordered list with type selector + properties per action. Blocking/Atomic toggles.
- **BodyMotion / HeadMotion** — type selector + properties
- **Reference** — component name picker with Modify override editor

Empty sub-blocks show `+ Add Sensor` / `+ Add Action` buttons. Populated blocks show inline with clear button.

### Drag-and-drop reorder

- Grab handle to drag
- Drop gaps appear between sibling instructions
- Can drag between nesting levels
- Visual feedback: ghost node, drop target highlight

### Keyboard shortcuts

| Key | Action |
|---|---|
| Delete | Remove selected instruction |
| Ctrl+C / Ctrl+V | Type-aware copy/paste |
| Ctrl+D | Duplicate selected |
| Ctrl+Z / Ctrl+Y | Undo/redo |
| Up/Down | Move selection through tree |
| Left/Right | Collapse/expand |
| Enter | Drill into nested instructions (push breadcrumb) |
| Backspace | Pop breadcrumb (go up) |

## Compute Expression System

Any numeric, string, or boolean field can be replaced with `{"Compute": "expression"}`.

### ComputeValue toggle

Every compute-capable field renders with a `[Lit]` / `[fx]` toggle. Literal mode shows standard input. Compute mode shows the ComputeInput — a single-line expression editor.

### Tokenizer

Produces tokens: identifiers, numbers, strings, operators (`+`, `-`, `*`, `/`, `%`, `**`, `>`, `>=`, `<`, `<=`, `==`, `!=`, `&&`, `||`, `!`, `&`, `|`, `^`, `~`), delimiters (`(`, `)`, `[`, `]`, `,`), keywords (`true`, `false`).

### Parser

Recursive descent with Pratt operator precedence:
1. Logical OR (`||`)
2. Logical AND (`&&`)
3. Bitwise OR (`|`)
4. Bitwise XOR (`^`)
5. Bitwise AND (`&`)
6. Equality (`==`, `!=`)
7. Comparison (`>`, `>=`, `<`, `<=`)
8. Additive (`+`, `-`)
9. Multiplicative (`*`, `/`, `%`)
10. Exponentiation (`**`)
11. Unary (`!`, `~`, `-`)
12. Postfix (array index `[i]`, function call `f(x)`)
13. Primary (literals, identifiers, parenthesized expressions, array literals)

Produces an AST for validation and autocomplete. No evaluation — the game engine handles that.

### Validation

Live validation as user types (debounced ~300ms):
- Syntax errors — red underline on malformed token
- Unknown identifiers — warn if name is not a known parameter, function, or constant
- Arity checking — function argument count validation

### Autocomplete

Triggered on typing or Ctrl+Space:
- **Parameters** — all parameters in current file + inherited from referenced templates
- **Built-in functions** — `max(a, b)`, `min(a, b)`, `random()`, `randomInRange(min, max)`, `makeRange(min, max)`, `isEmpty(arr)`, `abs(x)`, etc. with signature hints
- **Constants** — `true`, `false`, `PI`

## Validation & Issues

### Validation sources

**Schema validation** (from `npc_descriptors.json`):
- Required attributes missing
- Attribute value out of range
- Unknown type name
- Deprecated type usage

**Structural validation** (from instruction tree):
- State sensor without matching state setter (orphan getter)
- State setter without matching state sensor (unreachable state)
- StartState not found in any sensor
- BusyStates referencing undefined states
- Empty instruction (no sensor, no actions, no reference)
- Reference to unknown component file

**Compute expression validation**:
- Syntax errors from the parser
- Unknown identifier references

### Issues panel

Each issue is clickable — navigates to the relevant instruction node. Issues update live as the user edits.

### Validation timing

- **On file open** — full validation pass
- **On edit** — incremental re-validation of changed subtree + dependent checks, debounced ~500ms
- **On save** — full validation pass, issues shown in notification if errors exist (save still proceeds)

## JSON Serialization

### Hytale format conventions

- **PascalCase keys** everywhere
- **Key ordering**: `Type`, `Reference`, `Sensor`, `Actions`, `BodyMotion`, `HeadMotion`, `Instructions`, `Continue`, `TreeMode`, then remaining keys alphabetically
- **Compact arrays** for simple values, multi-line for object arrays
- **`$`-prefixed fields** are editor metadata (preserved in file, ignored by engine)
- **Strict JSON** (no trailing commas, no comments)

### Round-trip fidelity

`serialize(parse(json))` produces output equivalent to the input. Unknown fields are preserved via catch-all maps on each model object. Tested against every NPC role file in Hytale assets.

## Undo/Redo

### Command pattern

Every edit produces an `EditCommand` with `apply()` and `undo()` methods:
- `SetValueCommand` — any property change
- `AddInstructionCommand` / `RemoveInstructionCommand`
- `ReorderInstructionCommand`
- `AddParameterCommand` / `RemoveParameterCommand`
- `SetRoleAttributeCommand`
- `CompositeCommand` — multi-part operations (e.g., drag-drop = remove + insert)

### Per-file history

Each open file tab has its own `UndoRedoManager` with max 50 entries. Ctrl+Z/Y operates on the active tab. A save checkpoint tracks dirty state — undo past the checkpoint makes the file dirty again.

## Text / Visual Sync

### Source of truth

The visual editor's domain model is authoritative while visual has focus. The text document is authoritative while text has focus. They sync on transition.

### Sync protocol

- Visual -> text: serialize domain model, update IntelliJ Document
- Text -> visual: parse Document, update domain model. Parse failure shows error banner; visual becomes read-only until text is fixed.
- Save from either side: sync first, then write to disk
- External file change: reload Document, re-parse, reset undo history, show notification

## File Management

### Setup flow

On first NPC file open:
1. **Assets path** — point to `HytaleAssets/` directory or ZIP. Auto-detection probes relative to project root.
2. **Descriptors path** — point to `npc_descriptors.json`. Auto-detection searches 5 candidate locations.
3. **Workspace path** (optional) — separate output directory for edits.

Settings persist via `PersistentStateComponent` (project-level).

### File type detection

`NpcEditorProvider` accepts a file if:
- `.json` file under `Server/NPC/Roles/` within configured paths, OR
- Explicitly opened via "Open with NPC Editor" action, OR
- Contains top-level `"Type"` field with value `"Variant"`, `"Abstract"`, `"Component"`, or `"Generic"`

Lower priority than IntelliJ's built-in JSON editor to avoid hijacking arbitrary JSON files.

### ZIP asset support

Extract `Server/NPC/Roles/**/*.json` to temp directory. Extracted files are read-only. User sets workspace path for edits. Temp directory cleaned up on project close.

### New file creation

Dialog with type picker (Variant, Abstract, Component, Generic). For Variant: reference template picker. For Component: Class picker. Generates template with sensible defaults.

## Testing Strategy

JUnit 4, `Files.createTempDirectory()` for temp dirs (matching project conventions).

### Unit tests (~210 estimated)

| Area | Coverage | Est. count |
|---|---|---|
| `parser/` | JSON -> model for all file types, malformed handling, unknown field preservation | ~30 |
| `parser/` | Round-trip fidelity against real Hytale NPC files | ~20 |
| `descriptor/` | Descriptor loading, type registry construction, attribute lookup | ~15 |
| `model/` | Immutability, copy-on-write, ComputeValue toggling | ~15 |
| `compute/` | Tokenizer: all token types, edge cases | ~20 |
| `compute/` | Parser: operator precedence, functions, nesting, error recovery | ~25 |
| `compute/` | Validator: syntax errors, unknown identifiers, arity | ~15 |
| `compute/` | Autocomplete: parameter suggestions, function signatures, filtering | ~10 |
| `state/` | Undo/redo: execute, undo, redo, max depth, composite commands | ~15 |
| `state/` | Clipboard: type matching, incompatible paste rejection | ~10 |
| `state/` | State discovery: tree scanning, getter/setter detection, mismatch detection | ~15 |
| `panels/` | Validation: required attrs, range checks, deprecated types, structural checks | ~20 |

### Integration tests

- NpcEditorProvider file acceptance/rejection
- Text <-> visual sync round-trip
- External file change reload
- Full editing workflow: open, edit, undo, save, verify output

### Test data

Real NPC role files from Hytale assets as fixtures:
- Simple variant (~20 lines)
- Complex template (~500+ lines, deep nesting, multiple states)
- Component file
- Files with compute expressions
- Files with `$`-prefixed editor metadata
- Malformed file for error recovery testing

## Feature Parity Checklist

| Feature | Electron App | This Design |
|---|---|---|
| Instruction tree editor | Yes | Yes |
| Variant editor (Reference + Modify) | Yes | Yes |
| Template editor (role attributes) | Yes | Yes |
| Component editor (by Class) | Yes | Yes |
| Type registry from npc_descriptors.json | Yes | Yes |
| Sensor/Action/Motion type selectors | Yes | Yes |
| Compound sensors (And/Or/Not) | Yes | Yes |
| Compute expression editor + autocomplete | Yes | Yes |
| Drag-and-drop reorder | Yes | Yes |
| Copy/paste (type-aware) | Yes | Yes |
| Undo/redo (per-file) | Yes | Yes |
| File tree browser | Yes | Yes |
| Palette / type catalog | Yes | Yes |
| Properties panel (parameters) | Yes | Yes |
| Validation / issues panel | Yes | Yes |
| State discovery + validation | Yes (flat list) | Yes (list + canvas graph) |
| New file creation | Yes | Yes |
| Breadcrumb navigation | Yes | Yes |
| Dark/light mode | Yes | Yes (HyveTheme) |
| ZIP asset extraction | Yes | Yes |
| Debug flags editor | Yes | Yes |
| Category color coding | Yes | Yes |
| Inline documentation from descriptors | Yes | Yes |
| Text/visual split view | No | Yes |
| State flow canvas graph | No | Yes |
