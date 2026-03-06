# NPC Editor Milestone 9 — File Management Design

> **Date**: 2026-03-06
> **Status**: Approved
> **Module**: `plugins/hyve-npc/`, `plugins/hyve-common/`
> **Scope**: NPC settings, ZIP extraction, setup banner, new file action, settings panel, Mac path support
> **Depends on**: Milestones 1–8 (full NPC editor pipeline including state flow canvas)

## Context

Milestones 1–8 built the complete NPC visual editor: domain model, JSON parser/serializer, compute expressions, editor state with undo/redo, IntelliJ shell, instruction tree UI, file-type editors, validation, and state flow canvas. The editor can open and edit NPC role JSON files — but has no way to get those files onto disk in the first place.

NPC roles live inside `Assets.zip` under `Server/NPC/Roles/`. Users currently need to manually extract them. There is no "New NPC File" action and no first-run guidance when the roles directory doesn't exist.

Milestone 9 delivers the zero-to-editing pipeline: extract NPC roles from Assets.zip, configure the roles directory, prompt users on first run, and create new NPC files from templates.

## Approach

**Configurable roles directory.** `NpcSettings` stores whether to use the Hytale install directory or a custom project directory. Resolution goes through `HytaleInstallPath.npcRolesPath()` for install mode (with Mac bundle support) or a user-provided path for custom mode.

**Background ZIP extraction.** `NpcRolesExtractor` reads `Assets.zip`, extracts `Server/NPC/Roles/**/*.json` to the target directory. Runs as a `Task.Backgroundable` with progress reporting. Does not overwrite existing files by default.

**Setup banner.** `EditorNotificationProvider` displays a non-modal banner when the roles directory is unconfigured or missing. Offers "Extract from Assets.zip" and "Configure Path" actions.

**New file action.** `NewNpcFileAction` creates NPC files from minimal skeleton templates for all four role types.

## Mac Path Support

`HytaleInstallPath.dataRoot()` already handles Mac `.app` bundle resolution (`Client/Hytale.app/Contents/Resources/Data/`), but it is private. The derived path methods (`assetsZipPath()`, `serverJarPath()`, etc.) all go through `dataRoot()` internally.

`NpcRolesPath.resolveFrom()` currently receives `HytaleInstallPath.get()` (the raw install root) and naively appends `Server/NPC/Roles`. On Mac, the actual path is `{installRoot}/Client/Hytale.app/Contents/Resources/Data/Server/NPC/Roles`.

**Fix:** Add `npcRolesPath()` to `HytaleInstallPath`:

```kotlin
fun npcRolesPath(): Path? {
    return dataRoot()?.resolve("Server/NPC/Roles")
}
```

`NpcSettings.resolveRolesDirectory()` in `HYTALE_INSTALL` mode calls `HytaleInstallPath.npcRolesPath()`. `NpcRolesPath.resolveFrom()` stays as-is for the `CUSTOM` mode case where the user provides an explicit path.

## NpcSettings

Project-level `PersistentStateComponent` storing the NPC roles directory configuration.

```kotlin
data class NpcSettingsState(
    var rolesMode: RolesMode = RolesMode.HYTALE_INSTALL,
    var customRolesPath: String = ""
)

enum class RolesMode {
    HYTALE_INSTALL,   // Derive from HytaleInstallPath: {root}/Server/NPC/Roles
    CUSTOM            // User-specified directory (e.g., inside their project)
}
```

### Resolution logic

`NpcSettings.resolveRolesDirectory(): Path?`
- `HYTALE_INSTALL` -> `HytaleInstallPath.npcRolesPath()`, returns null if path doesn't exist on disk
- `CUSTOM` -> validates `customRolesPath` exists as a directory

The file tree sidebar (`FileTreeState`) currently derives the roles directory inline. M9 refactors it to read from `NpcSettings.resolveRolesDirectory()`, making the source configurable.

## NpcRolesExtractor

Extracts NPC role files from `Assets.zip` to the configured roles directory.

```kotlin
object NpcRolesExtractor {
    fun extract(
        assetsZipPath: Path,
        targetDirectory: Path,
        progressIndicator: ProgressIndicator
    ): ExtractionResult
}

data class ExtractionResult(
    val extractedCount: Int,
    val skippedCount: Int,      // Already exist on disk, not overwritten
    val errors: List<String>
)
```

### Behavior

- Scans `Assets.zip` for entries matching `Server/NPC/Roles/**/*.json`
- Strips the `Server/NPC/Roles/` prefix, writes to `targetDirectory` preserving subdirectory structure (e.g., `Creature/Critter/Squirrel.json`)
- Does not overwrite existing files by default — user-edited files are preserved. A "force overwrite" option available for resetting to vanilla.
- Creates parent directories as needed
- Reports progress via `ProgressIndicator` (fraction = entries processed / total)

### Invocation

Wrapped in `NpcRolesExtractTask`, an IntelliJ `Task.Backgroundable` — runs on a background thread with a progress bar in the status area. Called from the setup banner or from the NPC settings panel.

### Error handling

If `Assets.zip` is missing or the NPC roles prefix isn't found inside it, returns an error result. The caller shows a balloon notification.

## Setup Banner

`NpcSetupNotificationProvider` extends `EditorNotificationProvider`. Displays a banner at the top of the NPC editor when the roles directory is unconfigured or missing.

### When it shows

`NpcSettings.resolveRolesDirectory()` returns `null` or the returned path doesn't exist on disk. Checked on every NPC file open and when settings change.

### Banner content

```
! NPC roles directory not found.  [Extract from Assets.zip]  [Configure Path]  [Dismiss]
```

- **Extract from Assets.zip** — Resolves `HytaleInstallPath.assetsZipPath()`. If found, prompts for target directory (defaulting to `{installPath}/Server/NPC/Roles/` or Mac equivalent via `npcRolesPath()`), then runs `NpcRolesExtractor` as a background task. On completion, updates `NpcSettings` and refreshes the file tree.
- **Configure Path** — Opens Tools -> Hyve -> NPC settings panel.
- **Dismiss** — Hides the banner for the current session (not persisted across IDE restarts).

### Implementation

Returns an `EditorNotificationPanel` for files accepted by `NpcFileDetector`. Returns `null` (no banner) when the roles directory is valid or the banner has been dismissed.

### File tree integration

After extraction completes, fires `NpcSettings` change event -> `FileTreeState` picks up the new directory and reloads.

## NewNpcFileAction

Action registered in the Tools menu and available via right-click context. Creates a new NPC role JSON file from a minimal skeleton template.

### Dialog

`NewNpcFileDialog` extends `DialogWrapper` with two fields:
- **File name** — text input, auto-appends `.json` if missing
- **Role type** — dropdown: Variant, Abstract Template, Generic Template, Component

### Templates

Minimal valid JSON for each type, stored in `NpcFileTemplates`:

```json
// Variant
{ "Type": "VARIANT", "Extends": "", "Instructions": [] }

// Abstract Template
{ "Type": "ABSTRACT", "Instructions": [] }

// Generic Template
{ "Type": "GENERIC", "Instructions": [] }

// Component
{ "Type": "COMPONENT", "Instructions": [] }
```

### Target directory logic

- Right-click on a directory in file tree -> creates in that directory
- Right-click on a file in file tree -> creates in that file's parent directory
- Tools menu invocation -> creates in the roles root directory
- Roles directory not configured -> shows error balloon, no-op

### After creation

Opens the new file in the NPC visual editor via `FileEditorManager.openFile()`, then refreshes `FileTreeState`.

## NPC Settings Panel

Sub-configurable under Tools -> Hyve -> NPC. Swing UI matching the `HyveSettingsConfigurable` pattern.

```
+---------------------------------------------------+
| NPC Roles Directory                                |
|                                                    |
| (o) Hytale install directory                       |
|     Server/NPC/Roles (resolved: /path/to/...)      |
|                                                    |
| ( ) Custom directory                               |
|     [________________________] [Browse...]          |
|                                                    |
| Status: 897 NPC files found                        |
|                                                    |
| [Extract from Assets.zip]  [Refresh]               |
+---------------------------------------------------+
```

- Radio buttons toggle `RolesMode`
- Custom path field enabled only when `CUSTOM` selected
- Status label shows file count or error state
- "Extract from Assets.zip" button triggers `NpcRolesExtractor` with a target confirmation dialog
- "Refresh" rescans the directory and updates file count

### Registration

`NpcSettingsConfigurable` registered as a child of `hyve.settings` in the launcher's `hyve-npc.xml`:

```xml
<projectConfigurable
    parentId="hyve.settings"
    id="hyve.npc.settings"
    displayName="NPC"
    instance="com.hyve.npc.settings.NpcSettingsConfigurable"/>
```

## File Organization

### New files

```
settings/
  NpcSettings.kt                  # PersistentStateComponent, RolesMode, resolveRolesDirectory()
  NpcSettingsConfigurable.kt      # Swing settings panel under Tools -> Hyve -> NPC
extract/
  NpcRolesExtractor.kt            # ZIP extraction logic (Assets.zip -> target dir)
  NpcRolesExtractTask.kt          # Task.Backgroundable wrapper with progress
actions/
  NewNpcFileAction.kt             # New NPC file dialog + template creation
  NewNpcFileDialog.kt             # DialogWrapper with name + role type fields
  NpcFileTemplates.kt             # Skeleton JSON strings for each role type
editor/
  NpcSetupNotificationProvider.kt # Banner when roles dir missing
```

### Modified files

```
hyve-common/.../HytaleInstallPath.kt         # Add npcRolesPath()
hyve-npc/.../editor/NpcRolesPath.kt          # Add resolveFromCustom() for CUSTOM mode
hyve-npc/.../ui/sidebar/FileTreePanel.kt     # Read from NpcSettings instead of inline resolution
hyve-npc/.../editor/NpcEditorContent.kt      # Wire FileTreeState to NpcSettings
hyve-plugin/.../META-INF/hyve-npc.xml        # Add settings, notification provider, action registrations
```

## Testing Strategy

JUnit 4 for all tests (matching project conventions). `Files.createTempDirectory()` for temp dirs.

| Area | Coverage | Est. count |
|------|----------|------------|
| `NpcRolesExtractor` | Extract from real zip, skip existing, force overwrite, missing prefix, empty zip, Mac paths | ~7 |
| `NpcSettings` | Resolve HYTALE_INSTALL mode, resolve CUSTOM mode, null paths, persistence round-trip | ~5 |
| `NpcFileTemplates` | Each template produces valid JSON, parseable by NpcJsonParser | ~4 |
| `NewNpcFileAction` | File creation in target dir, auto-append .json, duplicate name handling | ~3 |
| `NpcSetupNotificationProvider` | Shows when missing, hides when configured, hides after dismiss | ~3 |
| `HytaleInstallPath.npcRolesPath()` | Direct path, Mac bundle path, null install | ~3 |

**~25 tests total.**
