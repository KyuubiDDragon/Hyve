# Decompiled Sources Syntax Highlighting

## Problem

When a user clicks a search result in the Knowledge tool window to open a decompiled `.java` file, IntelliJ only provides basic lexical highlighting. Full semantic highlighting, symbol resolution, and navigation are missing because the decompiled directory is not registered with IntelliJ's project model.

The user's previous workaround was opening the decompiled sources as a separate IntelliJ project and marking the root folder as "Source root."

## Goal

Register the decompiled Java sources directory as a synthetic library via `AdditionalLibraryRootsProvider` so that IntelliJ's Java language engine provides full syntax highlighting, symbol resolution, and navigation when files are opened from search results.

## Scope

- **In scope**: Registering decompiled sources as a synthetic library, version-change triggers, post-decompilation triggers.
- **Out of scope**: Syntax highlighting in search result card snippets (explicitly excluded per user request). `BuildIndexAction` (single-corpus) is excluded — it does not run decompilation.

## Design

### New Class: `DecompiledSourcesLibraryProvider`

**Location**: `plugins/hyve-knowledge/src/com/hyve/knowledge/bridge/DecompiledSourcesLibraryProvider.kt`

Extends `AdditionalLibraryRootsProvider`. Overrides `getAdditionalProjectLibraries(Project)`:

1. Reads `KnowledgeSettings.getInstance().resolvedDecompilePath()`.
2. Resolves the directory as a `VirtualFile` via `LocalFileSystem.getInstance().refreshAndFindFileByPath()` (ensures VFS is fresh after decompilation writes).
3. If the directory exists, returns a custom `SyntheticLibrary` subclass that also implements `ItemPresentation` (required for display in External Libraries tree). `SyntheticLibrary.newImmutableLibrary()` does not support `ItemPresentation` — the subclass approach is necessary.
4. If it does not exist (pre-decompilation), returns an empty collection.
5. Presentation name logic:
   - If `decompileOutputPath` is custom (non-empty): `"Hytale Decompiled Sources"`
   - If `activeVersion` is set: `"Hytale Decompiled Sources (<version-slug>)"`
   - Otherwise (legacy unversioned): `"Hytale Decompiled Sources"`

### Registration

Declared in both plugin descriptors via the `<additionalLibraryRootsProvider>` extension point:

- `plugins/hyve-knowledge/resources/META-INF/plugin.xml` (standalone module development/testing — excluded from shipped build by `resources.filter.exclude`)
- `hyve-plugin/src/main/resources/META-INF/hyve-knowledge.xml` (merged descriptor that ships in the distributed plugin)

```xml
<additionalLibraryRootsProvider
    implementation="com.hyve.knowledge.bridge.DecompiledSourcesLibraryProvider"/>
```

No project model mutation is needed. The library is synthetic and read-only.

### Version Change Trigger

When `activeVersion` changes, fire `AdditionalLibraryRootsListener.fireAdditionalLibraryChanged(project, null, emptyList(), emptyList(), null)`. This causes IntelliJ to re-call `getAdditionalProjectLibraries()`, picking up the new decompiled path.

Integration points:

1. **`KnowledgeSettingsConfigurable`** (line ~79-83): After `state.activeVersion = newVersion`, fire the listener event. Since `KnowledgeSettings` is app-level (`Service.Level.APP`), iterate `ProjectManager.getInstance().openProjects` and fire on each project's message bus. This code runs on EDT (Swing UI setter), so no threading concern.
2. **`BuildAllIndexAction.BuildAllTask.onSuccess()`**: Fire the listener event on the task's project. `onSuccess()` runs on EDT, so no threading concern. Do NOT fire from `run()` which executes on a background thread.
3. **`BuildAllIndexAction.SiblingIndexTask.onFinished()`**: Fire **after** the original `activeVersion` is restored. `onFinished()` runs after `onSuccess()` and restores the original install path and version. Firing in `onSuccess()` would temporarily expose the sibling's decompiled path before `onFinished()` undoes it.

### Post-Decompilation Trigger

`BuildAllIndexAction` runs decompilation as part of indexing. After decompilation completes and sources are written to disk, the `onSuccess()` callback fires `AdditionalLibraryRootsListener` so the library appears immediately without requiring a restart.

### What This Provides

- Full Java keyword and semantic syntax highlighting in opened decompiled files.
- Symbol resolution across decompiled classes (click a type reference to navigate to its decompiled source).
- Code structure view, find usages, go-to-definition within the decompiled codebase.
- Automatic update when the active Hytale version changes or after re-indexing.

## Files Changed

| File | Change |
|------|--------|
| `plugins/hyve-knowledge/src/com/hyve/knowledge/bridge/DecompiledSourcesLibraryProvider.kt` | New — `AdditionalLibraryRootsProvider` implementation with inner `SyntheticLibrary` + `ItemPresentation` subclass |
| `plugins/hyve-knowledge/resources/META-INF/plugin.xml` | Add `<additionalLibraryRootsProvider>` extension |
| `hyve-plugin/src/main/resources/META-INF/hyve-knowledge.xml` | Add `<additionalLibraryRootsProvider>` extension |
| `plugins/hyve-knowledge/src/com/hyve/knowledge/settings/KnowledgeSettingsConfigurable.kt` | Fire `AdditionalLibraryRootsListener` on version change |
| `plugins/hyve-knowledge/src/com/hyve/knowledge/actions/BuildAllIndexAction.kt` | Fire `AdditionalLibraryRootsListener` in `BuildAllTask.onSuccess()` and `SiblingIndexTask.onFinished()` |

## Testing

- Unit test: Presentation name reflects version slug when set, omits it for legacy/custom paths.
- Manual integration: Change active version in settings, verify library root updates. Run indexing, verify library appears after decompilation completes. Open decompiled file, verify full syntax highlighting.
