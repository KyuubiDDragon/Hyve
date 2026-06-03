// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.rendering.layout

import com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension
import com.kyuubisoft.hytaleui.core.domain.anchor.AnchorValue
import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyMap
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue
import com.kyuubisoft.hytaleui.core.id.ElementType
import com.kyuubisoft.hytaleui.schema.SchemaRegistry
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.data.Offset
import org.junit.Test

class LayoutEngineTest {
    private val engine = LayoutEngine(SchemaRegistry.default())
    private val parentBounds = Rect(0f, 0f, 400f, 300f)
    private val delta = Offset.offset(0.5f)

    private fun group(
        layoutMode: String? = null,
        anchor: AnchorValue? = null,
        padding: PropertyValue.Tuple? = null,
        spacing: Float? = null,
        children: List<UIElement> = emptyList()
    ): UIElement {
        val props = mutableListOf<Pair<String, PropertyValue>>()
        if (layoutMode != null) props.add("LayoutMode" to PropertyValue.Text(layoutMode, quoted = false))
        if (anchor != null) props.add("Anchor" to PropertyValue.Anchor(anchor))
        if (padding != null) props.add("Padding" to padding)
        if (spacing != null) props.add("Spacing" to PropertyValue.Number(spacing.toDouble()))
        return UIElement(
            type = ElementType("Group"),
            id = null,
            properties = PropertyMap.of(*props.toTypedArray()),
            children = children
        )
    }

    private fun child(
        width: Float? = null,
        height: Float? = null,
        flexWeight: Float? = null
    ): UIElement {
        val props = mutableListOf<Pair<String, PropertyValue>>()
        val anchorValue = AnchorValue(
            left = null, top = null, right = null, bottom = null,
            width = width?.let { AnchorDimension.Absolute(it) },
            height = height?.let { AnchorDimension.Absolute(it) }
        )
        if (width != null || height != null) props.add("Anchor" to PropertyValue.Anchor(anchorValue))
        if (flexWeight != null) props.add("FlexWeight" to PropertyValue.Number(flexWeight.toDouble()))
        return UIElement(
            type = ElementType("Label"),
            id = null,
            properties = PropertyMap.of(*props.toTypedArray())
        )
    }

    private fun paddingTuple(vararg entries: Pair<String, Double>): PropertyValue.Tuple {
        return PropertyValue.Tuple(entries.associate { (k, v) -> k to PropertyValue.Number(v) })
    }

    // --- Padding (GAP-L01) ---

    @Test
    fun `padding Full shrinks child content area`() {
        val parent = group(
            layoutMode = "Top",
            padding = paddingTuple("Full" to 20.0),
            children = listOf(child(height = 50f))
        )

        val layout = engine.calculateLayout(parent, parentBounds)
        val childBounds = layout[parent.children[0]]!!

        // Content area should be inset by 20 on each side: x=20, width=360
        assertThat(childBounds.x).isCloseTo(20f, delta)
        assertThat(childBounds.width).isCloseTo(360f, delta)
    }

    @Test
    fun `padding Horizontal and Vertical shrinks content area`() {
        val parent = group(
            layoutMode = "Top",
            padding = paddingTuple("Horizontal" to 10.0, "Vertical" to 5.0),
            children = listOf(child(height = 50f))
        )

        val layout = engine.calculateLayout(parent, parentBounds)
        val childBounds = layout[parent.children[0]]!!

        assertThat(childBounds.x).isCloseTo(10f, delta)
        assertThat(childBounds.y).isCloseTo(5f, delta)
        assertThat(childBounds.width).isCloseTo(380f, delta)
    }

    @Test
    fun `padding with individual sides`() {
        val parent = group(
            layoutMode = "Top",
            padding = paddingTuple("Left" to 20.0, "Right" to 30.0, "Top" to 10.0, "Bottom" to 15.0),
            children = listOf(child(height = 50f))
        )

        val layout = engine.calculateLayout(parent, parentBounds)
        val childBounds = layout[parent.children[0]]!!

        assertThat(childBounds.x).isCloseTo(20f, delta)
        assertThat(childBounds.y).isCloseTo(10f, delta)
        assertThat(childBounds.width).isCloseTo(350f, delta) // 400 - 20 - 30
    }

    @Test
    fun `padding applies to non-layout containers too`() {
        val innerChild = child(width = 100f, height = 50f)
        val parent = group(
            padding = paddingTuple("Full" to 15.0),
            anchor = AnchorValue(
                left = AnchorDimension.Absolute(0f), top = AnchorDimension.Absolute(0f),
                width = AnchorDimension.Absolute(200f), height = AnchorDimension.Absolute(100f),
                right = null, bottom = null
            ),
            children = listOf(innerChild)
        )

        val layout = engine.calculateLayout(parent, parentBounds)
        val childBounds = layout[innerChild]!!

        // Child should be positioned within the padded content area
        // Parent: 0,0 200x100. Content area: 15,15 170x70.
        // Child anchor: width=100, height=50, no position → centered in content area
        assertThat(childBounds.x).isCloseTo(50f, delta) // 15 + (170-100)/2 = 50
        assertThat(childBounds.y).isCloseTo(25f, delta) // 15 + (70-50)/2 = 25
    }

    // --- FlexWeight (GAP-L02) ---

    @Test
    fun `flexWeight distributes remaining space in Top layout`() {
        val c1 = child(height = 100f)       // fixed 100px
        val c2 = child(flexWeight = 1f)     // gets rest
        val parent = group(layoutMode = "Top", children = listOf(c1, c2))

        val layout = engine.calculateLayout(parent, parentBounds) // parent 300px tall

        assertThat(layout[c1]!!.height).isCloseTo(100f, delta)
        assertThat(layout[c2]!!.height).isCloseTo(200f, delta) // 300 - 100
        assertThat(layout[c2]!!.y).isCloseTo(100f, delta)
    }

    @Test
    fun `flexWeight distributes proportionally among multiple flex children`() {
        val c1 = child(flexWeight = 1f)
        val c2 = child(flexWeight = 2f)
        val c3 = child(height = 60f) // fixed
        val parent = group(layoutMode = "Top", children = listOf(c1, c2, c3))

        val layout = engine.calculateLayout(parent, parentBounds)
        // remaining = 300 - 60 = 240. c1 gets 240/3=80, c2 gets 240*2/3=160

        assertThat(layout[c1]!!.height).isCloseTo(80f, delta)
        assertThat(layout[c2]!!.height).isCloseTo(160f, delta)
        assertThat(layout[c3]!!.height).isCloseTo(60f, delta)
    }

    @Test
    fun `flexWeight works in Left layout`() {
        val c1 = child(width = 100f)
        val c2 = child(flexWeight = 1f)
        val parent = group(layoutMode = "Left", children = listOf(c1, c2))

        val layout = engine.calculateLayout(parent, parentBounds) // parent 400px wide

        assertThat(layout[c1]!!.width).isCloseTo(100f, delta)
        assertThat(layout[c2]!!.width).isCloseTo(300f, delta)
        assertThat(layout[c2]!!.x).isCloseTo(100f, delta)
    }

    // --- LayoutMode: Right (GAP-L03) ---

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

    // --- LayoutMode: Bottom (GAP-L04) ---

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

    // --- LayoutMode: Center (GAP-L05) ---

    @Test
    fun `Center layout centers children using anchor`() {
        val c = child(width = 200f, height = 100f)
        val parent = group(layoutMode = "Center", children = listOf(c))

        val layout = engine.calculateLayout(parent, parentBounds)

        // Centered: x = (400-200)/2=100, y = (300-100)/2=100
        assertThat(layout[c]!!.x).isCloseTo(100f, delta)
        assertThat(layout[c]!!.y).isCloseTo(100f, delta)
    }

    @Test
    fun `Middle layout still works as before`() {
        val c = child(width = 200f, height = 100f)
        val parent = group(layoutMode = "Middle", children = listOf(c))

        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c]!!.x).isCloseTo(100f, delta)
        assertThat(layout[c]!!.y).isCloseTo(100f, delta)
    }

    @Test
    fun `Center layout element with Left anchor respects offset`() {
        // Simulates an element with LayoutMode: Center and Left offset in a Left-stacking parent.
        // The Left offset should position the element, not be ignored by centering.
        val armChild = UIElement(
            type = ElementType("Group"), id = null,
            properties = PropertyMap.of(
                "LayoutMode" to PropertyValue.Text("Center", quoted = false),
                "Anchor" to PropertyValue.Anchor(AnchorValue(
                    left = AnchorDimension.Absolute(40f), top = null, right = null, bottom = null,
                    width = AnchorDimension.Absolute(20f), height = AnchorDimension.Absolute(50f)
                ))
            )
        )
        val parent = group(layoutMode = "Left", children = listOf(armChild))

        val layout = engine.calculateLayout(parent, parentBounds)

        // Element should be at Left: 40 from its allocated slot, not centered
        assertThat(layout[armChild]!!.x).isCloseTo(40f, delta)
        assertThat(layout[armChild]!!.width).isCloseTo(20f, delta)
    }

    @Test
    fun `Center layout element with Top anchor in Top stack respects offset`() {
        // Simulates a row with negative Top offset to overlap with previous elements
        val row = UIElement(
            type = ElementType("Group"), id = null,
            properties = PropertyMap.of(
                "LayoutMode" to PropertyValue.Text("Center", quoted = false),
                "Anchor" to PropertyValue.Anchor(AnchorValue(
                    left = null, top = AnchorDimension.Absolute(-20f), right = null, bottom = null,
                    width = null, height = AnchorDimension.Absolute(50f)
                ))
            )
        )
        val spacer = child(height = 100f)
        val parent = group(layoutMode = "Top", children = listOf(spacer, row))

        val layout = engine.calculateLayout(parent, parentBounds)

        // Row is second child: sequential position y=100, then Top: -20 shifts to y=80
        assertThat(layout[row]!!.y).isCloseTo(80f, delta)
        assertThat(layout[row]!!.height).isCloseTo(50f, delta)
    }

    @Test
    fun `negative Top offset pulls flow backward for next sibling`() {
        // Element with negative Top: pulled up, flow tracks visual end
        val spacer = child(height = 100f)
        val shifted = UIElement(
            type = ElementType("Group"), id = null,
            properties = PropertyMap.of(
                "Anchor" to PropertyValue.Anchor(AnchorValue(
                    left = null, top = AnchorDimension.Absolute(-60f), right = null, bottom = null,
                    width = null, height = AnchorDimension.Absolute(50f)
                ))
            )
        )
        val after = child(height = 30f)
        val parent = group(layoutMode = "Top", children = listOf(spacer, shifted, after))

        val layout = engine.calculateLayout(parent, parentBounds)

        // spacer: y=0, h=100 → visual end=100, flow at 100
        // shifted: starts at y=100, Top: -60 → actual y=40, h=50, visual end=90
        //          flow advances to 90 (tracks visual end, even backward)
        // after: starts at y=90
        assertThat(layout[shifted]!!.y).isCloseTo(40f, delta)
        assertThat(layout[after]!!.y).isCloseTo(90f, delta)
    }

    @Test
    fun `positive offset extends flow to visual end`() {
        // Element with positive Left offset: next sibling starts after the shifted element
        val first = UIElement(
            type = ElementType("Label"), id = null,
            properties = PropertyMap.of(
                "Anchor" to PropertyValue.Anchor(AnchorValue(
                    left = AnchorDimension.Absolute(40f), top = null, right = null, bottom = null,
                    width = AnchorDimension.Absolute(20f), height = null
                ))
            )
        )
        val second = UIElement(
            type = ElementType("Label"), id = null,
            properties = PropertyMap.of(
                "Anchor" to PropertyValue.Anchor(AnchorValue(
                    left = AnchorDimension.Absolute(3f), top = null, right = null, bottom = null,
                    width = AnchorDimension.Absolute(22f), height = null
                ))
            )
        )
        val parent = group(layoutMode = "Left", children = listOf(first, second))

        val layout = engine.calculateLayout(parent, parentBounds)

        // first: sequential x=0, Left: 40 → actual x=40, width=20, visual end=60
        //        flow advances to max(0, 60) = 60
        // second: sequential x=60, Left: 3 → actual x=63, width=22
        assertThat(layout[first]!!.x).isCloseTo(40f, delta)
        assertThat(layout[second]!!.x).isCloseTo(63f, delta)
    }

    // --- Combined: Padding + FlexWeight ---

    @Test
    fun `padding and flexWeight work together in Left layout`() {
        val c1 = child(width = 50f)
        val c2 = child(flexWeight = 1f)
        val parent = group(
            layoutMode = "Left",
            padding = paddingTuple("Full" to 10.0),
            children = listOf(c1, c2)
        )

        val layout = engine.calculateLayout(parent, parentBounds)
        // Content area: x=10, width=380. c1 gets 50, c2 gets 330.

        assertThat(layout[c1]!!.x).isCloseTo(10f, delta)
        assertThat(layout[c1]!!.width).isCloseTo(50f, delta)
        assertThat(layout[c2]!!.x).isCloseTo(60f, delta)
        assertThat(layout[c2]!!.width).isCloseTo(330f, delta)
    }

    // --- TopScrolling / BottomScrolling / LeftScrolling (GAP-L07) ---

    @Test
    fun `TopScrolling positions children identically to Top`() {
        val c1 = child(height = 100f)
        val c2 = child(height = 80f)
        val parent = group(layoutMode = "TopScrolling", children = listOf(c1, c2))

        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c1]!!.y).isCloseTo(0f, delta)
        assertThat(layout[c1]!!.height).isCloseTo(100f, delta)
        assertThat(layout[c2]!!.y).isCloseTo(100f, delta)
        assertThat(layout[c2]!!.height).isCloseTo(80f, delta)
    }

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

    @Test
    fun `LeftScrolling positions children identically to Left`() {
        val c1 = child(width = 100f)
        val c2 = child(width = 80f)
        val parent = group(layoutMode = "LeftScrolling", children = listOf(c1, c2))

        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c1]!!.x).isCloseTo(0f, delta)
        assertThat(layout[c1]!!.width).isCloseTo(100f, delta)
        assertThat(layout[c2]!!.x).isCloseTo(100f, delta)
        assertThat(layout[c2]!!.width).isCloseTo(80f, delta)
    }

    // --- Full layout mode (GAP-L06) ---

    @Test
    fun `Full layout mode positions children via anchor`() {
        val c1 = UIElement(
            type = ElementType("Label"), id = null,
            properties = PropertyMap.of(
                "Anchor" to PropertyValue.Anchor(AnchorValue(
                    left = AnchorDimension.Absolute(10f), top = AnchorDimension.Absolute(20f),
                    width = AnchorDimension.Absolute(100f), height = AnchorDimension.Absolute(50f),
                    right = null, bottom = null
                ))
            )
        )
        val c2 = UIElement(
            type = ElementType("Label"), id = null,
            properties = PropertyMap.of(
                "Anchor" to PropertyValue.Anchor(AnchorValue(
                    left = AnchorDimension.Absolute(150f), top = AnchorDimension.Absolute(100f),
                    width = AnchorDimension.Absolute(80f), height = AnchorDimension.Absolute(60f),
                    right = null, bottom = null
                ))
            )
        )
        val parent = group(layoutMode = "Full", children = listOf(c1, c2))

        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c1]!!.x).isCloseTo(10f, delta)
        assertThat(layout[c1]!!.y).isCloseTo(20f, delta)
        assertThat(layout[c2]!!.x).isCloseTo(150f, delta)
        assertThat(layout[c2]!!.y).isCloseTo(100f, delta)
    }

    // --- CenterMiddle alias (GAP-L08) ---

    @Test
    fun `CenterMiddle centers children same as Center`() {
        val c = child(width = 100f, height = 50f)
        val parent = group(layoutMode = "CenterMiddle", children = listOf(c))

        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c]!!.x).isCloseTo(150f, delta) // (400-100)/2
        assertThat(layout[c]!!.y).isCloseTo(125f, delta) // (300-50)/2
    }

    // --- LeftCenterWrap (GAP-L09) ---

    @Test
    fun `LeftCenterWrap wraps children to next row`() {
        val c1 = child(width = 200f, height = 40f)
        val c2 = child(width = 250f, height = 60f) // c1+c2 = 450 > 400, so c2 wraps
        val c3 = child(width = 100f, height = 30f)
        val parent = group(layoutMode = "LeftCenterWrap", children = listOf(c1, c2, c3))

        val layout = engine.calculateLayout(parent, parentBounds)

        // Row 1: c1 (200x40) only, vertically centered in row height 40
        assertThat(layout[c1]!!.x).isCloseTo(0f, delta)
        assertThat(layout[c1]!!.y).isCloseTo(0f, delta)
        // Row 2: c2 (250x60), c3 (100x30) -> row height 60
        assertThat(layout[c2]!!.x).isCloseTo(0f, delta)
        assertThat(layout[c2]!!.y).isCloseTo(40f, delta) // after row 1
        assertThat(layout[c3]!!.x).isCloseTo(250f, delta)
        assertThat(layout[c3]!!.y).isCloseTo(55f, delta) // 40 + (60-30)/2 = 55, centered in row
    }

    // --- Helper: child with MinWidth/MaxWidth constraints ---

    private fun childWithConstraints(
        width: Float? = null,
        height: Float? = null,
        minWidth: Float? = null,
        maxWidth: Float? = null,
        flexWeight: Float? = null
    ): UIElement {
        val props = mutableListOf<Pair<String, PropertyValue>>()
        val anchorValue = AnchorValue(
            left = null, top = null, right = null, bottom = null,
            width = width?.let { AnchorDimension.Absolute(it) },
            height = height?.let { AnchorDimension.Absolute(it) }
        )
        if (width != null || height != null) props.add("Anchor" to PropertyValue.Anchor(anchorValue))
        if (minWidth != null) props.add("MinWidth" to PropertyValue.Number(minWidth.toDouble()))
        if (maxWidth != null) props.add("MaxWidth" to PropertyValue.Number(maxWidth.toDouble()))
        if (flexWeight != null) props.add("FlexWeight" to PropertyValue.Number(flexWeight.toDouble()))
        return UIElement(
            type = ElementType("Label"),
            id = null,
            properties = PropertyMap.of(*props.toTypedArray())
        )
    }

    // --- MinWidth / MaxWidth constraints ---

    @Test
    fun `MinWidth prevents undersized child in Top layout`() {
        val c = childWithConstraints(width = 50f, height = 40f, minWidth = 100f)
        val parent = group(layoutMode = "Top", children = listOf(c))
        val layout = engine.calculateLayout(parent, parentBounds)
        // Width should be clamped up to MinWidth=100
        assertThat(layout[c]!!.width).isCloseTo(100f, delta)
    }

    @Test
    fun `MaxWidth caps oversized child in Top layout`() {
        val c = childWithConstraints(width = 300f, height = 40f, maxWidth = 150f)
        val parent = group(layoutMode = "Top", children = listOf(c))
        val layout = engine.calculateLayout(parent, parentBounds)
        assertThat(layout[c]!!.width).isCloseTo(150f, delta)
    }

    @Test
    fun `MinWidth + MaxWidth together clamp width`() {
        // Width 50 < MinWidth 80, so clamps to 80. MaxWidth 200 has no effect.
        val c = childWithConstraints(width = 50f, height = 40f, minWidth = 80f, maxWidth = 200f)
        val parent = group(layoutMode = "Top", children = listOf(c))
        val layout = engine.calculateLayout(parent, parentBounds)
        assertThat(layout[c]!!.width).isCloseTo(80f, delta)
    }

    @Test
    fun `MinWidth has no effect when child already wider`() {
        val c = childWithConstraints(width = 200f, height = 40f, minWidth = 100f)
        val parent = group(layoutMode = "Top", children = listOf(c))
        val layout = engine.calculateLayout(parent, parentBounds)
        assertThat(layout[c]!!.width).isCloseTo(200f, delta)
    }

    @Test
    fun `MaxWidth has no effect when child already narrower`() {
        val c = childWithConstraints(width = 100f, height = 40f, maxWidth = 200f)
        val parent = group(layoutMode = "Top", children = listOf(c))
        val layout = engine.calculateLayout(parent, parentBounds)
        assertThat(layout[c]!!.width).isCloseTo(100f, delta)
    }

    @Test
    fun `MinWidth works in Left layout (horizontal)`() {
        val c = childWithConstraints(width = 30f, height = 40f, minWidth = 80f)
        val parent = group(layoutMode = "Left", children = listOf(c))
        val layout = engine.calculateLayout(parent, parentBounds)
        assertThat(layout[c]!!.width).isCloseTo(80f, delta)
    }

    @Test
    fun `MinWidth works on anchor-based non-layout children`() {
        val c = childWithConstraints(width = 50f, height = 40f, minWidth = 120f)
        // No layoutMode, so child uses anchor-based positioning
        val parent = group(children = listOf(c))
        val layout = engine.calculateLayout(parent, parentBounds)
        assertThat(layout[c]!!.width).isCloseTo(120f, delta)
    }

    // --- Spacing ---

    @Test
    fun `Spacing adds gaps in Top layout`() {
        val c1 = child(height = 50f)
        val c2 = child(height = 50f)
        val c3 = child(height = 50f)
        val parent = group(layoutMode = "Top", spacing = 10f, children = listOf(c1, c2, c3))
        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c1]!!.y).isCloseTo(0f, delta)
        assertThat(layout[c2]!!.y).isCloseTo(60f, delta) // 50 + 10
        assertThat(layout[c3]!!.y).isCloseTo(120f, delta) // 60 + 50 + 10
    }

    @Test
    fun `Spacing adds gaps in Left layout`() {
        val c1 = child(width = 80f)
        val c2 = child(width = 100f)
        val parent = group(layoutMode = "Left", spacing = 15f, children = listOf(c1, c2))
        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c1]!!.x).isCloseTo(0f, delta)
        assertThat(layout[c2]!!.x).isCloseTo(95f, delta) // 80 + 15
    }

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

    @Test
    fun `Spacing zero is same as no spacing`() {
        val c1 = child(height = 50f)
        val c2 = child(height = 50f)
        val withZero = group(layoutMode = "Top", spacing = 0f, children = listOf(c1, c2))
        val layout = engine.calculateLayout(withZero, parentBounds)

        assertThat(layout[c1]!!.y).isCloseTo(0f, delta)
        assertThat(layout[c2]!!.y).isCloseTo(50f, delta)
    }

    @Test
    fun `single child has no spacing gap`() {
        val c = child(height = 50f)
        val parent = group(layoutMode = "Top", spacing = 20f, children = listOf(c))
        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c]!!.y).isCloseTo(0f, delta)
        assertThat(layout[c]!!.height).isCloseTo(50f, delta)
    }

    @Test
    fun `Spacing + padding combined`() {
        val c1 = child(height = 40f)
        val c2 = child(height = 40f)
        val parent = group(
            layoutMode = "Top",
            padding = paddingTuple("Full" to 10.0),
            spacing = 5f,
            children = listOf(c1, c2)
        )
        val layout = engine.calculateLayout(parent, parentBounds)

        // Content area starts at y=10 after padding
        assertThat(layout[c1]!!.y).isCloseTo(10f, delta)
        assertThat(layout[c2]!!.y).isCloseTo(55f, delta) // 10 + 40 + 5
    }

    @Test
    fun `Spacing + FlexWeight reduces available space`() {
        val c1 = child(height = 60f)
        val c2 = child(flexWeight = 1f)
        val parent = group(layoutMode = "Top", spacing = 20f, children = listOf(c1, c2))
        val layout = engine.calculateLayout(parent, parentBounds)

        // Total space 300. Fixed: 60. Spacing: 20 (1 gap). Remaining: 300 - 60 - 20 = 220
        assertThat(layout[c1]!!.height).isCloseTo(60f, delta)
        assertThat(layout[c2]!!.height).isCloseTo(220f, delta)
        assertThat(layout[c2]!!.y).isCloseTo(80f, delta) // 60 + 20
    }

    @Test
    fun `Spacing in TopScrolling works like Top`() {
        val c1 = child(height = 50f)
        val c2 = child(height = 50f)
        val parent = group(layoutMode = "TopScrolling", spacing = 10f, children = listOf(c1, c2))
        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c1]!!.y).isCloseTo(0f, delta)
        assertThat(layout[c2]!!.y).isCloseTo(60f, delta) // 50 + 10
    }

    @Test
    fun `Spacing in LeftScrolling works like Left`() {
        val c1 = child(width = 80f)
        val c2 = child(width = 100f)
        val parent = group(layoutMode = "LeftScrolling", spacing = 10f, children = listOf(c1, c2))
        val layout = engine.calculateLayout(parent, parentBounds)

        assertThat(layout[c1]!!.x).isCloseTo(0f, delta)
        assertThat(layout[c2]!!.x).isCloseTo(90f, delta) // 80 + 10
    }

    // --- Center/Middle/CenterMiddle flow layout (GAP-L10) ---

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

    // --- MiddleCenter + RightScrolling (GAP-L11) ---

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

    // --- Center/Middle with FlexWeight and Spacing (GAP-L12) ---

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

    // --- Flow Anchor Margins (GAP-L14) ---

    private fun childWithAnchor(anchor: AnchorValue, text: String? = null): UIElement {
        val props = mutableListOf<Pair<String, PropertyValue>>(
            "Anchor" to PropertyValue.Anchor(anchor)
        )
        if (text != null) props.add("Text" to PropertyValue.Text(text, quoted = true))
        return UIElement(
            type = ElementType("Label"),
            id = null,
            properties = PropertyMap.of(*props.toTypedArray())
        )
    }

    @Test
    fun `Right anchor in horizontal flow acts as after-margin`() {
        val child1 = childWithAnchor(AnchorValue(
            width = AnchorDimension.Absolute(100f),
            right = AnchorDimension.Absolute(8f)
        ))
        val child2 = childWithAnchor(AnchorValue(
            width = AnchorDimension.Absolute(100f)
        ))
        val parent = group(layoutMode = "Center", children = listOf(child1, child2))
        val layout = engine.calculateLayout(parent, parentBounds)
        val b1 = layout[child1]!!
        val b2 = layout[child2]!!
        assertThat(b1.width).isCloseTo(100f, delta)
        assertThat(b2.width).isCloseTo(100f, delta)
        assertThat(b2.bounds.x - (b1.bounds.x + b1.width)).isCloseTo(8f, delta)
    }

    @Test
    fun `Left anchor in horizontal flow acts as before-margin`() {
        val child1 = childWithAnchor(AnchorValue(width = AnchorDimension.Absolute(100f)))
        val child2 = childWithAnchor(AnchorValue(
            width = AnchorDimension.Absolute(100f),
            left = AnchorDimension.Absolute(4f)
        ))
        val parent = group(layoutMode = "Center", children = listOf(child1, child2))
        val layout = engine.calculateLayout(parent, parentBounds)
        val b1 = layout[child1]!!
        val b2 = layout[child2]!!
        assertThat(b2.bounds.x - (b1.bounds.x + b1.width)).isCloseTo(4f, delta)
    }

    @Test
    fun `Top anchor in vertical flow acts as before-margin`() {
        val child1 = childWithAnchor(AnchorValue(height = AnchorDimension.Absolute(50f)))
        val child2 = childWithAnchor(AnchorValue(
            height = AnchorDimension.Absolute(50f),
            top = AnchorDimension.Absolute(8f)
        ))
        val parent = group(layoutMode = "Top", children = listOf(child1, child2))
        val layout = engine.calculateLayout(parent, parentBounds)
        val b1 = layout[child1]!!
        val b2 = layout[child2]!!
        assertThat(b2.bounds.y - (b1.bounds.y + b1.height)).isCloseTo(8f, delta)
    }

    @Test
    fun `cross-axis anchor is still positional in flow layout`() {
        val child1 = childWithAnchor(AnchorValue(
            width = AnchorDimension.Absolute(100f),
            height = AnchorDimension.Absolute(50f),
            bottom = AnchorDimension.Absolute(8f)
        ))
        val parent = group(layoutMode = "Center", children = listOf(child1))
        val layout = engine.calculateLayout(parent, parentBounds)
        val b1 = layout[child1]!!
        // Cross-axis: Bottom:8 + Height:50 → y = 300 - 8 - 50 = 242
        assertThat(b1.bounds.y).isCloseTo(242f, delta)
        assertThat(b1.height).isCloseTo(50f, delta)
    }

    @Test
    fun `margin at non-zero content area offset produces correct delta`() {
        val offsetParent = Rect(100f, 50f, 400f, 300f)
        val child1 = childWithAnchor(AnchorValue(
            width = AnchorDimension.Absolute(100f),
            left = AnchorDimension.Absolute(8f)
        ))
        val parent = group(layoutMode = "Left", children = listOf(child1))
        val layout = engine.calculateLayout(parent, offsetParent)
        val b1 = layout[child1]!!
        assertThat(b1.bounds.x).isCloseTo(108f, delta)
    }

    // --- ContentMeasurer integration (GAP-L13) ---

    private val mockMeasurer = object : ContentMeasurer {
        override fun measureIntrinsicSize(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
            val text = (element.getProperty("Text") as? PropertyValue.Text)?.value ?: return 0f
            return when (axis) {
                Axis.HORIZONTAL -> text.length * 10f  // 10px per char
                Axis.VERTICAL -> 20f
            }
        }
    }

    private val engineWithMeasurer = LayoutEngine(SchemaRegistry.default(), mockMeasurer)

    private fun label(
        text: String,
        anchor: AnchorValue? = null
    ): UIElement {
        val props = mutableListOf<Pair<String, PropertyValue>>(
            "Text" to PropertyValue.Text(text, quoted = true)
        )
        if (anchor != null) props.add("Anchor" to PropertyValue.Anchor(anchor))
        return UIElement(
            type = ElementType("Label"),
            id = null,
            properties = PropertyMap.of(*props.toTypedArray())
        )
    }

    @Test
    fun `unsized label in horizontal flow uses content width instead of flex fill`() {
        val parent = group(
            layoutMode = "Center",
            children = listOf(
                label("Hello"),
                child(width = 100f)
            )
        )
        val layout = engineWithMeasurer.calculateLayout(parent, parentBounds)
        val labelBounds = layout[parent.children[0]]!!
        val fixedBounds = layout[parent.children[1]]!!
        assertThat(labelBounds.width).isCloseTo(50f, delta)
        assertThat(fixedBounds.width).isCloseTo(100f, delta)
    }

    @Test
    fun `unsized label in vertical flow uses content height instead of flex fill`() {
        val parent = group(
            layoutMode = "Top",
            children = listOf(label("Hi"), child(height = 100f))
        )
        val layout = engineWithMeasurer.calculateLayout(parent, parentBounds)
        val labelBounds = layout[parent.children[0]]!!
        assertThat(labelBounds.height).isCloseTo(20f, delta)
    }

    @Test
    fun `content measurer returning 0 falls back to implicit flex for containers with content`() {
        val emptyContainer = group(layoutMode = "Top")
        val parent = group(
            layoutMode = "Center",
            children = listOf(emptyContainer, child(width = 100f))
        )
        val layout = engineWithMeasurer.calculateLayout(parent, parentBounds)
        val containerBounds = layout[emptyContainer]!!
        assertThat(containerBounds.width).isCloseTo(300f, delta)
    }

    @Test
    fun `empty element with no content collapses to zero in flow`() {
        val emptyElement = UIElement(
            type = ElementType("Group"),
            id = null,
            properties = PropertyMap.of(*emptyArray<Pair<String, PropertyValue>>())
        )
        val parent = group(
            layoutMode = "Center",
            children = listOf(emptyElement, child(width = 100f))
        )
        val layout = engineWithMeasurer.calculateLayout(parent, parentBounds)
        val emptyBounds = layout[emptyElement]!!
        assertThat(emptyBounds.width).isCloseTo(0f, delta)
    }

    // --- Container intrinsic measurement (GAP-L15) ---

    private val containerAwareMeasurer = object : ContentMeasurer {
        override fun measureIntrinsicSize(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
            val text = (element.getProperty("Text") as? PropertyValue.Text)?.value
            if (text != null) {
                return when (axis) {
                    Axis.HORIZONTAL -> text.length * 10f
                    Axis.VERTICAL -> 20f
                }
            }
            val layoutMode = (element.getProperty("LayoutMode") as? PropertyValue.Text)?.value
            if (layoutMode != null && element.children.isNotEmpty()) {
                val unconstrainedSize = 100000f
                val measureBounds = when (axis) {
                    Axis.HORIZONTAL -> Rect(0f, 0f, unconstrainedSize, crossAxisSize)
                    Axis.VERTICAL -> Rect(0f, 0f, crossAxisSize, unconstrainedSize)
                }
                val tempEngine = LayoutEngine(SchemaRegistry.default(), this)
                val tempResults = tempEngine.calculateLayout(element, measureBounds)
                val childBounds = element.children.mapNotNull { tempResults[it]?.bounds }
                if (childBounds.isEmpty()) return 0f
                return when (axis) {
                    Axis.HORIZONTAL -> {
                        val minX = childBounds.minOf { it.x }
                        val maxX = childBounds.maxOf { it.x + it.width }
                        maxX - minX
                    }
                    Axis.VERTICAL -> {
                        val minY = childBounds.minOf { it.y }
                        val maxY = childBounds.maxOf { it.y + it.height }
                        maxY - minY
                    }
                }
            }
            return 0f
        }
    }

    private val engineWithContainerMeasurer = LayoutEngine(SchemaRegistry.default(), containerAwareMeasurer)

    @Test
    fun `unsized group with LayoutMode in flow uses children bounding box as intrinsic size`() {
        val innerGroup = group(
            layoutMode = "Center",
            children = listOf(child(width = 50f), child(width = 50f))
        )
        val parent = group(
            layoutMode = "Center",
            children = listOf(innerGroup, child(width = 80f))
        )
        val layout = engineWithContainerMeasurer.calculateLayout(parent, parentBounds)
        val innerBounds = layout[innerGroup]!!
        assertThat(innerBounds.width).isCloseTo(100f, delta)
    }
}
