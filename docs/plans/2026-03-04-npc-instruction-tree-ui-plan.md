# NPC Instruction Tree UI — Milestone 5 Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Build the visual instruction tree editor with property panel, drag-drop, keyboard shortcuts, breadcrumbs, and compute autocomplete for NPC role files.

**Architecture:** Flat virtualized list rendering all visible instructions in a `LazyColumn` with depth-based indentation. A `FlatNode` layer converts nested `Instruction` trees via DFS. Horizontal split layout: instruction tree (~65%) + property panel (~35%). All edits flow through `NpcEditorState.executeCommand()` using existing command infrastructure.

**Tech Stack:** Compose Desktop, Jewel UI, HyveTheme, existing NPC domain model + editor state + TypeRegistry + ComputeAutocomplete from milestones 1-4.

**Design doc:** `docs/plans/2026-03-04-npc-instruction-tree-ui-design.md`

---

## Task 1: NPC Theme Colors

Add six NPC-specific colors to the shared theme.

**Files:**
- Modify: `plugins/hyve-common/src/com/hyve/common/compose/HyveColors.kt`

**Step 1: Write failing test**

No test needed — these are static color constants. Visual correctness verified in later tasks.

**Step 2: Add NPC color fields to HyveExtendedColors**

In `HyveColors.kt`, add six fields to `HyveExtendedColors`:

```kotlin
// NPC Category Colors
val npcSensor: Color = HyveColors.Honey,       // placeholder, overridden below
val npcAction: Color = HyveColors.Honey,
val npcBodyMotion: Color = HyveColors.Honey,
val npcHeadMotion: Color = HyveColors.Honey,
val npcReference: Color = HyveColors.Honey,
val npcOutcome: Color = HyveColors.Honey,
```

Add constants to `HyveColors`:

```kotlin
val NpcSensor = Color(0xFF7091F0)
val NpcAction = Color(0xFFCC3361)
val NpcBodyMotion = Color(0xFF00E7B6)
val NpcHeadMotion = Color(0xFFB08CE0)
val NpcReference = Color(0xFFEAB934)
val NpcOutcome = Color(0xFFE0A060)
```

Add constants to `HyveColorsLight`:

```kotlin
val NpcSensor = Color(0xFF5070D0)
val NpcAction = Color(0xFFB02850)
val NpcBodyMotion = Color(0xFF00B890)
val NpcHeadMotion = Color(0xFF8A6BB8)
val NpcReference = Color(0xFFC89A20)
val NpcOutcome = Color(0xFFC08840)
```

Wire into `darkColors()` and `lightColors()`:

```kotlin
// In darkColors():
npcSensor = HyveColors.NpcSensor,
npcAction = HyveColors.NpcAction,
npcBodyMotion = HyveColors.NpcBodyMotion,
npcHeadMotion = HyveColors.NpcHeadMotion,
npcReference = HyveColors.NpcReference,
npcOutcome = HyveColors.NpcOutcome,

// In lightColors():
npcSensor = HyveColorsLight.NpcSensor,
npcAction = HyveColorsLight.NpcAction,
npcBodyMotion = HyveColorsLight.NpcBodyMotion,
npcHeadMotion = HyveColorsLight.NpcHeadMotion,
npcReference = HyveColorsLight.NpcReference,
npcOutcome = HyveColorsLight.NpcOutcome,
```

**Step 3: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add plugins/hyve-common/src/com/hyve/common/compose/HyveColors.kt
git commit -m "feat(npc): add NPC category colors to HyveExtendedColors"
```

---

## Task 2: FlatNode & InstructionTreeState

Core tree flattening logic and view-only state management.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/tree/FlatNode.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionTreeState.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/ui/tree/InstructionTreeStateTest.kt`

**Step 1: Write failing tests**

```kotlin
package com.hyve.npc.ui.tree

import com.hyve.npc.model.*
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot
import org.junit.Assert.*
import org.junit.Test

class InstructionTreeStateTest {

    private val role = NpcRole(
        type = RoleType.ABSTRACT,
        instructions = listOf(
            Instruction(name = "parent", instructions = listOf(
                Instruction(name = "child0"),
                Instruction(name = "child1")
            )),
            Instruction(name = "sibling")
        )
    )

    @Test
    fun `flatten with all collapsed returns only top-level`() {
        val state = InstructionTreeState()
        val nodes = state.flatten(role)
        assertEquals(2, nodes.size)
        assertEquals("parent", nodes[0].instruction.name)
        assertEquals(0, nodes[0].depth)
        assertTrue(nodes[0].hasChildren)
        assertFalse(nodes[0].isExpanded)
        assertEquals("sibling", nodes[1].instruction.name)
    }

    @Test
    fun `expand reveals children`() {
        val state = InstructionTreeState()
        val parentPath = InstructionPath(InstructionRoot.MAIN, listOf(0))
        state.toggleExpanded(parentPath)

        val nodes = state.flatten(role)
        assertEquals(4, nodes.size)
        assertEquals("parent", nodes[0].instruction.name)
        assertTrue(nodes[0].isExpanded)
        assertEquals("child0", nodes[1].instruction.name)
        assertEquals(1, nodes[1].depth)
        assertEquals("child1", nodes[2].instruction.name)
        assertEquals(1, nodes[2].depth)
        assertEquals("sibling", nodes[3].instruction.name)
        assertEquals(0, nodes[3].depth)
    }

    @Test
    fun `collapse hides children`() {
        val state = InstructionTreeState()
        val parentPath = InstructionPath(InstructionRoot.MAIN, listOf(0))
        state.toggleExpanded(parentPath)
        state.toggleExpanded(parentPath)

        val nodes = state.flatten(role)
        assertEquals(2, nodes.size)
    }

    @Test
    fun `flatten includes interaction root when present`() {
        val roleWithInteraction = role.copy(
            interactionInstruction = Instruction(name = "interact")
        )
        val state = InstructionTreeState()
        val nodes = state.flatten(roleWithInteraction)

        // 2 main + 1 interaction
        val interactionNodes = nodes.filter { it.root == InstructionRoot.INTERACTION }
        assertEquals(1, interactionNodes.size)
        assertEquals("interact", interactionNodes[0].instruction.name)
    }

    @Test
    fun `flatten includes death root when present`() {
        val roleWithDeath = role.copy(
            deathInstruction = Instruction(name = "death")
        )
        val state = InstructionTreeState()
        val nodes = state.flatten(roleWithDeath)

        val deathNodes = nodes.filter { it.root == InstructionRoot.DEATH }
        assertEquals(1, deathNodes.size)
    }

    @Test
    fun `isExpanded returns false for unknown paths`() {
        val state = InstructionTreeState()
        assertFalse(state.isExpanded(InstructionPath(InstructionRoot.MAIN, listOf(99))))
    }

    @Test
    fun `expandTo expands all ancestors`() {
        val state = InstructionTreeState()
        val deepPath = InstructionPath(InstructionRoot.MAIN, listOf(0, 1))
        state.expandTo(deepPath)

        assertTrue(state.isExpanded(InstructionPath(InstructionRoot.MAIN, listOf(0))))
    }

    @Test
    fun `clearStalePaths removes entries not in role`() {
        val state = InstructionTreeState()
        val stalePath = InstructionPath(InstructionRoot.MAIN, listOf(99))
        state.toggleExpanded(stalePath)
        assertTrue(state.isExpanded(stalePath))

        state.clearStalePaths(role)
        assertFalse(state.isExpanded(stalePath))
    }
}
```

**Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests "com.hyve.npc.ui.tree.InstructionTreeStateTest"`
Expected: FAIL — classes don't exist

**Step 3: Implement FlatNode**

```kotlin
package com.hyve.npc.ui.tree

import com.hyve.npc.model.Instruction
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot

/**
 * A flattened instruction node for rendering in a LazyColumn.
 * Produced by DFS walk of the instruction tree with expansion state.
 */
data class FlatNode(
    val instruction: Instruction,
    val path: InstructionPath,
    val depth: Int,
    val hasChildren: Boolean,
    val isExpanded: Boolean,
    val root: InstructionRoot
)
```

**Step 4: Implement InstructionTreeState**

```kotlin
package com.hyve.npc.ui.tree

import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot
import com.hyve.npc.state.NpcTreeOps

/**
 * View-only state for the instruction tree UI.
 * Manages expansion state, flattening, and path validation.
 * Not part of undo/redo — purely visual concerns.
 */
class InstructionTreeState {

    private val expanded = mutableSetOf<InstructionPath>()

    fun isExpanded(path: InstructionPath): Boolean = path in expanded

    fun toggleExpanded(path: InstructionPath) {
        if (path in expanded) expanded.remove(path) else expanded.add(path)
    }

    fun setExpanded(path: InstructionPath, value: Boolean) {
        if (value) expanded.add(path) else expanded.remove(path)
    }

    /** Expand all ancestors of the given path so it becomes visible. */
    fun expandTo(path: InstructionPath) {
        var current = path.parent
        while (current != null) {
            expanded.add(current)
            current = current.parent
        }
    }

    /** Remove expansion entries that no longer resolve to valid instructions. */
    fun clearStalePaths(role: NpcRole) {
        expanded.removeAll { NpcTreeOps.get(role, it) == null }
    }

    /** Flatten the instruction tree into a list for LazyColumn rendering. */
    fun flatten(role: NpcRole): List<FlatNode> {
        val result = mutableListOf<FlatNode>()

        // Main instructions
        flattenList(role.instructions, InstructionRoot.MAIN, emptyList(), 0, result)

        // Interaction root (if present)
        role.interactionInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.INTERACTION, emptyList())
            val isExp = isExpanded(path)
            result.add(FlatNode(inst, path, 0, inst.instructions.isNotEmpty(), isExp, InstructionRoot.INTERACTION))
            if (isExp) {
                flattenList(inst.instructions, InstructionRoot.INTERACTION, emptyList(), 1, result)
            }
        }

        // Death root (if present)
        role.deathInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.DEATH, emptyList())
            val isExp = isExpanded(path)
            result.add(FlatNode(inst, path, 0, inst.instructions.isNotEmpty(), isExp, InstructionRoot.DEATH))
            if (isExp) {
                flattenList(inst.instructions, InstructionRoot.DEATH, emptyList(), 1, result)
            }
        }

        return result
    }

    private fun flattenList(
        instructions: List<Instruction>,
        root: InstructionRoot,
        parentIndices: List<Int>,
        depth: Int,
        result: MutableList<FlatNode>
    ) {
        for ((index, inst) in instructions.withIndex()) {
            val indices = parentIndices + index
            val path = InstructionPath(root, indices)
            val hasChildren = inst.instructions.isNotEmpty()
            val isExp = isExpanded(path)
            result.add(FlatNode(inst, path, depth, hasChildren, isExp, root))
            if (hasChildren && isExp) {
                flattenList(inst.instructions, root, indices, depth + 1, result)
            }
        }
    }
}
```

**Step 5: Run tests to verify they pass**

Run: `./gradlew test --tests "com.hyve.npc.ui.tree.InstructionTreeStateTest"`
Expected: ALL PASS

**Step 6: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/tree/FlatNode.kt \
       plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionTreeState.kt \
       plugins/hyve-npc/testSrc/com/hyve/npc/ui/tree/InstructionTreeStateTest.kt
git commit -m "feat(npc): FlatNode and InstructionTreeState for tree flattening"
```

---

## Task 3: Instruction Summary Helpers

Pure functions that generate display text for instruction slots. No UI — just string logic.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionSummary.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/ui/tree/InstructionSummaryTest.kt`

**Step 1: Write failing tests**

```kotlin
package com.hyve.npc.ui.tree

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class InstructionSummaryTest {

    @Test
    fun `sensorSummary for State sensor shows state name`() {
        val inst = Instruction(sensor = Sensor.State(state = "Idle"))
        assertEquals("State \"Idle\"", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for And sensor shows count`() {
        val inst = Instruction(sensor = Sensor.And(sensors = listOf(
            Sensor.State(state = "a"), Sensor.State(state = "b")
        )))
        assertEquals("And (2 sensors)", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for Or sensor shows count`() {
        val inst = Instruction(sensor = Sensor.Or(sensors = listOf(
            Sensor.State(state = "a"), Sensor.State(state = "b"), Sensor.State(state = "c")
        )))
        assertEquals("Or (3 sensors)", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for Not sensor shows inner type`() {
        val inst = Instruction(sensor = Sensor.Not(sensor = Sensor.State(state = "Combat")))
        assertEquals("Not (State)", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for Reference shows reference name`() {
        val inst = Instruction(sensor = Sensor.Reference(reference = "MyComponent"))
        assertEquals("Ref \"MyComponent\"", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for Generic shows type`() {
        val inst = Instruction(sensor = Sensor.Generic(type = "TargetEntity"))
        assertEquals("TargetEntity", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for null sensor returns null`() {
        assertNull(InstructionSummary.sensorSummary(Instruction()))
    }

    @Test
    fun `actionsSummary joins action types`() {
        val inst = Instruction(actions = listOf(
            Action.State(state = "busy"),
            Action.Generic(type = "PlayAnimation")
        ))
        assertEquals("setState, PlayAnimation", InstructionSummary.actionsSummary(inst))
    }

    @Test
    fun `actionsSummary for State action shows setState`() {
        val inst = Instruction(actions = listOf(Action.State(state = "x")))
        assertEquals("setState", InstructionSummary.actionsSummary(inst))
    }

    @Test
    fun `actionsSummary for ParentState action shows setParentState`() {
        val inst = Instruction(actions = listOf(Action.ParentState(state = "x")))
        assertEquals("setParentState", InstructionSummary.actionsSummary(inst))
    }

    @Test
    fun `actionsSummary for empty actions returns null`() {
        assertNull(InstructionSummary.actionsSummary(Instruction()))
    }

    @Test
    fun `outcomeState extracts state from State action`() {
        val inst = Instruction(actions = listOf(Action.State(state = "Combat")))
        assertEquals("Combat", InstructionSummary.outcomeState(inst))
    }

    @Test
    fun `outcomeState returns null when no State action`() {
        val inst = Instruction(actions = listOf(Action.Generic(type = "PlayAnimation")))
        assertNull(InstructionSummary.outcomeState(inst))
    }

    @Test
    fun `categoryColor returns sensor when sensor present`() {
        val inst = Instruction(sensor = Sensor.State(state = "x"))
        assertEquals(InstructionCategory.SENSOR, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns action when no sensor but actions`() {
        val inst = Instruction(actions = listOf(Action.State(state = "x")))
        assertEquals(InstructionCategory.ACTION, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns body_motion for motion-only`() {
        val inst = Instruction(bodyMotion = BodyMotion.Generic(type = "Walk"))
        assertEquals(InstructionCategory.BODY_MOTION, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns head_motion when only head motion`() {
        val inst = Instruction(headMotion = HeadMotion.Generic(type = "LookAt"))
        assertEquals(InstructionCategory.HEAD_MOTION, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns reference for reference instruction`() {
        val inst = Instruction(reference = InstructionReference(reference = "comp"))
        assertEquals(InstructionCategory.REFERENCE, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns default for empty instruction`() {
        assertEquals(InstructionCategory.DEFAULT, InstructionSummary.category(Instruction()))
    }

    @Test
    fun `title uses name when present`() {
        val inst = Instruction(name = "MyInst", sensor = Sensor.State(state = "x"))
        assertEquals("MyInst", InstructionSummary.title(inst))
    }

    @Test
    fun `title falls back to sensor summary`() {
        val inst = Instruction(sensor = Sensor.State(state = "Idle"))
        assertEquals("State \"Idle\"", InstructionSummary.title(inst))
    }

    @Test
    fun `title falls back to reference`() {
        val inst = Instruction(reference = InstructionReference(reference = "Comp"))
        assertEquals("Ref \"Comp\"", InstructionSummary.title(inst))
    }

    @Test
    fun `title falls back to Instruction for empty`() {
        assertEquals("Instruction", InstructionSummary.title(Instruction()))
    }

    @Test
    fun `flagLabels returns active flags`() {
        val inst = Instruction(continueEval = true, treeMode = true)
        val flags = InstructionSummary.flagLabels(inst)
        assertTrue("continue" in flags)
        assertTrue("tree-mode" in flags)
        assertEquals(2, flags.size)
    }

    @Test
    fun `flagLabels returns empty for no flags`() {
        assertTrue(InstructionSummary.flagLabels(Instruction()).isEmpty())
    }
}
```

**Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests "com.hyve.npc.ui.tree.InstructionSummaryTest"`
Expected: FAIL

**Step 3: Implement InstructionSummary**

```kotlin
package com.hyve.npc.ui.tree

import com.hyve.npc.model.*

enum class InstructionCategory {
    SENSOR, ACTION, BODY_MOTION, HEAD_MOTION, REFERENCE, DEFAULT
}

/**
 * Pure functions for generating display text from Instruction data.
 * No UI dependencies — used by both InstructionSlot and BreadcrumbBar.
 */
object InstructionSummary {

    fun sensorSummary(instruction: Instruction): String? {
        return when (val s = instruction.sensor) {
            null -> null
            is Sensor.State -> "State \"${s.state}\""
            is Sensor.And -> "And (${s.sensors.size} sensors)"
            is Sensor.Or -> "Or (${s.sensors.size} sensors)"
            is Sensor.Not -> "Not (${s.sensor.type})"
            is Sensor.Reference -> "Ref \"${s.reference}\""
            is Sensor.Generic -> s.type
        }
    }

    fun actionsSummary(instruction: Instruction): String? {
        if (instruction.actions.isEmpty()) return null
        return instruction.actions.joinToString(", ") { action ->
            when (action) {
                is Action.State -> "setState"
                is Action.ParentState -> "setParentState"
                is Action.Generic -> action.type
            }
        }
    }

    fun outcomeState(instruction: Instruction): String? {
        return instruction.actions.filterIsInstance<Action.State>().firstOrNull()?.state
            ?: instruction.actions.filterIsInstance<Action.ParentState>().firstOrNull()?.state
    }

    fun category(instruction: Instruction): InstructionCategory {
        return when {
            instruction.sensor != null -> InstructionCategory.SENSOR
            instruction.actions.isNotEmpty() -> InstructionCategory.ACTION
            instruction.reference != null -> InstructionCategory.REFERENCE
            instruction.bodyMotion != null -> InstructionCategory.BODY_MOTION
            instruction.headMotion != null -> InstructionCategory.HEAD_MOTION
            else -> InstructionCategory.DEFAULT
        }
    }

    fun title(instruction: Instruction): String {
        return instruction.name
            ?: sensorSummary(instruction)
            ?: instruction.reference?.let { "Ref \"${it.reference}\"" }
            ?: "Instruction"
    }

    fun flagLabels(instruction: Instruction): List<String> {
        val flags = mutableListOf<String>()
        if (instruction.continueEval) flags.add("continue")
        if (instruction.treeMode) flags.add("tree-mode")
        if (instruction.invertTreeModeResult) flags.add("invert")
        if (instruction.actionsBlocking) flags.add("blocking")
        if (instruction.actionsAtomic) flags.add("atomic")
        if (instruction.resetOnStateChange) flags.add("reset")
        return flags
    }
}
```

**Step 4: Run tests**

Run: `./gradlew test --tests "com.hyve.npc.ui.tree.InstructionSummaryTest"`
Expected: ALL PASS

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionSummary.kt \
       plugins/hyve-npc/testSrc/com/hyve/npc/ui/tree/InstructionSummaryTest.kt
git commit -m "feat(npc): InstructionSummary helpers for slot display text"
```

---

## Task 4: CategoryIndicator, FlagBadge, CollapsibleGroup Components

Small reusable composables for the tree and property panel.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/components/CategoryIndicator.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/components/FlagBadge.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/components/CollapsibleGroup.kt`

**Step 1: No unit tests** — these are thin Compose wrappers. Correctness verified visually in integration.

**Step 2: Implement CategoryIndicator**

```kotlin
package com.hyve.npc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveShapes
import com.hyve.common.compose.HyveThemeColors
import com.hyve.npc.ui.tree.InstructionCategory

/** 3dp vertical color bar indicating the instruction's dominant category. */
@Composable
fun CategoryIndicator(
    category: InstructionCategory,
    modifier: Modifier = Modifier
) {
    val color = categoryColor(category)
    Box(
        modifier
            .width(3.dp)
            .fillMaxHeight()
            .clip(HyveShapes.accentBar)
            .background(color)
    )
}

@Composable
fun categoryColor(category: InstructionCategory): Color {
    val colors = HyveThemeColors.colors
    return when (category) {
        InstructionCategory.SENSOR -> colors.npcSensor
        InstructionCategory.ACTION -> colors.npcAction
        InstructionCategory.BODY_MOTION -> colors.npcBodyMotion
        InstructionCategory.HEAD_MOTION -> colors.npcHeadMotion
        InstructionCategory.REFERENCE -> colors.npcReference
        InstructionCategory.DEFAULT -> colors.slate
    }
}
```

**Step 3: Implement FlagBadge**

```kotlin
package com.hyve.npc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.HyveShapes
import com.hyve.common.compose.HyveThemeColors
import org.jetbrains.jewel.ui.component.Text

/** Small rounded chip showing an instruction flag name. */
@Composable
fun FlagBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val (bgColor, textColor) = flagColors(label, colors)

    Text(
        text = label,
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        color = textColor,
        modifier = modifier
            .clip(HyveShapes.badge)
            .background(bgColor)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    )
}

private fun flagColors(label: String, colors: com.hyve.common.compose.HyveExtendedColors): Pair<Color, Color> {
    return when (label) {
        "continue" -> colors.success.copy(alpha = 0.15f) to colors.success
        "tree-mode" -> colors.accent.copy(alpha = 0.15f) to colors.accent
        "blocking" -> colors.warning.copy(alpha = 0.15f) to colors.warning
        "atomic" -> colors.error.copy(alpha = 0.15f) to colors.error
        "invert" -> colors.info.copy(alpha = 0.15f) to colors.info
        "reset" -> colors.npcOutcome.copy(alpha = 0.15f) to colors.npcOutcome
        else -> colors.slate.copy(alpha = 0.3f) to colors.textSecondary
    }
}
```

**Step 4: Implement CollapsibleGroup**

```kotlin
package com.hyve.npc.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveThemeColors
import com.hyve.common.compose.HyveTypography
import org.jetbrains.jewel.ui.component.Text

/**
 * Collapsible section for the property panel.
 * Header with expand/collapse toggle, content hidden when collapsed.
 */
@Composable
fun CollapsibleGroup(
    title: String,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val colors = HyveThemeColors.colors

    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (expanded) "\u25BE" else "\u25B8",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textSecondary
            )
            Spacer(Modifier.width(HyveSpacing.xs))
            Text(
                text = title,
                style = HyveTypography.sectionHeader
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = HyveSpacing.lg, end = HyveSpacing.sm, bottom = HyveSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(HyveSpacing.xs),
                content = content
            )
        }
    }
}
```

**Step 5: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 6: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/components/CategoryIndicator.kt \
       plugins/hyve-npc/src/com/hyve/npc/ui/components/FlagBadge.kt \
       plugins/hyve-npc/src/com/hyve/npc/ui/components/CollapsibleGroup.kt
git commit -m "feat(npc): CategoryIndicator, FlagBadge, CollapsibleGroup composables"
```

---

## Task 5: InstructionSlot Composable

The core row composable for each instruction in the tree.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionSlot.kt`

**Step 1: Implement InstructionSlot**

```kotlin
package com.hyve.npc.ui.tree

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.*
import com.hyve.npc.ui.components.CategoryIndicator
import com.hyve.npc.ui.components.FlagBadge
import org.jetbrains.jewel.ui.component.Text

/**
 * A single row in the instruction tree LazyColumn.
 * Shows category indicator, index, expand toggle, content summary, and outcome.
 */
@Composable
fun InstructionSlot(
    node: FlatNode,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val category = InstructionSummary.category(node.instruction)
    val title = InstructionSummary.title(node.instruction)
    val actionsSummary = InstructionSummary.actionsSummary(node.instruction)
    val outcome = InstructionSummary.outcomeState(node.instruction)
    val flags = InstructionSummary.flagLabels(node.instruction)

    val bgColor = when {
        isSelected -> colors.npcSensor.copy(alpha = 0.08f)
        isHovered -> colors.slateLight.copy(alpha = 0.3f)
        else -> colors.midnight
    }
    val borderColor = when {
        isSelected -> colors.npcSensor.copy(alpha = 0.5f)
        isHovered -> colors.slate
        else -> colors.slate.copy(alpha = 0.5f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = (node.depth * 24).dp)
            .border(1.dp, borderColor, HyveShapes.card)
            .background(bgColor, HyveShapes.card)
            .hoverable(interactionSource)
            .clickable { onSelect() }
            .padding(vertical = HyveSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Category indicator
        CategoryIndicator(category)

        // Index
        Text(
            text = "${node.path.lastIndex}",
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textDisabled,
            modifier = Modifier.width(28.dp).padding(start = HyveSpacing.xs)
        )

        // Expand toggle
        if (node.hasChildren) {
            Text(
                text = if (node.isExpanded) "\u25BE" else "\u25B8",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textSecondary,
                modifier = Modifier
                    .clickable { onToggleExpand() }
                    .padding(horizontal = 2.dp)
            )
        } else {
            Spacer(Modifier.width(14.dp))
        }

        Spacer(Modifier.width(HyveSpacing.xs))

        // Content area
        Column(modifier = Modifier.weight(1f)) {
            // Line 1: title
            Text(
                text = title,
                style = HyveTypography.itemTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Line 2: actions summary
            if (actionsSummary != null) {
                Text(
                    text = "Actions: $actionsSummary",
                    style = HyveTypography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Flag badges
            if (flags.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    for (flag in flags) {
                        FlagBadge(flag)
                    }
                }
            }
        }

        // Outcome state
        if (outcome != null) {
            Text(
                text = "\u2192 $outcome",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.npcOutcome,
                modifier = Modifier.padding(horizontal = HyveSpacing.sm)
            )
        }
    }
}
```

**Step 2: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionSlot.kt
git commit -m "feat(npc): InstructionSlot composable for tree row rendering"
```

---

## Task 6: BreadcrumbBar

Navigation breadcrumbs showing path to selected instruction.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/components/BreadcrumbBar.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/ui/components/BreadcrumbBarSegmentsTest.kt`

**Step 1: Write failing tests for segment generation**

```kotlin
package com.hyve.npc.ui.components

import com.hyve.npc.model.*
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot
import org.junit.Assert.*
import org.junit.Test

class BreadcrumbBarSegmentsTest {

    private val role = NpcRole(
        type = RoleType.ABSTRACT,
        instructions = listOf(
            Instruction(name = "named", instructions = listOf(
                Instruction(sensor = Sensor.State(state = "Idle"))
            )),
            Instruction(sensor = Sensor.Generic(type = "TargetEntity"))
        )
    )

    @Test
    fun `no segments when nothing selected`() {
        val segments = buildBreadcrumbSegments(role, null)
        assertTrue(segments.isEmpty())
    }

    @Test
    fun `top-level selection shows root and instruction`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val segments = buildBreadcrumbSegments(role, path)
        assertEquals(2, segments.size)
        assertEquals("Instructions", segments[0].label)
        assertNull(segments[0].path) // root has no path
        assertEquals("[0] named", segments[1].label)
        assertEquals(path, segments[1].path)
    }

    @Test
    fun `nested selection shows full path`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0, 0))
        val segments = buildBreadcrumbSegments(role, path)
        assertEquals(3, segments.size)
        assertEquals("Instructions", segments[0].label)
        assertEquals("[0] named", segments[1].label)
        assertEquals("[0] State \"Idle\"", segments[2].label)
    }

    @Test
    fun `interaction root label`() {
        val roleWithInteraction = role.copy(
            interactionInstruction = Instruction(name = "interact")
        )
        val path = InstructionPath(InstructionRoot.INTERACTION, emptyList())
        val segments = buildBreadcrumbSegments(roleWithInteraction, path)
        assertEquals("Interaction", segments[0].label)
    }

    @Test
    fun `death root label`() {
        val roleWithDeath = role.copy(
            deathInstruction = Instruction(name = "die")
        )
        val path = InstructionPath(InstructionRoot.DEATH, emptyList())
        val segments = buildBreadcrumbSegments(roleWithDeath, path)
        assertEquals("Death", segments[0].label)
    }
}
```

**Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests "com.hyve.npc.ui.components.BreadcrumbBarSegmentsTest"`
Expected: FAIL

**Step 3: Implement breadcrumb segment logic + composable**

```kotlin
package com.hyve.npc.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveThemeColors
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot
import com.hyve.npc.state.NpcTreeOps
import com.hyve.npc.ui.tree.InstructionSummary
import org.jetbrains.jewel.ui.component.Text

data class BreadcrumbSegment(
    val label: String,
    val path: InstructionPath?
)

fun buildBreadcrumbSegments(role: NpcRole, selectedPath: InstructionPath?): List<BreadcrumbSegment> {
    if (selectedPath == null) return emptyList()

    val segments = mutableListOf<BreadcrumbSegment>()

    // Root label
    val rootLabel = when (selectedPath.root) {
        InstructionRoot.MAIN -> "Instructions"
        InstructionRoot.INTERACTION -> "Interaction"
        InstructionRoot.DEATH -> "Death"
    }
    segments.add(BreadcrumbSegment(rootLabel, null))

    // For INTERACTION/DEATH with empty indices, the root instruction itself is selected
    if (selectedPath.root != InstructionRoot.MAIN && selectedPath.indices.isEmpty()) {
        val inst = NpcTreeOps.get(role, selectedPath)
        if (inst != null) {
            val label = InstructionSummary.title(inst)
            segments[0] = BreadcrumbSegment(rootLabel, null)
        }
        return segments
    }

    // Build ancestor paths
    for (i in selectedPath.indices.indices) {
        val ancestorIndices = selectedPath.indices.take(i + 1)
        val ancestorPath = InstructionPath(selectedPath.root, ancestorIndices)
        val inst = NpcTreeOps.get(role, ancestorPath)
        if (inst != null) {
            val title = InstructionSummary.title(inst)
            val index = ancestorIndices.last()
            segments.add(BreadcrumbSegment("[$index] $title", ancestorPath))
        }
    }

    return segments
}

/** Horizontal breadcrumb bar with clickable segments separated by "›". */
@Composable
fun BreadcrumbBar(
    role: NpcRole,
    selectedPath: InstructionPath?,
    onNavigate: (InstructionPath?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val segments = buildBreadcrumbSegments(role, selectedPath)

    if (segments.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((index, segment) in segments.withIndex()) {
            if (index > 0) {
                Text(
                    text = " \u203A ",
                    fontSize = 11.sp,
                    color = colors.textDisabled
                )
            }
            val isLast = index == segments.lastIndex
            Text(
                text = segment.label,
                style = HyveTypography.caption.copy(
                    color = if (isLast) colors.textPrimary else colors.textSecondary
                ),
                modifier = if (!isLast && segment.path != null) {
                    Modifier.clickable { onNavigate(segment.path) }
                } else {
                    Modifier
                }
            )
        }
    }
}
```

**Step 4: Run tests**

Run: `./gradlew test --tests "com.hyve.npc.ui.components.BreadcrumbBarSegmentsTest"`
Expected: ALL PASS

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/components/BreadcrumbBar.kt \
       plugins/hyve-npc/testSrc/com/hyve/npc/ui/components/BreadcrumbBarSegmentsTest.kt
git commit -m "feat(npc): BreadcrumbBar with segment generation and click navigation"
```

---

## Task 7: InstructionTreePanel

The left panel composable assembling LazyColumn + root headers + keyboard handler.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionTreePanel.kt`

**Step 1: Implement InstructionTreePanel**

```kotlin
package com.hyve.npc.ui.tree

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import org.jetbrains.jewel.ui.component.Text

/**
 * Left panel containing the instruction tree as a flat LazyColumn.
 * Handles keyboard navigation, expand/collapse, and selection.
 */
@Composable
fun InstructionTreePanel(
    role: NpcRole,
    editorState: NpcEditorState,
    treeState: InstructionTreeState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val selectedPath by editorState.selectedPath

    // Flatten tree reactively
    val flatNodes = remember(role, treeState) { treeState.flatten(role) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.midnight)
            .onKeyEvent { event -> handleTreeKeyEvent(event, flatNodes, selectedPath, editorState, treeState, role) }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = HyveSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Main instructions header
            item(key = "header-main") {
                RootHeader("Instructions", InstructionRoot.MAIN, role.instructions.size)
            }

            // Main instruction nodes
            val mainNodes = flatNodes.filter { it.root == InstructionRoot.MAIN }
            itemsIndexed(mainNodes, key = { _, node -> "main-${node.path}" }) { _, node ->
                InstructionSlot(
                    node = node,
                    isSelected = node.path == selectedPath,
                    onSelect = { editorState.selectInstruction(node.path) },
                    onToggleExpand = { treeState.toggleExpanded(node.path) },
                    modifier = Modifier.padding(horizontal = HyveSpacing.xs)
                )
            }

            // Interaction root (if present)
            if (role.interactionInstruction != null) {
                item(key = "header-interaction") {
                    Spacer(Modifier.height(HyveSpacing.sm))
                    RootHeader("Interaction", InstructionRoot.INTERACTION, null)
                }
                val interactionNodes = flatNodes.filter { it.root == InstructionRoot.INTERACTION }
                itemsIndexed(interactionNodes, key = { _, node -> "interaction-${node.path}" }) { _, node ->
                    InstructionSlot(
                        node = node,
                        isSelected = node.path == selectedPath,
                        onSelect = { editorState.selectInstruction(node.path) },
                        onToggleExpand = { treeState.toggleExpanded(node.path) },
                        modifier = Modifier.padding(horizontal = HyveSpacing.xs)
                    )
                }
            }

            // Death root (if present)
            if (role.deathInstruction != null) {
                item(key = "header-death") {
                    Spacer(Modifier.height(HyveSpacing.sm))
                    RootHeader("Death", InstructionRoot.DEATH, null)
                }
                val deathNodes = flatNodes.filter { it.root == InstructionRoot.DEATH }
                itemsIndexed(deathNodes, key = { _, node -> "death-${node.path}" }) { _, node ->
                    InstructionSlot(
                        node = node,
                        isSelected = node.path == selectedPath,
                        onSelect = { editorState.selectInstruction(node.path) },
                        onToggleExpand = { treeState.toggleExpanded(node.path) },
                        modifier = Modifier.padding(horizontal = HyveSpacing.xs)
                    )
                }
            }
        }
    }
}

@Composable
private fun RootHeader(title: String, root: InstructionRoot, count: Int?) {
    val colors = HyveThemeColors.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
    ) {
        Text(
            text = title,
            style = HyveTypography.sectionHeader,
            modifier = Modifier.weight(1f)
        )
        if (count != null) {
            Text(
                text = "$count",
                style = HyveTypography.badge
            )
        }
    }
}

private fun handleTreeKeyEvent(
    event: KeyEvent,
    flatNodes: List<FlatNode>,
    selectedPath: InstructionPath?,
    editorState: NpcEditorState,
    treeState: InstructionTreeState,
    role: NpcRole
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false

    val currentIndex = if (selectedPath != null) {
        flatNodes.indexOfFirst { it.path == selectedPath }
    } else -1

    return when {
        // Arrow navigation
        event.key == Key.DirectionDown && !event.isAltPressed -> {
            val next = if (currentIndex < flatNodes.lastIndex) currentIndex + 1 else currentIndex
            if (next >= 0) editorState.selectInstruction(flatNodes[next].path)
            true
        }
        event.key == Key.DirectionUp && !event.isAltPressed -> {
            val prev = if (currentIndex > 0) currentIndex - 1 else 0
            if (flatNodes.isNotEmpty()) editorState.selectInstruction(flatNodes[prev].path)
            true
        }
        event.key == Key.DirectionRight -> {
            if (currentIndex >= 0) {
                val node = flatNodes[currentIndex]
                if (node.hasChildren && !node.isExpanded) {
                    treeState.toggleExpanded(node.path)
                } else if (node.hasChildren && node.isExpanded) {
                    // Select first child
                    val childIndex = currentIndex + 1
                    if (childIndex < flatNodes.size) editorState.selectInstruction(flatNodes[childIndex].path)
                }
            }
            true
        }
        event.key == Key.DirectionLeft -> {
            if (currentIndex >= 0) {
                val node = flatNodes[currentIndex]
                if (node.isExpanded) {
                    treeState.toggleExpanded(node.path)
                } else {
                    // Select parent
                    node.path.parent?.let { editorState.selectInstruction(it) }
                }
            }
            true
        }
        event.key == Key.Enter -> {
            if (currentIndex >= 0) treeState.toggleExpanded(flatNodes[currentIndex].path)
            true
        }

        // Delete
        event.key == Key.Delete -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                editorState.executeCommand(RemoveInstructionCommand(selectedPath, inst))
                // Select adjacent after removal
                val adjIndex = (currentIndex).coerceAtMost(flatNodes.size - 2).coerceAtLeast(0)
                if (flatNodes.size > 1) editorState.selectInstruction(flatNodes[adjIndex].path)
                else editorState.selectInstruction(null)
            }
            true
        }

        // Copy (Ctrl+C)
        event.key == Key.C && event.isCtrlPressed -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                editorState.clipboard.copy(com.hyve.npc.state.ClipboardContent.InstructionContent(inst))
            }
            true
        }

        // Paste (Ctrl+V)
        event.key == Key.V && event.isCtrlPressed -> {
            if (selectedPath != null && editorState.clipboard.canPaste(com.hyve.npc.state.ClipboardContentType.INSTRUCTION)) {
                val content = editorState.clipboard.paste() as? com.hyve.npc.state.ClipboardContent.InstructionContent ?: return false
                val parentPath = selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
                val insertIndex = selectedPath.lastIndex + 1
                editorState.executeCommand(InsertInstructionCommand(parentPath, insertIndex, content.instruction))
            }
            true
        }

        // Cut (Ctrl+X)
        event.key == Key.X && event.isCtrlPressed -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                editorState.clipboard.copy(com.hyve.npc.state.ClipboardContent.InstructionContent(inst))
                editorState.executeCommand(RemoveInstructionCommand(selectedPath, inst))
            }
            true
        }

        // Duplicate (Ctrl+D)
        event.key == Key.D && event.isCtrlPressed -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                val parentPath = selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
                val insertIndex = selectedPath.lastIndex + 1
                editorState.executeCommand(InsertInstructionCommand(parentPath, insertIndex, inst))
            }
            true
        }

        // Undo (Ctrl+Z)
        event.key == Key.Z && event.isCtrlPressed && !event.isShiftPressed -> {
            editorState.undo()
            true
        }

        // Redo (Ctrl+Shift+Z)
        event.key == Key.Z && event.isCtrlPressed && event.isShiftPressed -> {
            editorState.redo()
            true
        }

        // Move up (Alt+Up)
        event.key == Key.DirectionUp && event.isAltPressed -> {
            if (selectedPath != null && selectedPath.lastIndex > 0) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                val parentPath = selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
                val newIndex = selectedPath.lastIndex - 1
                editorState.executeCommand(MoveInstructionCommand(selectedPath, parentPath, newIndex, inst))
                editorState.selectInstruction(InstructionPath(selectedPath.root, selectedPath.indices.dropLast(1) + newIndex))
            }
            true
        }

        // Move down (Alt+Down)
        event.key == Key.DirectionDown && event.isAltPressed -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                val parentPath = selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
                val siblingCount = if (parentPath.indices.isEmpty() && parentPath.root == InstructionRoot.MAIN) {
                    role.instructions.size
                } else {
                    NpcTreeOps.get(role, parentPath)?.instructions?.size ?: return false
                }
                if (selectedPath.lastIndex < siblingCount - 1) {
                    val newIndex = selectedPath.lastIndex + 1
                    editorState.executeCommand(MoveInstructionCommand(selectedPath, parentPath, newIndex, inst))
                    editorState.selectInstruction(InstructionPath(selectedPath.root, selectedPath.indices.dropLast(1) + newIndex))
                }
            }
            true
        }

        // New instruction (Ctrl+N)
        event.key == Key.N && event.isCtrlPressed -> {
            val parentPath = if (selectedPath != null) {
                selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
            } else {
                InstructionPath(InstructionRoot.MAIN, emptyList())
            }
            val insertIndex = if (selectedPath != null) selectedPath.lastIndex + 1 else role.instructions.size
            editorState.executeCommand(InsertInstructionCommand(parentPath, insertIndex, Instruction()))
            true
        }

        else -> false
    }
}
```

**Step 2: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionTreePanel.kt
git commit -m "feat(npc): InstructionTreePanel with keyboard shortcuts"
```

---

## Task 8: DescriptorField Composable

Renders the appropriate input widget for a given `AttributeDescriptor`.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/fields/DescriptorField.kt`

**Step 1: Implement DescriptorField**

```kotlin
package com.hyve.npc.ui.fields

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveThemeColors
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.descriptor.AttributeDescriptor
import com.hyve.npc.descriptor.AttributeValidator
import kotlinx.serialization.json.*
import org.jetbrains.jewel.ui.component.Checkbox
import org.jetbrains.jewel.ui.component.Dropdown
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField

/**
 * Renders an input widget based on an AttributeDescriptor's type and validator.
 * Handles string, int, number, boolean, enum, and fallback JSON editing.
 */
@Composable
fun DescriptorField(
    descriptor: AttributeDescriptor,
    value: JsonElement?,
    onValueChanged: (JsonElement) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Label
        Text(
            text = descriptor.name,
            style = HyveTypography.caption,
            modifier = Modifier.width(100.dp)
        )

        Spacer(Modifier.width(HyveSpacing.xs))

        // Value input
        when {
            descriptor.validator is AttributeValidator.EnumValues -> {
                EnumField(
                    values = (descriptor.validator as AttributeValidator.EnumValues).values,
                    selected = value?.jsonPrimitive?.contentOrNull,
                    onSelected = { onValueChanged(JsonPrimitive(it)) }
                )
            }
            descriptor.type.equals("boolean", ignoreCase = true) -> {
                BooleanField(
                    checked = value?.jsonPrimitive?.booleanOrNull ?: false,
                    onChanged = { onValueChanged(JsonPrimitive(it)) }
                )
            }
            descriptor.type.equals("int", ignoreCase = true) ||
            descriptor.type.equals("number", ignoreCase = true) ||
            descriptor.type.equals("double", ignoreCase = true) ||
            descriptor.type.equals("float", ignoreCase = true) -> {
                NumberField(
                    value = value?.jsonPrimitive?.contentOrNull ?: "",
                    onChanged = { text ->
                        text.toDoubleOrNull()?.let { onValueChanged(JsonPrimitive(it)) }
                    }
                )
            }
            else -> {
                StringField(
                    value = value?.jsonPrimitive?.contentOrNull ?: "",
                    onChanged = { onValueChanged(JsonPrimitive(it)) }
                )
            }
        }
    }
}

@Composable
private fun StringField(value: String, onChanged: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    TextField(
        value = text,
        onValueChange = { text = it; onChanged(it) },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun NumberField(value: String, onChanged: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    TextField(
        value = text,
        onValueChange = { newText ->
            // Allow partial numeric input (e.g., "-", "1.")
            if (newText.isEmpty() || newText == "-" || newText == "." || newText.toDoubleOrNull() != null) {
                text = newText
                onChanged(newText)
            }
        },
        modifier = Modifier.width(80.dp)
    )
}

@Composable
private fun BooleanField(checked: Boolean, onChanged: (Boolean) -> Unit) {
    Checkbox(
        checked = checked,
        onCheckedChange = { onChanged(it) }
    )
}

@Composable
private fun EnumField(values: List<String>, selected: String?, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Dropdown(
        menuContent = {
            for (v in values) {
                selectableItem(
                    selected = v == selected,
                    onClick = { onSelected(v); expanded = false }
                ) {
                    Text(v)
                }
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(selected ?: "(none)")
    }
}
```

**Step 2: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/fields/DescriptorField.kt
git commit -m "feat(npc): DescriptorField renders input widgets from AttributeDescriptor"
```

---

## Task 9: ComputeField with Autocomplete

Text input for `ComputeValue<T>` fields with literal/compute toggle, validation, and autocomplete popup.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/fields/ComputeField.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/fields/AutocompletePopup.kt`

**Step 1: Implement AutocompletePopup**

```kotlin
package com.hyve.npc.ui.fields

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.hyve.common.compose.*
import com.hyve.npc.compute.CompletionItem
import com.hyve.npc.compute.CompletionKind
import org.jetbrains.jewel.ui.component.Text

/**
 * Floating autocomplete suggestion list for compute expressions.
 * Shows functions, variables, and constants with kind icons.
 */
@Composable
fun AutocompletePopup(
    items: List<CompletionItem>,
    selectedIndex: Int,
    onSelect: (CompletionItem) -> Unit,
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) return

    val colors = HyveThemeColors.colors

    Popup(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(280.dp)
                .shadow(4.dp, HyveShapes.dialog)
                .clip(HyveShapes.dialog)
                .border(1.dp, colors.slate, HyveShapes.dialog)
                .background(colors.deepNight)
        ) {
            LazyColumn(
                modifier = Modifier.heightIn(max = 200.dp)
            ) {
                itemsIndexed(items) { index, item ->
                    val isSelected = index == selectedIndex
                    val bgColor = if (isSelected) colors.npcSensor.copy(alpha = 0.15f) else colors.deepNight

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bgColor)
                            .clickable { onSelect(item) }
                            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Kind icon
                        val kindLabel = when (item.kind) {
                            CompletionKind.FUNCTION -> "fn"
                            CompletionKind.VARIABLE -> "var"
                            CompletionKind.CONSTANT -> "const"
                        }
                        val kindColor = when (item.kind) {
                            CompletionKind.FUNCTION -> colors.npcSensor
                            CompletionKind.VARIABLE -> colors.npcAction
                            CompletionKind.CONSTANT -> colors.accent
                        }
                        Text(
                            text = kindLabel,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = kindColor,
                            modifier = Modifier.width(32.dp)
                        )

                        // Label
                        Text(
                            text = item.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            fontFamily = FontFamily.Monospace
                        )

                        Spacer(Modifier.weight(1f))

                        // Detail
                        if (item.detail != null) {
                            Text(
                                text = item.detail,
                                fontSize = 10.sp,
                                color = colors.textDisabled
                            )
                        }
                    }
                }
            }
        }
    }
}
```

**Step 2: Implement ComputeField**

```kotlin
package com.hyve.npc.ui.fields

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.*
import com.hyve.npc.compute.ComputeAutocomplete
import com.hyve.npc.compute.ComputeValidator
import com.hyve.npc.compute.CompletionItem
import com.hyve.npc.model.ComputeValue
import org.jetbrains.jewel.ui.component.Checkbox
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField

/**
 * Input field for ComputeValue<T> properties.
 *
 * Supports:
 * - Literal mode: typed input (string, number, boolean)
 * - Compute mode: monospace expression input with validation and autocomplete
 * - Toggle button to switch modes
 */
@Composable
fun <T> ComputeField(
    value: ComputeValue<T>,
    onChanged: (ComputeValue<T>) -> Unit,
    availableParameters: Set<String>,
    modifier: Modifier = Modifier,
    literalToString: (T) -> String = { it.toString() },
    stringToLiteral: ((String) -> T?)? = null
) {
    val colors = HyveThemeColors.colors
    val isCompute = value is ComputeValue.Compute

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isCompute) {
            ComputeExpressionInput(
                expression = (value as ComputeValue.Compute).expression,
                onChanged = { @Suppress("UNCHECKED_CAST") onChanged(ComputeValue.Compute<T>(it) as ComputeValue<T>) },
                availableParameters = availableParameters,
                modifier = Modifier.weight(1f)
            )
        } else {
            val literal = value as ComputeValue.Literal
            LiteralInput(
                value = literalToString(literal.value),
                onChanged = { text ->
                    if (stringToLiteral != null) {
                        stringToLiteral(text)?.let {
                            @Suppress("UNCHECKED_CAST")
                            onChanged(ComputeValue.Literal(it) as ComputeValue<T>)
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.width(HyveSpacing.xs))

        // Compute toggle
        Text(
            text = "\u26A1",
            fontSize = 12.sp,
            color = if (isCompute) colors.accent else colors.textDisabled,
            modifier = Modifier
                .clip(HyveShapes.small)
                .clickable {
                    if (isCompute) {
                        @Suppress("UNCHECKED_CAST")
                        stringToLiteral?.invoke("")?.let { onChanged(ComputeValue.Literal(it) as ComputeValue<T>) }
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        onChanged(ComputeValue.Compute<T>("") as ComputeValue<T>)
                    }
                }
                .padding(HyveSpacing.xs)
        )
    }
}

@Composable
private fun ComputeExpressionInput(
    expression: String,
    onChanged: (String) -> Unit,
    availableParameters: Set<String>,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var text by remember(expression) { mutableStateOf(expression) }
    var showAutocomplete by remember { mutableStateOf(false) }
    var autocompleteItems by remember { mutableStateOf<List<CompletionItem>>(emptyList()) }
    var selectedAutocompleteIndex by remember { mutableStateOf(0) }
    var isFocused by remember { mutableStateOf(false) }

    // Validation
    val validationResult = remember(text, availableParameters) {
        if (text.isBlank()) null
        else ComputeValidator.validate(text, availableParameters)
    }
    val isValid = validationResult?.valid ?: true
    val borderColor = when {
        !isValid -> colors.error
        isFocused -> colors.npcSensor
        else -> colors.slate
    }

    Column(modifier = modifier) {
        Box {
            TextField(
                value = text,
                onValueChange = { newText ->
                    text = newText
                    onChanged(newText)
                    // Update autocomplete
                    val items = ComputeAutocomplete.complete(newText, newText.length, availableParameters)
                    autocompleteItems = items
                    showAutocomplete = items.isNotEmpty() && isFocused
                    selectedAutocompleteIndex = 0
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, borderColor, HyveShapes.input)
                    .onFocusChanged { focusState ->
                        isFocused = focusState.isFocused
                        if (!focusState.isFocused) showAutocomplete = false
                    }
                    .onKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                        when {
                            // Ctrl+Space trigger
                            event.key == Key.Spacebar && event.isCtrlPressed -> {
                                val items = ComputeAutocomplete.complete(text, text.length, availableParameters)
                                autocompleteItems = items
                                showAutocomplete = items.isNotEmpty()
                                selectedAutocompleteIndex = 0
                                true
                            }
                            showAutocomplete && event.key == Key.DirectionDown -> {
                                selectedAutocompleteIndex = (selectedAutocompleteIndex + 1).coerceAtMost(autocompleteItems.lastIndex)
                                true
                            }
                            showAutocomplete && event.key == Key.DirectionUp -> {
                                selectedAutocompleteIndex = (selectedAutocompleteIndex - 1).coerceAtLeast(0)
                                true
                            }
                            showAutocomplete && (event.key == Key.Enter || event.key == Key.Tab) -> {
                                acceptCompletion(autocompleteItems, selectedAutocompleteIndex, text) { newText ->
                                    text = newText
                                    onChanged(newText)
                                }
                                showAutocomplete = false
                                true
                            }
                            showAutocomplete && event.key == Key.Escape -> {
                                showAutocomplete = false
                                true
                            }
                            else -> false
                        }
                    }
            )

            if (showAutocomplete) {
                AutocompletePopup(
                    items = autocompleteItems,
                    selectedIndex = selectedAutocompleteIndex,
                    onSelect = { item ->
                        acceptCompletionItem(item, text) { newText ->
                            text = newText
                            onChanged(newText)
                        }
                        showAutocomplete = false
                    },
                    onDismiss = { showAutocomplete = false }
                )
            }
        }

        // Error tooltip
        if (!isValid && validationResult != null) {
            Text(
                text = validationResult.errors.firstOrNull() ?: "Invalid expression",
                fontSize = 10.sp,
                color = colors.error,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun LiteralInput(
    value: String,
    onChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by remember(value) { mutableStateOf(value) }
    TextField(
        value = text,
        onValueChange = { text = it; onChanged(it) },
        modifier = modifier.fillMaxWidth()
    )
}

private fun acceptCompletion(
    items: List<CompletionItem>,
    index: Int,
    currentText: String,
    onResult: (String) -> Unit
) {
    val item = items.getOrNull(index) ?: return
    acceptCompletionItem(item, currentText, onResult)
}

private fun acceptCompletionItem(
    item: CompletionItem,
    currentText: String,
    onResult: (String) -> Unit
) {
    val prefix = ComputeAutocomplete.extractPrefix(currentText, currentText.length)
    val insertText = item.insertText ?: item.label
    val newText = currentText.dropLast(prefix.length) + insertText
    onResult(newText)
}
```

**Step 2: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/fields/ComputeField.kt \
       plugins/hyve-npc/src/com/hyve/npc/ui/fields/AutocompletePopup.kt
git commit -m "feat(npc): ComputeField with validation and autocomplete popup"
```

---

## Task 10: SensorEditor

Property panel group for editing the selected instruction's sensor.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/property/SensorEditor.kt`

**Step 1: Implement SensorEditor**

```kotlin
package com.hyve.npc.ui.property

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveThemeColors
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.descriptor.DescriptorCategory
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Sensor
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.DescriptorField
import kotlinx.serialization.json.JsonElement
import org.jetbrains.jewel.ui.component.Dropdown
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField

/**
 * Property panel editor for a sensor.
 * Shows type dropdown (from TypeRegistry) and descriptor-driven attribute fields.
 */
@Composable
fun SensorEditor(
    sensor: Sensor?,
    typeRegistry: TypeRegistry,
    onSensorChanged: (Sensor?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val sensorTypes = remember(typeRegistry) {
        listOf("(none)", "State", "And", "Or", "Not", "Reference") +
            typeRegistry.getActiveByCategory(DescriptorCategory.SENSOR).map { it.name }
    }

    CollapsibleGroup("Sensor", modifier = modifier) {
        // Type dropdown
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Type", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
            Spacer(Modifier.width(HyveSpacing.xs))

            val currentType = sensor?.type ?: "(none)"
            Dropdown(
                menuContent = {
                    for (t in sensorTypes) {
                        selectableItem(
                            selected = t == currentType,
                            onClick = {
                                val newSensor = when (t) {
                                    "(none)" -> null
                                    "State" -> Sensor.State(state = "")
                                    "And" -> Sensor.And(sensors = emptyList())
                                    "Or" -> Sensor.Or(sensors = emptyList())
                                    "Not" -> Sensor.Not(sensor = Sensor.State(state = ""))
                                    "Reference" -> Sensor.Reference(reference = "")
                                    else -> Sensor.Generic(type = t)
                                }
                                onSensorChanged(newSensor)
                            }
                        ) { Text(t) }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(currentType)
            }
        }

        // Type-specific fields
        when (sensor) {
            is Sensor.State -> {
                StateField(sensor.state) { newState ->
                    onSensorChanged(sensor.copy(state = newState))
                }
                GenericProperties(sensor.type, sensor.properties, typeRegistry) { newProps ->
                    onSensorChanged(sensor.copy(properties = newProps))
                }
            }
            is Sensor.Reference -> {
                ReferenceField(sensor.reference) { newRef ->
                    onSensorChanged(sensor.copy(reference = newRef))
                }
            }
            is Sensor.Generic -> {
                GenericProperties(sensor.type, sensor.properties, typeRegistry) { newProps ->
                    onSensorChanged(sensor.copy(properties = newProps))
                }
            }
            is Sensor.And, is Sensor.Or, is Sensor.Not -> {
                // Compound sensor editing — show count and placeholder
                Text(
                    text = "Compound sensor editing (${sensor.type})",
                    style = HyveTypography.caption
                )
            }
            null -> {}
        }
    }
}

@Composable
private fun StateField(state: String, onChanged: (String) -> Unit) {
    var text by remember(state) { mutableStateOf(state) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("State", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
        Spacer(Modifier.width(HyveSpacing.xs))
        TextField(
            value = text,
            onValueChange = { text = it; onChanged(it) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ReferenceField(reference: String, onChanged: (String) -> Unit) {
    var text by remember(reference) { mutableStateOf(reference) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Reference", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
        Spacer(Modifier.width(HyveSpacing.xs))
        TextField(
            value = text,
            onValueChange = { text = it; onChanged(it) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Render descriptor-driven fields for a generic sensor/action/motion type. */
@Composable
fun GenericProperties(
    typeName: String,
    properties: Map<String, JsonElement>,
    typeRegistry: TypeRegistry,
    onPropertiesChanged: (Map<String, JsonElement>) -> Unit
) {
    val descriptor = typeRegistry.getByName(typeName) ?: return

    for (attr in descriptor.attributes) {
        DescriptorField(
            descriptor = attr,
            value = properties[attr.name],
            onValueChanged = { newValue ->
                onPropertiesChanged(properties + (attr.name to newValue))
            }
        )
    }
}
```

**Step 2: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/property/SensorEditor.kt
git commit -m "feat(npc): SensorEditor with type dropdown and descriptor-driven fields"
```

---

## Task 11: ActionListEditor & MotionEditor

Property panel editors for actions and motions.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/property/ActionListEditor.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/property/MotionEditor.kt`

**Step 1: Implement ActionListEditor**

```kotlin
package com.hyve.npc.ui.property

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveThemeColors
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.descriptor.DescriptorCategory
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Action
import com.hyve.npc.ui.components.CollapsibleGroup
import kotlinx.serialization.json.JsonElement
import org.jetbrains.jewel.ui.component.Dropdown
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField

/**
 * Ordered list of actions with add/remove. Each action shows type + key field.
 */
@Composable
fun ActionListEditor(
    actions: List<Action>,
    typeRegistry: TypeRegistry,
    onActionsChanged: (List<Action>) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors

    CollapsibleGroup("Actions", modifier = modifier) {
        for ((index, action) in actions.withIndex()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "[$index]",
                    style = HyveTypography.badge,
                    modifier = Modifier.width(24.dp)
                )

                Text(
                    text = action.type,
                    style = HyveTypography.itemTitle,
                    modifier = Modifier.weight(1f)
                )

                // State value for State/ParentState actions
                when (action) {
                    is Action.State -> {
                        var state by remember(action.state) { mutableStateOf(action.state) }
                        TextField(
                            value = state,
                            onValueChange = { newState ->
                                state = newState
                                val newActions = actions.toMutableList()
                                newActions[index] = action.copy(state = newState)
                                onActionsChanged(newActions)
                            },
                            modifier = Modifier.width(120.dp)
                        )
                    }
                    is Action.ParentState -> {
                        var state by remember(action.state) { mutableStateOf(action.state) }
                        TextField(
                            value = state,
                            onValueChange = { newState ->
                                state = newState
                                val newActions = actions.toMutableList()
                                newActions[index] = action.copy(state = newState)
                                onActionsChanged(newActions)
                            },
                            modifier = Modifier.width(120.dp)
                        )
                    }
                    is Action.Generic -> {
                        GenericProperties(action.type, action.properties, typeRegistry) { newProps ->
                            val newActions = actions.toMutableList()
                            newActions[index] = action.copy(properties = newProps)
                            onActionsChanged(newActions)
                        }
                    }
                }

                Spacer(Modifier.width(HyveSpacing.xs))

                // Remove button
                Text(
                    text = "\u00D7",
                    color = colors.error,
                    modifier = Modifier.clickable {
                        onActionsChanged(actions.toMutableList().apply { removeAt(index) })
                    }
                )
            }
        }

        // Add action button
        AddActionButton(typeRegistry) { newAction ->
            onActionsChanged(actions + newAction)
        }
    }
}

@Composable
private fun AddActionButton(typeRegistry: TypeRegistry, onAdd: (Action) -> Unit) {
    val colors = HyveThemeColors.colors
    val actionTypes = remember(typeRegistry) {
        listOf("State", "ParentState") +
            typeRegistry.getActiveByCategory(DescriptorCategory.ACTION).map { it.name }
    }

    Dropdown(
        menuContent = {
            for (t in actionTypes) {
                selectableItem(selected = false, onClick = {
                    val action = when (t) {
                        "State" -> Action.State(state = "")
                        "ParentState" -> Action.ParentState(state = "")
                        else -> Action.Generic(type = t)
                    }
                    onAdd(action)
                }) { Text(t) }
            }
        }
    ) {
        Text("+ Add Action", color = colors.npcSensor)
    }
}
```

**Step 2: Implement MotionEditor**

```kotlin
package com.hyve.npc.ui.property

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.descriptor.DescriptorCategory
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.BodyMotion
import com.hyve.npc.model.HeadMotion
import com.hyve.npc.ui.components.CollapsibleGroup
import org.jetbrains.jewel.ui.component.Dropdown
import org.jetbrains.jewel.ui.component.Text

/** Property editor for body motion. */
@Composable
fun BodyMotionEditor(
    motion: BodyMotion?,
    typeRegistry: TypeRegistry,
    onChanged: (BodyMotion?) -> Unit,
    modifier: Modifier = Modifier
) {
    val motionTypes = remember(typeRegistry) {
        listOf("(none)", "Nothing") +
            typeRegistry.getActiveByCategory(DescriptorCategory.BODY_MOTION).map { it.name }
    }

    CollapsibleGroup("Body Motion", modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Type", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
            Spacer(Modifier.width(HyveSpacing.xs))

            val currentType = motion?.type ?: "(none)"
            Dropdown(
                menuContent = {
                    for (t in motionTypes) {
                        selectableItem(selected = t == currentType, onClick = {
                            val newMotion = when (t) {
                                "(none)" -> null
                                "Nothing" -> BodyMotion.Nothing
                                else -> BodyMotion.Generic(type = t)
                            }
                            onChanged(newMotion)
                        }) { Text(t) }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(currentType) }
        }

        if (motion is BodyMotion.Generic) {
            GenericProperties(motion.type, motion.properties, typeRegistry) { newProps ->
                onChanged(motion.copy(properties = newProps))
            }
        }
    }
}

/** Property editor for head motion. */
@Composable
fun HeadMotionEditor(
    motion: HeadMotion?,
    typeRegistry: TypeRegistry,
    onChanged: (HeadMotion?) -> Unit,
    modifier: Modifier = Modifier
) {
    val motionTypes = remember(typeRegistry) {
        listOf("(none)", "Nothing") +
            typeRegistry.getActiveByCategory(DescriptorCategory.HEAD_MOTION).map { it.name }
    }

    CollapsibleGroup("Head Motion", modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Type", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
            Spacer(Modifier.width(HyveSpacing.xs))

            val currentType = motion?.type ?: "(none)"
            Dropdown(
                menuContent = {
                    for (t in motionTypes) {
                        selectableItem(selected = t == currentType, onClick = {
                            val newMotion = when (t) {
                                "(none)" -> null
                                "Nothing" -> HeadMotion.Nothing
                                else -> HeadMotion.Generic(type = t)
                            }
                            onChanged(newMotion)
                        }) { Text(t) }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(currentType) }
        }

        if (motion is HeadMotion.Generic) {
            GenericProperties(motion.type, motion.properties, typeRegistry) { newProps ->
                onChanged(motion.copy(properties = newProps))
            }
        }
    }
}
```

**Step 3: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/property/ActionListEditor.kt \
       plugins/hyve-npc/src/com/hyve/npc/ui/property/MotionEditor.kt
git commit -m "feat(npc): ActionListEditor and MotionEditor property panel groups"
```

---

## Task 12: PropertyPanel

The right panel assembling all property editors for the selected instruction.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/property/PropertyPanel.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/property/InstructionPropertyGroup.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/property/InstructionFlagsGroup.kt`

**Step 1: Implement InstructionPropertyGroup**

```kotlin
package com.hyve.npc.ui.property

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.model.ComputeValue
import com.hyve.npc.model.Instruction
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.ComputeField
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField

/** Core instruction properties: name, tag, enabled, weight. */
@Composable
fun InstructionPropertyGroup(
    instruction: Instruction,
    availableParameters: Set<String>,
    onChanged: (Instruction) -> Unit,
    modifier: Modifier = Modifier
) {
    CollapsibleGroup("Instruction", modifier = modifier) {
        // Name
        PropertyRow("Name") {
            var name by remember(instruction.name) { mutableStateOf(instruction.name ?: "") }
            TextField(
                value = name,
                onValueChange = { name = it; onChanged(instruction.copy(name = it.ifBlank { null })) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Tag
        PropertyRow("Tag") {
            var tag by remember(instruction.tag) { mutableStateOf(instruction.tag ?: "") }
            TextField(
                value = tag,
                onValueChange = { tag = it; onChanged(instruction.copy(tag = it.ifBlank { null })) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Enabled (ComputeValue<Boolean>)
        PropertyRow("Enabled") {
            ComputeField(
                value = instruction.enabled,
                onChanged = { onChanged(instruction.copy(enabled = it)) },
                availableParameters = availableParameters,
                literalToString = { it.toString() },
                stringToLiteral = { it.toBooleanStrictOrNull() }
            )
        }

        // Weight
        PropertyRow("Weight") {
            var weight by remember(instruction.weight) { mutableStateOf(instruction.weight?.toString() ?: "") }
            TextField(
                value = weight,
                onValueChange = { text ->
                    weight = text
                    onChanged(instruction.copy(weight = text.toDoubleOrNull()))
                },
                modifier = Modifier.width(80.dp)
            )
        }
    }
}

@Composable
fun PropertyRow(
    label: String,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = HyveTypography.caption, modifier = Modifier.width(100.dp))
        Spacer(Modifier.width(HyveSpacing.xs))
        content()
    }
}
```

**Step 2: Implement InstructionFlagsGroup**

```kotlin
package com.hyve.npc.ui.property

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hyve.npc.model.Instruction
import com.hyve.npc.ui.components.CollapsibleGroup
import org.jetbrains.jewel.ui.component.Checkbox

/** Boolean flag toggles for the instruction. */
@Composable
fun InstructionFlagsGroup(
    instruction: Instruction,
    onChanged: (Instruction) -> Unit,
    modifier: Modifier = Modifier
) {
    CollapsibleGroup("Flags", modifier = modifier) {
        FlagRow("Continue Eval", instruction.continueEval) {
            onChanged(instruction.copy(continueEval = it))
        }
        FlagRow("Tree Mode", instruction.treeMode) {
            onChanged(instruction.copy(treeMode = it))
        }
        FlagRow("Invert Result", instruction.invertTreeModeResult) {
            onChanged(instruction.copy(invertTreeModeResult = it))
        }
        FlagRow("Actions Blocking", instruction.actionsBlocking) {
            onChanged(instruction.copy(actionsBlocking = it))
        }
        FlagRow("Actions Atomic", instruction.actionsAtomic) {
            onChanged(instruction.copy(actionsAtomic = it))
        }
        FlagRow("Reset On State", instruction.resetOnStateChange) {
            onChanged(instruction.copy(resetOnStateChange = it))
        }
    }
}

@Composable
private fun FlagRow(label: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    PropertyRow(label) {
        Checkbox(checked = checked, onCheckedChange = { onChanged(it) })
    }
}
```

**Step 3: Implement PropertyPanel**

```kotlin
package com.hyve.npc.ui.property

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import org.jetbrains.jewel.ui.component.Text

/**
 * Right panel showing editable properties for the selected instruction.
 * Assembles InstructionPropertyGroup, Flags, SensorEditor, ActionListEditor, and MotionEditors.
 */
@Composable
fun PropertyPanel(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val selectedPath by editorState.selectedPath

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.deepNight)
    ) {
        // Header
        Text(
            text = "Properties",
            style = HyveTypography.sectionHeader,
            modifier = Modifier.padding(HyveSpacing.sm)
        )

        val path = selectedPath
        val instruction = if (path != null) NpcTreeOps.get(role, path) else null

        if (instruction == null) {
            EmptyState("Select an instruction to view properties")
            return@Column
        }

        val availableParameters = remember(role) { role.parameters.keys }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = HyveSpacing.xs)
        ) {
            // Instruction properties
            InstructionPropertyGroup(
                instruction = instruction,
                availableParameters = availableParameters,
                onChanged = { newInst -> commitChange(editorState, path!!, instruction, newInst) }
            )

            // Flags
            InstructionFlagsGroup(
                instruction = instruction,
                onChanged = { newInst -> commitChange(editorState, path!!, instruction, newInst) }
            )

            // Sensor
            SensorEditor(
                sensor = instruction.sensor,
                typeRegistry = typeRegistry,
                onSensorChanged = { newSensor ->
                    commitChange(editorState, path!!, instruction, instruction.copy(sensor = newSensor))
                }
            )

            // Actions
            ActionListEditor(
                actions = instruction.actions,
                typeRegistry = typeRegistry,
                onActionsChanged = { newActions ->
                    commitChange(editorState, path!!, instruction, instruction.copy(actions = newActions))
                }
            )

            // Body Motion
            BodyMotionEditor(
                motion = instruction.bodyMotion,
                typeRegistry = typeRegistry,
                onChanged = { newMotion ->
                    commitChange(editorState, path!!, instruction, instruction.copy(bodyMotion = newMotion))
                }
            )

            // Head Motion
            HeadMotionEditor(
                motion = instruction.headMotion,
                typeRegistry = typeRegistry,
                onChanged = { newMotion ->
                    commitChange(editorState, path!!, instruction, instruction.copy(headMotion = newMotion))
                }
            )
        }
    }
}

private fun commitChange(
    editorState: NpcEditorState,
    path: InstructionPath,
    old: Instruction,
    new: Instruction
) {
    if (old == new) return
    editorState.executeCommand(
        ReplaceInstructionCommand(path, old, new, "Edit instruction")
    )
}
```

**Step 4: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/property/PropertyPanel.kt \
       plugins/hyve-npc/src/com/hyve/npc/ui/property/InstructionPropertyGroup.kt \
       plugins/hyve-npc/src/com/hyve/npc/ui/property/InstructionFlagsGroup.kt
git commit -m "feat(npc): PropertyPanel with instruction, flags, sensor, action, and motion editors"
```

---

## Task 13: DragOverlay & Drag-Drop Integration

Floating drag preview and drop indicator composables, plus drag integration into InstructionSlot.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/tree/DragOverlay.kt`
- Modify: `plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionSlot.kt` — add drag source modifier
- Modify: `plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionTreePanel.kt` — add drop targets and overlay

**Step 1: Implement DragOverlay**

```kotlin
package com.hyve.npc.ui.tree

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.model.Instruction
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.ui.components.CategoryIndicator
import org.jetbrains.jewel.ui.component.Text

sealed class DropTarget {
    data class Between(val parentPath: InstructionPath?, val index: Int) : DropTarget()
    data class Into(val targetPath: InstructionPath) : DropTarget()
}

/** Floating compact preview shown during drag. */
@Composable
fun DragPreview(
    instruction: Instruction,
    offset: Offset,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val category = InstructionSummary.category(instruction)
    val title = InstructionSummary.title(instruction)
    val outcome = InstructionSummary.outcomeState(instruction)

    Box(
        modifier = modifier.offset { IntOffset(offset.x.toInt(), offset.y.toInt()) }
    ) {
        Row(
            modifier = Modifier
                .width(200.dp)
                .shadow(4.dp, HyveShapes.card)
                .clip(HyveShapes.card)
                .border(1.dp, colors.npcSensor, HyveShapes.card)
                .background(colors.midnight)
                .padding(HyveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIndicator(category, Modifier.height(24.dp))
            Spacer(Modifier.width(HyveSpacing.xs))
            Text(
                text = title,
                style = HyveTypography.itemTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (outcome != null) {
                Text(
                    text = "\u2192 $outcome",
                    style = HyveTypography.caption.copy(color = colors.npcOutcome)
                )
            }
        }
    }
}

/** Thin blue bar between instruction slots indicating drop position. */
@Composable
fun DropIndicator(modifier: Modifier = Modifier) {
    val colors = HyveThemeColors.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(colors.npcSensor)
    )
}
```

**Step 2: Add drag source modifier to InstructionSlot**

Add `onDragStart: (Offset) -> Unit` and `onDrag: (Offset) -> Unit` and `onDragEnd: () -> Unit` parameters to `InstructionSlot`. Wrap the root Row with:

```kotlin
.pointerInput(node.path) {
    detectDragGesturesAfterLongPress(
        onDragStart = { offset -> onDragStart(offset) },
        onDrag = { change, _ -> onDrag(change.position) },
        onDragEnd = { onDragEnd() },
        onDragCancel = { onDragEnd() }
    )
}
```

**Step 3: Wire drop targets into InstructionTreePanel**

Add drag state tracking in `InstructionTreePanel` and render `DropIndicator` between items and `DragPreview` overlay.

**Step 4: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/tree/DragOverlay.kt \
       plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionSlot.kt \
       plugins/hyve-npc/src/com/hyve/npc/ui/tree/InstructionTreePanel.kt
git commit -m "feat(npc): drag-drop with preview overlay and drop indicators"
```

---

## Task 14: NpcEditorContent & Wire Into NpcVisualEditor

Top-level composable that assembles everything, and replace the placeholder in NpcVisualEditor.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/NpcEditorContent.kt`
- Modify: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcVisualEditor.kt`

**Step 1: Implement NpcEditorContent**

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
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.NpcEditorState
import com.hyve.npc.ui.components.BreadcrumbBar
import com.hyve.npc.ui.property.PropertyPanel
import com.hyve.npc.ui.tree.InstructionTreePanel
import com.hyve.npc.ui.tree.InstructionTreeState
import org.jetbrains.jewel.ui.component.Text

/**
 * Top-level editor content composable.
 * Horizontal split: breadcrumbs + instruction tree (left) | property panel (right).
 */
@Composable
fun NpcEditorContent(
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val isLoading by editorState.isLoading
    val error by editorState.error
    val role by editorState.role
    val selectedPath by editorState.selectedPath

    val treeState = remember { InstructionTreeState() }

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
            Column(modifier.fillMaxSize().background(colors.deepNight)) {
                // Breadcrumb bar
                BreadcrumbBar(
                    role = role!!,
                    selectedPath = selectedPath,
                    onNavigate = { path ->
                        editorState.selectInstruction(path)
                        if (path != null) treeState.expandTo(path)
                    }
                )

                // Main split
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left: instruction tree
                    InstructionTreePanel(
                        role = role!!,
                        editorState = editorState,
                        treeState = treeState,
                        modifier = Modifier.weight(0.65f)
                    )

                    // Divider
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(colors.slate)
                    )

                    // Right: property panel
                    PropertyPanel(
                        role = role!!,
                        editorState = editorState,
                        typeRegistry = typeRegistry,
                        modifier = Modifier.weight(0.35f)
                    )
                }
            }
        }
    }
}
```

**Step 2: Replace placeholder in NpcVisualEditor**

In `NpcVisualEditor.kt`, replace the `EditorContent()` method body:

```kotlin
@Composable
override fun EditorContent() {
    NpcEditorContent(
        editorState = editorState,
        typeRegistry = typeRegistry
    )
}
```

Add a `typeRegistry` field. The TypeRegistry should be loaded from the project's `npc_descriptors.json` (or use `TypeRegistry.empty()` as fallback):

```kotlin
private val typeRegistry: TypeRegistry = try {
    val descriptorJson = javaClass.classLoader.getResource("npc_descriptors.json")?.readText()
    if (descriptorJson != null) TypeRegistry.fromJson(descriptorJson) else TypeRegistry.empty()
} catch (e: Exception) {
    LOG.warn("Failed to load npc_descriptors.json", e)
    TypeRegistry.empty()
}
```

**Step 3: Verify build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/NpcEditorContent.kt \
       plugins/hyve-npc/src/com/hyve/npc/editor/NpcVisualEditor.kt
git commit -m "feat(npc): NpcEditorContent wires tree + property panel into visual editor"
```

---

## Task 15: Integration Test & Manual Verification

Verify the full editor works end-to-end.

**Files:**
- Modify: `plugins/hyve-npc/testSrc/com/hyve/npc/ui/tree/InstructionTreeStateTest.kt` — add edge cases

**Step 1: Add integration edge case tests**

```kotlin
@Test
fun `flatten deep nesting with mixed expansion`() {
    val deep = NpcRole(
        type = RoleType.ABSTRACT,
        instructions = listOf(
            Instruction(name = "L0", instructions = listOf(
                Instruction(name = "L1", instructions = listOf(
                    Instruction(name = "L2")
                ))
            ))
        )
    )
    val state = InstructionTreeState()
    // Expand L0 only
    state.toggleExpanded(InstructionPath(InstructionRoot.MAIN, listOf(0)))

    val nodes = state.flatten(deep)
    assertEquals(2, nodes.size) // L0 (expanded) + L1 (collapsed)
    assertEquals(0, nodes[0].depth)
    assertEquals(1, nodes[1].depth)
    assertTrue(nodes[1].hasChildren)
    assertFalse(nodes[1].isExpanded)

    // Now expand L1
    state.toggleExpanded(InstructionPath(InstructionRoot.MAIN, listOf(0, 0)))
    val nodes2 = state.flatten(deep)
    assertEquals(3, nodes2.size) // L0 + L1 + L2
    assertEquals(2, nodes2[2].depth)
    assertFalse(nodes2[2].hasChildren)
}

@Test
fun `flatten empty role produces empty list`() {
    val emptyRole = NpcRole(type = RoleType.ABSTRACT)
    val state = InstructionTreeState()
    assertTrue(state.flatten(emptyRole).isEmpty())
}
```

**Step 2: Run all tests**

Run: `./gradlew test`
Expected: ALL PASS

**Step 3: Run IDE for manual testing**

Run: `./gradlew runIde`
Expected: Open an NPC JSON file → visual editor shows instruction tree with property panel.

**Step 4: Commit**

```bash
git add plugins/hyve-npc/testSrc/com/hyve/npc/ui/tree/InstructionTreeStateTest.kt
git commit -m "test(npc): integration edge case tests for tree flattening"
```

---

## Summary

| Task | What | New Files | Tests |
|------|------|-----------|-------|
| 1 | NPC theme colors | — | — |
| 2 | FlatNode + InstructionTreeState | 2 src, 1 test | 8 tests |
| 3 | InstructionSummary helpers | 1 src, 1 test | 18 tests |
| 4 | CategoryIndicator, FlagBadge, CollapsibleGroup | 3 src | — |
| 5 | InstructionSlot | 1 src | — |
| 6 | BreadcrumbBar | 1 src, 1 test | 5 tests |
| 7 | InstructionTreePanel + keyboard | 1 src | — |
| 8 | DescriptorField | 1 src | — |
| 9 | ComputeField + AutocompletePopup | 2 src | — |
| 10 | SensorEditor | 1 src | — |
| 11 | ActionListEditor + MotionEditor | 2 src | — |
| 12 | PropertyPanel + groups | 3 src | — |
| 13 | DragOverlay + drag integration | 1 src + 2 modify | — |
| 14 | NpcEditorContent + wire up | 1 src + 1 modify | — |
| 15 | Integration tests + verification | 1 modify | 2 tests |

Total: ~20 new files, ~33 tests, 15 commits.
