# NPC Editor Milestone 6 — File-Type Editors & Sidebars Design

> **Date**: 2026-03-04
> **Status**: Approved
> **Module**: `plugins/hyve-npc/`
> **Scope**: VariantEditor, TemplateEditor, ComponentEditor, FileTree sidebar, PalettePanel
> **Depends on**: Milestones 1–5 (domain model, compute expressions, editor state, IntelliJ shell, instruction tree UI)

## Context

Milestones 1–5 built the NPC editor's foundation: domain model, JSON parser/serializer, compute expression system, type registry, editor state with undo/redo, IntelliJ shell, and instruction tree UI with drag-drop, property panel, breadcrumbs, and keyboard shortcuts.

The current `NpcEditorContent` is a flat two-panel split (instruction tree + property panel) that always renders the instruction tree regardless of file type. This ignores the structural differences between NPC file types:

- **Variant files** (~10–50 lines): Just `Reference` + `Modify` + `Parameters`. No instructions — behavior is inherited from a parent template.
- **Abstract/Generic files** (~100–1000+ lines): Full instruction trees, parameters, motion controllers, state transitions, interaction/death instructions.
- **Component files** (~20–100 lines): A `Class` field (Instruction, Sensor, Action, etc.) + a `Content` field whose structure depends on Class.

The Hytale reference Electron app routes its editor by file type — Variants get a reference picker, Abstract/Generic get tabbed sub-editors, Components route by Class. This design brings the same routing to Hyve plus a file tree sidebar and type palette panel.

## Approach

Build each editor and sidebar as standalone composables, then wire them into a refactored `NpcEditorContent` in a final integration step. This keeps each component testable in isolation and avoids breaking the existing working editor during development.

## Overall Layout

Three-panel layout replacing the current two-panel split.

```
┌────────────┬──────────────────────────────┬─────────────────┐
│ FileTree   │ Center Editor                │ [Properties]    │
│            │ (routed by RoleType)         │ [Palette]       │
│ Browse     │                              ├─────────────────┤
│ NPC/Roles/ │  VARIANT  → VariantEditor    │ Active tab      │
│            │  ABSTRACT → TemplateEditor   │ content         │
│            │  GENERIC  → TemplateEditor   │                 │
│            │  COMPONENT→ ComponentEditor  │                 │
└────────────┴──────────────────────────────┴─────────────────┘
```

**Proportions:** Left sidebar ~20%, center ~50%, right sidebar ~30%. Left sidebar is collapsible via toggle button. 1dp dividers between panels.

**Right sidebar** has a tab bar at the top switching between Properties (existing `PropertyPanel`, context-sensitive to selected instruction) and Palette (new `PalettePanel`, searchable type catalog from `TypeRegistry`).

## VariantEditor

Dedicated center panel for Variant files. No instruction tree — variants inherit all behavior from their reference.

```
┌─────────────────────────────────────────────┐
│ VariantEditor                               │
├─────────────────────────────────────────────┤
│ Reference                                   │
│ ┌─────────────────────────────────────────┐ │
│ │ Template_Beasts_Passive_Critter      [▼]│ │
│ └─────────────────────────────────────────┘ │
│                                             │
│ Modify Overrides                            │
│ ┌───────────────┬─────────────────────────┐ │
│ │ Appearance    │ Squirrel                │ │
│ │ DropList      │ Drop_Squirrel           │ │
│ │ MaxHealth     │ 15                      │ │
│ │ NameTrans...  │ ⚡ NameTranslationKey   │ │
│ └───────────────┴─────────────────────────┘ │
│ [+ Add Override]                            │
│                                             │
│ Parameters                                  │
│ ┌───────────────┬─────────────────────────┐ │
│ │ NameTrans...  │ server.npcRoles.Sq...   │ │
│ │   Description │ Translation key for...  │ │
│ └───────────────┴─────────────────────────┘ │
│ [+ Add Parameter]                           │
└─────────────────────────────────────────────┘
```

### Reference field

Text input with autocomplete from the FileTree's known `.json` files (template names). Matches the Electron app's reference picker — shows available parent templates.

### Modify overrides

Key-value table. Keys are property names on the parent template (string input). Values support compute expressions via `ComputeField` (reusing the existing field component). Add/remove rows. Each override produces a `SetRoleFieldCommand` through `editorState.executeCommand()`.

### Parameters section

Reuses the same parameter editing pattern shared across all file-type editors — name, value (JsonElement), description, typeHint, private flag. Add/remove/rename. Uses existing `AddParameterCommand`, `RemoveParameterCommand`, `UpdateParameterCommand`, `RenameParameterCommand`.

### Right sidebar behavior

Properties tab shows variant-level fields. Palette tab remains available but is less useful for variants (no instruction to insert into).

## TemplateEditor

Center panel for Abstract and Generic files. Wraps the existing instruction tree + property panel into a tabbed layout with 6 sub-tabs.

```
┌─────────────────────────────────────────────────────┐
│ [Instructions] [Interaction] [Death] [Transitions]  │
│ [Motion Controllers] [Properties]                   │
├─────────────────────────────────────────────────────┤
│                                                     │
│  (active tab content)                               │
│                                                     │
└─────────────────────────────────────────────────────┘
```

### Instructions tab

The existing `InstructionTreePanel` + `BreadcrumbBar`. No changes needed. This is the `role.instructions` list, already fully functional from milestone 5.

### Interaction tab

Single-instruction editor for `role.interactionInstruction`. If null, shows "No interaction instruction" + `[+ Add]` button. If present, shows the same property groups from `PropertyPanel` (sensor, actions, flags, motion) for that single instruction. No tree — it's just one instruction.

### Death tab

Same as Interaction but for `role.deathInstruction`.

### Transitions tab

Editor for `role.stateTransitions` list. Each `StateTransition` has a list of `StateTransitionEntry` (from/to state pairs) plus actions.

```
┌─────────────────────────────────────────────┐
│ Transition 1                           [x]  │
│   States: Idle → Combat, Sleep → Combat     │
│   Actions: PlayAnimation, SetState          │
├─────────────────────────────────────────────┤
│ Transition 2                           [x]  │
│   States: Combat → Idle                     │
│   Actions: PlayAnimation                    │
├─────────────────────────────────────────────┤
│ [+ Add Transition]                          │
└─────────────────────────────────────────────┘
```

Each transition is a collapsible card. State pairs are editable rows with from/to dropdowns populated from `editorState.discoveredStates`. Actions reuse `ActionListEditor`. Add/remove transitions.

### Motion Controllers tab

Editor for `role.motionControllerList`. Each `MotionController` has a type + properties map.

```
┌─────────────────────────────────────────────┐
│ MotionController: Walk               [x]    │
│   Speed: 3.0                                │
│   Acceleration: 1.5                         │
├─────────────────────────────────────────────┤
│ MotionController: Swim               [x]    │
│   Speed: 2.0                                │
├─────────────────────────────────────────────┤
│ [+ Add Motion Controller]                   │
└─────────────────────────────────────────────┘
```

Type selector from TypeRegistry (fallback to freeform text if motion controller types aren't in npc_descriptors.json). Properties rendered as generic key-value fields. Add/remove controllers.

### Properties tab

Full parameter table editor for `role.parameters`. Each parameter: name (editable), value (JsonElement with type-appropriate input), description, typeHint, private flag, validate, confine.

Also shows top-level role fields: `startState`, `busyStates`, `appearance`, `maxHealth`, `nameTranslationKey`, `debug`. All editable via `SetRoleFieldCommand`.

### Tab indicators

Instructions always visible. Interaction and Death tabs show a dot indicator when their instruction is non-null. Transitions tab shows count badge. Motion Controllers shows count badge. Properties always visible.

## ComponentEditor

Center panel for Component files. Routes Content editing based on the `Class` field.

```
┌─────────────────────────────────────────────────────┐
│ Class: [Instruction ▼]  Interface: [Hytale.Co... ]  │
├─────────────────────────────────────────────────────┤
│ Parameters                                          │
│ ┌───────────────┬─────────────────────────────────┐ │
│ │ _ImportStates │ [Main]                          │ │
│ │ _ExportStates │ [Main, Combat]                  │ │
│ │ Delay         │ [3, 5]  "Wait time before..."   │ │
│ └───────────────┴─────────────────────────────────┘ │
│ [+ Add Parameter]                                   │
├─────────────────────────────────────────────────────┤
│ Content                                             │
│ ┌─────────────────────────────────────────────────┐ │
│ │ (routed by Class — see table below)             │ │
│ └─────────────────────────────────────────────────┘ │
└─────────────────────────────────────────────────────┘
```

### Header

Class dropdown with known values: Instruction, Sensor, ActionList, BodyMotion, HeadMotion. Interface text field (optional, freeform string like `Hytale.Component.Sensor.Time`). Changing Class clears Content and generates a fresh default.

### Parameters section

Same parameter editor shared across all file-type editors. `_ImportStates` and `_ExportStates` get special rendering — tag-style chips with add/remove, since they're string arrays rather than full Parameter objects. Regular parameters render with value + description.

### Content routing

| Class | Content structure | Editor |
|-------|------------------|--------|
| `Instruction` | Single `Instruction` object | Reuse property groups from PropertyPanel — sensor, actions, flags, body/head motion. If the instruction has nested instructions, show a mini instruction tree. |
| `Sensor` | Sensor definition | `SensorEditor` with type selector + descriptor-driven fields |
| `ActionList` | Array of actions | `ActionListEditor` — ordered action list with type + properties |
| `BodyMotion` | Body motion definition | `MotionEditor` with type selector + descriptor fields |
| `HeadMotion` | Head motion definition | `MotionEditor` with type selector + descriptor fields |
| Unknown | Raw `JsonObject` | Generic key-value editor with string keys and JSON value inputs |

Content is stored as `JsonObject` on `NpcRole.content`. The ComponentEditor parses it into the appropriate domain model type based on Class for structured editing, then serializes back to JsonObject on edits.

### New commands

- `SetComponentClassCommand` — changes the Class field and resets Content
- `SetComponentContentCommand` — updates the Content JsonObject

## FileTree

Left sidebar. Real filesystem tree browsing the NPC roles directory.

```
┌────────────────────────┐
│ NPC Roles        [⟳][⚙]│
├────────────────────────┤
│ 🔍 Filter...           │
├────────────────────────┤
│ ▼ Creature/            │
│   ▼ Critter/           │
│     Squirrel.json  [V] │
│     Rabbit.json    [V] │
│   ▶ Beast/             │
│ ▼ Intelligent/         │
│   ▼ Aggressive/        │
│     ▼ Trork/           │
│       Hunter.json  [V] │
│       ▼ Templates/     │
│         T_Melee.json[A]│
│ ▶ _Core/               │
│   ▶ Components/        │
└────────────────────────┘

[V] = Variant  [A] = Abstract  [C] = Component  [G] = Generic
```

### Path resolution

New `NpcRolesPath` object in `com.hyve.npc.editor`. Resolves in order:

1. NPC-specific override (new key on `HytaleInstallPath`: `KEY_NPC_ROLES`)
2. Extracted assets path: `{dataRoot}/Server/NPC/Roles/`
3. If neither resolves → show "Configure NPC roles path" with a directory picker button

### Tree data model

`NpcFileTree` class holding a recursive `FileTreeNode` structure:

```kotlin
sealed class FileTreeNode {
    data class Directory(val name: String, val path: Path, val children: List<FileTreeNode>)
    data class NpcFile(val name: String, val path: Path, val roleType: RoleType?)
}
```

Built by scanning the directory on a background thread. `roleType` is sniffed from each file's top-level `"Type"` field (quick partial JSON parse — just read first few lines, not full parse). Files that aren't valid NPC JSON show no badge.

### Type badge

Small colored label after the filename — `V` `A` `C` `G` matching category indicator colors from the instruction tree (reuse `HyveExtendedColors`).

### Filter

Text input at top. Filters by filename substring, case-insensitive. Directories that contain no matching files collapse away.

### File click

Opens that file in the NPC editor. Uses IntelliJ's `FileEditorManager.openFile()` to navigate to the VirtualFile. The currently open file is highlighted in the tree with a selection background.

### Refresh

Button at top reloads the directory tree. Also auto-refreshes on VFS change events via `BulkFileListener` (catches external file adds/deletes/renames).

### Settings gear

Opens `HyveSettingsConfigurable` or shows a small popover to set the NPC roles path override directly.

### No context menu

File operations (new, rename, delete, duplicate) are deferred to milestone 9 (File Management). The tree is read-only for now — browse and open only.

## PalettePanel

Right sidebar tab alongside Properties. Searchable catalog of all sensor/action/motion types from `TypeRegistry`.

```
┌─────────────────────────────┐
│ 🔍 Search types...          │
├─────────────────────────────┤
│ ▼ Sensor (23)               │
│   State                     │
│   Mob                       │
│   TargetEntity              │
│   Time                      │
│   Health                    │
│   And                       │
│   Or                        │
│   Not                       │
│   ...                       │
│ ▼ Action (18)               │
│   State                     │
│   PlayAnimation             │
│   Attack                    │
│   Nothing                   │
│   ...                       │
│ ▼ BodyMotion (12)           │
│   Walk                      │
│   Run                       │
│   Swim                      │
│   Nothing                   │
│   ...                       │
│ ▼ HeadMotion (8)            │
│   LookAtTarget              │
│   Nothing                   │
│   ...                       │
└─────────────────────────────┘
```

### Data source

`TypeRegistry.categories` → groups. `TypeRegistry.getActiveByCategory(category)` → items per group. Deprecated types hidden by default (toggle to show them, rendered with strikethrough).

### Search

Filters across all categories by type name substring, case-insensitive. Matching types stay visible; empty categories collapse away.

### Type item rendering

Name on the left. On hover, shows a tooltip with `TypeDescriptor.shortDescription`. Click expands inline to show the full attribute list from `TypeDescriptor.attributes` — name, type, required/optional badge, and `shortDescription` per attribute.

### Insert action

Click the type name (or a `[+]` button) to insert into the currently selected instruction:

- **Sensor type clicked** → sets the selected instruction's sensor to that type (replaces existing)
- **Action type clicked** → appends an action of that type to the selected instruction's action list
- **BodyMotion/HeadMotion clicked** → sets the selected instruction's motion to that type

If no instruction is selected, the click does nothing (disabled state with tooltip "Select an instruction first"). All insertions go through `editorState.executeCommand()` with `ReplaceInstructionCommand`.

### No drag-to-insert

The existing drag-drop system handles instruction reordering. Drag-from-palette is a separate interaction model deferred to a future milestone. Click-to-insert is sufficient.

### Category header

Category name + count. Collapsible. Expand/collapse state persisted in composable `remember`.

## File Organization

New and modified files under `plugins/hyve-npc/src/com/hyve/npc/`:

```
editor/
├── NpcRolesPath.kt              (NEW — path resolution for NPC roles directory)
ui/
├── NpcEditorContent.kt          (MODIFIED — three-panel layout with RoleType routing)
├── sidebar/
│   ├── FileTreePanel.kt         (NEW — left sidebar file browser)
│   ├── FileTreeState.kt         (NEW — expansion, filter, selection state)
│   ├── FileTreeNode.kt          (NEW — recursive tree data model)
│   └── NpcFileScanner.kt        (NEW — background directory scanner with type sniffing)
├── editors/
│   ├── VariantEditor.kt         (NEW — reference + modify + parameters)
│   ├── TemplateEditor.kt        (NEW — 6-tab wrapper for Abstract/Generic)
│   ├── ComponentEditor.kt       (NEW — class-routed content editor)
│   ├── SingleInstructionEditor.kt (NEW — shared by Interaction/Death tabs)
│   ├── TransitionsEditor.kt     (NEW — state transition list editor)
│   ├── MotionControllersEditor.kt (NEW — motion controller list editor)
│   ├── ParameterTableEditor.kt  (NEW — shared parameter editing across all types)
│   └── RolePropertiesEditor.kt  (NEW — top-level role fields for Properties tab)
├── palette/
│   ├── PalettePanel.kt          (NEW — right sidebar type catalog)
│   ├── PaletteCategory.kt       (NEW — collapsible category group)
│   └── PaletteItem.kt           (NEW — single type entry with expand/tooltip)
├── components/
│   └── RightSidebarTabs.kt      (NEW — tabbed container for Properties + Palette)
state/
├── ComponentCommands.kt         (NEW — SetComponentClassCommand, SetComponentContentCommand)
├── TransitionCommands.kt        (NEW — Add/Remove/UpdateTransition commands)
├── MotionControllerCommands.kt  (NEW — Add/Remove/UpdateMotionController commands)
```

## New Commands

| Command | Description |
|---------|-------------|
| `SetComponentClassCommand` | Changes component Class field, resets Content to default |
| `SetComponentContentCommand` | Updates component Content JsonObject |
| `AddTransitionCommand` | Appends a StateTransition to the list |
| `RemoveTransitionCommand` | Removes a StateTransition by index |
| `UpdateTransitionCommand` | Replaces a StateTransition at index |
| `AddMotionControllerCommand` | Appends a MotionController to the list |
| `RemoveMotionControllerCommand` | Removes a MotionController by index |
| `UpdateMotionControllerCommand` | Replaces a MotionController at index |

All commands implement `NpcEditCommand` and flow through `editorState.executeCommand()` for undo/redo support.

## Testing Strategy

JUnit 4 for all tests (matching project conventions).

### Unit tests

| Area | Coverage | Est. count |
|------|----------|------------|
| `NpcRolesPath` | Path resolution order, override precedence, missing directory handling | ~5 |
| `NpcFileScanner` | Directory scanning, type sniffing, filter matching | ~8 |
| `FileTreeNode` | Tree construction, filtering, empty directory pruning | ~6 |
| `ComponentCommands` | SetClass resets content, SetContent round-trip, undo/redo | ~6 |
| `TransitionCommands` | Add/remove/update transitions, undo/redo | ~6 |
| `MotionControllerCommands` | Add/remove/update controllers, undo/redo | ~6 |
| `VariantEditor` routing | Modify override add/remove, reference field edit commands | ~5 |
| `TemplateEditor` tab routing | Tab switching, Interaction/Death null handling | ~5 |
| `ComponentEditor` content routing | Class-based editor selection, content parse/serialize | ~8 |
| `PalettePanel` insert logic | Sensor/action/motion insertion into selected instruction | ~6 |

### Integration tests

- `NpcEditorContent` routes to correct editor by RoleType
- FileTree opens files via `FileEditorManager`
- Palette insert produces correct undo-able command
- Full round-trip: open variant → edit modify → save → re-parse → verify
