# NPC Editor Milestone 7 — Right Panels & Validation Engine Design

> **Date**: 2026-03-05
> **Status**: Approved
> **Module**: `plugins/hyve-npc/`
> **Scope**: StatesPanel, IssuesPanel, unified validation engine with incremental re-validation
> **Depends on**: Milestones 1–6 (domain model, compute expressions, editor state, IntelliJ shell, instruction tree UI, file-type editors & sidebars)

## Context

Milestones 1–6 built the NPC editor's domain model, parser, compute expression system, type registry, editor state with undo/redo, IntelliJ shell, instruction tree UI with drag-drop and property editing, file-type editors (Variant, Template, Component), file tree sidebar, and palette panel.

The right sidebar currently has two tabs: Properties (instruction-level property editing) and Palette (searchable type catalog). The original design specifies four right sidebar tabs — Properties, Palette, States, and Issues — plus a validation engine.

### What exists

- **StateDiscovery** (`state/StateDiscovery.kt`): Scans instructions for State sensors/actions, discovers implicit states with getter/setter/start/busy flags. Integrated into `NpcEditorState.discoveredStates`.
- **StateValidation** (`state/StateValidation.kt`): Validates orphan getters, unreachable setters, undefined start states, undefined busy states. Returns `List<StateIssue>`.
- **ComputeValidator** (`compute/ComputeValidator.kt`): Validates compute expressions for syntax errors, unknown identifiers, arity mismatches. Returns `ValidationResult`.
- **TypeRegistry** (`descriptor/TypeRegistry.kt`): Holds all type descriptors with attribute definitions, validators, deprecation state. Not currently used for per-instruction schema validation.
- **RightSidebarTabs** (`ui/components/RightSidebarTabs.kt`): Two-tab container (Properties, Palette).

### What M7 adds

- **ValidationEngine**: Centralized validation aggregating schema, structural, and compute checks with incremental re-validation support.
- **StatesPanel**: Right sidebar tab showing discovered states with validation badges and click-to-navigate.
- **IssuesPanel**: Right sidebar tab showing all validation issues with filtering, severity indicators, and click-to-navigate.
- **RightSidebarTabs expansion**: From 2 tabs to 4 with badge indicators.

### What M7 does NOT include

- **PropertiesPanel**: File-level parameter editing is already covered by the TemplateEditor's Properties sub-tab (M6). No separate right-sidebar version.
- **State flow canvas**: The canvas graph is M8 scope. StatesPanel is a list companion, not a graph.

## Approach

Centralized ValidationEngine in NpcEditorState (Approach A). A single engine owns all validation rules, maintains a path-keyed issue map, and supports incremental invalidation. Three internal validation phases (schema, structural, compute) run as part of the engine rather than as separate pipeline stages.

## ValidationEngine

### Data Model

```kotlin
enum class IssueSeverity { ERROR, WARNING }
enum class IssueCategory { SCHEMA, STRUCTURAL, COMPUTE }

data class ValidationIssue(
    val id: String,                     // stable ID for dedup (e.g., "schema:MAIN/0/1:missing-required:Key")
    val severity: IssueSeverity,
    val category: IssueCategory,
    val message: String,                // human-readable description
    val path: InstructionPath?,         // null for role-level issues
    val attributeName: String? = null,  // specific field within the instruction
    val stateName: String? = null       // for state-related issues
)
```

### Engine API

```kotlin
class ValidationEngine(private val typeRegistry: TypeRegistry) {
    // Path-keyed issue storage
    private val issueMap: MutableMap<InstructionPath?, MutableList<ValidationIssue>>

    // Full validation — run on file open and after role-level changes
    fun validateFull(role: NpcRole): List<ValidationIssue>

    // Incremental validation — run after instruction-level edits
    fun validateIncremental(
        role: NpcRole,
        changedPath: InstructionPath
    ): List<ValidationIssue>

    // Query
    fun allIssues(): List<ValidationIssue>
    fun issuesForPath(path: InstructionPath): List<ValidationIssue>
    fun issuesForState(stateName: String): List<ValidationIssue>
    fun errorCount(): Int
    fun warningCount(): Int
}
```

### Validation Phases

#### Schema validation (per-instruction, uses TypeRegistry)

Validates each instruction's sensor, actions, and motions against their `TypeDescriptor` definitions.

| Rule | Severity | Condition |
|------|----------|-----------|
| Missing required attribute | ERROR | `AttributeDescriptor.required == "Yes"` and attribute absent from instruction |
| Value out of range | ERROR | Value violates `IntRange` or `DoubleRange` validator |
| String empty | ERROR | Empty string on field with `StringNotEmpty` validator |
| Enum value invalid | ERROR | Value not in `EnumValues` validator list |
| Unknown type name | ERROR | Sensor/action/motion type not found in TypeRegistry |
| Deprecated type | WARNING | `TypeDescriptor.state == "Deprecated"` |

Implementation: Walk the instruction tree. For each instruction, look up its sensor type, action types, body/head motion types in the TypeRegistry. For each type, validate all present attributes against the descriptor's attribute definitions.

#### Structural validation (extends existing StateValidation)

Subsumes the existing `StateValidation` rules and adds new structural checks.

| Rule | Severity | Condition |
|------|----------|-----------|
| Orphan getter | WARNING | State has sensor (getter) but no action (setter), not start state |
| Unreachable setter | WARNING | State has action (setter) but no sensor (getter) |
| Undefined start state | ERROR | `role.startState` not found in any State sensor |
| Undefined busy state | ERROR | Busy state name not in discovered states |
| Empty instruction | WARNING | Instruction has no sensor, no actions, no reference, no nested instructions |
| Unknown component reference | WARNING | Reference points to a component file not found in the file tree (when file tree is available) |

#### Compute expression validation (surfaces existing ComputeValidator)

Walks the instruction tree, finds all `ComputeValue.Compute` fields, runs `ComputeValidator.validate()` on each expression.

| Rule | Severity | Condition |
|------|----------|-----------|
| Syntax error | ERROR | `ComputeValidator` reports parse failure |
| Unknown identifier | WARNING | Referenced variable not in available parameters or builtins |
| Arity mismatch | ERROR | Function called with wrong number of arguments |

### Incremental Strategy

On `validateIncremental(role, changedPath)`:

1. **Invalidate**: Remove all issues keyed to `changedPath` and any descendant paths from the issue map.
2. **Re-validate subtree**: Run schema + compute validation on the changed instruction and its descendants only.
3. **Re-validate state**: Run full structural/state validation (state getters/setters can be anywhere in the tree, so structural validation is always global).
4. **Merge**: Insert new issues into the issue map. Return the full issue list.

On `validateFull(role)`:

1. Clear the entire issue map.
2. Run all three phases on the full instruction tree.
3. Return the full issue list.

### Incremental Path Threading

Commands know their target path. The `NpcEditCommand` interface gets an `affectedPath: InstructionPath?` property. Existing commands derive this from their constructor parameters:

- `ReplaceInstructionCommand(path, ...)` → `affectedPath = path`
- `InsertInstructionCommand(parentPath, index, ...)` → `affectedPath = parentPath.child(index)`
- `RemoveInstructionCommand(path, ...)` → `affectedPath = path.parent`
- `MoveInstructionCommand(from, toParent, ...)` → `affectedPath = null` (full re-validation — two locations changed)
- `SetRoleFieldCommand(...)` → `affectedPath = null` (role-level change triggers full)
- `SetComponentClassCommand(...)` → `affectedPath = null`
- Parameter commands → `affectedPath = null` (parameters affect compute validation globally)

### Integration with NpcEditorState

```kotlin
class NpcEditorState {
    private val validationEngine = ValidationEngine(typeRegistry)

    private val _validationIssues = mutableStateOf<List<ValidationIssue>>(emptyList())
    val validationIssues: State<List<ValidationIssue>> = _validationIssues

    fun executeCommand(command: NpcEditCommand, allowMerge: Boolean = true) {
        // ... existing undo/redo logic ...
        val changedPath = command.affectedPath
        onRoleChanged(changedPath)
    }

    private fun onRoleChanged(changedPath: InstructionPath?) {
        refreshDiscovery()
        val role = _role.value ?: return
        if (changedPath != null) {
            validationEngine.validateIncremental(role, changedPath)
        } else {
            validationEngine.validateFull(role)
        }
        _validationIssues.value = validationEngine.allIssues()
    }

    fun setRole(role: NpcRole) {
        // ... existing logic ...
        validationEngine.validateFull(role)
        _validationIssues.value = validationEngine.allIssues()
    }
}
```

## StatesPanel

Right sidebar tab. Compact list of discovered states with validation status and click-to-navigate.

### Layout

```
┌─────────────────────────────────┐
│ States (7)                      │
├─────────────────────────────────┤
│ ★ Idle                    G S ✓ │
│   Idle.Wander             G S ✓ │
│   Idle.Rest               G S ✓ │
│ ⚡ Combat                  G S ⚠ │
│   Combat.Chase            G S ✓ │
│   Combat.Attack           G S ✓ │
│   Sleep                   G   ✗ │
└─────────────────────────────────┘

★ = start state    ⚡ = busy state
G = has getter     S = has setter
✓ = valid    ⚠ = warning    ✗ = error
```

### Composable Signature

```kotlin
@Composable
fun StatesPanel(
    editorState: NpcEditorState,
    onNavigateToInstruction: (InstructionPath) -> Unit,
    modifier: Modifier = Modifier
)
```

### State Item Rendering

Each row shows:
- **Indent**: Sub-states (containing `.`) indented 16dp under their parent group
- **Badge**: Start state marker (★) or busy state marker (⚡) before the name, colored with `HyveThemeColors`
- **Name**: State name. Bold for top-level groups, regular weight for sub-states.
- **Getter/setter chips**: Small `G` and `S` labels showing whether the state has a getter (sensor), setter (action), or both. Muted color when absent.
- **Validation icon**: Green check (no issues), yellow warning (warnings only), red X (errors). Determined by filtering `validationIssues` where `stateName` matches.

### Interactions

- **Click state row** → find the first instruction with a State sensor matching that name, call `onNavigateToInstruction(path)`. The parent wires this to `editorState.selectInstruction(path)` + `treeState.expandTo(path)`.
- **Hover state row** → tooltip with getter count, setter count, and any validation issue messages for that state.

### Data Sources

- `editorState.discoveredStates` — the state list with `hasGetter`, `hasSetter`, `isStartState`, `isBusyState` flags
- `editorState.validationIssues` — filtered by `stateName` for per-state validation status

### Grouping

Sub-states (names containing `.`) are grouped under their parent. Example: `Combat.Chase` and `Combat.Attack` appear indented under `Combat`. Sort order: start state first, then alphabetical. Sub-states sorted alphabetically within their group.

### Empty State

"No states discovered" in `colors.silverMist` text when the file has no State sensors or actions.

## IssuesPanel

Right sidebar tab. Aggregated validation issues with filtering and click-to-navigate.

### Layout

```
┌──────────────────────────────────────┐
│ Issues (12)   [All ▼] [🔍 Filter]    │
├──────────────────────────────────────┤
│ ✗ ERROR  Missing required "Key"      │
│   Sensor State @ Instructions[2]     │
│──────────────────────────────────────│
│ ✗ ERROR  Unknown type "Foob"         │
│   Action @ Instructions[0]→[1]       │
│──────────────────────────────────────│
│ ⚠ WARN   Deprecated type "OldSensor"│
│   Sensor @ Instructions[5]           │
│──────────────────────────────────────│
│ ⚠ WARN   Orphan getter "Patrol"     │
│   State has sensor but no setter     │
│──────────────────────────────────────│
│ ✗ ERROR  Syntax error in compute     │
│   Enabled @ Instructions[3]          │
│──────────────────────────────────────│
│ ⚠ WARN   Empty instruction           │
│   Instructions[7] has no content     │
└──────────────────────────────────────┘
```

### Composable Signature

```kotlin
@Composable
fun IssuesPanel(
    editorState: NpcEditorState,
    onNavigateToInstruction: (InstructionPath) -> Unit,
    modifier: Modifier = Modifier
)
```

### Issue Item Rendering

Each issue row shows two lines:
- **Line 1**: Severity icon (red circle for ERROR, yellow triangle for WARNING) + severity label in matching color + issue message
- **Line 2**: Location context in muted text. For instruction-level issues: `{element} @ {path breadcrumb}` (e.g., "Sensor State @ Instructions[2]→[0]"). For state issues: descriptive text. For role-level issues: "Role" prefix.

### Header Controls

- **Count badge**: Total issue count next to "Issues" header. Red background if any errors, yellow if only warnings, green if zero.
- **Category filter dropdown**: All / Schema / Structural / Compute — filters by `IssueCategory`
- **Severity filter**: Toggle to show errors only or all issues
- **Search**: Text input filtering issues by message substring, case-insensitive

### Sorting

Errors first, then warnings. Within each severity, sorted by document order (path comparison: root type → index chain).

### Interactions

- **Click issue row** → navigate to the offending instruction via `onNavigateToInstruction(issue.path)`. For state issues without a specific path, resolve to the first instruction containing that state using `navigateToState(stateName)`.
- **Issues update live** as the user edits, driven by the validation engine's incremental re-validation through `editorState.validationIssues`.

### Empty State

Green checkmark icon + "No issues found" in `colors.silverMist` text.

## RightSidebarTabs Expansion

The existing `RightSidebarTabs` grows from 2 tabs to 4.

### Tab Order

1. **Properties** — existing instruction property editor (PropertyPanel)
2. **Palette** — existing searchable type catalog (PalettePanel)
3. **States** — new StatesPanel
4. **Issues** — new IssuesPanel

### Badge Indicators

The Issues tab shows a badge dot:
- **Red dot** when `validationIssues` contains any ERROR severity issues
- **Yellow dot** when `validationIssues` contains only WARNING severity issues
- **No dot** when clean

The States tab shows no badge (state count is visible in the panel header).

### Tab Bar Rendering

Horizontal tab bar at the top of the right sidebar. Each tab is a text label. Active tab has bold text + accent underline. Inactive tabs have secondary text color.

With 4 tabs, the labels use abbreviated text to fit: `Props` | `Palette` | `States` | `Issues`.

## State Navigation Utility

Both StatesPanel and IssuesPanel need to navigate to instructions. A shared utility in `NpcEditorState`:

```kotlin
// Find the first instruction path containing a State sensor with the given name
fun findStateInstructionPath(stateName: String): InstructionPath?

// Navigate: select instruction + expand ancestors
fun navigateToInstruction(path: InstructionPath) {
    selectInstruction(path)
}
```

`findStateInstructionPath` walks the instruction tree (main, interaction, death) looking for a State sensor where the `Key` attribute matches `stateName`. Returns the path of the first match, or null.

The UI composables call `onNavigateToInstruction(path)` which the parent wires to `editorState.navigateToInstruction(path)` + `treeState.expandTo(path)`.

## File Organization

### New Files

```
state/
├── ValidationEngine.kt           — centralized validation with incremental support
├── ValidationIssue.kt            — issue data model (IssueSeverity, IssueCategory, ValidationIssue)
├── SchemaValidator.kt            — per-instruction type registry attribute validation
├── StructuralValidator.kt        — state validation + empty instructions + unknown references
├── ComputeExpressionValidator.kt — surfaces ComputeValidator per compute field in tree
ui/
├── panels/
│   ├── StatesPanel.kt            — discovered states list with validation badges
│   └── IssuesPanel.kt            — aggregated issues with filters and navigation
```

### Modified Files

```
state/
├── NpcEditorState.kt             — add ValidationEngine, validationIssues state,
│                                   thread changedPath through onRoleChanged(),
│                                   add findStateInstructionPath(), navigateToInstruction()
├── NpcEditCommand.kt             — add affectedPath property to interface
├── InstructionCommands.kt        — implement affectedPath on each command
├── ComponentCommands.kt          — implement affectedPath on each command
├── StateValidation.kt            — refactored: logic moves to StructuralValidator,
│                                   this file either deleted or kept as thin delegation
ui/
├── components/
│   └── RightSidebarTabs.kt       — expand from 2 to 4 tabs, add badge indicators,
│                                   abbreviated tab labels, wire StatesPanel/IssuesPanel
```

## Testing Strategy

### Unit Tests

- **ValidationEngineTest**: Full validation produces correct issues for a role with known problems. Incremental validation only re-validates the changed subtree. Issue map correctly invalidated.
- **SchemaValidatorTest**: Missing required attributes detected. Value out of range detected. Unknown types detected. Deprecated types produce warnings. Valid instructions produce no issues.
- **StructuralValidatorTest**: Orphan getters, unreachable setters, undefined start/busy states (existing StateValidation tests migrated). Empty instruction detected. Unknown reference detected.
- **ComputeExpressionValidatorTest**: Syntax errors surfaced. Unknown identifiers surfaced. Valid expressions produce no issues.
- **StatesPanelTest**: Renders discovered states with correct grouping. Sub-states indented under parents. Validation badges reflect issue state.
- **IssuesPanelTest**: Renders issues sorted by severity then path. Category filter works. Severity filter works. Search filter works. Click navigates.
- **RightSidebarTabsTest**: All 4 tabs render. Badge indicator reflects issue state. Tab switching shows correct panel.
