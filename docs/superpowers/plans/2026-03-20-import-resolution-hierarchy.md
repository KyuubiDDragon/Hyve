# Directory-Scoped Imports and Hierarchy Naming Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix import resolution to scan sibling .ui files (matching game behavior) and clean up hierarchy display to match source file structure.

**Architecture:** ImportResolver scans sibling .ui files when an import resolves via search path fallback, merging their templates into the primary scope. Hierarchy display uses a `hierarchyDisplayName()` extension to suppress `_auto_` prefixes and show variable references. Synthetic Root is hidden from the hierarchy tree.

**Tech Stack:** Kotlin, JUnit 4, AssertJ, Compose (Jewel)

**Spec:** `docs/superpowers/specs/2026-03-20-import-resolution-hierarchy-design.md`

---

### Task 1: Directory-scoped sibling imports

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/parser/imports/ImportResolver.kt`
- Modify: `plugins/hyve-ui/testSrc/com/hyve/ui/parser/imports/ImportResolverSearchPathTest.kt`

- [ ] **Step 1: Write failing test for sibling template availability**

Add to `ImportResolverSearchPathTest.kt`:

```kotlin
@Test
fun `search path import includes sibling ui file templates`() {
    // Arrange: Main imports Common.ui via search path.
    // Container.ui is a sibling of Common.ui and defines @DecoratedContainer.
    val projectDir = tempFolder.newFolder("project")
    val vanillaDir = tempFolder.newFolder("vanilla")
    val vanillaCommonDir = File(vanillaDir, "Common")
    vanillaCommonDir.mkdirs()

    val mainFile = File(projectDir, "Main.ui")
    mainFile.writeText("Group {}")

    File(vanillaCommonDir, "Common.ui").writeText("@CommonVar = 1;")
    File(vanillaCommonDir, "Container.ui").writeText("""
        @DecoratedContainer = Group {
            LayoutMode: Top;
        };
    """.trimIndent())

    val resolver = ImportResolver(
        baseDirectory = projectDir.toPath(),
        searchPaths = listOf(vanillaDir.toPath())
    )
    val scope = VariableScope(name = "test")
    val doc = minimalDocument(imports = mapOf(ImportAlias("\$C") to "Common.ui"))

    // Act
    val errors = resolver.resolveImports(doc, mainFile.toPath(), scope)

    // Assert: both Common.ui vars and Container.ui templates available
    assertThat(errors).isEmpty()
    val resolved = scope.getResolvedImport("C")
    assertThat(resolved).isNotNull
    assertThat(resolved!!.getVariable("CommonVar")).isNotNull
    assertThat(resolved.getTemplate("DecoratedContainer")).isNotNull
}
```

- [ ] **Step 2: Write test for sibling-only scanning (no subdirectories)**

```kotlin
@Test
fun `search path sibling scan does not include subdirectories`() {
    val projectDir = tempFolder.newFolder("project")
    val vanillaDir = tempFolder.newFolder("vanilla")
    val vanillaCommonDir = File(vanillaDir, "Common")
    vanillaCommonDir.mkdirs()
    val subDir = File(vanillaCommonDir, "SubFolder")
    subDir.mkdirs()

    val mainFile = File(projectDir, "Main.ui")
    mainFile.writeText("Group {}")

    File(vanillaCommonDir, "Common.ui").writeText("@CommonVar = 1;")
    // Template in subdirectory should NOT be found
    File(subDir, "Deep.ui").writeText("@DeepTemplate = Group {};")

    val resolver = ImportResolver(
        baseDirectory = projectDir.toPath(),
        searchPaths = listOf(vanillaDir.toPath())
    )
    val scope = VariableScope(name = "test")
    val doc = minimalDocument(imports = mapOf(ImportAlias("\$C") to "Common.ui"))

    val errors = resolver.resolveImports(doc, mainFile.toPath(), scope)

    assertThat(errors).isEmpty()
    val resolved = scope.getResolvedImport("C")
    assertThat(resolved).isNotNull
    assertThat(resolved!!.getTemplate("DeepTemplate")).isNull()
}
```

- [ ] **Step 3: Write test that primary definitions take priority over siblings**

```kotlin
@Test
fun `primary file definitions take priority over sibling definitions`() {
    val projectDir = tempFolder.newFolder("project")
    val vanillaDir = tempFolder.newFolder("vanilla")
    val vanillaCommonDir = File(vanillaDir, "Common")
    vanillaCommonDir.mkdirs()

    val mainFile = File(projectDir, "Main.ui")
    mainFile.writeText("Group {}")

    // Primary defines @Shared
    File(vanillaCommonDir, "Common.ui").writeText("@Shared = 42;")
    // Sibling also defines @Shared with different value
    File(vanillaCommonDir, "Other.ui").writeText("@Shared = 99;")

    val resolver = ImportResolver(
        baseDirectory = projectDir.toPath(),
        searchPaths = listOf(vanillaDir.toPath())
    )
    val scope = VariableScope(name = "test")
    val doc = minimalDocument(imports = mapOf(ImportAlias("\$C") to "Common.ui"))

    val errors = resolver.resolveImports(doc, mainFile.toPath(), scope)

    assertThat(errors).isEmpty()
    val resolved = scope.getResolvedImport("C")
    assertThat(resolved).isNotNull
    // Primary value (42) wins over sibling value (99)
    val shared = resolved!!.getVariable("Shared") as? com.hyve.ui.core.domain.properties.PropertyValue.Number
    assertThat(shared?.value).isEqualTo(42.0)
}
```

- [ ] **Step 4: Run tests to verify they fail**

Run: `cd hyve-plugin && ./gradlew test --tests "com.hyve.ui.parser.imports.ImportResolverSearchPathTest" --rerun`
Expected: 3 new tests FAIL

- [ ] **Step 5: Implement sibling scanning in ImportResolver**

In `ImportResolver.resolveImports()`, after a successful search-path resolution (after `break@outer` at line 92), add sibling scanning. The key change is in the `is ImportResult.Success` branch at line 99. Replace lines 98-101 with:

```kotlin
is ImportResult.Success -> {
    // If this import was resolved via search path, scan sibling .ui files
    // in the same directory and merge their templates into the scope.
    // This matches the game's behavior where importing Common.ui makes
    // all templates from sibling files (Container.ui, etc.) available.
    if (resolvedViaSearchPath) {
        mergeSiblingDefinitions(resolvedFilePath, result.scope)
    }
    scope.setResolvedImport(aliasName, result.scope)
}
```

To track whether search path was used and which file was resolved, add variables before the resolution block:

```kotlin
var resolvedViaSearchPath = false
var resolvedFilePath = resolvedPath
```

Set them when search path succeeds (inside the `outer@` loop, before `break@outer`):

```kotlin
if (result is ImportResult.Success) {
    resolvedViaSearchPath = true
    resolvedFilePath = candidate
    break@outer
}
```

Add the `mergeSiblingDefinitions` method:

```kotlin
/**
 * Scan sibling .ui files in the same directory and merge their
 * templates/variables into the given scope. Matches the game's
 * behavior where importing a file makes all sibling definitions available.
 *
 * - Only immediate siblings (not subdirectories)
 * - Primary file's definitions take priority (already in scope)
 * - Among siblings, first-encountered-wins (alphabetical order)
 * - Uses cache to avoid re-parsing files imported elsewhere
 */
private fun mergeSiblingDefinitions(primaryFile: Path, primaryScope: VariableScope) {
    val parentDir = primaryFile.parent ?: return
    val primaryNormalized = primaryFile.toAbsolutePath().normalize()

    try {
        val siblings = parentDir.toFile().listFiles { f ->
            f.isFile && f.extension.equals("ui", ignoreCase = true) &&
                f.toPath().toAbsolutePath().normalize() != primaryNormalized
        }?.sortedBy { it.name } ?: return

        for (siblingFile in siblings) {
            val siblingPath = siblingFile.toPath()
            val normalizedSiblingPath = siblingPath.toAbsolutePath().normalize().toString()

            // Skip files currently being resolved (circular prevention)
            if (normalizedSiblingPath in resolvingFiles) continue

            try {
                val source = siblingPath.readText()
                val parser = UIParser(source)
                val parseResult = parser.parse()

                if (parseResult is com.hyve.ui.core.result.Result.Success) {
                    val siblingDoc = parseResult.value
                    // Extract only definitions not already in the primary scope
                    for ((styleName, styleDef) in siblingDoc.styles) {
                        if (styleDef.elementType != null && primaryScope.getTemplate(styleName.value) == null) {
                            primaryScope.defineTemplate(styleName.value, styleDef)
                        }
                        val value = styleDef.properties[com.hyve.ui.core.id.PropertyName("_value")]
                            ?: styleDef.properties[com.hyve.ui.core.id.PropertyName("_styleAlias")]
                        if (value != null && primaryScope.getVariable(styleName.value) == null) {
                            primaryScope.defineVariable(styleName.value, value)
                        } else if (styleDef.properties.isNotEmpty() && styleDef.elementType == null
                            && primaryScope.getVariable(styleName.value) == null) {
                            val tupleValue = PropertyValue.Tuple(
                                styleDef.properties.map { (k, v) -> k.value to v }.toMap()
                            )
                            primaryScope.defineVariable(styleName.value, tupleValue)
                        }
                    }
                }
            } catch (_: Exception) {
                // Silently skip unparseable sibling files
            }
        }
    } catch (_: Exception) {
        // Silently skip if directory listing fails
    }
}
```

- [ ] **Step 6: Run tests to verify they pass**

Run: `cd hyve-plugin && ./gradlew test --tests "com.hyve.ui.parser.imports.ImportResolverSearchPathTest" --rerun`
Expected: ALL PASS

- [ ] **Step 7: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/parser/imports/ImportResolver.kt plugins/hyve-ui/testSrc/com/hyve/ui/parser/imports/ImportResolverSearchPathTest.kt
git commit -m "feat: scan sibling .ui files for search-path-resolved imports

When an import resolves via search path fallback, scan sibling .ui files
in the same directory and merge their templates into the import scope.
Matches the game's behavior where importing Common.ui makes templates
from Container.ui, ActionButton.ui, etc. available."
```

---

### Task 2: Add hierarchyDisplayName() extension function

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/core/domain/elements/AutoIdAssigner.kt`
- Create: `plugins/hyve-ui/testSrc/com/hyve/ui/core/domain/elements/HierarchyDisplayNameTest.kt`

- [ ] **Step 1: Write tests for hierarchyDisplayName()**

Create `plugins/hyve-ui/testSrc/com/hyve/ui/core/domain/elements/HierarchyDisplayNameTest.kt`:

```kotlin
// Copyright 2026 Hyve. All rights reserved.
package com.hyve.ui.core.domain.elements

import com.hyve.ui.core.domain.properties.PropertyMap
import com.hyve.ui.core.domain.properties.PropertyValue
import com.hyve.ui.core.id.ElementId
import com.hyve.ui.core.id.ElementType
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class HierarchyDisplayNameTest {

    @Test
    fun `explicit id is shown as-is`() {
        val element = UIElement(
            type = ElementType("Group"),
            id = ElementId("MyPanel"),
            properties = PropertyMap.empty()
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("MyPanel")
    }

    @Test
    fun `auto-generated id shows type name instead`() {
        val element = UIElement(
            type = ElementType("Group"),
            id = ElementId("_auto_Group_3"),
            properties = PropertyMap.empty()
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("Group")
    }

    @Test
    fun `VariableRefElement shows variable reference text`() {
        val element = UIElement(
            type = ElementType("_VariableRefElement"),
            id = ElementId("_auto__VariableRefElement_1"),
            properties = PropertyMap.of(
                "_variableRef" to PropertyValue.Text("\$C.@DecoratedContainer")
            )
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("\$C.@DecoratedContainer")
    }

    @Test
    fun `StylePrefixedElement shows style prefix text`() {
        val element = UIElement(
            type = ElementType("_StylePrefixedElement"),
            id = ElementId("_auto__StylePrefixedElement_0"),
            properties = PropertyMap.of(
                "_stylePrefix" to PropertyValue.Text("@FooterButton")
            )
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("@FooterButton")
    }

    @Test
    fun `VariableRefElement with explicit id shows the id`() {
        val element = UIElement(
            type = ElementType("_VariableRefElement"),
            id = ElementId("MyContainer"),
            properties = PropertyMap.of(
                "_variableRef" to PropertyValue.Text("\$C.@DecoratedContainer")
            )
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("MyContainer")
    }

    @Test
    fun `element with no id shows type name`() {
        val element = UIElement(
            type = ElementType("Label"),
            id = null,
            properties = PropertyMap.empty()
        )
        assertThat(element.hierarchyDisplayName()).isEqualTo("Label")
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd hyve-plugin && ./gradlew test --tests "com.hyve.ui.core.domain.elements.HierarchyDisplayNameTest" --rerun`
Expected: FAIL — `hierarchyDisplayName` not defined

- [ ] **Step 3: Implement hierarchyDisplayName()**

Add to `plugins/hyve-ui/src/com/hyve/ui/core/domain/elements/AutoIdAssigner.kt`:

```kotlin
/**
 * Display name for the hierarchy tree. Centralizes three display rules:
 * 1. Auto-generated IDs show type name (e.g., "Group" not "_auto_Group_3")
 * 2. Unresolved _VariableRefElement shows the reference (e.g., "$C.@PageOverlay")
 * 3. Unresolved _StylePrefixedElement shows the prefix (e.g., "@FooterButton")
 *
 * Elements with explicit user-authored IDs show the ID as-is.
 */
fun UIElement.hierarchyDisplayName(): String {
    // Explicit user-authored ID takes priority
    if (id != null && !id.isAutoGenerated()) return id.value

    // Unresolved template references show their reference text
    if (type.value == "_VariableRefElement") {
        val ref = (properties[com.hyve.ui.core.id.PropertyName("_variableRef")] as? com.hyve.ui.core.domain.properties.PropertyValue.Text)?.value
        if (ref != null) return ref
    }
    if (type.value == "_StylePrefixedElement") {
        val prefix = (properties[com.hyve.ui.core.id.PropertyName("_stylePrefix")] as? com.hyve.ui.core.domain.properties.PropertyValue.Text)?.value
        if (prefix != null) return prefix
    }

    // Fall back to type name
    return type.value
}
```

- [ ] **Step 4: Update UIElement.displayName() to suppress auto-IDs**

In `plugins/hyve-ui/src/com/hyve/ui/core/domain/elements/UIElement.kt`, replace the `displayName()` method (line ~157):

```kotlin
fun displayName(): String {
    if (id != null && !id.isAutoGenerated()) {
        return "${type.value} #${id.value}"
    }
    return type.value
}
```

Note: `isAutoGenerated()` is imported from `AutoIdAssigner.kt` in the same package.

- [ ] **Step 5: Run tests to verify they pass**

Run: `cd hyve-plugin && ./gradlew test --tests "com.hyve.ui.core.domain.elements.HierarchyDisplayNameTest" --rerun`
Expected: ALL PASS

- [ ] **Step 6: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/core/domain/elements/AutoIdAssigner.kt plugins/hyve-ui/src/com/hyve/ui/core/domain/elements/UIElement.kt plugins/hyve-ui/testSrc/com/hyve/ui/core/domain/elements/HierarchyDisplayNameTest.kt
git commit -m "feat: add hierarchyDisplayName() for clean hierarchy display

Suppresses _auto_ prefix on unnamed elements, shows variable references
for unresolved templates, and updates displayName() to skip auto-IDs."
```

---

### Task 3: Update hierarchy tree display and hide synthetic Root

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/components/hierarchy/TreeNode.kt`
- Modify: `plugins/hyve-ui/src/com/hyve/ui/components/hierarchy/HierarchyTree.kt`

- [ ] **Step 1: Update TreeNode display name to use hierarchyDisplayName()**

In `TreeNode.kt`, find the display name assignment (line ~138):

```kotlin
val displayName = element.id?.value ?: "${element.type.value}_${index + 1}"
```

Replace with:

```kotlin
val displayName = element.hierarchyDisplayName()
```

Add import at top of file:

```kotlin
import com.hyve.ui.core.domain.elements.hierarchyDisplayName
```

- [ ] **Step 2: Update HierarchyTree status messages**

In `HierarchyTree.kt`, find all places that use `element.id?.value ?: element.type.value` for status messages and replace with `element.hierarchyDisplayName()`.

At line ~486 (rename):
```kotlin
val oldName = element.hierarchyDisplayName()
```

At line ~499 (visibility toggle):
```kotlin
val name = element.hierarchyDisplayName()
```

At line ~511 (lock toggle):
```kotlin
val name = element.hierarchyDisplayName()
```

Add import at top of file:

```kotlin
import com.hyve.ui.core.domain.elements.hierarchyDisplayName
```

- [ ] **Step 3: Update search/filter to match display names**

In `HierarchyTree.kt`, update `filterElement` (line ~827) to search display names:

```kotlin
private fun filterElement(element: UIElement, query: String): UIElement? {
    val queryLower = query.lowercase()

    val thisMatches = element.type.value.lowercase().contains(queryLower) ||
            element.hierarchyDisplayName().lowercase().contains(queryLower)

    val filteredChildren = element.children.mapNotNull { filterElement(it, query) }

    return if (thisMatches || filteredChildren.isNotEmpty()) {
        element.copy(children = filteredChildren)
    } else {
        null
    }
}
```

- [ ] **Step 4: Hide synthetic Root in hierarchy**

In `HierarchyTree.kt`, find where the root element is rendered (line ~159-175). The current code renders `filteredRoot` as a single `HierarchyTreeNode` with `isRoot = true`. Change it to skip the synthetic Root and render its children as top-level nodes.

Replace the root rendering block with:

```kotlin
if (filteredRoot != null) {
    val isSyntheticRoot = filteredRoot.type.value == "Root"
    if (isSyntheticRoot) {
        // Skip synthetic Root — render children as top-level nodes
        filteredRoot.children.forEachIndexed { index, child ->
            HierarchyTreeNode(
                element = child,
                depth = 0,
                index = index,
                isRoot = false,
                // ... pass all the same callbacks
            )
        }
    } else {
        HierarchyTreeNode(
            element = filteredRoot,
            depth = 0,
            index = 0,
            isRoot = true,
            // ... existing callbacks
        )
    }
}
```

Note: The actual `HierarchyTreeNode` call has many parameters. Copy all existing parameters from the current call, only changing `element`, `index`, and `isRoot`.

- [ ] **Step 5: Build and verify no compilation errors**

Run: `cd hyve-plugin && ./gradlew compileKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 6: Run full test suite**

Run: `cd hyve-plugin && ./gradlew test --rerun`
Expected: ALL PASS

- [ ] **Step 7: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/components/hierarchy/TreeNode.kt plugins/hyve-ui/src/com/hyve/ui/components/hierarchy/HierarchyTree.kt
git commit -m "feat: clean hierarchy display and hide synthetic Root

TreeNode uses hierarchyDisplayName() for clean element names.
Status messages and search use display names instead of raw IDs.
Synthetic Root is hidden — children render as top-level nodes."
```

---

### Task 4: Full verification

**Files:**
- No file changes — verification only

- [ ] **Step 1: Run full test suite**

Run: `cd hyve-plugin && ./gradlew test --rerun`
Expected: ALL PASS

- [ ] **Step 2: Run full build**

Run: `cd hyve-plugin && ./gradlew build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Verify no remaining _auto_ display references**

Search for display-facing uses of `_auto_` or raw `element.id?.value` patterns that should use `hierarchyDisplayName()`:

```bash
grep -rn "element\.id?\.value\|_auto_" plugins/hyve-ui/src/com/hyve/ui/components/hierarchy/ plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt
```

Review matches — remaining uses of `element.id?.value` for internal logic (not display) are fine. Display-facing uses should use `hierarchyDisplayName()`.
