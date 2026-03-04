# NPC Instruction Tree UI — Milestone 5 Design

## Overview

Milestone 5 builds the visual instruction tree editor for NPC role files. It replaces the placeholder in `NpcVisualEditor.EditorContent()` with a full interactive tree + property panel UI. Depends on milestones 1–4 (domain model, compute expressions, editor state, IntelliJ shell).

## Approach

**Flat virtualized list (Approach A).** All visible instructions render in a single `LazyColumn` with depth-based indentation. A flattening layer converts the nested `Instruction` tree into a `List<FlatNode>` via DFS. This gives consistent scroll performance regardless of tree size.

## Layout

```
┌─────────────────────────────────────────────────────────┐
│ Breadcrumb Bar                                          │
├────────────────────────────────┬────────────────────────┤
│ Instruction Tree (~65%)        │ Property Panel (~35%)  │
│ LazyColumn with InstructionSlot│ Scrollable groups      │
└────────────────────────────────┴────────────────────────┘
```

Top-level composable hierarchy:

```
NpcVisualEditor.EditorContent()
└── NpcEditorContent(editorState, typeRegistry)
    ├── BreadcrumbBar(selectedPath, onNavigate)
    └── Row (horizontal split)
        ├── InstructionTreePanel(role, editorState, typeRegistry)
        │   ├── InstructionRootHeader("Instructions" / "Interaction" / "Death")
        │   └── LazyColumn
        │       └── InstructionSlot(node, isSelected, onSelect, onDragStart, ...)
        └── PropertyPanel(selectedInstruction, typeRegistry, onEdit)
            ├── InstructionPropertyGroup
            ├── SensorEditor
            ├── ActionListEditor
            └── MotionEditor
```

All mutations flow through `NpcEditorState.executeCommand()`. No composable directly mutates the model.

## Tree Flattening & Expansion

**FlatNode:**

```kotlin
data class FlatNode(
    val instruction: Instruction,
    val path: InstructionPath,
    val depth: Int,
    val hasChildren: Boolean,
    val isExpanded: Boolean,
    val root: InstructionRoot
)
```

**Expansion state** lives in `InstructionTreeState` as `mutableStateMapOf<InstructionPath, Boolean>()`. This is view-only state, not document state — not included in undo/redo.

**Flattening algorithm:** DFS walk of `role.instructions`, `role.interactionInstruction`, and `role.deathInstruction`. Emit a `FlatNode` per instruction. If expanded and has children, recurse. Result recomputed via `derivedStateOf` on `role` or expansion state changes.

**Root sections:** Three instruction roots separated by sticky headers. INTERACTION and DEATH only appear if non-null in the NpcRole.

**Path stability:** On structural edits, stale expansion map entries are cleared. If `selectedPath` points to a removed instruction, selection clears.

## Instruction Slot Rendering

```
┌─┬──┬──┬─────────────────────────────────────────┬──────────┐
│▐│01│▶ │ Sensor: State "idle"                     │→ busy    │
│▐│  │  │ Actions: setState, playAnimation         │          │
│▐│  │  │ [continue] [tree-mode]                   │          │
└─┴──┴──┴─────────────────────────────────────────┴──────────┘
 ↑  ↑  ↑              ↑                               ↑
 │  │  │         SlotContent                     SlotOutcome
 │  │  ExpandToggle                           (state target)
 │  SlotIndex (depth-indented)
 CategoryIndicator (3px colored bar)
```

**Category indicator colors:**

| Category | Dark | Light |
|----------|------|-------|
| Sensor | `#7091F0` | `#5070D0` |
| Action | `#CC3361` | `#B02850` |
| Body Motion | `#00E7B6` | `#00B890` |
| Head Motion | `#B08CE0` | `#8A6BB8` |
| Reference | `#EAB934` | `#C89A20` |
| Default | Slate border color | Slate border color |

Indicator color reflects the instruction's dominant element: sensor > action > motion > reference > default.

**SlotContent** renders two lines:
- Line 1: Sensor type + key parameter (e.g., `State "idle"`, `And (3 sensors)`)
- Line 2: Comma-separated action types

**Flag badges:** Rounded chips for `continueEval`, `treeMode`, `actionsBlocking`, `actionsAtomic`. Colored backgrounds (green=continue, purple=tree-mode).

**Indentation:** `depth * 24.dp` left padding on SlotIndex.

**Selection:** Click → `editorState.selectInstruction(path)`. Blue border on selected slot.

## Property Panel

Right panel with collapsible groups for the selected instruction.

**Groups:**

| Group | Composable | Fields |
|-------|-----------|--------|
| Instruction | `InstructionPropertyGroup` | Name, tag, enabled (ComputeField), weight, executeFor |
| Flags | `InstructionFlagsGroup` | continueEval, treeMode, invertTreeModeResult, actionsBlocking, actionsAtomic, resetOnStateChange |
| Sensor | `SensorEditor` | Type dropdown (TypeRegistry SENSOR), descriptor-driven attribute fields. Compound sensors (And/Or/Not) show nested sensor lists. |
| Actions | `ActionListEditor` | Ordered list with type + key field per action. Add/remove buttons. Types from TypeRegistry ACTION. |
| Body Motion | `MotionEditor` | Type dropdown (TypeRegistry BODY_MOTION), descriptor-driven fields |
| Head Motion | `MotionEditor` | Type dropdown (TypeRegistry HEAD_MOTION), descriptor-driven fields |

**Descriptor-driven field rendering** from `AttributeDescriptor`:

| Descriptor type | Widget |
|----------------|--------|
| `string` | TextField (or ComputeField if computable) |
| `int`, `number` | Numeric TextField with validation |
| `boolean` | Checkbox |
| Enum (EnumValues validator) | Dropdown |
| `string[]`, `int[]` | Editable list with add/remove |
| Other | Raw TextField with JSON value |

**Edit flow:** Field change → `ReplaceInstructionCommand(path, old, new)` → `editorState.executeCommand()`. Rapid same-field edits merge via existing command merge support.

**Empty state:** "Select an instruction to view properties" in muted text.

## Drag-Drop System

Pointer-input-based drag-drop for reordering and reparenting.

**Initiation:** Long-press (200ms) or pointer-down + 4dp movement on InstructionSlot.

**Drag state** in `InstructionTreeState`:

```kotlin
class DragState {
    val isDragging: State<Boolean>
    val draggedPath: State<InstructionPath?>
    val dragOffset: State<Offset>
    val dropTarget: State<DropTarget?>
}

sealed class DropTarget {
    data class Between(val parentPath: InstructionPath?, val index: Int) : DropTarget()
    data class Into(val targetPath: InstructionPath) : DropTarget()
}
```

**Visual feedback:**
- Dragged slot: 0.3 opacity in original position
- Drag overlay: floating preview with category bar + name, rendered outside LazyColumn
- Between drop: 3dp blue bar between slots
- Into drop: dashed blue border on target slot
- Invalid targets (own subtree): no indicator

**Hit testing:** Top/bottom 25% of slot → Between (insert above/below). Center 50% → Into (nest as child).

**Drop execution:** `MoveInstructionCommand(fromPath, toParentPath, toIndex)` via `editorState.executeCommand()`. Cross-root moves allowed.

## Keyboard Shortcuts

Handled via `Modifier.onKeyEvent` on the tree panel. Operate on the selected instruction.

| Key | Action |
|-----|--------|
| `↑` / `↓` | Move selection to adjacent visible slot |
| `←` | Collapse or select parent |
| `→` | Expand or select first child |
| `Enter` | Toggle expand/collapse |
| `Delete` | Remove instruction |
| `Ctrl+C` | Copy to clipboard |
| `Ctrl+V` | Paste after selection |
| `Ctrl+X` | Cut (copy + remove) |
| `Ctrl+D` | Duplicate after current |
| `Ctrl+Z` | Undo |
| `Ctrl+Shift+Z` | Redo |
| `Alt+↑` / `Alt+↓` | Move instruction up/down within parent |
| `Ctrl+N` | Add new empty instruction after selection |

## Breadcrumbs

Bar above the tree showing the path to the selected instruction:

```
Instructions › [0] State "idle" › [1] And › [0] TargetEntity
```

Each segment is clickable — navigates selection to that ancestor. Root segment shows instruction root name. Segments show slot index + sensor type summary or instruction name.

Selecting a deeply nested breadcrumb auto-expands all ancestors.

## Compute Autocomplete

`ComputeField` — specialized input for `ComputeValue<T>` fields.

**Mode toggle:** `⚡` button switches between literal input and compute expression mode.

**Validation:** `ComputeValidator.validate()` runs debounced (150ms) on keystroke. Invalid → red underline + tooltip.

**Autocomplete popup** appears on identifier input or `Ctrl+Space`:

```
┌──────────────────────────────┐
│ fn  max(a, b) → number       │
│ var health        parameter   │
│ const PI          number      │
└──────────────────────────────┘
```

Sources: `ComputeBuiltins.functions`, `ComputeBuiltins.constants`, `role.parameters.keys`. Filtered by prefix, case-insensitive.

Popup keyboard: `↑`/`↓` navigate, `Enter`/`Tab` accept, `Escape` dismiss. Positioned below cursor, flips above if overflow.

## File Organization

New files under `plugins/hyve-npc/src/com/hyve/npc/`:

```
ui/
├── NpcEditorContent.kt
├── tree/
│   ├── InstructionTreePanel.kt
│   ├── InstructionTreeState.kt
│   ├── InstructionSlot.kt
│   ├── FlatNode.kt
│   └── DragOverlay.kt
├── property/
│   ├── PropertyPanel.kt
│   ├── InstructionPropertyGroup.kt
│   ├── InstructionFlagsGroup.kt
│   ├── SensorEditor.kt
│   ├── ActionListEditor.kt
│   └── MotionEditor.kt
├── fields/
│   ├── ComputeField.kt
│   ├── DescriptorField.kt
│   └── AutocompletePopup.kt
└── components/
    ├── BreadcrumbBar.kt
    ├── CategoryIndicator.kt
    ├── FlagBadge.kt
    └── CollapsibleGroup.kt
```

## Color Additions

Six new fields in `HyveExtendedColors`, `darkColors()`, `lightColors()`:

| Field | Dark | Light |
|-------|------|-------|
| `npcSensor` | `#7091F0` | `#5070D0` |
| `npcAction` | `#CC3361` | `#B02850` |
| `npcBodyMotion` | `#00E7B6` | `#00B890` |
| `npcHeadMotion` | `#B08CE0` | `#8A6BB8` |
| `npcReference` | `#EAB934` | `#C89A20` |
| `npcOutcome` | `#E0A060` | `#C08840` |

No other changes to `hyve-common`. No new dependencies.
