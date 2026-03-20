# Decompiled Sources Syntax Highlighting Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Register decompiled Java sources as a `SyntheticLibrary` so IntelliJ provides full syntax highlighting, symbol resolution, and navigation when opening files from Knowledge search results.

**Architecture:** Single `AdditionalLibraryRootsProvider` implementation reads the decompiled path from `KnowledgeSettings`, exposes it via a custom `SyntheticLibrary` subclass that implements `ItemPresentation`, and refreshes via `AdditionalLibraryRootsListener` when the active version changes or indexing completes.

**Tech Stack:** IntelliJ Platform SDK (`AdditionalLibraryRootsProvider`, `SyntheticLibrary`, `AdditionalLibraryRootsListener`), Kotlin, JUnit 4

**Build system:** All Gradle commands run from `hyve-plugin/` directory (`cd hyve-plugin && ./gradlew ...`). There is no `:plugins:hyve-knowledge` module — all plugin sources compile as part of the single `hyve-plugin` project.

---

## File Map

| File | Action | Responsibility |
|------|--------|----------------|
| `plugins/hyve-knowledge/src/com/hyve/knowledge/bridge/DecompiledSourcesLibraryProvider.kt` | Create | `AdditionalLibraryRootsProvider` + inner `SyntheticLibrary` subclass |
| `plugins/hyve-knowledge/testSrc/com/hyve/knowledge/bridge/DecompiledSourcesLibraryProviderTest.kt` | Create | Unit tests for presentation name logic |
| `hyve-plugin/src/main/resources/META-INF/hyve-knowledge.xml` | Modify | Add `<additionalLibraryRootsProvider>` extension |
| `plugins/hyve-knowledge/resources/META-INF/plugin.xml` | Modify | Add `<additionalLibraryRootsProvider>` extension (dev reference, excluded from shipped build) |
| `plugins/hyve-knowledge/src/com/hyve/knowledge/settings/KnowledgeSettingsConfigurable.kt` | Modify | Fire library roots changed on version switch |
| `plugins/hyve-knowledge/src/com/hyve/knowledge/actions/BuildAllIndexAction.kt` | Modify | Fire library roots changed in `BuildAllTask.onSuccess()` and `SiblingIndexTask.onFinished()` |

**Note on plugin descriptors:** `hyve-plugin/build.gradle.kts` excludes per-plugin `META-INF/plugin.xml` files (`resources.filter.exclude("META-INF/plugin.xml")`). The shipped descriptor is `hyve-knowledge.xml`. We update both for development completeness, but only `hyve-knowledge.xml` is loaded at runtime.

---

### Task 1: Write failing tests for `DecompiledSourcesLibraryProvider`

**Files:**
- Create: `plugins/hyve-knowledge/testSrc/com/hyve/knowledge/bridge/DecompiledSourcesLibraryProviderTest.kt`

- [ ] **Step 1: Write the test class**

Tests exercise the pure presentation name logic extracted into a companion function. The `resolveLibraryRoot` function depends on `LocalFileSystem.getInstance()` which requires a running IntelliJ Application — it cannot be unit-tested without the platform test framework. We test only the pure logic here; VFS resolution is verified manually via `runIde`.

```kotlin
// Copyright 2026 Hyve. All rights reserved.
package com.hyve.knowledge.bridge

import org.junit.Assert.*
import org.junit.Test

class DecompiledSourcesLibraryProviderTest {

    @Test
    fun `presentationName includes version slug when set`() {
        val name = DecompiledSourcesLibraryProvider.presentationName(
            activeVersion = "pre-release-0.4.2-abc1234",
            customPath = "",
        )
        assertEquals("Hytale Decompiled Sources (pre-release-0.4.2-abc1234)", name)
    }

    @Test
    fun `presentationName omits version for legacy unversioned`() {
        val name = DecompiledSourcesLibraryProvider.presentationName(
            activeVersion = "",
            customPath = "",
        )
        assertEquals("Hytale Decompiled Sources", name)
    }

    @Test
    fun `presentationName omits version when custom path is set`() {
        val name = DecompiledSourcesLibraryProvider.presentationName(
            activeVersion = "pre-release-0.4.2-abc1234",
            customPath = "/custom/path",
        )
        assertEquals("Hytale Decompiled Sources", name)
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd hyve-plugin && ./gradlew test --tests "com.hyve.knowledge.bridge.DecompiledSourcesLibraryProviderTest" --info`

Expected: FAIL — `DecompiledSourcesLibraryProvider` class does not exist yet.

- [ ] **Step 3: Commit**

```bash
git add plugins/hyve-knowledge/testSrc/com/hyve/knowledge/bridge/DecompiledSourcesLibraryProviderTest.kt
git commit -m "test: add failing tests for DecompiledSourcesLibraryProvider"
```

---

### Task 2: Implement `DecompiledSourcesLibraryProvider`

**Files:**
- Create: `plugins/hyve-knowledge/src/com/hyve/knowledge/bridge/DecompiledSourcesLibraryProvider.kt`

- [ ] **Step 1: Write the implementation**

`SyntheticLibrary.newImmutableLibrary()` does not accept `ItemPresentation` — the library must implement `ItemPresentation` directly for IntelliJ to display it in the External Libraries tree. We subclass `SyntheticLibrary` and implement `ItemPresentation` on the subclass.

```kotlin
// Copyright 2026 Hyve. All rights reserved.
package com.hyve.knowledge.bridge

import com.hyve.knowledge.settings.KnowledgeSettings
import com.intellij.navigation.ItemPresentation
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.AdditionalLibraryRootsProvider
import com.intellij.openapi.roots.SyntheticLibrary
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import java.io.File
import javax.swing.Icon

class DecompiledSourcesLibraryProvider : AdditionalLibraryRootsProvider() {

    override fun getAdditionalProjectLibraries(project: Project): Collection<SyntheticLibrary> {
        val settings = KnowledgeSettings.getInstance()
        val decompileDir = settings.resolvedDecompilePath()
        val root = resolveLibraryRoot(decompileDir) ?: return emptyList()

        val name = presentationName(
            activeVersion = settings.state.activeVersion,
            customPath = settings.state.decompileOutputPath,
        )

        return listOf(DecompiledSourcesLibrary(root, name))
    }

    private class DecompiledSourcesLibrary(
        private val root: VirtualFile,
        private val displayName: String,
    ) : SyntheticLibrary(), ItemPresentation {

        override fun getSourceRoots(): Collection<VirtualFile> = listOf(root)
        override fun getPresentableText(): String = displayName
        override fun getIcon(unused: Boolean): Icon? = null

        override fun equals(other: Any?): Boolean =
            other is DecompiledSourcesLibrary && root == other.root

        override fun hashCode(): Int = root.hashCode()
    }

    companion object {
        fun presentationName(activeVersion: String, customPath: String): String {
            if (customPath.isNotBlank() || activeVersion.isBlank()) {
                return "Hytale Decompiled Sources"
            }
            return "Hytale Decompiled Sources ($activeVersion)"
        }

        private fun resolveLibraryRoot(decompileDir: File): VirtualFile? {
            if (!decompileDir.isDirectory) return null
            return LocalFileSystem.getInstance()
                .refreshAndFindFileByPath(decompileDir.absolutePath.replace('\\', '/'))
        }
    }
}
```

- [ ] **Step 2: Run tests to verify they pass**

Run: `cd hyve-plugin && ./gradlew test --tests "com.hyve.knowledge.bridge.DecompiledSourcesLibraryProviderTest" --info`

Expected: All 3 tests PASS.

- [ ] **Step 3: Commit**

```bash
git add plugins/hyve-knowledge/src/com/hyve/knowledge/bridge/DecompiledSourcesLibraryProvider.kt
git commit -m "feat: add DecompiledSourcesLibraryProvider for syntax highlighting"
```

---

### Task 3: Register extension point in plugin descriptors

**Files:**
- Modify: `hyve-plugin/src/main/resources/META-INF/hyve-knowledge.xml:2-41` (extensions block)
- Modify: `plugins/hyve-knowledge/resources/META-INF/plugin.xml:32-58` (extensions block)

- [ ] **Step 1: Add extension to shipped hyve-knowledge.xml**

In `hyve-plugin/src/main/resources/META-INF/hyve-knowledge.xml`, add inside the `<extensions defaultExtensionNs="com.intellij">` block, after the `<notificationGroup>` element (line 39):

```xml
    <additionalLibraryRootsProvider
        implementation="com.hyve.knowledge.bridge.DecompiledSourcesLibraryProvider"/>
```

- [ ] **Step 2: Add extension to standalone plugin.xml**

In `plugins/hyve-knowledge/resources/META-INF/plugin.xml`, add inside the `<extensions defaultExtensionNs="com.intellij">` block, after the `<notificationGroup>` element (line 57):

```xml
    <additionalLibraryRootsProvider
        implementation="com.hyve.knowledge.bridge.DecompiledSourcesLibraryProvider"/>
```

- [ ] **Step 3: Verify build compiles**

Run: `cd hyve-plugin && ./gradlew classes`

Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add plugins/hyve-knowledge/resources/META-INF/plugin.xml hyve-plugin/src/main/resources/META-INF/hyve-knowledge.xml
git commit -m "feat: register DecompiledSourcesLibraryProvider extension point"
```

---

### Task 4: Fire library roots changed on version switch in settings

**Files:**
- Modify: `plugins/hyve-knowledge/src/com/hyve/knowledge/settings/KnowledgeSettingsConfigurable.kt:77-83`

- [ ] **Step 1: Add the listener fire after version change**

In `KnowledgeSettingsConfigurable.kt`, the version-change setter is at lines 77-83 inside the `GeneralConfigurable` class. After line 82 (`KnowledgeConfig.writeToFile(settings.toConfig())`), add the library roots refresh. Add the necessary imports at the top of the file.

Add imports:
```kotlin
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.roots.AdditionalLibraryRootsListener
```

The setter block (lines 77-83) becomes:

```kotlin
setter = { value ->
    val newVersion = if (value == "(legacy / unversioned)") "" else value ?: ""
    if (newVersion != state.activeVersion) {
        state.activeVersion = newVersion
        KnowledgeDatabaseFactory.resetInstance()
        KnowledgeConfig.writeToFile(settings.toConfig())
        for (openProject in ProjectManager.getInstance().openProjects) {
            AdditionalLibraryRootsListener.fireAdditionalLibraryChanged(
                openProject, null, emptyList(), emptyList(), null,
            )
        }
    }
},
```

Note: `fireAdditionalLibraryChanged` takes 5 parameters: `(project, libraryName, addedRoots, removedRoots, libraryPresentableName)`. Passing `null` for names and empty lists for roots triggers a full rescan, which is what we want since the entire library root changes.

- [ ] **Step 2: Verify build compiles**

Run: `cd hyve-plugin && ./gradlew classes`

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add plugins/hyve-knowledge/src/com/hyve/knowledge/settings/KnowledgeSettingsConfigurable.kt
git commit -m "feat: refresh library roots when active version changes in settings"
```

---

### Task 5: Fire library roots changed after indexing completes

**Files:**
- Modify: `plugins/hyve-knowledge/src/com/hyve/knowledge/actions/BuildAllIndexAction.kt:215-227` (BuildAllTask.onSuccess) and `plugins/hyve-knowledge/src/com/hyve/knowledge/actions/BuildAllIndexAction.kt:408-415` (SiblingIndexTask.onFinished)

- [ ] **Step 1: Add the import**

Add import at the top of `BuildAllIndexAction.kt`:
```kotlin
import com.intellij.openapi.roots.AdditionalLibraryRootsListener
```

- [ ] **Step 2: Add the listener fire to BuildAllTask.onSuccess()**

In `BuildAllTask.onSuccess()` (line 215), insert the library roots refresh after the notification (line 223) and before `checkForSiblingPatchlines()`:

```kotlin
        override fun onSuccess() {
            NotificationGroupManager.getInstance()
                .getNotificationGroup("Hyve Knowledge")
                .createNotification(
                    "All knowledge indices built",
                    results.joinToString("\n"),
                    NotificationType.INFORMATION,
                )
                .notify(project)

            project?.let {
                AdditionalLibraryRootsListener.fireAdditionalLibraryChanged(
                    it, null, emptyList(), emptyList(), null,
                )
            }

            checkForSiblingPatchlines()
        }
```

- [ ] **Step 3: Add the listener fire to SiblingIndexTask.onFinished()**

The sibling task's `onFinished()` (line 408) restores the original `activeVersion`. The library roots refresh must happen **after** this restoration so the provider reads the correct (restored) version. Add the fire at the end of `onFinished()`:

```kotlin
        override fun onFinished() {
            // Always restore original state, even on failure/cancel
            val settings = KnowledgeSettings.getInstance()
            originalInstallPath?.let { HytaleInstallPath.set(it) }
            settings.state.activeVersion = originalActiveVersion
            KnowledgeDatabaseFactory.resetInstance()
            KnowledgeConfig.writeToFile(settings.toConfig())

            project?.let {
                AdditionalLibraryRootsListener.fireAdditionalLibraryChanged(
                    it, null, emptyList(), emptyList(), null,
                )
            }
        }
```

Note: We fire in `onFinished()` (not `onSuccess()`) because `onFinished()` runs after `onSuccess()` and after the active version is restored. Firing in `onSuccess()` would temporarily expose the sibling's decompiled path, which `onFinished()` immediately undoes.

- [ ] **Step 4: Verify build compiles**

Run: `cd hyve-plugin && ./gradlew classes`

Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Run all existing tests to verify no regressions**

Run: `cd hyve-plugin && ./gradlew test --info`

Expected: All tests PASS.

- [ ] **Step 6: Commit**

```bash
git add plugins/hyve-knowledge/src/com/hyve/knowledge/actions/BuildAllIndexAction.kt
git commit -m "feat: refresh library roots after indexing and sibling patchline indexing"
```

---

### Task 6: Manual verification with `runIde`

- [ ] **Step 1: Launch the dev IDE**

Run: `cd hyve-plugin && ./gradlew runIde`

- [ ] **Step 2: Verify the synthetic library appears**

1. Open any project in the dev IDE.
2. If you have decompiled sources at `~/.hyve/knowledge/decompiled/` (or a versioned path), check **Project** view > **External Libraries** — a "Hytale Decompiled Sources" entry should appear.
3. If no decompiled sources exist, the entry should not appear.

- [ ] **Step 3: Verify syntax highlighting**

1. Open the Knowledge tool window and search for something (e.g., "getHealth").
2. Click a code search result to open the decompiled `.java` file.
3. Verify that the file has full Java syntax highlighting (keywords colored, strings highlighted, type references navigable).

- [ ] **Step 4: Verify version change refresh**

1. Go to Settings > Hyve Knowledge > Active Version.
2. Switch to a different version.
3. Verify the External Libraries entry updates to reflect the new version slug.

- [ ] **Step 5: Commit all remaining changes (if any)**

If manual testing revealed any fixes needed, commit them:
```bash
git add -A
git commit -m "fix: adjustments from manual verification"
```
