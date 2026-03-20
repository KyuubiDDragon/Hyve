# Unified Flow Layout Engine Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix LayoutEngine flow layout modes (Center/Middle/CenterMiddle/Right/Bottom) to match official Hytale documentation, add missing MiddleCenter and RightScrolling modes.

**Architecture:** Replace the split between "stack modes" (reversed for Right/Bottom) and "center modes" (independent positioning) with a unified 3-pass flow algorithm. A `FlowConfig` data model maps each layout mode to its flow direction and alignment. All flow modes use forward placement + alignment offset.

**Tech Stack:** Kotlin, JUnit 4, AssertJ

**Spec:** `docs/superpowers/specs/2026-03-20-unified-flow-layout-design.md`

---

### Task 1: Add FlowConfig data model and shiftBoundsRecursive helper

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt`

This task adds infrastructure without changing any behavior. The new types and helper are used by subsequent tasks.

- [ ] **Step 1: Add Alignment enum and FlowConfig data class**

Add after the `STACK_LAYOUT_MODES` set (around line 82):

```kotlin
/** Alignment for flow layout modes */
private enum class Alignment { START, CENTER, END }

/** Configuration for a flow layout mode */
private data class FlowConfig(
    val isVertical: Boolean,
    val primaryAlign: Alignment,
    val crossAlign: Alignment
)

/** Maps each flow layout mode to its configuration per Hytale docs */
private val FLOW_CONFIGS = mapOf(
    "Left" to FlowConfig(isVertical = false, primaryAlign = Alignment.START, crossAlign = Alignment.START),
    "Center" to FlowConfig(isVertical = false, primaryAlign = Alignment.CENTER, crossAlign = Alignment.START),
    "Right" to FlowConfig(isVertical = false, primaryAlign = Alignment.END, crossAlign = Alignment.START),
    "Top" to FlowConfig(isVertical = true, primaryAlign = Alignment.START, crossAlign = Alignment.START),
    "Middle" to FlowConfig(isVertical = true, primaryAlign = Alignment.CENTER, crossAlign = Alignment.START),
    "Bottom" to FlowConfig(isVertical = true, primaryAlign = Alignment.END, crossAlign = Alignment.START),
    "CenterMiddle" to FlowConfig(isVertical = false, primaryAlign = Alignment.CENTER, crossAlign = Alignment.CENTER),
    "MiddleCenter" to FlowConfig(isVertical = true, primaryAlign = Alignment.CENTER, crossAlign = Alignment.CENTER),
    "LeftScrolling" to FlowConfig(isVertical = false, primaryAlign = Alignment.START, crossAlign = Alignment.START),
    "RightScrolling" to FlowConfig(isVertical = false, primaryAlign = Alignment.END, crossAlign = Alignment.START),
    "TopScrolling" to FlowConfig(isVertical = true, primaryAlign = Alignment.START, crossAlign = Alignment.START),
    "BottomScrolling" to FlowConfig(isVertical = true, primaryAlign = Alignment.END, crossAlign = Alignment.START),
)
```

- [ ] **Step 2: Add shiftBoundsRecursive helper**

Add as a private method on `LayoutEngine` (after `layoutWrapChildren`):

```kotlin
/**
 * Recursively shift bounds for an element and all its descendants.
 * Walks the element tree to avoid modifying the results map during iteration.
 */
private fun shiftBoundsRecursive(
    element: UIElement,
    dx: Float,
    dy: Float,
    results: MutableMap<UIElement, ElementBounds>
) {
    results[element]?.let { bounds ->
        results[element] = bounds.copy(bounds = bounds.bounds.offset(dx, dy))
    }
    element.children.forEach { child ->
        shiftBoundsRecursive(child, dx, dy, results)
    }
}
```

- [ ] **Step 3: Add FLOW_LAYOUT_MODES and update MANAGED_LAYOUT_MODES**

Add `FLOW_LAYOUT_MODES` alongside the existing `STACK_LAYOUT_MODES` (keep `STACK_LAYOUT_MODES` until Task 4 to avoid breaking references). Update `MANAGED_LAYOUT_MODES` to include the new modes:

```kotlin
/** All layout modes that position children automatically */
private val MANAGED_LAYOUT_MODES = setOf(
    "Top", "Left", "Right", "Bottom", "Middle", "Center",
    "TopScrolling", "BottomScrolling", "LeftScrolling", "RightScrolling",
    "Full", "CenterMiddle", "MiddleCenter", "LeftCenterWrap"
)

// Keep STACK_LAYOUT_MODES temporarily — still referenced by calculateElementBounds
// and CanvasState until Task 4 replaces them.

/** Flow-based layout modes (children flow in a direction with alignment) */
private val FLOW_LAYOUT_MODES = FLOW_CONFIGS.keys
```

- [ ] **Step 4: Build and verify no compilation errors**

Run: `./gradlew :plugins:hyve-ui:compileKotlin`
Expected: BUILD SUCCESSFUL (no behavior changed)

- [ ] **Step 5: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt
git commit -m "refactor: add FlowConfig data model and shiftBoundsRecursive helper"
```

---

### Task 2: Update existing tests for correct Right/Bottom/BottomScrolling behavior

**Files:**
- Modify: `plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt`

Per Hytale docs, Right/Bottom/BottomScrolling flow forward (L-to-R / T-to-B) with end-alignment. Update existing tests to assert correct behavior. Tests will FAIL until Task 4 implements the fix.

- [ ] **Step 1: Update Right layout test**

Replace the test at line ~183:

```kotlin
@Test
fun `Right layout positions children left to right, right-aligned`() {
    val c1 = child(width = 80f)
    val c2 = child(width = 120f)
    val parent = group(layoutMode = "Right", children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Total width = 200, right offset = 400 - 200 = 200
    // c1 is first (leftmost): x = 200
    assertThat(layout[c1]!!.x).isCloseTo(200f, delta)
    assertThat(layout[c1]!!.width).isCloseTo(80f, delta)
    // c2 is second: x = 200 + 80 = 280
    assertThat(layout[c2]!!.x).isCloseTo(280f, delta)
    assertThat(layout[c2]!!.width).isCloseTo(120f, delta)
}
```

- [ ] **Step 2: Update Bottom layout test**

Replace the test at line ~200:

```kotlin
@Test
fun `Bottom layout positions children top to bottom, bottom-aligned`() {
    val c1 = child(height = 50f)
    val c2 = child(height = 70f)
    val parent = group(layoutMode = "Bottom", children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Total height = 120, bottom offset = 300 - 120 = 180
    // c1 is first (topmost): y = 180
    assertThat(layout[c1]!!.y).isCloseTo(180f, delta)
    assertThat(layout[c1]!!.height).isCloseTo(50f, delta)
    // c2 is second: y = 180 + 50 = 230
    assertThat(layout[c2]!!.y).isCloseTo(230f, delta)
    assertThat(layout[c2]!!.height).isCloseTo(70f, delta)
}
```

- [ ] **Step 3: Update BottomScrolling test**

Replace the test at line ~383:

```kotlin
@Test
fun `BottomScrolling positions children top to bottom, bottom-aligned`() {
    val c1 = child(height = 100f)
    val c2 = child(height = 80f)
    val parent = group(layoutMode = "BottomScrolling", children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Total = 180, offset = 300 - 180 = 120
    assertThat(layout[c1]!!.y).isCloseTo(120f, delta)
    assertThat(layout[c1]!!.height).isCloseTo(100f, delta)
    assertThat(layout[c2]!!.y).isCloseTo(220f, delta)
    assertThat(layout[c2]!!.height).isCloseTo(80f, delta)
}
```

- [ ] **Step 4: Update Spacing in Bottom test**

Replace the test at line ~589:

```kotlin
@Test
fun `Spacing adds gaps in Bottom layout`() {
    val c1 = child(height = 50f)
    val c2 = child(height = 50f)
    val parent = group(layoutMode = "Bottom", spacing = 10f, children = listOf(c1, c2))
    val layout = engine.calculateLayout(parent, parentBounds)

    // Total = 50 + 10 + 50 = 110, offset = 300 - 110 = 190
    assertThat(layout[c1]!!.y).isCloseTo(190f, delta)
    assertThat(layout[c2]!!.y).isCloseTo(250f, delta) // 190 + 50 + 10
}
```

- [ ] **Step 5: Update Spacing in Right test**

Replace the test at line ~601:

```kotlin
@Test
fun `Spacing adds gaps in Right layout`() {
    val c1 = child(width = 80f)
    val c2 = child(width = 100f)
    val parent = group(layoutMode = "Right", spacing = 10f, children = listOf(c1, c2))
    val layout = engine.calculateLayout(parent, parentBounds)

    // Total = 80 + 10 + 100 = 190, offset = 400 - 190 = 210
    assertThat(layout[c1]!!.x).isCloseTo(210f, delta)
    assertThat(layout[c2]!!.x).isCloseTo(300f, delta) // 210 + 80 + 10
}
```

- [ ] **Step 6: Run tests to verify they fail**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.rendering.layout.LayoutEngineTest"`
Expected: FAIL — updated tests assert new behavior against old implementation.

- [ ] **Step 7: Commit**

```bash
git add plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt
git commit -m "test: update Right/Bottom/BottomScrolling tests to match Hytale docs

Tests assert forward ordering with end-alignment per official docs.
Will fail until layoutFlowChildren is implemented."
```

---

### Task 3: Add new tests for Center/Middle/CenterMiddle/MiddleCenter/RightScrolling

**Files:**
- Modify: `plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt`

Add tests for multi-child flow behavior, new modes, and interactions with FlexWeight/spacing.

- [ ] **Step 1: Add Center multi-child test**

```kotlin
@Test
fun `Center layout flows children left to right, centered`() {
    val c1 = child(width = 100f)
    val c2 = child(width = 80f)
    val parent = group(layoutMode = "Center", children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Total width = 180, center offset = (400 - 180) / 2 = 110
    assertThat(layout[c1]!!.x).isCloseTo(110f, delta)
    assertThat(layout[c1]!!.width).isCloseTo(100f, delta)
    assertThat(layout[c2]!!.x).isCloseTo(210f, delta)
    assertThat(layout[c2]!!.width).isCloseTo(80f, delta)
}
```

- [ ] **Step 2: Add Middle multi-child test**

```kotlin
@Test
fun `Middle layout flows children top to bottom, centered`() {
    val c1 = child(height = 60f)
    val c2 = child(height = 40f)
    val parent = group(layoutMode = "Middle", children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Total height = 100, center offset = (300 - 100) / 2 = 100
    assertThat(layout[c1]!!.y).isCloseTo(100f, delta)
    assertThat(layout[c1]!!.height).isCloseTo(60f, delta)
    assertThat(layout[c2]!!.y).isCloseTo(160f, delta)
    assertThat(layout[c2]!!.height).isCloseTo(40f, delta)
}
```

- [ ] **Step 3: Add CenterMiddle multi-child test**

```kotlin
@Test
fun `CenterMiddle flows left to right, centered both axes`() {
    val c1 = child(width = 100f, height = 50f)
    val c2 = child(width = 80f, height = 50f)
    val parent = group(layoutMode = "CenterMiddle", children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Primary (horizontal): total = 180, offset = (400 - 180) / 2 = 110
    // Cross (vertical): both children centered at y = (300-50)/2 = 125 by anchor
    //   bounding box already centered, cross offset = 0
    assertThat(layout[c1]!!.x).isCloseTo(110f, delta)
    assertThat(layout[c1]!!.y).isCloseTo(125f, delta)
    assertThat(layout[c2]!!.x).isCloseTo(210f, delta)
    assertThat(layout[c2]!!.y).isCloseTo(125f, delta)
}
```

- [ ] **Step 4: Add MiddleCenter test**

```kotlin
@Test
fun `MiddleCenter flows top to bottom, centered both axes`() {
    val c1 = child(width = 100f, height = 60f)
    val c2 = child(width = 100f, height = 40f)
    val parent = group(layoutMode = "MiddleCenter", children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Primary (vertical): total = 100, offset = (300 - 100) / 2 = 100
    // Cross (horizontal): both centered at x = (400-100)/2 = 150 by anchor
    //   bounding box already centered, cross offset = 0
    assertThat(layout[c1]!!.x).isCloseTo(150f, delta)
    assertThat(layout[c1]!!.y).isCloseTo(100f, delta)
    assertThat(layout[c2]!!.x).isCloseTo(150f, delta)
    assertThat(layout[c2]!!.y).isCloseTo(160f, delta)
}
```

- [ ] **Step 5: Add RightScrolling test**

```kotlin
@Test
fun `RightScrolling positions children left to right, right-aligned`() {
    val c1 = child(width = 100f)
    val c2 = child(width = 80f)
    val parent = group(layoutMode = "RightScrolling", children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Total = 180, offset = 400 - 180 = 220
    assertThat(layout[c1]!!.x).isCloseTo(220f, delta)
    assertThat(layout[c1]!!.width).isCloseTo(100f, delta)
    assertThat(layout[c2]!!.x).isCloseTo(320f, delta)
    assertThat(layout[c2]!!.width).isCloseTo(80f, delta)
}
```

- [ ] **Step 6: Add Center with FlexWeight test**

```kotlin
@Test
fun `Center with FlexWeight fills space, no centering offset`() {
    val c1 = child(width = 100f)
    val c2 = child(flexWeight = 1f)
    val parent = group(layoutMode = "Center", children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Flex fills all remaining: total = 400, center offset = 0
    assertThat(layout[c1]!!.x).isCloseTo(0f, delta)
    assertThat(layout[c1]!!.width).isCloseTo(100f, delta)
    assertThat(layout[c2]!!.x).isCloseTo(100f, delta)
    assertThat(layout[c2]!!.width).isCloseTo(300f, delta)
}
```

- [ ] **Step 7: Add Center with spacing test**

```kotlin
@Test
fun `Center with spacing centers the spaced group`() {
    val c1 = child(width = 100f)
    val c2 = child(width = 80f)
    val parent = group(layoutMode = "Center", spacing = 20f, children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Total = 100 + 20 + 80 = 200, center offset = (400 - 200) / 2 = 100
    assertThat(layout[c1]!!.x).isCloseTo(100f, delta)
    assertThat(layout[c2]!!.x).isCloseTo(220f, delta) // 100 + 100 + 20
}
```

- [ ] **Step 8: Add Middle with spacing test**

```kotlin
@Test
fun `Middle with spacing centers the spaced group`() {
    val c1 = child(height = 60f)
    val c2 = child(height = 40f)
    val parent = group(layoutMode = "Middle", spacing = 10f, children = listOf(c1, c2))

    val layout = engine.calculateLayout(parent, parentBounds)

    // Total = 60 + 10 + 40 = 110, center offset = (300 - 110) / 2 = 95
    assertThat(layout[c1]!!.y).isCloseTo(95f, delta)
    assertThat(layout[c2]!!.y).isCloseTo(165f, delta) // 95 + 60 + 10
}
```

- [ ] **Step 9: Run tests to verify new tests fail**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.rendering.layout.LayoutEngineTest"`
Expected: FAIL — new tests assert flow behavior, old implementation uses independent positioning.

- [ ] **Step 10: Commit**

```bash
git add plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt
git commit -m "test: add tests for Center/Middle/CenterMiddle/MiddleCenter/RightScrolling flow

Tests cover multi-child flow, FlexWeight, and spacing interactions.
Will fail until layoutFlowChildren is implemented."
```

---

### Task 4: Implement unified layoutFlowChildren and update routing

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt`
- Modify: `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt`

Replace `layoutStackChildren` with `layoutFlowChildren`. Update `calculateElementBounds` to route all flow modes through the new function. Update `calculateBounds` to handle new modes. Update CanvasState.kt references and drag/resize logic.

- [ ] **Step 1: Replace layoutStackChildren with layoutFlowChildren**

Replace the entire `layoutStackChildren` method (lines ~250-345) with:

```kotlin
/**
 * Layout children in a flow direction with alignment.
 *
 * Three-pass algorithm:
 * 1. Measure fixed-size children and collect flex weights
 * 2. Place children forward (always in document order)
 * 3. Calculate alignment offset and shift all descendants
 */
private fun layoutFlowChildren(
    element: UIElement,
    layoutMode: String,
    contentArea: Rect,
    results: MutableMap<UIElement, ElementBounds>
) {
    val config = FLOW_CONFIGS[layoutMode] ?: return
    val isVertical = config.isVertical
    val spacing = (resolveProperty(element, "Spacing") as? PropertyValue.Number)?.value?.toFloat() ?: 0f
    val totalSpace = if (isVertical) contentArea.height else contentArea.width

    // Pass 1: measure fixed children and collect flex weights
    data class ChildInfo(val child: UIElement, val fixedSize: Float, val flexWeight: Float)

    val childInfos = element.children.map { child ->
        val flexWeight = (child.getProperty("FlexWeight") as? PropertyValue.Number)?.value?.toFloat() ?: 0f
        val childAnchor = child.getProperty("Anchor") as? PropertyValue.Anchor

        val fixedSize = if (flexWeight > 0f) {
            0f // Flex children get their size from remaining space
        } else if (isVertical) {
            childAnchor?.anchor?.height?.let {
                when (it) {
                    is AnchorDimension.Absolute -> it.pixels
                    is AnchorDimension.Relative -> it.ratio * contentArea.height
                }
            } ?: 0f
        } else {
            childAnchor?.anchor?.width?.let {
                when (it) {
                    is AnchorDimension.Absolute -> it.pixels
                    is AnchorDimension.Relative -> it.ratio * contentArea.width
                }
            } ?: 0f
        }

        ChildInfo(child, fixedSize, flexWeight)
    }

    val totalFixed = childInfos.sumOf { it.fixedSize.toDouble() }.toFloat()
    val totalWeight = childInfos.sumOf { it.flexWeight.toDouble() }.toFloat()
    val totalSpacing = if (childInfos.size > 1) spacing * (childInfos.size - 1) else 0f
    val remainingSpace = (totalSpace - totalFixed - totalSpacing).coerceAtLeast(0f)

    // Pass 2: place children forward (always in document order)
    var currentOffset = 0f

    childInfos.forEach { (child, fixedSize, flexWeight) ->
        val childSize = if (flexWeight > 0f && totalWeight > 0f) {
            remainingSpace * (flexWeight / totalWeight)
        } else {
            fixedSize
        }

        val childRect = if (isVertical) {
            Rect(contentArea.x, contentArea.y + currentOffset, contentArea.width, childSize)
        } else {
            Rect(contentArea.x + currentOffset, contentArea.y, childSize, contentArea.height)
        }

        calculateElementBounds(child, childRect, results)

        // Advance offset to the child's actual visual end position.
        // Each child's position is based on where the previous child visually ends,
        // not a fixed sequential slot. This means negative offsets (e.g. Top: -60)
        // pull the flow backward, so subsequent siblings start closer to the shifted
        // element's visual end rather than being pushed down by the unshifted slot.
        val actualBounds = results[child]?.bounds
        currentOffset = if (isVertical) {
            actualBounds?.let { it.y + it.height - contentArea.y }
                ?: (currentOffset + childSize)
        } else {
            actualBounds?.let { it.x + it.width - contentArea.x }
                ?: (currentOffset + childSize)
        }

        // Add inter-child spacing
        if (spacing > 0f) currentOffset += spacing
    }

    // Pass 3: calculate alignment offsets and shift descendants
    // Subtract trailing spacing to get actual visual extent
    val totalUsed = if (element.children.isNotEmpty() && spacing > 0f) {
        currentOffset - spacing
    } else {
        currentOffset
    }

    val primaryOffset = when (config.primaryAlign) {
        Alignment.START -> 0f
        Alignment.CENTER -> ((totalSpace - totalUsed) / 2f).coerceAtLeast(0f)
        Alignment.END -> (totalSpace - totalUsed).coerceAtLeast(0f)
    }

    val crossOffset = if (config.crossAlign == Alignment.CENTER && element.children.isNotEmpty()) {
        // Center the bounding box of all children in the cross axis
        val childBounds = element.children.mapNotNull { results[it]?.bounds }
        if (childBounds.isEmpty()) {
            0f
        } else if (isVertical) {
            // Cross axis is horizontal
            val minX = childBounds.minOf { it.x }
            val maxX = childBounds.maxOf { it.right }
            val currentCenter = (minX + maxX) / 2f
            val desiredCenter = contentArea.x + contentArea.width / 2f
            desiredCenter - currentCenter
        } else {
            // Cross axis is vertical
            val minY = childBounds.minOf { it.y }
            val maxY = childBounds.maxOf { it.bottom }
            val currentCenter = (minY + maxY) / 2f
            val desiredCenter = contentArea.y + contentArea.height / 2f
            desiredCenter - currentCenter
        }
    } else {
        0f
    }

    // Apply alignment offsets to all children and their descendants
    val dx = if (isVertical) crossOffset else primaryOffset
    val dy = if (isVertical) primaryOffset else crossOffset

    if (dx != 0f || dy != 0f) {
        element.children.forEach { child ->
            shiftBoundsRecursive(child, dx, dy, results)
        }
    }
}
```

- [ ] **Step 2: Update calculateElementBounds to route flow modes**

Replace the layout mode dispatch in `calculateElementBounds` (lines ~206-231). The old code has three branches: stack modes, wrap, and center/middle. Replace with:

```kotlin
if (layoutMode != null && layoutMode in MANAGED_LAYOUT_MODES) {
    // Apply padding to get the content area for children
    val padding = readPadding(element)
    val contentArea = bounds.bounds.inset(padding)

    if (layoutMode in FLOW_LAYOUT_MODES) {
        layoutFlowChildren(element, layoutMode, contentArea, results)
    } else if (layoutMode == "LeftCenterWrap") {
        layoutWrapChildren(element, contentArea, results)
    } else if (layoutMode == "Full") {
        // Full: children use anchor-based positioning (identical to no layout mode)
        element.children.forEach { child ->
            calculateElementBounds(child, contentArea, results)
        }
    }
}
```

This removes the old Center/Middle/CenterMiddle branch that positioned children independently with double anchor application.

- [ ] **Step 3: Update calculateBounds to handle new modes**

In `calculateBounds` (lines ~141-170), update the `when` to consolidate all flow modes. Replace the existing Center/Middle/CenterMiddle and stack mode cases with:

```kotlin
val bounds = when {
    layoutMode?.value in FLOW_LAYOUT_MODES -> {
        // All flow modes: element's own position comes from its anchor
        val anchor = element.getProperty("Anchor") as? PropertyValue.Anchor
        if (anchor != null) AnchorCalculator.calculateBounds(anchor.anchor, parentBounds)
        else parentBounds
    }
    layoutMode?.value == "Full" || layoutMode?.value == "LeftCenterWrap" -> {
        val anchor = element.getProperty("Anchor") as? PropertyValue.Anchor
        if (anchor != null) AnchorCalculator.calculateBounds(anchor.anchor, parentBounds)
        else parentBounds
    }
    else -> {
        // Default: anchor-based layout
        val anchor = element.getProperty("Anchor") as? PropertyValue.Anchor
        if (anchor != null) {
            AnchorCalculator.calculateBounds(anchor.anchor, parentBounds)
        } else {
            // No anchor and no layout mode - default to fill parent
            parentBounds
        }
    }
}
```

- [ ] **Step 4: Remove old code from LayoutEngine**

Delete the following dead code:
- `STACK_LAYOUT_MODES` set (lines ~78-82)
- `calculateStackLayout` method (lines ~411-426)
- `Direction` enum (lines ~432-435)

Update the companion object:

```kotlin
companion object {
    /** Set of layout mode values that manage child positioning */
    val MANAGED_MODES = MANAGED_LAYOUT_MODES

    /** Set of flow layout modes where children flow in a direction */
    val FLOW_MODES = FLOW_LAYOUT_MODES
}
```

- [ ] **Step 5: Update CanvasState.kt references**

`CanvasState.kt` references `LayoutEngine.STACK_MODES` and has hardcoded layout mode sets that need updating.

**5a.** Replace `STACK_MODES` with `FLOW_MODES` at lines 1735 and 1747. Update the comments to reflect that all flow modes (including Center/Middle/CenterMiddle/MiddleCenter) are now layout-managed, since they are sequential flow layouts per Hytale docs:

At line ~1723:
```kotlin
/**
 * Check if an element's position is controlled by its parent's LayoutMode.
 *
 * Returns true when the parent has a flow LayoutMode (Top, Left, Center, etc.),
 * meaning the layout engine overrides child positions in the flow direction.
 */
fun isLayoutManaged(element: UIElement): Boolean {
    val parent = findParent(element) ?: return false
    val layoutMode = ((parent.getProperty("LayoutMode")
        ?: resolveStyleToTuple(parent.getProperty("Style"))?.get("LayoutMode"))
        as? PropertyValue.Text)?.value
    return layoutMode in LayoutEngine.FLOW_MODES
}
```

At line ~1738:
```kotlin
/**
 * Get the parent's LayoutMode for an element, if it is layout-managed.
 * Returns the layout mode string, or null if not flow-managed.
 */
fun getParentLayoutMode(element: UIElement): String? {
    val parent = findParent(element) ?: return null
    val layoutMode = ((parent.getProperty("LayoutMode")
        ?: resolveStyleToTuple(parent.getProperty("Style"))?.get("LayoutMode"))
        as? PropertyValue.Text)?.value
    return if (layoutMode in LayoutEngine.FLOW_MODES) layoutMode else null
}
```

**5b.** Add `RightScrolling` and new modes to the hardcoded sets in `getOwnDragAxes` (line ~1789):

```kotlin
if (layoutMode in setOf("Top", "Bottom", "Middle", "MiddleCenter", "TopScrolling", "BottomScrolling")) {
    val hasHPos = anchor?.left != null || anchor?.right != null
    return Pair(hasHPos, false)
}
if (layoutMode in setOf("Left", "Right", "Center", "CenterMiddle", "LeftScrolling", "RightScrolling")) {
    val hasVPos = anchor?.top != null || anchor?.bottom != null
    return Pair(false, hasVPos)
}
```

**5c.** Add `RightScrolling` and new modes to `allowedResizeHandles` (line ~1814):

```kotlin
fun allowedResizeHandles(element: UIElement): Set<ResizeHandle> {
    val layoutMode = getParentLayoutMode(element)
    return when (layoutMode) {
        "Top", "Bottom", "Middle", "MiddleCenter", "TopScrolling", "BottomScrolling" ->
            setOf(ResizeHandle.BOTTOM_CENTER, ResizeHandle.BOTTOM_RIGHT, ResizeHandle.RIGHT_CENTER)
        "Left", "Right", "Center", "CenterMiddle", "LeftScrolling", "RightScrolling" ->
            setOf(ResizeHandle.RIGHT_CENTER, ResizeHandle.BOTTOM_RIGHT, ResizeHandle.BOTTOM_CENTER)
        else -> ResizeHandle.entries.toSet()
    }
}
```

- [ ] **Step 6: Run all tests**

Run: `./gradlew :plugins:hyve-ui:test`
Expected: ALL PASS

- [ ] **Step 7: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt
git commit -m "fix: implement unified flow layout with correct alignment per Hytale docs

Replace split stack/center layout with unified 3-pass flow algorithm:
- Center/Middle/CenterMiddle are now sequential flow layouts with centering
- Right/Bottom flow forward with end-alignment (not reversed)
- Add MiddleCenter and RightScrolling support
- Fix double anchor application bug in Center/Middle/CenterMiddle
- Update CanvasState drag/resize logic for new flow modes"
```

---

### Task 5: Full test suite verification and final commit

**Files:**
- No file changes — verification only

- [ ] **Step 1: Run the full hyve-ui test suite**

Run: `./gradlew :plugins:hyve-ui:test`
Expected: ALL PASS

- [ ] **Step 2: Run a full project build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Check for any remaining references to old layout modes**

Search for `STACK_LAYOUT_MODES`, `STACK_MODES`, `layoutStackChildren`, `isReversed` in the layout package:

Run: `grep -rn "STACK_\|isReversed\|layoutStack" plugins/hyve-ui/src/`
Expected: No matches
