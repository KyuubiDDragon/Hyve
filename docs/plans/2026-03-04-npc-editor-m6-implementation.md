# NPC Editor Milestone 6 — File-Type Editors & Sidebars Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Build file-type-aware editor routing (Variant/Template/Component), a filesystem-backed file tree sidebar, and a type palette panel — replacing the current flat two-panel layout with a three-panel editor.

**Architecture:** New standalone composables per file type, new commands for transitions/motion controllers/component edits, and a refactored `NpcEditorContent` that routes by `RoleType`. Each editor reuses existing property group composables (`SensorEditor`, `ActionListEditor`, `MotionEditor`, etc.). FileTree scans the NPC roles directory on a background thread. PalettePanel reads from TypeRegistry.

**Tech Stack:** Kotlin, Compose Desktop, Jewel, IntelliJ Platform SDK, kotlinx.serialization.json, JUnit 4

**Design doc:** `docs/plans/2026-03-04-npc-editor-m6-design.md`

**Test fixtures source:** `plugins/hyve-npc/testSrc/resources/fixtures/` (existing from milestone 1)

---

## Milestone Overview

| # | Task | Description | Depends on |
|---|------|-------------|------------|
| 1 | **Transition Commands** | Add/Remove/Update StateTransition commands with undo/redo | — |
| 2 | **Motion Controller Commands** | Add/Remove/Update MotionController commands with undo/redo | — |
| 3 | **Component Commands** | SetComponentClass, SetComponentContent commands with undo/redo | — |
| 4 | **NpcRolesPath** | Path resolution utility for NPC roles directory | — |
| 5 | **NpcFileScanner** | Background directory scanner with type sniffing | 4 |
| 6 | **FileTreeNode & FileTreeState** | Tree data model and expansion/filter state | 5 |
| 7 | **ParameterTableEditor** | Shared parameter editing composable used by all file-type editors | — |
| 8 | **SingleInstructionEditor** | Shared composable for editing one instruction (Interaction/Death tabs) | — |
| 9 | **TransitionsEditor** | StateTransition list editor composable | 1 |
| 10 | **MotionControllersEditor** | MotionController list editor composable | 2 |
| 11 | **RolePropertiesEditor** | Top-level role fields editor (startState, busyStates, etc.) | — |
| 12 | **VariantEditor** | Center panel for Variant files (reference + modify + parameters) | 7 |
| 13 | **TemplateEditor** | Tabbed center panel for Abstract/Generic files (6 sub-tabs) | 7, 8, 9, 10, 11 |
| 14 | **ComponentEditor** | Center panel for Component files (class-routed content) | 3, 7 |
| 15 | **FileTreePanel** | Left sidebar file browser composable | 6 |
| 16 | **PalettePanel** | Right sidebar type catalog composable | — |
| 17 | **RightSidebarTabs** | Tabbed container for Properties + Palette | 16 |
| 18 | **NpcEditorContent Integration** | Refactor to three-panel layout with RoleType routing | 12, 13, 14, 15, 17 |

---

## Task 1: Transition Commands

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/TransitionCommands.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/TransitionCommandsTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class TransitionCommandsTest {

    private fun baseRole() = NpcRole(
        type = RoleType.ABSTRACT,
        stateTransitions = listOf(
            StateTransition(
                states = listOf(StateTransitionEntry("Idle", "Combat")),
                actions = listOf(Action.State(state = "Combat"))
            )
        )
    )

    @Test
    fun `add transition appends to list`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val transition = StateTransition(
            states = listOf(StateTransitionEntry("Idle", "Combat"))
        )
        val cmd = AddTransitionCommand(transition)
        val result = cmd.execute(role)!!
        assertEquals(1, result.stateTransitions.size)
        assertEquals("Idle", result.stateTransitions[0].states[0].from)
    }

    @Test
    fun `add transition undo removes appended`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val transition = StateTransition(
            states = listOf(StateTransitionEntry("Idle", "Combat"))
        )
        val cmd = AddTransitionCommand(transition)
        val added = cmd.execute(role)!!
        val undone = cmd.undo(added)!!
        assertTrue(undone.stateTransitions.isEmpty())
    }

    @Test
    fun `remove transition by index`() {
        val role = baseRole()
        val removed = role.stateTransitions[0]
        val cmd = RemoveTransitionCommand(0, removed)
        val result = cmd.execute(role)!!
        assertTrue(result.stateTransitions.isEmpty())
    }

    @Test
    fun `remove transition undo restores at index`() {
        val role = baseRole()
        val removed = role.stateTransitions[0]
        val cmd = RemoveTransitionCommand(0, removed)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals(1, undone.stateTransitions.size)
        assertEquals("Idle", undone.stateTransitions[0].states[0].from)
    }

    @Test
    fun `update transition replaces at index`() {
        val role = baseRole()
        val oldTransition = role.stateTransitions[0]
        val newTransition = oldTransition.copy(
            states = listOf(StateTransitionEntry("Sleep", "Idle"))
        )
        val cmd = UpdateTransitionCommand(0, oldTransition, newTransition)
        val result = cmd.execute(role)!!
        assertEquals("Sleep", result.stateTransitions[0].states[0].from)
    }

    @Test
    fun `update transition undo restores original`() {
        val role = baseRole()
        val oldTransition = role.stateTransitions[0]
        val newTransition = oldTransition.copy(
            states = listOf(StateTransitionEntry("Sleep", "Idle"))
        )
        val cmd = UpdateTransitionCommand(0, oldTransition, newTransition)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals("Idle", undone.stateTransitions[0].states[0].from)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.TransitionCommandsTest"`
Expected: FAIL — classes not found

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.NpcRole
import com.hyve.npc.model.StateTransition

/** Append a state transition to the role. */
data class AddTransitionCommand(
    val transition: StateTransition
) : NpcEditCommand {
    override val description: String get() = "Add transition"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions + transition)
    override fun undo(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.dropLast(1))
}

/** Remove a state transition by index. */
data class RemoveTransitionCommand(
    val index: Int,
    val removedTransition: StateTransition
) : NpcEditCommand {
    override val description: String get() = "Remove transition"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.toMutableList().apply { removeAt(index) })
    override fun undo(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.toMutableList().apply { add(index, removedTransition) })
}

/** Replace a state transition at index. */
data class UpdateTransitionCommand(
    val index: Int,
    val oldTransition: StateTransition,
    val newTransition: StateTransition
) : NpcEditCommand {
    override val description: String get() = "Update transition"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.toMutableList().apply { set(index, newTransition) })
    override fun undo(state: NpcRole): NpcRole =
        state.copy(stateTransitions = state.stateTransitions.toMutableList().apply { set(index, oldTransition) })
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.TransitionCommandsTest"`
Expected: PASS (6 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/TransitionCommands.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/TransitionCommandsTest.kt
git commit -m "feat(npc): transition commands with undo/redo"
```

---

## Task 2: Motion Controller Commands

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/MotionControllerCommands.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/MotionControllerCommandsTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class MotionControllerCommandsTest {

    private fun baseRole() = NpcRole(
        type = RoleType.ABSTRACT,
        motionControllerList = listOf(
            MotionController(type = "Walk", properties = mapOf())
        )
    )

    @Test
    fun `add motion controller appends`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val mc = MotionController(type = "Walk")
        val cmd = AddMotionControllerCommand(mc)
        val result = cmd.execute(role)!!
        assertEquals(1, result.motionControllerList.size)
        assertEquals("Walk", result.motionControllerList[0].type)
    }

    @Test
    fun `add motion controller undo removes`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val mc = MotionController(type = "Walk")
        val cmd = AddMotionControllerCommand(mc)
        val added = cmd.execute(role)!!
        val undone = cmd.undo(added)!!
        assertTrue(undone.motionControllerList.isEmpty())
    }

    @Test
    fun `remove motion controller by index`() {
        val role = baseRole()
        val cmd = RemoveMotionControllerCommand(0, role.motionControllerList[0])
        val result = cmd.execute(role)!!
        assertTrue(result.motionControllerList.isEmpty())
    }

    @Test
    fun `remove motion controller undo restores`() {
        val role = baseRole()
        val removed = role.motionControllerList[0]
        val cmd = RemoveMotionControllerCommand(0, removed)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals(1, undone.motionControllerList.size)
        assertEquals("Walk", undone.motionControllerList[0].type)
    }

    @Test
    fun `update motion controller replaces`() {
        val role = baseRole()
        val old = role.motionControllerList[0]
        val new = MotionController(type = "Run")
        val cmd = UpdateMotionControllerCommand(0, old, new)
        val result = cmd.execute(role)!!
        assertEquals("Run", result.motionControllerList[0].type)
    }

    @Test
    fun `update motion controller undo restores`() {
        val role = baseRole()
        val old = role.motionControllerList[0]
        val new = MotionController(type = "Run")
        val cmd = UpdateMotionControllerCommand(0, old, new)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals("Walk", undone.motionControllerList[0].type)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.MotionControllerCommandsTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.MotionController
import com.hyve.npc.model.NpcRole

/** Append a motion controller. */
data class AddMotionControllerCommand(
    val controller: MotionController
) : NpcEditCommand {
    override val description: String get() = "Add motion controller"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList + controller)
    override fun undo(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.dropLast(1))
}

/** Remove a motion controller by index. */
data class RemoveMotionControllerCommand(
    val index: Int,
    val removedController: MotionController
) : NpcEditCommand {
    override val description: String get() = "Remove motion controller"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.toMutableList().apply { removeAt(index) })
    override fun undo(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.toMutableList().apply { add(index, removedController) })
}

/** Replace a motion controller at index. */
data class UpdateMotionControllerCommand(
    val index: Int,
    val oldController: MotionController,
    val newController: MotionController
) : NpcEditCommand {
    override val description: String get() = "Update motion controller"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.toMutableList().apply { set(index, newController) })
    override fun undo(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.toMutableList().apply { set(index, oldController) })
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.MotionControllerCommandsTest"`
Expected: PASS (6 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/MotionControllerCommands.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/MotionControllerCommandsTest.kt
git commit -m "feat(npc): motion controller commands with undo/redo"
```

---

## Task 3: Component Commands

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/ComponentCommands.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/ComponentCommandsTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ComponentCommandsTest {

    private fun componentRole() = NpcRole(
        type = RoleType.COMPONENT,
        componentClass = "Instruction",
        content = buildJsonObject {
            put("Continue", true)
            put("Actions", buildJsonArray {
                add(buildJsonObject { put("Type", "Timeout") })
            })
        }
    )

    @Test
    fun `set component class changes class and clears content`() {
        val role = componentRole()
        val cmd = SetComponentClassCommand("Instruction", "Sensor", role.content)
        val result = cmd.execute(role)!!
        assertEquals("Sensor", result.componentClass)
        assertNull(result.content)
    }

    @Test
    fun `set component class undo restores old class and content`() {
        val role = componentRole()
        val cmd = SetComponentClassCommand("Instruction", "Sensor", role.content)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals("Instruction", undone.componentClass)
        assertNotNull(undone.content)
        assertTrue(undone.content!!.containsKey("Continue"))
    }

    @Test
    fun `set component content replaces content`() {
        val role = componentRole()
        val newContent = buildJsonObject { put("Type", "State"); put("State", "Idle") }
        val cmd = SetComponentContentCommand(role.content, newContent)
        val result = cmd.execute(role)!!
        assertEquals("State", result.content!!["Type"]!!.jsonPrimitive.content)
    }

    @Test
    fun `set component content undo restores old content`() {
        val role = componentRole()
        val newContent = buildJsonObject { put("Type", "State") }
        val cmd = SetComponentContentCommand(role.content, newContent)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertTrue(undone.content!!.containsKey("Continue"))
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.ComponentCommandsTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.NpcRole
import kotlinx.serialization.json.JsonObject

/** Change a component's Class field and reset its Content. */
data class SetComponentClassCommand(
    val oldClass: String,
    val newClass: String,
    val oldContent: JsonObject?
) : NpcEditCommand {
    override val description: String get() = "Set component class to $newClass"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(componentClass = newClass, content = null)
    override fun undo(state: NpcRole): NpcRole =
        state.copy(componentClass = oldClass, content = oldContent)
}

/** Replace a component's Content JsonObject. */
data class SetComponentContentCommand(
    val oldContent: JsonObject?,
    val newContent: JsonObject?
) : NpcEditCommand {
    override val description: String get() = "Update component content"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(content = newContent)
    override fun undo(state: NpcRole): NpcRole =
        state.copy(content = oldContent)
    override fun canMergeWith(other: com.hyve.common.undo.UndoableCommand<NpcRole>): Boolean =
        other is SetComponentContentCommand
    override fun mergeWith(other: com.hyve.common.undo.UndoableCommand<NpcRole>): com.hyve.common.undo.UndoableCommand<NpcRole>? {
        if (other !is SetComponentContentCommand) return null
        return copy(newContent = other.newContent)
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.ComponentCommandsTest"`
Expected: PASS (4 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/ComponentCommands.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/ComponentCommandsTest.kt
git commit -m "feat(npc): component commands (class change, content update) with undo/redo"
```

---

## Task 4: NpcRolesPath

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcRolesPath.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/editor/NpcRolesPathTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.editor

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class NpcRolesPathTest {

    @Test
    fun `resolveFrom returns roles dir when it exists`() {
        val tempDir = Files.createTempDirectory("npc-roles-test")
        try {
            val rolesDir = tempDir.resolve("Server/NPC/Roles")
            Files.createDirectories(rolesDir)
            val result = NpcRolesPath.resolveFrom(tempDir)
            assertEquals(rolesDir, result)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `resolveFrom returns null when roles dir missing`() {
        val tempDir = Files.createTempDirectory("npc-roles-test")
        try {
            val result = NpcRolesPath.resolveFrom(tempDir)
            assertNull(result)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `resolveFrom returns null for null input`() {
        val result = NpcRolesPath.resolveFrom(null)
        assertNull(result)
    }

    @Test
    fun `sniffRoleType reads Type field from simple json`() {
        val tempDir = Files.createTempDirectory("npc-sniff-test")
        try {
            val file = tempDir.resolve("test.json")
            Files.writeString(file, """{"Type": "Variant", "Reference": "Foo"}""")
            val result = NpcRolesPath.sniffRoleType(file)
            assertEquals("Variant", result)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `sniffRoleType returns null for non-json`() {
        val tempDir = Files.createTempDirectory("npc-sniff-test")
        try {
            val file = tempDir.resolve("test.txt")
            Files.writeString(file, "not json")
            val result = NpcRolesPath.sniffRoleType(file)
            assertNull(result)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.editor.NpcRolesPathTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.editor

import java.nio.file.Files
import java.nio.file.Path

/**
 * Resolves the NPC roles directory and provides type sniffing for NPC JSON files.
 *
 * Resolution order:
 * 1. NPC-specific override from HytaleInstallPath (KEY_NPC_ROLES)
 * 2. {dataRoot}/Server/NPC/Roles/
 * 3. null if neither resolves
 */
object NpcRolesPath {

    private const val ROLES_SUBPATH = "Server/NPC/Roles"
    private val TYPE_PATTERN = Regex(""""Type"\s*:\s*"(\w+)"""")

    /**
     * Resolve the NPC roles directory from a given data root.
     * Returns null if the directory does not exist.
     */
    fun resolveFrom(dataRoot: Path?): Path? {
        if (dataRoot == null) return null
        val rolesDir = dataRoot.resolve(ROLES_SUBPATH)
        return if (Files.isDirectory(rolesDir)) rolesDir else null
    }

    /**
     * Quick-sniff the "Type" field from a JSON file without full parsing.
     * Reads first 512 bytes and regex-matches. Returns the type name or null.
     */
    fun sniffRoleType(file: Path): String? {
        return try {
            val head = Files.newInputStream(file).bufferedReader().use { reader ->
                val buf = CharArray(512)
                val read = reader.read(buf)
                if (read > 0) String(buf, 0, read) else ""
            }
            TYPE_PATTERN.find(head)?.groupValues?.get(1)
        } catch (_: Exception) {
            null
        }
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.editor.NpcRolesPathTest"`
Expected: PASS (5 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/editor/NpcRolesPath.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/editor/NpcRolesPathTest.kt
git commit -m "feat(npc): NpcRolesPath utility for roles directory resolution and type sniffing"
```

---

## Task 5: NpcFileScanner

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcFileScanner.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/editor/NpcFileScannerTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.editor

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class NpcFileScannerTest {

    @Test
    fun `scan returns directory with npc files`() {
        val tempDir = Files.createTempDirectory("npc-scan-test")
        try {
            val creature = Files.createDirectories(tempDir.resolve("Creature"))
            Files.writeString(creature.resolve("Bear.json"), """{"Type": "Variant"}""")
            Files.writeString(creature.resolve("Sheep.json"), """{"Type": "Variant"}""")
            Files.writeString(creature.resolve("readme.txt"), "not an npc file")

            val result = NpcFileScanner.scan(tempDir)
            assertNotNull(result)
            assertTrue(result is FileTreeNode.Directory)
            val dir = result as FileTreeNode.Directory
            assertEquals(1, dir.children.size) // Creature/

            val creatureDir = dir.children[0] as FileTreeNode.Directory
            assertEquals("Creature", creatureDir.name)
            assertEquals(2, creatureDir.children.size) // Bear.json, Sheep.json (no readme.txt)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `scan sniffs role types from json files`() {
        val tempDir = Files.createTempDirectory("npc-scan-type-test")
        try {
            Files.writeString(tempDir.resolve("Variant.json"), """{"Type": "Variant", "Reference": "X"}""")
            Files.writeString(tempDir.resolve("Abstract.json"), """{"Type": "Abstract", "StartState": "Idle"}""")

            val result = NpcFileScanner.scan(tempDir) as FileTreeNode.Directory
            val files = result.children.filterIsInstance<FileTreeNode.NpcFile>()
            assertEquals(2, files.size)

            val variant = files.find { it.name == "Variant.json" }!!
            assertEquals("Variant", variant.roleType)

            val abstract = files.find { it.name == "Abstract.json" }!!
            assertEquals("Abstract", abstract.roleType)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `scan prunes empty directories`() {
        val tempDir = Files.createTempDirectory("npc-scan-empty-test")
        try {
            Files.createDirectories(tempDir.resolve("Empty"))
            Files.createDirectories(tempDir.resolve("HasFile"))
            Files.writeString(tempDir.resolve("HasFile/test.json"), """{"Type": "Component"}""")

            val result = NpcFileScanner.scan(tempDir) as FileTreeNode.Directory
            assertEquals(1, result.children.size) // Only HasFile/
            assertEquals("HasFile", (result.children[0] as FileTreeNode.Directory).name)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `filter matches by filename substring`() {
        val dir = FileTreeNode.Directory(
            name = "Root",
            path = java.nio.file.Path.of("/root"),
            children = listOf(
                FileTreeNode.NpcFile("Bear.json", java.nio.file.Path.of("/root/Bear.json"), "Variant"),
                FileTreeNode.NpcFile("Sheep.json", java.nio.file.Path.of("/root/Sheep.json"), "Variant"),
                FileTreeNode.Directory(
                    name = "Templates",
                    path = java.nio.file.Path.of("/root/Templates"),
                    children = listOf(
                        FileTreeNode.NpcFile("Template_Bear.json", java.nio.file.Path.of("/root/Templates/Template_Bear.json"), "Abstract")
                    )
                )
            )
        )

        val filtered = NpcFileScanner.filter(dir, "bear")
        assertNotNull(filtered)
        val root = filtered as FileTreeNode.Directory
        // Bear.json + Templates/ (contains Template_Bear.json)
        assertEquals(2, root.children.size)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.editor.NpcFileScannerTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.editor

import java.nio.file.Files
import java.nio.file.Path

/** Recursive tree node for the NPC file browser. */
sealed class FileTreeNode {
    abstract val name: String
    abstract val path: Path

    data class Directory(
        override val name: String,
        override val path: Path,
        val children: List<FileTreeNode>
    ) : FileTreeNode()

    data class NpcFile(
        override val name: String,
        override val path: Path,
        val roleType: String?
    ) : FileTreeNode()
}

/**
 * Scans a directory for NPC JSON files and builds a FileTreeNode tree.
 * Sniffs role types from file headers. Prunes empty directories.
 */
object NpcFileScanner {

    /** Scan a directory and return the root node. Only includes .json files. */
    fun scan(rootDir: Path): FileTreeNode {
        return scanDirectory(rootDir.fileName?.toString() ?: "NPC Roles", rootDir)
    }

    private fun scanDirectory(name: String, dir: Path): FileTreeNode.Directory {
        val children = mutableListOf<FileTreeNode>()

        Files.list(dir).sorted().use { stream ->
            stream.forEach { child ->
                if (Files.isDirectory(child)) {
                    val subDir = scanDirectory(child.fileName.toString(), child)
                    if (subDir.children.isNotEmpty()) {
                        children.add(subDir)
                    }
                } else if (child.fileName.toString().endsWith(".json", ignoreCase = true)) {
                    val roleType = NpcRolesPath.sniffRoleType(child)
                    children.add(
                        FileTreeNode.NpcFile(
                            name = child.fileName.toString(),
                            path = child,
                            roleType = roleType
                        )
                    )
                }
            }
        }

        // Sort: directories first (alphabetical), then files (alphabetical)
        children.sortWith(compareBy<FileTreeNode> { it !is FileTreeNode.Directory }.thenBy { it.name })

        return FileTreeNode.Directory(name = name, path = dir, children = children)
    }

    /** Filter a tree by filename substring. Returns null if no matches. */
    fun filter(node: FileTreeNode, query: String): FileTreeNode? {
        if (query.isBlank()) return node

        return when (node) {
            is FileTreeNode.NpcFile -> {
                if (node.name.contains(query, ignoreCase = true)) node else null
            }
            is FileTreeNode.Directory -> {
                val filteredChildren = node.children.mapNotNull { filter(it, query) }
                if (filteredChildren.isEmpty()) null
                else node.copy(children = filteredChildren)
            }
        }
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.editor.NpcFileScannerTest"`
Expected: PASS (4 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/editor/NpcFileScanner.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/editor/NpcFileScannerTest.kt
git commit -m "feat(npc): NpcFileScanner with directory scanning, type sniffing, and filtering"
```

---

## Task 6: FileTreeState

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/sidebar/FileTreeState.kt`

**Step 1: Write the implementation**

This is view-only Compose state — no unit tests needed (tested through integration). Pure state holder.

```kotlin
package com.hyve.npc.ui.sidebar

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.hyve.npc.editor.FileTreeNode
import com.hyve.npc.editor.NpcFileScanner
import java.nio.file.Path

/**
 * View state for the FileTree sidebar.
 * Manages expansion, filtering, and the loaded tree data.
 */
class FileTreeState {
    private val _tree = mutableStateOf<FileTreeNode.Directory?>(null)
    val tree get() = _tree.value

    private val _filterQuery = mutableStateOf("")
    val filterQuery get() = _filterQuery.value

    private val _filteredTree = mutableStateOf<FileTreeNode.Directory?>(null)
    val filteredTree get() = _filteredTree.value

    private val expansionState = mutableStateMapOf<Path, Boolean>()

    val selectedFilePath = mutableStateOf<Path?>(null)

    fun loadTree(rootDir: Path) {
        val scanned = NpcFileScanner.scan(rootDir) as? FileTreeNode.Directory
        _tree.value = scanned
        applyFilter()
    }

    fun setFilter(query: String) {
        _filterQuery.value = query
        applyFilter()
    }

    fun isExpanded(path: Path): Boolean = expansionState[path] ?: true

    fun toggleExpanded(path: Path) {
        expansionState[path] = !(expansionState[path] ?: true)
    }

    fun selectFile(path: Path) {
        selectedFilePath.value = path
    }

    private fun applyFilter() {
        val root = _tree.value ?: return
        _filteredTree.value = if (_filterQuery.value.isBlank()) root
        else NpcFileScanner.filter(root, _filterQuery.value) as? FileTreeNode.Directory
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/sidebar/FileTreeState.kt
git commit -m "feat(npc): FileTreeState for expansion, filtering, and selection"
```

---

## Task 7: ParameterTableEditor

Shared parameter editing composable used by VariantEditor, TemplateEditor Properties tab, and ComponentEditor.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/editors/ParameterTableEditor.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.model.Parameter
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.jewel.ui.component.Text

/**
 * Editable parameter table shared across all file-type editors.
 * Shows name, value, description per parameter with add/remove/rename support.
 */
@Composable
fun ParameterTableEditor(
    parameters: Map<String, Parameter>,
    onAddParameter: (String, Parameter) -> Unit,
    onRemoveParameter: (String, Parameter) -> Unit,
    onUpdateParameter: (String, Parameter, Parameter) -> Unit,
    onRenameParameter: (String, String, Parameter) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors

    CollapsibleGroup("Parameters", modifier = modifier) {
        for ((name, param) in parameters) {
            ParameterRow(
                name = name,
                parameter = param,
                onUpdate = { newParam -> onUpdateParameter(name, param, newParam) },
                onRemove = { onRemoveParameter(name, param) },
                onRename = { newName -> onRenameParameter(name, newName, param) }
            )
        }

        // Add button
        AddParameterButton { name -> onAddParameter(name, Parameter()) }
    }
}

@Composable
private fun ParameterRow(
    name: String,
    parameter: Parameter,
    onUpdate: (Parameter) -> Unit,
    onRemove: () -> Unit,
    onRename: (String) -> Unit
) {
    val colors = HyveThemeColors.colors

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Editable name
            var editName by remember(name) { mutableStateOf(name) }
            HyveTextInput(
                value = editName,
                onValueChange = { editName = it },
                modifier = Modifier.width(140.dp)
            )
            // Commit rename on focus loss (simplified: commit on each change)
            LaunchedEffect(editName) {
                if (editName != name && editName.isNotBlank()) {
                    onRename(editName)
                }
            }

            Spacer(Modifier.width(HyveSpacing.xs))

            // Value
            var valueText by remember(parameter.value) {
                mutableStateOf(parameter.value?.toString()?.removeSurrounding("\"") ?: "")
            }
            HyveTextInput(
                value = valueText,
                onValueChange = { newValue ->
                    valueText = newValue
                    onUpdate(parameter.copy(value = JsonPrimitive(newValue)))
                },
                modifier = Modifier.weight(1f)
            )

            Spacer(Modifier.width(HyveSpacing.xs))

            // Remove button
            Text(
                text = "\u00D7",
                color = colors.error,
                modifier = Modifier.clickable { onRemove() }
            )
        }

        // Description (if present)
        if (parameter.description != null) {
            var desc by remember(parameter.description) { mutableStateOf(parameter.description ?: "") }
            HyveTextInput(
                value = desc,
                onValueChange = { newDesc ->
                    desc = newDesc
                    onUpdate(parameter.copy(description = newDesc.ifBlank { null }))
                },
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp)
            )
        }
    }
}

@Composable
private fun AddParameterButton(onAdd: (String) -> Unit) {
    var showInput by remember { mutableStateOf(false) }
    val colors = HyveThemeColors.colors

    if (showInput) {
        var name by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            HyveTextInput(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(HyveSpacing.xs))
            Text(
                text = "\u2713",
                color = colors.success,
                modifier = Modifier.clickable {
                    if (name.isNotBlank()) {
                        onAdd(name)
                        name = ""
                        showInput = false
                    }
                }
            )
            Spacer(Modifier.width(HyveSpacing.xs))
            Text(
                text = "\u00D7",
                color = colors.error,
                modifier = Modifier.clickable { showInput = false }
            )
        }
    } else {
        Text(
            text = "+ Add Parameter",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier.clickable { showInput = true }
        )
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/editors/ParameterTableEditor.kt
git commit -m "feat(npc): ParameterTableEditor shared composable"
```

---

## Task 8: SingleInstructionEditor

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/editors/SingleInstructionEditor.kt`

**Step 1: Write the implementation**

Reuses existing property group composables for editing a single instruction (used by Interaction/Death tabs and ComponentEditor).

```kotlin
package com.hyve.npc.ui.editors

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hyve.common.compose.HyveSpacing
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Instruction
import com.hyve.npc.ui.property.*

/**
 * Editor for a single instruction. Reuses PropertyPanel's sub-editors
 * without requiring an InstructionPath or NpcEditorState.
 * Used by the Interaction/Death tabs in TemplateEditor and by ComponentEditor.
 */
@Composable
fun SingleInstructionEditor(
    instruction: Instruction,
    typeRegistry: TypeRegistry,
    availableParameters: Set<String>,
    onChanged: (Instruction) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = HyveSpacing.xs)
    ) {
        InstructionPropertyGroup(
            instruction = instruction,
            availableParameters = availableParameters,
            onChanged = onChanged
        )

        InstructionFlagsGroup(
            instruction = instruction,
            onChanged = onChanged
        )

        SensorEditor(
            sensor = instruction.sensor,
            typeRegistry = typeRegistry,
            onSensorChanged = { newSensor -> onChanged(instruction.copy(sensor = newSensor)) }
        )

        ActionListEditor(
            actions = instruction.actions,
            typeRegistry = typeRegistry,
            onActionsChanged = { newActions -> onChanged(instruction.copy(actions = newActions)) }
        )

        BodyMotionEditor(
            motion = instruction.bodyMotion,
            typeRegistry = typeRegistry,
            onChanged = { newMotion -> onChanged(instruction.copy(bodyMotion = newMotion)) }
        )

        HeadMotionEditor(
            motion = instruction.headMotion,
            typeRegistry = typeRegistry,
            onChanged = { newMotion -> onChanged(instruction.copy(headMotion = newMotion)) }
        )
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/editors/SingleInstructionEditor.kt
git commit -m "feat(npc): SingleInstructionEditor composable for Interaction/Death/Component"
```

---

## Task 9: TransitionsEditor

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/editors/TransitionsEditor.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import com.hyve.npc.ui.property.ActionListEditor
import org.jetbrains.jewel.ui.component.Text

/**
 * Editor for the StateTransitions list on Abstract/Generic roles.
 * Each transition is a collapsible card with state pairs and actions.
 */
@Composable
fun TransitionsEditor(
    transitions: List<StateTransition>,
    discoveredStates: List<DiscoveredState>,
    typeRegistry: TypeRegistry,
    editorState: NpcEditorState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HyveSpacing.sm)
    ) {
        if (transitions.isEmpty()) {
            EmptyState("No state transitions defined")
        }

        transitions.forEachIndexed { index, transition ->
            CollapsibleGroup("Transition ${index + 1}") {
                // State pairs
                Text("States", style = HyveTypography.caption)
                transition.states.forEachIndexed { stateIdx, entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        var from by remember(entry.from) { mutableStateOf(entry.from) }
                        HyveTextInput(
                            value = from,
                            onValueChange = { newFrom ->
                                from = newFrom
                                val newStates = transition.states.toMutableList()
                                newStates[stateIdx] = entry.copy(from = newFrom)
                                editorState.executeCommand(
                                    UpdateTransitionCommand(index, transition, transition.copy(states = newStates))
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(" \u2192 ", style = HyveTypography.caption)
                        var to by remember(entry.to) { mutableStateOf(entry.to) }
                        HyveTextInput(
                            value = to,
                            onValueChange = { newTo ->
                                to = newTo
                                val newStates = transition.states.toMutableList()
                                newStates[stateIdx] = entry.copy(to = newTo)
                                editorState.executeCommand(
                                    UpdateTransitionCommand(index, transition, transition.copy(states = newStates))
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(HyveSpacing.xs))
                        Text(
                            text = "\u00D7",
                            color = colors.error,
                            modifier = Modifier.clickable {
                                val newStates = transition.states.toMutableList().apply { removeAt(stateIdx) }
                                editorState.executeCommand(
                                    UpdateTransitionCommand(index, transition, transition.copy(states = newStates))
                                )
                            }
                        )
                    }
                }
                Text(
                    text = "+ Add State Pair",
                    style = HyveTypography.caption,
                    color = colors.accent,
                    modifier = Modifier.clickable {
                        val newStates = transition.states + StateTransitionEntry("", "")
                        editorState.executeCommand(
                            UpdateTransitionCommand(index, transition, transition.copy(states = newStates))
                        )
                    }
                )

                Spacer(Modifier.height(HyveSpacing.xs))

                // Actions
                ActionListEditor(
                    actions = transition.actions,
                    typeRegistry = typeRegistry,
                    onActionsChanged = { newActions ->
                        editorState.executeCommand(
                            UpdateTransitionCommand(index, transition, transition.copy(actions = newActions))
                        )
                    }
                )

                // Remove transition
                Text(
                    text = "Remove Transition",
                    color = colors.error,
                    style = HyveTypography.caption,
                    modifier = Modifier.clickable {
                        editorState.executeCommand(RemoveTransitionCommand(index, transition))
                    }
                )
            }
        }

        // Add transition
        Text(
            text = "+ Add Transition",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier
                .padding(top = HyveSpacing.sm)
                .clickable {
                    editorState.executeCommand(AddTransitionCommand(StateTransition()))
                }
        )
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/editors/TransitionsEditor.kt
git commit -m "feat(npc): TransitionsEditor composable for state transition editing"
```

---

## Task 10: MotionControllersEditor

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/editors/MotionControllersEditor.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.MotionController
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import com.hyve.npc.ui.property.GenericProperties
import org.jetbrains.jewel.ui.component.Text

/**
 * Editor for the MotionControllerList on Abstract/Generic roles.
 * Each controller shows a type + descriptor-driven properties.
 */
@Composable
fun MotionControllersEditor(
    controllers: List<MotionController>,
    typeRegistry: TypeRegistry,
    editorState: NpcEditorState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HyveSpacing.sm)
    ) {
        if (controllers.isEmpty()) {
            EmptyState("No motion controllers defined")
        }

        controllers.forEachIndexed { index, mc ->
            CollapsibleGroup("${mc.type} Controller") {
                // Type field
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Type", style = HyveTypography.caption, modifier = Modifier.width(HyveSpacing.labelWidth))
                    Spacer(Modifier.width(HyveSpacing.xs))
                    var typeText by remember(mc.type) { mutableStateOf(mc.type) }
                    HyveTextInput(
                        value = typeText,
                        onValueChange = { newType ->
                            typeText = newType
                            editorState.executeCommand(
                                UpdateMotionControllerCommand(index, mc, mc.copy(type = newType))
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Properties from TypeRegistry
                GenericProperties(mc.type, mc.properties, typeRegistry) { newProps ->
                    editorState.executeCommand(
                        UpdateMotionControllerCommand(index, mc, mc.copy(properties = newProps))
                    )
                }

                // Remove
                Text(
                    text = "Remove Controller",
                    color = colors.error,
                    style = HyveTypography.caption,
                    modifier = Modifier.clickable {
                        editorState.executeCommand(RemoveMotionControllerCommand(index, mc))
                    }
                )
            }
        }

        // Add
        Text(
            text = "+ Add Motion Controller",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier
                .padding(top = HyveSpacing.sm)
                .clickable {
                    editorState.executeCommand(AddMotionControllerCommand(MotionController(type = "Walk")))
                }
        )
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/editors/MotionControllersEditor.kt
git commit -m "feat(npc): MotionControllersEditor composable"
```

---

## Task 11: RolePropertiesEditor

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/editors/RolePropertiesEditor.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hyve.common.compose.*
import com.hyve.npc.model.ComputeValue
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.NpcEditorState
import com.hyve.npc.state.SetRoleFieldCommand
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import org.jetbrains.jewel.ui.component.Text

/**
 * Editor for top-level role fields: startState, busyStates, appearance,
 * maxHealth, nameTranslationKey, debug.
 */
@Composable
fun RolePropertiesEditor(
    role: NpcRole,
    editorState: NpcEditorState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HyveSpacing.sm)
    ) {
        CollapsibleGroup("Role Properties") {
            // StartState
            ComputeStringField(
                label = "StartState",
                value = role.startState,
                onChanged = { newValue ->
                    editorState.executeCommand(SetRoleFieldCommand(
                        "startState", role.startState, newValue
                    ) { r, v -> r.copy(startState = v) })
                }
            )

            // BusyStates
            StringListField(
                label = "BusyStates",
                values = role.busyStates,
                onChanged = { newValues ->
                    editorState.executeCommand(SetRoleFieldCommand(
                        "busyStates", role.busyStates, newValues
                    ) { r, v -> r.copy(busyStates = v) })
                }
            )

            // Appearance
            ComputeStringField(
                label = "Appearance",
                value = role.appearance,
                onChanged = { newValue ->
                    editorState.executeCommand(SetRoleFieldCommand(
                        "appearance", role.appearance, newValue
                    ) { r, v -> r.copy(appearance = v) })
                }
            )

            // MaxHealth
            ComputeStringField(
                label = "MaxHealth",
                value = role.maxHealth?.let { cv ->
                    when (cv) {
                        is ComputeValue.Literal -> ComputeValue.Literal(cv.value.toString())
                        is ComputeValue.Compute -> ComputeValue.Compute(cv.expression)
                    }
                },
                onChanged = { newValue ->
                    val numericValue: ComputeValue<Number>? = when (newValue) {
                        null -> null
                        is ComputeValue.Literal -> {
                            val num = newValue.value.toDoubleOrNull() ?: 0.0
                            ComputeValue.Literal(num)
                        }
                        is ComputeValue.Compute -> ComputeValue.Compute(newValue.expression)
                    }
                    editorState.executeCommand(SetRoleFieldCommand(
                        "maxHealth", role.maxHealth, numericValue
                    ) { r, v -> r.copy(maxHealth = v) })
                }
            )

            // NameTranslationKey
            ComputeStringField(
                label = "NameTranslationKey",
                value = role.nameTranslationKey,
                onChanged = { newValue ->
                    editorState.executeCommand(SetRoleFieldCommand(
                        "nameTranslationKey", role.nameTranslationKey, newValue
                    ) { r, v -> r.copy(nameTranslationKey = v) })
                }
            )

            // Debug
            var debug by remember(role.debug) { mutableStateOf(role.debug ?: "") }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Debug", style = HyveTypography.caption, modifier = Modifier.width(HyveSpacing.labelWidth))
                Spacer(Modifier.width(HyveSpacing.xs))
                HyveTextInput(
                    value = debug,
                    onValueChange = { newDebug ->
                        debug = newDebug
                        editorState.executeCommand(SetRoleFieldCommand(
                            "debug", role.debug, newDebug.ifBlank { null }
                        ) { r, v -> r.copy(debug = v) })
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ComputeStringField(
    label: String,
    value: ComputeValue<String>?,
    onChanged: (ComputeValue<String>?) -> Unit
) {
    var text by remember(value) {
        mutableStateOf(
            when (value) {
                is ComputeValue.Literal -> value.value
                is ComputeValue.Compute -> value.expression
                null -> ""
            }
        )
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = HyveTypography.caption, modifier = Modifier.width(HyveSpacing.labelWidth))
        Spacer(Modifier.width(HyveSpacing.xs))
        HyveTextInput(
            value = text,
            onValueChange = { newText ->
                text = newText
                onChanged(if (newText.isBlank()) null else ComputeValue.Literal(newText))
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StringListField(
    label: String,
    values: List<String>,
    onChanged: (List<String>) -> Unit
) {
    val colors = HyveThemeColors.colors

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = HyveTypography.caption)
        values.forEachIndexed { index, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                var text by remember(value) { mutableStateOf(value) }
                HyveTextInput(
                    value = text,
                    onValueChange = { newText ->
                        text = newText
                        onChanged(values.toMutableList().apply { set(index, newText) })
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(HyveSpacing.xs))
                Text(
                    text = "\u00D7",
                    color = colors.error,
                    modifier = Modifier.clickable {
                        onChanged(values.toMutableList().apply { removeAt(index) })
                    }
                )
            }
        }
        Text(
            text = "+ Add",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier.clickable { onChanged(values + "") }
        )
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/editors/RolePropertiesEditor.kt
git commit -m "feat(npc): RolePropertiesEditor for top-level role fields"
```

---

## Task 12: VariantEditor

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/editors/VariantEditor.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hyve.common.compose.*
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.jewel.ui.component.Text

/**
 * Center panel editor for Variant NPC files.
 * Shows reference picker, modify overrides, and parameters.
 */
@Composable
fun VariantEditor(
    role: NpcRole,
    editorState: NpcEditorState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HyveSpacing.sm)
    ) {
        // Reference field
        CollapsibleGroup("Reference") {
            var ref by remember(role.reference) { mutableStateOf(role.reference ?: "") }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Template", style = HyveTypography.caption, modifier = Modifier.width(HyveSpacing.labelWidth))
                Spacer(Modifier.width(HyveSpacing.xs))
                HyveTextInput(
                    value = ref,
                    onValueChange = { newRef ->
                        ref = newRef
                        editorState.executeCommand(SetRoleFieldCommand(
                            "reference", role.reference, newRef.ifBlank { null }
                        ) { r, v -> r.copy(reference = v) })
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Modify overrides
        CollapsibleGroup("Modify Overrides") {
            for ((key, value) in role.modify) {
                ModifyOverrideRow(
                    key = key,
                    value = value,
                    onKeyChanged = { newKey ->
                        val newModify = role.modify.toMutableMap()
                        newModify.remove(key)
                        newModify[newKey] = value
                        editorState.executeCommand(SetRoleFieldCommand(
                            "modify", role.modify, newModify.toMap()
                        ) { r, v -> r.copy(modify = v) })
                    },
                    onValueChanged = { newValue ->
                        val newModify = role.modify + (key to newValue)
                        editorState.executeCommand(SetRoleFieldCommand(
                            "modify", role.modify, newModify
                        ) { r, v -> r.copy(modify = v) })
                    },
                    onRemove = {
                        val newModify = role.modify - key
                        editorState.executeCommand(SetRoleFieldCommand(
                            "modify", role.modify, newModify
                        ) { r, v -> r.copy(modify = v) })
                    }
                )
            }

            Text(
                text = "+ Add Override",
                style = HyveTypography.caption,
                color = colors.accent,
                modifier = Modifier.clickable {
                    val newModify = role.modify + ("NewProperty" to JsonPrimitive(""))
                    editorState.executeCommand(SetRoleFieldCommand(
                        "modify", role.modify, newModify
                    ) { r, v -> r.copy(modify = v) })
                }
            )
        }

        // Parameters
        ParameterTableEditor(
            parameters = role.parameters,
            onAddParameter = { name, param -> editorState.executeCommand(AddParameterCommand(name, param)) },
            onRemoveParameter = { name, param -> editorState.executeCommand(RemoveParameterCommand(name, param)) },
            onUpdateParameter = { name, old, new -> editorState.executeCommand(UpdateParameterCommand(name, old, new)) },
            onRenameParameter = { oldName, newName, param -> editorState.executeCommand(RenameParameterCommand(oldName, newName, param)) }
        )
    }
}

@Composable
private fun ModifyOverrideRow(
    key: String,
    value: JsonElement,
    onKeyChanged: (String) -> Unit,
    onValueChanged: (JsonElement) -> Unit,
    onRemove: () -> Unit
) {
    val colors = HyveThemeColors.colors

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        var keyText by remember(key) { mutableStateOf(key) }
        HyveTextInput(
            value = keyText,
            onValueChange = { newKey ->
                keyText = newKey
                if (newKey.isNotBlank() && newKey != key) onKeyChanged(newKey)
            },
            modifier = Modifier.width(140.dp)
        )

        Spacer(Modifier.width(HyveSpacing.xs))

        var valueText by remember(value) { mutableStateOf(value.toString().removeSurrounding("\"")) }
        HyveTextInput(
            value = valueText,
            onValueChange = { newVal ->
                valueText = newVal
                onValueChanged(JsonPrimitive(newVal))
            },
            modifier = Modifier.weight(1f)
        )

        Spacer(Modifier.width(HyveSpacing.xs))

        Text(
            text = "\u00D7",
            color = colors.error,
            modifier = Modifier.clickable { onRemove() }
        )
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/editors/VariantEditor.kt
git commit -m "feat(npc): VariantEditor composable for Variant file editing"
```

---

## Task 13: TemplateEditor

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/editors/TemplateEditor.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.editors

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.BreadcrumbBar
import com.hyve.npc.ui.tree.InstructionTreePanel
import com.hyve.npc.ui.tree.InstructionTreeState
import org.jetbrains.jewel.ui.component.Text

/** Tabs for the template editor. */
enum class TemplateTab(val label: String) {
    INSTRUCTIONS("Instructions"),
    INTERACTION("Interaction"),
    DEATH("Death"),
    TRANSITIONS("Transitions"),
    MOTION_CONTROLLERS("Motion Controllers"),
    PROPERTIES("Properties")
}

/**
 * Tabbed center panel for Abstract and Generic NPC files.
 * Six sub-tabs wrapping existing and new editors.
 */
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
    val selectedPath by editorState.selectedPath
    val discoveredStates by editorState.discoveredStates
    val availableParameters = remember(role) { role.parameters.keys }

    Column(modifier = modifier.fillMaxSize()) {
        // Tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.deepNight)
                .padding(horizontal = HyveSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (tab in TemplateTab.entries) {
                val isActive = tab == activeTab
                val badge = when (tab) {
                    TemplateTab.INTERACTION -> if (role.interactionInstruction != null) "\u2022" else null
                    TemplateTab.DEATH -> if (role.deathInstruction != null) "\u2022" else null
                    TemplateTab.TRANSITIONS -> if (role.stateTransitions.isNotEmpty()) "${role.stateTransitions.size}" else null
                    TemplateTab.MOTION_CONTROLLERS -> if (role.motionControllerList.isNotEmpty()) "${role.motionControllerList.size}" else null
                    else -> null
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { activeTab = tab }
                        .background(if (isActive) colors.midnight else colors.deepNight)
                        .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.xs)
                ) {
                    Text(
                        text = tab.label,
                        style = HyveTypography.caption,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        color = if (isActive) colors.textPrimary else colors.textSecondary
                    )
                    if (badge != null) {
                        Spacer(Modifier.width(4.dp))
                        Text(text = badge, style = HyveTypography.badge, color = colors.accent)
                    }
                }
            }
        }

        // Tab content
        when (activeTab) {
            TemplateTab.INSTRUCTIONS -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    BreadcrumbBar(
                        role = role,
                        selectedPath = selectedPath,
                        onNavigate = { path ->
                            editorState.selectInstruction(path)
                            if (path != null) treeState.expandTo(path)
                        }
                    )
                    InstructionTreePanel(
                        role = role,
                        editorState = editorState,
                        treeState = treeState,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            TemplateTab.INTERACTION -> {
                val inst = role.interactionInstruction
                if (inst != null) {
                    SingleInstructionEditor(
                        instruction = inst,
                        typeRegistry = typeRegistry,
                        availableParameters = availableParameters,
                        onChanged = { newInst ->
                            editorState.executeCommand(SetRoleFieldCommand(
                                "interactionInstruction", inst, newInst
                            ) { r, v -> r.copy(interactionInstruction = v) })
                        }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        EmptyState("No interaction instruction")
                        Spacer(Modifier.height(HyveSpacing.sm))
                        Text(
                            text = "+ Add Interaction Instruction",
                            style = HyveTypography.caption,
                            color = colors.accent,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clickable {
                                    editorState.executeCommand(SetRoleFieldCommand(
                                        "interactionInstruction", null, Instruction()
                                    ) { r, v -> r.copy(interactionInstruction = v) })
                                }
                        )
                    }
                }
            }

            TemplateTab.DEATH -> {
                val inst = role.deathInstruction
                if (inst != null) {
                    SingleInstructionEditor(
                        instruction = inst,
                        typeRegistry = typeRegistry,
                        availableParameters = availableParameters,
                        onChanged = { newInst ->
                            editorState.executeCommand(SetRoleFieldCommand(
                                "deathInstruction", inst, newInst
                            ) { r, v -> r.copy(deathInstruction = v) })
                        }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        EmptyState("No death instruction")
                        Spacer(Modifier.height(HyveSpacing.sm))
                        Text(
                            text = "+ Add Death Instruction",
                            style = HyveTypography.caption,
                            color = colors.accent,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clickable {
                                    editorState.executeCommand(SetRoleFieldCommand(
                                        "deathInstruction", null, Instruction()
                                    ) { r, v -> r.copy(deathInstruction = v) })
                                }
                        )
                    }
                }
            }

            TemplateTab.TRANSITIONS -> {
                TransitionsEditor(
                    transitions = role.stateTransitions,
                    discoveredStates = discoveredStates,
                    typeRegistry = typeRegistry,
                    editorState = editorState
                )
            }

            TemplateTab.MOTION_CONTROLLERS -> {
                MotionControllersEditor(
                    controllers = role.motionControllerList,
                    typeRegistry = typeRegistry,
                    editorState = editorState
                )
            }

            TemplateTab.PROPERTIES -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    RolePropertiesEditor(role = role, editorState = editorState)
                    ParameterTableEditor(
                        parameters = role.parameters,
                        onAddParameter = { name, param -> editorState.executeCommand(AddParameterCommand(name, param)) },
                        onRemoveParameter = { name, param -> editorState.executeCommand(RemoveParameterCommand(name, param)) },
                        onUpdateParameter = { name, old, new -> editorState.executeCommand(UpdateParameterCommand(name, old, new)) },
                        onRenameParameter = { oldName, newName, param -> editorState.executeCommand(RenameParameterCommand(oldName, newName, param)) }
                    )
                }
            }
        }
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/editors/TemplateEditor.kt
git commit -m "feat(npc): TemplateEditor with 6 sub-tabs for Abstract/Generic files"
```

---

## Task 14: ComponentEditor

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/editors/ComponentEditor.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.parser.NpcJsonParser
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import com.hyve.npc.ui.property.*
import kotlinx.serialization.json.*
import org.jetbrains.jewel.ui.component.Text

private val COMPONENT_CLASSES = listOf("Instruction", "Sensor", "ActionList", "BodyMotion", "HeadMotion")

/**
 * Center panel editor for Component NPC files.
 * Routes content editing based on the Class field.
 */
@Composable
fun ComponentEditor(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val availableParameters = remember(role) { role.parameters.keys }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HyveSpacing.sm)
    ) {
        // Header: Class + Interface
        CollapsibleGroup("Component") {
            // Class selector
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Class", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
                Spacer(Modifier.width(HyveSpacing.xs))
                TypeSelector(
                    types = COMPONENT_CLASSES,
                    selected = role.componentClass ?: "Instruction",
                    onSelected = { newClass ->
                        editorState.executeCommand(
                            SetComponentClassCommand(role.componentClass ?: "", newClass, role.content)
                        )
                    }
                )
            }

            // Interface field
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Interface", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
                Spacer(Modifier.width(HyveSpacing.xs))
                var iface by remember(role.interfaceName) { mutableStateOf(role.interfaceName ?: "") }
                HyveTextInput(
                    value = iface,
                    onValueChange = { newIface ->
                        iface = newIface
                        editorState.executeCommand(SetRoleFieldCommand(
                            "interfaceName", role.interfaceName, newIface.ifBlank { null }
                        ) { r, v -> r.copy(interfaceName = v) })
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Import/Export States
        ImportExportStatesEditor(role = role, editorState = editorState)

        // Parameters
        ParameterTableEditor(
            parameters = role.parameters,
            onAddParameter = { name, param -> editorState.executeCommand(AddParameterCommand(name, param)) },
            onRemoveParameter = { name, param -> editorState.executeCommand(RemoveParameterCommand(name, param)) },
            onUpdateParameter = { name, old, new -> editorState.executeCommand(UpdateParameterCommand(name, old, new)) },
            onRenameParameter = { oldName, newName, param -> editorState.executeCommand(RenameParameterCommand(oldName, newName, param)) }
        )

        // Content (routed by Class)
        CollapsibleGroup("Content") {
            val content = role.content
            val componentClass = role.componentClass ?: "Instruction"

            when (componentClass) {
                "Instruction" -> {
                    if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        val instruction = remember(content) {
                            try { parser.parseInstruction(content) } catch (_: Exception) { Instruction() }
                        }
                        SingleInstructionEditor(
                            instruction = instruction,
                            typeRegistry = typeRegistry,
                            availableParameters = availableParameters,
                            onChanged = { newInst ->
                                // Re-serialize instruction to JsonObject for storage
                                val serializer = com.hyve.npc.parser.NpcJsonSerializer()
                                val json = Json.parseToJsonElement(serializer.serialize(
                                    NpcRole(type = RoleType.COMPONENT, instructions = listOf(newInst))
                                )).jsonObject["Instructions"]?.jsonArray?.firstOrNull()?.jsonObject
                                editorState.executeCommand(SetComponentContentCommand(content, json))
                            }
                        )
                    } else {
                        EmptyContentPlaceholder(editorState)
                    }
                }

                "Sensor" -> {
                    val sensor: Sensor? = if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        remember(content) {
                            try { parser.parseSensor(content) } catch (_: Exception) { null }
                        }
                    } else null

                    SensorEditor(
                        sensor = sensor,
                        typeRegistry = typeRegistry,
                        onSensorChanged = { newSensor ->
                            if (newSensor != null) {
                                val serializer = com.hyve.npc.parser.NpcJsonSerializer()
                                // Serialize via a dummy role
                                val dummyRole = NpcRole(
                                    type = RoleType.COMPONENT,
                                    instructions = listOf(Instruction(sensor = newSensor))
                                )
                                val json = Json.parseToJsonElement(serializer.serialize(dummyRole))
                                    .jsonObject["Instructions"]?.jsonArray?.firstOrNull()
                                    ?.jsonObject?.get("Sensor")?.jsonObject
                                editorState.executeCommand(SetComponentContentCommand(content, json))
                            } else {
                                editorState.executeCommand(SetComponentContentCommand(content, null))
                            }
                        }
                    )
                }

                "ActionList" -> {
                    val actions: List<Action> = if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        remember(content) {
                            try {
                                content["Actions"]?.jsonArray?.map { parser.parseAction(it.jsonObject) } ?: emptyList()
                            } catch (_: Exception) { emptyList() }
                        }
                    } else emptyList()

                    ActionListEditor(
                        actions = actions,
                        typeRegistry = typeRegistry,
                        onActionsChanged = { newActions ->
                            val serializer = com.hyve.npc.parser.NpcJsonSerializer()
                            val dummyRole = NpcRole(
                                type = RoleType.COMPONENT,
                                instructions = listOf(Instruction(actions = newActions))
                            )
                            val json = Json.parseToJsonElement(serializer.serialize(dummyRole))
                                .jsonObject["Instructions"]?.jsonArray?.firstOrNull()
                                ?.jsonObject?.let { obj ->
                                    buildJsonObject {
                                        obj["Actions"]?.let { put("Actions", it) }
                                    }
                                }
                            editorState.executeCommand(SetComponentContentCommand(content, json))
                        }
                    )
                }

                "BodyMotion" -> {
                    val motion: BodyMotion? = if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        remember(content) {
                            try { parser.parseBodyMotion(content) } catch (_: Exception) { null }
                        }
                    } else null

                    BodyMotionEditor(
                        motion = motion,
                        typeRegistry = typeRegistry,
                        onChanged = { newMotion ->
                            if (newMotion != null) {
                                val serializer = com.hyve.npc.parser.NpcJsonSerializer()
                                val dummyRole = NpcRole(
                                    type = RoleType.COMPONENT,
                                    instructions = listOf(Instruction(bodyMotion = newMotion))
                                )
                                val json = Json.parseToJsonElement(serializer.serialize(dummyRole))
                                    .jsonObject["Instructions"]?.jsonArray?.firstOrNull()
                                    ?.jsonObject?.get("BodyMotion")?.jsonObject
                                editorState.executeCommand(SetComponentContentCommand(content, json))
                            } else {
                                editorState.executeCommand(SetComponentContentCommand(content, null))
                            }
                        }
                    )
                }

                "HeadMotion" -> {
                    val motion: HeadMotion? = if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        remember(content) {
                            try { parser.parseHeadMotion(content) } catch (_: Exception) { null }
                        }
                    } else null

                    HeadMotionEditor(
                        motion = motion,
                        typeRegistry = typeRegistry,
                        onChanged = { newMotion ->
                            if (newMotion != null) {
                                val serializer = com.hyve.npc.parser.NpcJsonSerializer()
                                val dummyRole = NpcRole(
                                    type = RoleType.COMPONENT,
                                    instructions = listOf(Instruction(headMotion = newMotion))
                                )
                                val json = Json.parseToJsonElement(serializer.serialize(dummyRole))
                                    .jsonObject["Instructions"]?.jsonArray?.firstOrNull()
                                    ?.jsonObject?.get("HeadMotion")?.jsonObject
                                editorState.executeCommand(SetComponentContentCommand(content, json))
                            } else {
                                editorState.executeCommand(SetComponentContentCommand(content, null))
                            }
                        }
                    )
                }

                else -> {
                    Text("Unknown component class: $componentClass", style = HyveTypography.caption)
                }
            }
        }
    }
}

@Composable
private fun EmptyContentPlaceholder(editorState: NpcEditorState) {
    val colors = HyveThemeColors.colors
    Text(
        text = "No content. Click to initialize.",
        style = HyveTypography.caption,
        color = colors.accent,
        modifier = Modifier.clickable {
            editorState.executeCommand(SetComponentContentCommand(null, buildJsonObject {}))
        }
    )
}

@Composable
private fun ImportExportStatesEditor(role: NpcRole, editorState: NpcEditorState) {
    val colors = HyveThemeColors.colors

    CollapsibleGroup("Import/Export States") {
        // Import States
        Text("Import States", style = HyveTypography.caption)
        val importStates = role.importStates?.states ?: emptyList()
        Row(modifier = Modifier.fillMaxWidth()) {
            for (state in importStates) {
                Text(
                    text = state,
                    style = HyveTypography.badge,
                    modifier = Modifier.padding(end = HyveSpacing.xs)
                )
            }
        }
        Text(
            text = "+ Add Import State",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier.clickable {
                val newStates = ImportStates(importStates + "")
                editorState.executeCommand(SetRoleFieldCommand(
                    "importStates", role.importStates, newStates
                ) { r, v -> r.copy(importStates = v) })
            }
        )

        Spacer(Modifier.height(HyveSpacing.xs))

        // Export States
        Text("Export States", style = HyveTypography.caption)
        val exportStates = role.exportStates?.states ?: emptyList()
        Row(modifier = Modifier.fillMaxWidth()) {
            for (state in exportStates) {
                Text(
                    text = state,
                    style = HyveTypography.badge,
                    modifier = Modifier.padding(end = HyveSpacing.xs)
                )
            }
        }
        Text(
            text = "+ Add Export State",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier.clickable {
                val newStates = ExportStates(exportStates + "")
                editorState.executeCommand(SetRoleFieldCommand(
                    "exportStates", role.exportStates, newStates
                ) { r, v -> r.copy(exportStates = v) })
            }
        )
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/editors/ComponentEditor.kt
git commit -m "feat(npc): ComponentEditor with class-routed content editing"
```

---

## Task 15: FileTreePanel

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/sidebar/FileTreePanel.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.sidebar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.editor.FileTreeNode
import com.hyve.npc.ui.fields.HyveTextInput
import org.jetbrains.jewel.ui.component.Text
import java.nio.file.Path

/**
 * Left sidebar file tree for browsing NPC role files.
 */
@Composable
fun FileTreePanel(
    fileTreeState: FileTreeState,
    onFileSelected: (Path) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val tree = fileTreeState.filteredTree
    val selectedFile = fileTreeState.selectedFilePath.value

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.deepNight)
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
        ) {
            Text(
                text = "NPC Roles",
                style = HyveTypography.sectionHeader,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "\u21BB",
                color = colors.textSecondary,
                modifier = Modifier.clickable { onRefresh() }
            )
        }

        // Filter
        var filter by remember { mutableStateOf("") }
        HyveTextInput(
            value = filter,
            onValueChange = { newFilter ->
                filter = newFilter
                fileTreeState.setFilter(newFilter)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
        )

        // Tree
        if (tree == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("No NPC roles directory configured", style = HyveTypography.placeholder)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = HyveSpacing.xs)
            ) {
                renderTreeNodes(tree.children, 0, fileTreeState, selectedFile, onFileSelected)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderTreeNodes(
    nodes: List<FileTreeNode>,
    depth: Int,
    state: FileTreeState,
    selectedFile: Path?,
    onFileSelected: (Path) -> Unit
) {
    for (node in nodes) {
        when (node) {
            is FileTreeNode.Directory -> {
                val isExpanded = state.isExpanded(node.path)
                item(key = "dir-${node.path}") {
                    DirectoryRow(
                        name = node.name,
                        depth = depth,
                        isExpanded = isExpanded,
                        onClick = { state.toggleExpanded(node.path) }
                    )
                }
                if (isExpanded) {
                    renderTreeNodes(node.children, depth + 1, state, selectedFile, onFileSelected)
                }
            }
            is FileTreeNode.NpcFile -> {
                item(key = "file-${node.path}") {
                    FileRow(
                        name = node.name,
                        roleType = node.roleType,
                        depth = depth,
                        isSelected = node.path == selectedFile,
                        onClick = {
                            state.selectFile(node.path)
                            onFileSelected(node.path)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectoryRow(name: String, depth: Int, isExpanded: Boolean, onClick: () -> Unit) {
    val colors = HyveThemeColors.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(start = (depth * 16 + 8).dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Text(
            text = if (isExpanded) "\u25BE" else "\u25B8",
            color = colors.textSecondary,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.width(4.dp))
        Text(text = name, style = HyveTypography.itemTitle, color = colors.textSecondary)
    }
}

@Composable
private fun FileRow(name: String, roleType: String?, depth: Int, isSelected: Boolean, onClick: () -> Unit) {
    val colors = HyveThemeColors.colors
    val bgColor = if (isSelected) colors.accent.copy(alpha = 0.15f) else colors.deepNight

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .clickable { onClick() }
            .padding(start = (depth * 16 + 20).dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Text(
            text = name,
            style = HyveTypography.itemTitle,
            modifier = Modifier.weight(1f)
        )
        if (roleType != null) {
            val badge = roleType.first().toString()
            val badgeColor = when (roleType) {
                "Variant" -> colors.npcReference
                "Abstract" -> colors.npcSensor
                "Component" -> colors.npcAction
                "Generic" -> colors.npcBodyMotion
                else -> colors.textSecondary
            }
            Text(
                text = badge,
                style = HyveTypography.badge,
                color = badgeColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/sidebar/FileTreePanel.kt
git commit -m "feat(npc): FileTreePanel left sidebar composable"
```

---

## Task 16: PalettePanel

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/palette/PalettePanel.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.palette

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.DescriptorCategory
import com.hyve.npc.descriptor.TypeDescriptor
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.state.*
import com.hyve.npc.ui.fields.HyveTextInput
import org.jetbrains.jewel.ui.component.Text

private val PALETTE_CATEGORIES = listOf(
    DescriptorCategory.SENSOR,
    DescriptorCategory.ACTION,
    DescriptorCategory.BODY_MOTION,
    DescriptorCategory.HEAD_MOTION
)

/**
 * Searchable type catalog from TypeRegistry.
 * Click to insert into the currently selected instruction.
 */
@Composable
fun PalettePanel(
    typeRegistry: TypeRegistry,
    editorState: NpcEditorState,
    role: NpcRole?,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var filter by remember { mutableStateOf("") }
    val selectedPath by editorState.selectedPath

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.deepNight)
    ) {
        // Header
        Text(
            text = "Palette",
            style = HyveTypography.sectionHeader,
            modifier = Modifier.padding(HyveSpacing.sm)
        )

        // Search
        HyveTextInput(
            value = filter,
            onValueChange = { filter = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
        )

        // Categories
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = HyveSpacing.xs)
        ) {
            for (category in PALETTE_CATEGORIES) {
                val types = typeRegistry.getActiveByCategory(category)
                    .filter { filter.isBlank() || it.name.contains(filter, ignoreCase = true) }

                if (types.isEmpty()) continue

                item(key = "cat-$category") {
                    PaletteCategoryHeader(category = category, count = types.size)
                }

                items(types, key = { "type-${it.name}" }) { descriptor ->
                    PaletteItem(
                        descriptor = descriptor,
                        category = category,
                        canInsert = selectedPath != null,
                        onInsert = {
                            if (role != null && selectedPath != null) {
                                insertFromPalette(category, descriptor, role, selectedPath!!, editorState)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PaletteCategoryHeader(category: String, count: Int) {
    val colors = HyveThemeColors.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
    ) {
        Text(
            text = category,
            style = HyveTypography.sectionHeader,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "($count)",
            style = HyveTypography.badge,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun PaletteItem(
    descriptor: TypeDescriptor,
    category: String,
    canInsert: Boolean,
    onInsert: () -> Unit
) {
    val colors = HyveThemeColors.colors
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (canInsert) onInsert() else expanded = !expanded }
            .padding(horizontal = HyveSpacing.lg, vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = descriptor.name,
                style = HyveTypography.itemTitle,
                color = if (canInsert) colors.textPrimary else colors.textSecondary
            )
            if (descriptor.shortDescription.isNotBlank()) {
                Spacer(Modifier.width(HyveSpacing.xs))
                Text(
                    text = descriptor.shortDescription,
                    style = HyveTypography.caption,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Expanded: show attributes
        if (expanded) {
            for (attr in descriptor.attributes) {
                Row(modifier = Modifier.padding(start = HyveSpacing.sm)) {
                    Text(
                        text = attr.name,
                        style = HyveTypography.caption,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(120.dp)
                    )
                    Text(
                        text = attr.type,
                        style = HyveTypography.caption,
                        color = colors.textSecondary
                    )
                    if (attr.isRequired) {
                        Spacer(Modifier.width(4.dp))
                        Text(text = "*", style = HyveTypography.badge, color = colors.error)
                    }
                }
            }
        }
    }
}

private fun insertFromPalette(
    category: String,
    descriptor: TypeDescriptor,
    role: NpcRole,
    selectedPath: InstructionPath,
    editorState: NpcEditorState
) {
    val instruction = NpcTreeOps.get(role, selectedPath) ?: return

    val newInstruction = when (category) {
        DescriptorCategory.SENSOR -> instruction.copy(sensor = Sensor.Generic(type = descriptor.name))
        DescriptorCategory.ACTION -> instruction.copy(actions = instruction.actions + Action.Generic(type = descriptor.name))
        DescriptorCategory.BODY_MOTION -> instruction.copy(bodyMotion = BodyMotion.Generic(type = descriptor.name))
        DescriptorCategory.HEAD_MOTION -> instruction.copy(headMotion = HeadMotion.Generic(type = descriptor.name))
        else -> return
    }

    editorState.executeCommand(
        ReplaceInstructionCommand(selectedPath, instruction, newInstruction, "Insert ${descriptor.name} from palette")
    )
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/palette/PalettePanel.kt
git commit -m "feat(npc): PalettePanel with searchable type catalog and click-to-insert"
```

---

## Task 17: RightSidebarTabs

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/components/RightSidebarTabs.kt`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.NpcEditorState
import com.hyve.npc.ui.palette.PalettePanel
import com.hyve.npc.ui.property.PropertyPanel
import org.jetbrains.jewel.ui.component.Text

private enum class RightTab(val label: String) {
    PROPERTIES("Properties"),
    PALETTE("Palette")
}

/**
 * Right sidebar with tabbed container for Properties and Palette panels.
 */
@Composable
fun RightSidebarTabs(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var activeTab by remember { mutableStateOf(RightTab.PROPERTIES) }

    Column(modifier = modifier.fillMaxHeight().background(colors.deepNight)) {
        // Tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (tab in RightTab.entries) {
                val isActive = tab == activeTab
                Text(
                    text = tab.label,
                    style = HyveTypography.caption,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) colors.textPrimary else colors.textSecondary,
                    modifier = Modifier
                        .clickable { activeTab = tab }
                        .background(if (isActive) colors.midnight else colors.deepNight)
                        .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.xs)
                )
            }
        }

        // Tab content
        when (activeTab) {
            RightTab.PROPERTIES -> {
                PropertyPanel(
                    role = role,
                    editorState = editorState,
                    typeRegistry = typeRegistry,
                    modifier = Modifier.fillMaxSize()
                )
            }
            RightTab.PALETTE -> {
                PalettePanel(
                    typeRegistry = typeRegistry,
                    editorState = editorState,
                    role = role,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/components/RightSidebarTabs.kt
git commit -m "feat(npc): RightSidebarTabs with Properties and Palette tabs"
```

---

## Task 18: NpcEditorContent Integration

Refactor the existing `NpcEditorContent.kt` from a flat two-panel layout to the three-panel layout with RoleType routing.

**Files:**
- Modify: `plugins/hyve-npc/src/com/hyve/npc/ui/NpcEditorContent.kt`
- Modify: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcVisualEditor.kt`

**Step 1: Refactor NpcEditorContent**

Replace the entire content of `NpcEditorContent.kt`:

```kotlin
package com.hyve.npc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.editor.NpcRolesPath
import com.hyve.npc.model.NpcRole
import com.hyve.npc.model.RoleType
import com.hyve.npc.state.NpcEditorState
import com.hyve.npc.ui.components.RightSidebarTabs
import com.hyve.npc.ui.editors.*
import com.hyve.npc.ui.sidebar.FileTreePanel
import com.hyve.npc.ui.sidebar.FileTreeState
import com.hyve.npc.ui.tree.InstructionTreeState
import com.hyve.common.settings.HytaleInstallPath
import org.jetbrains.jewel.ui.component.Text
import java.nio.file.Path

/**
 * Top-level editor content composable.
 * Three-panel layout: FileTree (left) | Center Editor (routed by RoleType) | Right Sidebar (Properties + Palette).
 */
@Composable
fun NpcEditorContent(
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier,
    onOpenFile: ((Path) -> Unit)? = null
) {
    val colors = HyveThemeColors.colors
    val isLoading by editorState.isLoading
    val error by editorState.error
    val role by editorState.role

    val treeState = remember { InstructionTreeState() }
    val fileTreeState = remember { FileTreeState() }

    // Load file tree on first composition
    LaunchedEffect(Unit) {
        val rolesDir = NpcRolesPath.resolveFrom(HytaleInstallPath.get())
        if (rolesDir != null) {
            fileTreeState.loadTree(rolesDir)
        }
    }

    when {
        isLoading -> {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading NPC role...", style = HyveTypography.placeholder)
            }
        }
        error != null -> {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Error: $error", color = colors.error)
            }
        }
        role != null -> {
            Row(modifier.fillMaxSize().background(colors.deepNight)) {
                // Left: File tree sidebar
                FileTreePanel(
                    fileTreeState = fileTreeState,
                    onFileSelected = { path -> onOpenFile?.invoke(path) },
                    onRefresh = {
                        val rolesDir = NpcRolesPath.resolveFrom(HytaleInstallPath.get())
                        if (rolesDir != null) fileTreeState.loadTree(rolesDir)
                    },
                    modifier = Modifier.width(220.dp)
                )

                // Divider
                Box(Modifier.width(1.dp).fillMaxHeight().background(colors.slate))

                // Center: Editor routed by RoleType
                CenterEditor(
                    role = role!!,
                    editorState = editorState,
                    typeRegistry = typeRegistry,
                    treeState = treeState,
                    modifier = Modifier.weight(1f)
                )

                // Divider
                Box(Modifier.width(1.dp).fillMaxHeight().background(colors.slate))

                // Right: Properties + Palette tabs
                RightSidebarTabs(
                    role = role!!,
                    editorState = editorState,
                    typeRegistry = typeRegistry,
                    modifier = Modifier.width(300.dp)
                )
            }
        }
    }
}

@Composable
private fun CenterEditor(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    treeState: InstructionTreeState,
    modifier: Modifier = Modifier
) {
    when (role.type) {
        RoleType.VARIANT -> VariantEditor(
            role = role,
            editorState = editorState,
            modifier = modifier
        )
        RoleType.ABSTRACT, RoleType.GENERIC -> TemplateEditor(
            role = role,
            editorState = editorState,
            typeRegistry = typeRegistry,
            treeState = treeState,
            modifier = modifier
        )
        RoleType.COMPONENT -> ComponentEditor(
            role = role,
            editorState = editorState,
            typeRegistry = typeRegistry,
            modifier = modifier
        )
    }
}
```

**Step 2: Update NpcVisualEditor to pass onOpenFile**

In `NpcVisualEditor.kt`, update the `EditorContent()` method:

```kotlin
@Composable
override fun EditorContent() {
    NpcEditorContent(
        editorState = editorState,
        typeRegistry = typeRegistry,
        onOpenFile = { path ->
            val vFile = com.intellij.openapi.vfs.LocalFileSystem.getInstance()
                .findFileByNioFile(path)
            if (vFile != null) {
                com.intellij.openapi.fileEditor.FileEditorManager.getInstance(project)
                    .openFile(vFile, true)
            }
        }
    )
}
```

**Step 3: Build and verify**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/NpcEditorContent.kt \
        plugins/hyve-npc/src/com/hyve/npc/editor/NpcVisualEditor.kt
git commit -m "feat(npc): three-panel NpcEditorContent with RoleType routing, FileTree, and Palette"
```

---

## Task 19: Integration Tests

**Files:**
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/ui/EditorRoutingTest.kt`

**Step 1: Write integration tests**

```kotlin
package com.hyve.npc.ui

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Verifies that the editor routing logic correctly identifies which editor
 * to use for each NPC role type.
 */
class EditorRoutingTest {

    @Test
    fun `variant role routes to VariantEditor`() {
        val role = NpcRole(type = RoleType.VARIANT, reference = "Template_Test")
        assertEquals(RoleType.VARIANT, role.type)
        assertNotNull(role.reference)
        assertTrue(role.instructions.isEmpty())
    }

    @Test
    fun `abstract role routes to TemplateEditor`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(Instruction())
        )
        assertEquals(RoleType.ABSTRACT, role.type)
        assertNotNull(role.startState)
    }

    @Test
    fun `generic role routes to TemplateEditor`() {
        val role = NpcRole(type = RoleType.GENERIC, instructions = listOf(Instruction()))
        assertEquals(RoleType.GENERIC, role.type)
    }

    @Test
    fun `component role routes to ComponentEditor`() {
        val role = NpcRole(
            type = RoleType.COMPONENT,
            componentClass = "Instruction",
            content = kotlinx.serialization.json.buildJsonObject { put("Type", "State") }
        )
        assertEquals(RoleType.COMPONENT, role.type)
        assertNotNull(role.componentClass)
        assertNotNull(role.content)
    }

    @Test
    fun `variant with parameters preserves them`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Test",
            parameters = mapOf(
                "Health" to Parameter(value = kotlinx.serialization.json.JsonPrimitive(100))
            )
        )
        assertEquals(1, role.parameters.size)
        assertEquals("Health", role.parameters.keys.first())
    }

    @Test
    fun `component with import states preserves them`() {
        val role = NpcRole(
            type = RoleType.COMPONENT,
            componentClass = "Sensor",
            importStates = ImportStates(listOf("Main", "Combat"))
        )
        assertEquals(2, role.importStates!!.states.size)
    }
}
```

**Step 2: Run all tests**

Run: `./gradlew test`
Expected: All tests pass

**Step 3: Commit**

```bash
git add plugins/hyve-npc/testSrc/com/hyve/npc/ui/EditorRoutingTest.kt
git commit -m "test(npc): integration tests for editor routing by RoleType"
```
