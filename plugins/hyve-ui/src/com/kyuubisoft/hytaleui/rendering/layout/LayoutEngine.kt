// Contract: CanvasState feeds resolved tree from VariableAwareParser --
// all @refs/expressions are concrete values (DL-001)
package com.kyuubisoft.hytaleui.rendering.layout

import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue
import com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension
import com.kyuubisoft.hytaleui.core.domain.anchor.AnchorValue
import com.kyuubisoft.hytaleui.rendering.painter.resolveStyleToTuple
import com.kyuubisoft.hytaleui.schema.SchemaRegistry

/**
 * Padding values extracted from a Padding property tuple.
 * Supports: (Full: N), (Horizontal: N, Vertical: N), (Left: N, Right: N, Top: N, Bottom: N)
 */
private data class PaddingValues(
    val left: Float = 0f,
    val right: Float = 0f,
    val top: Float = 0f,
    val bottom: Float = 0f
)

/**
 * Resolve a property from an element, falling back to the Style tuple.
 * In Hytale, style references like $C.@Container carry layout properties
 * (LayoutMode, Padding, Spacing, etc.) inside the resolved Style tuple.
 */
private fun resolveProperty(element: UIElement, name: String): PropertyValue? {
    element.getProperty(name)?.let { return it }
    val styleTuple = resolveStyleToTuple(element.getProperty("Style")) ?: return null
    return styleTuple.values[name]
}

/**
 * Read padding from an element's Padding property.
 * Supports shorthand forms: Full, Horizontal, Vertical.
 */
private fun readPadding(element: UIElement): PaddingValues {
    val padding = resolveStyleToTuple(resolveProperty(element, "Padding")) ?: return PaddingValues()
    val values = padding.values

    fun findFloat(key: String): Float? =
        values.entries.find { it.key.equals(key, ignoreCase = true) }
            ?.value?.let { (it as? PropertyValue.Number)?.value?.toFloat() }

    val full = findFloat("Full")
    if (full != null) return PaddingValues(full, full, full, full)

    val horizontal = findFloat("Horizontal") ?: 0f
    val vertical = findFloat("Vertical") ?: 0f

    return PaddingValues(
        left = findFloat("Left") ?: horizontal,
        right = findFloat("Right") ?: horizontal,
        top = findFloat("Top") ?: vertical,
        bottom = findFloat("Bottom") ?: vertical
    )
}

/**
 * Apply padding to a Rect, shrinking the content area.
 */
private fun Rect.inset(padding: PaddingValues): Rect {
    // Negative padding values are clamped to 0. In Hytale they counteract parent
    // template padding on a different element; within a single element's inset
    // they should not expand the content area outward.
    val l = padding.left.coerceAtLeast(0f)
    val t = padding.top.coerceAtLeast(0f)
    val r = padding.right.coerceAtLeast(0f)
    val b = padding.bottom.coerceAtLeast(0f)
    return Rect(
        x = x + l,
        y = y + t,
        width = (width - l - r).coerceAtLeast(0f),
        height = (height - t - b).coerceAtLeast(0f)
    )
}

/** All layout modes that position children automatically */
private val MANAGED_LAYOUT_MODES = setOf(
    "Top", "Left", "Right", "Bottom", "Middle", "Center",
    "TopScrolling", "BottomScrolling", "LeftScrolling", "RightScrolling",
    "Full", "CenterMiddle", "MiddleCenter", "LeftCenterWrap"
)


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

/** Flow-based layout modes (children flow in a direction with alignment) */
private val FLOW_LAYOUT_MODES = FLOW_CONFIGS.keys

/**
 * Layout engine that calculates absolute pixel bounds for UI elements.
 * Works exclusively with abstract element types from the abstraction layer.
 *
 * Supports:
 * - Anchor-based positioning (absolute and relative)
 * - LayoutMode: Top (vertical stack, top-to-bottom)
 * - LayoutMode: Bottom (vertical stack, bottom-to-top)
 * - LayoutMode: Left (horizontal stack, left-to-right)
 * - LayoutMode: Right (horizontal stack, right-to-left)
 * - LayoutMode: Middle / Center (centered children)
 * - Padding on containers
 * - FlexWeight distribution for stack layouts
 *
 * Key Design:
 * - Works with ABSTRACT types (ScrollView, Button, etc.) not format-specific types
 * - No .ui format knowledge - that's in the parser/exporter layers
 * - Recursive layout calculation for nested elements
 */
class LayoutEngine(
    private val schema: SchemaRegistry,
    private val contentMeasurer: ContentMeasurer? = null
) {
    /**
     * Calculate bounds for an element and all its children.
     *
     * Uses IdentityHashMap for O(1) lookup performance. Regular HashMap with UIElement keys
     * would be O(n) per lookup because UIElement is a data class with recursive equals/hashCode.
     *
     * @param element The UI element to calculate bounds for
     * @param parentBounds The parent container's bounds
     * @return Map of element to calculated bounds (uses reference equality)
     */
    fun calculateLayout(
        element: UIElement,
        parentBounds: Rect = Rect.screen()
    ): Map<UIElement, ElementBounds> {
        // Use IdentityHashMap for O(1) lookups based on reference equality
        // This is critical because UIElement is a data class with potentially deep children,
        // and standard HashMap would compute hashCode() recursively on every lookup
        val results = java.util.IdentityHashMap<UIElement, ElementBounds>()
        calculateElementBounds(element, parentBounds, results)
        return results
    }

    /**
     * Calculate bounds for a single element (without children).
     *
     * @param element The UI element
     * @param parentBounds The parent container's bounds
     * @return Calculated bounds
     */
    fun calculateBounds(
        element: UIElement,
        parentBounds: Rect,
        siblings: List<UIElement> = emptyList()
    ): ElementBounds {
        // Check if element has LayoutMode property (direct or via Style tuple)
        val layoutMode = resolveProperty(element, "LayoutMode") as? PropertyValue.Text

        val anchorProp = element.getProperty("Anchor") as? PropertyValue.Anchor
            ?: tryConvertTupleToAnchor(element.getProperty("Anchor"))

        val bounds = when {
            layoutMode?.value in FLOW_LAYOUT_MODES -> {
                if (anchorProp != null) AnchorCalculator.calculateBounds(anchorProp.anchor, parentBounds)
                else parentBounds
            }
            layoutMode?.value == "Full" || layoutMode?.value == "LeftCenterWrap" -> {
                if (anchorProp != null) AnchorCalculator.calculateBounds(anchorProp.anchor, parentBounds)
                else parentBounds
            }
            else -> {
                if (anchorProp != null) {
                    AnchorCalculator.calculateBounds(anchorProp.anchor, parentBounds)
                } else {
                    parentBounds
                }
            }
        }

        // Apply MinWidth/MaxWidth constraints
        val minWidth = (resolveProperty(element, "MinWidth") as? PropertyValue.Number)?.value?.toFloat()
        val maxWidth = (resolveProperty(element, "MaxWidth") as? PropertyValue.Number)?.value?.toFloat()
        val clampedBounds = if (minWidth != null || maxWidth != null) {
            val currentWidth = bounds.width
            val newWidth = currentWidth
                .let { w -> if (minWidth != null && w < minWidth) minWidth else w }
                .let { w -> if (maxWidth != null && w > maxWidth) maxWidth else w }
            if (newWidth != currentWidth) {
                Rect(bounds.x, bounds.y, newWidth, bounds.height)
            } else bounds
        } else bounds

        return ElementBounds(
            elementId = element.id,
            bounds = clampedBounds,
            visible = element.metadata.visible
        )
    }

    /**
     * Recursively calculate bounds for an element and all its children.
     */
    private fun calculateElementBounds(
        element: UIElement,
        parentBounds: Rect,
        results: MutableMap<UIElement, ElementBounds>
    ) {
        // Calculate bounds for this element
        val bounds = calculateBounds(element, parentBounds)
        results[element] = bounds

        // If element is a container with LayoutMode (direct or via Style), children stack/flow
        val layoutMode = (resolveProperty(element, "LayoutMode") as? PropertyValue.Text)?.value
        if (layoutMode != null && layoutMode in MANAGED_LAYOUT_MODES) {
            // Apply padding to get the content area for children
            val padding = readPadding(element)
            val contentArea = bounds.bounds.inset(padding)

            if (layoutMode in FLOW_LAYOUT_MODES) {
                layoutFlowChildren(element, layoutMode, contentArea, results)
            } else if (layoutMode == "LeftCenterWrap") {
                layoutWrapChildren(element, contentArea, results)
            } else if (layoutMode == "Full") {
                element.children.forEach { child ->
                    calculateElementBounds(child, contentArea, results)
                }
            }
        } else {
            // No layout mode - children use anchor-based positioning relative to this element
            // Still apply padding for non-layout containers
            val padding = readPadding(element)
            val contentArea = bounds.bounds.inset(padding)
            element.children.forEach { child ->
                calculateElementBounds(child, contentArea, results)
            }
        }
    }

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
            var flexWeight = (child.getProperty("FlexWeight") as? PropertyValue.Number)?.value?.toFloat() ?: 0f
            val childAnchor = child.getProperty("Anchor") as? PropertyValue.Anchor
                ?: tryConvertTupleToAnchor(child.getProperty("Anchor"))

            var fixedSize = if (flexWeight > 0f) {
                0f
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

            // Children without explicit size: try content measurement, then flex fill.
            // Empty elements (no children, no layout mode, no text) collapse to 0 —
            // they contribute nothing to the flow, matching Hytale's behavior.
            if (fixedSize == 0f && flexWeight == 0f) {
                val axis = if (isVertical) Axis.VERTICAL else Axis.HORIZONTAL
                val crossAxisSpace = if (isVertical) contentArea.width else contentArea.height
                val measured = contentMeasurer?.measureIntrinsicSize(child, axis, crossAxisSpace) ?: 0f
                if (measured > 0f) {
                    fixedSize = measured
                } else {
                    // Only collapse empty Groups with no children and no LayoutMode.
                    // Other element types (ItemGrid, Button, ProgressBar, etc.) have
                    // intrinsic content even without parsed children — they flex-fill.
                    val isEmptyGroup = child.type.value.equals("Group", ignoreCase = true)
                        && child.children.isEmpty()
                        && (resolveProperty(child, "LayoutMode") as? PropertyValue.Text)?.value == null
                    if (!isEmptyGroup) {
                        flexWeight = 1f
                    }
                    // else: empty group with no content → collapse to 0
                }
            }

            ChildInfo(child, fixedSize, flexWeight)
        }

        val totalMargins = childInfos.sumOf { (child, _, _) ->
            val childAnchor = (child.getProperty("Anchor") as? PropertyValue.Anchor)?.anchor
            val (before, after) = extractFlowMargins(childAnchor, isVertical, contentArea)
            (before + after).toDouble()
        }.toFloat()

        val totalFixed = childInfos.sumOf { it.fixedSize.toDouble() }.toFloat()
        val totalWeight = childInfos.sumOf { it.flexWeight.toDouble() }.toFloat()
        val totalSpacing = if (childInfos.size > 1) spacing * (childInfos.size - 1) else 0f
        val remainingSpace = (totalSpace - totalFixed - totalSpacing - totalMargins).coerceAtLeast(0f)

        // Pass 2: place children forward (always in document order)
        var currentOffset = 0f

        childInfos.forEach { (child, fixedSize, flexWeight) ->
            val childAnchorProp = child.getProperty("Anchor") as? PropertyValue.Anchor
                ?: tryConvertTupleToAnchor(child.getProperty("Anchor"))
            val childAnchor = childAnchorProp?.anchor
            val (beforeMargin, afterMargin) = extractFlowMargins(childAnchor, isVertical, contentArea)

            currentOffset += beforeMargin

            val childSize = if (flexWeight > 0f && totalWeight > 0f) {
                remainingSpace * (flexWeight / totalWeight)
            } else {
                fixedSize
            }

            // Build slot rect: flow-axis from placement, cross-axis from content area
            val slotRect = if (isVertical) {
                Rect(contentArea.x, contentArea.y + currentOffset, contentArea.width, childSize)
            } else {
                Rect(contentArea.x + currentOffset, contentArea.y, childSize, contentArea.height)
            }

            // Resolve cross-axis via AnchorCalculator (flow-axis fields nulled)
            val crossAnchor = crossAxisOnlyAnchor(childAnchor, isVertical)
            val crossBounds = AnchorCalculator.calculateBounds(crossAnchor, slotRect)

            // Compose final rect
            var finalRect = if (isVertical) {
                Rect(crossBounds.x, slotRect.y, crossBounds.width, slotRect.height)
            } else {
                Rect(slotRect.x, crossBounds.y, slotRect.width, crossBounds.height)
            }

            // For cross-axis centering: shrink-wrap children without explicit cross dimension
            // so that Pass 3 can shift them to the center instead of them filling the parent
            if (config.crossAlign == Alignment.CENTER) {
                val hasCrossDim = if (isVertical) {
                    childAnchor?.width != null || (childAnchor?.left != null && childAnchor?.right != null)
                } else {
                    childAnchor?.height != null || (childAnchor?.top != null && childAnchor?.bottom != null)
                }
                if (!hasCrossDim) {
                    val crossAxis = if (isVertical) Axis.HORIZONTAL else Axis.VERTICAL
                    val mainSize = if (isVertical) finalRect.height else finalRect.width
                    val measured = contentMeasurer?.measureIntrinsicSize(child, crossAxis, mainSize)
                    if (measured != null && measured > 0f) {
                        val parentCross = if (isVertical) contentArea.width else contentArea.height
                        val clamped = measured.coerceAtMost(parentCross)
                        finalRect = if (isVertical) {
                            Rect(contentArea.x, finalRect.y, clamped, finalRect.height)
                        } else {
                            Rect(finalRect.x, contentArea.y, finalRect.width, clamped)
                        }
                    }
                }
            }

            // Apply MinWidth/MaxWidth constraints
            val minWidth = (resolveProperty(child, "MinWidth") as? PropertyValue.Number)?.value?.toFloat()
            val maxWidth = (resolveProperty(child, "MaxWidth") as? PropertyValue.Number)?.value?.toFloat()
            val constrainedRect = if (minWidth != null || maxWidth != null) {
                val w = finalRect.width
                    .let { w -> if (minWidth != null && w < minWidth) minWidth else w }
                    .let { w -> if (maxWidth != null && w > maxWidth) maxWidth else w }
                if (w != finalRect.width) Rect(finalRect.x, finalRect.y, w, finalRect.height)
                else finalRect
            } else finalRect

            // Store bounds
            val elementBounds = ElementBounds(
                elementId = child.id,
                bounds = constrainedRect,
                visible = child.metadata.visible
            )
            results[child] = elementBounds

            // Recurse into children
            val childLayoutMode = (resolveProperty(child, "LayoutMode") as? PropertyValue.Text)?.value
            if (childLayoutMode != null && childLayoutMode in MANAGED_LAYOUT_MODES) {
                val childPadding = readPadding(child)
                val childContentArea = constrainedRect.inset(childPadding)
                if (childLayoutMode in FLOW_LAYOUT_MODES) {
                    layoutFlowChildren(child, childLayoutMode, childContentArea, results)
                } else if (childLayoutMode == "LeftCenterWrap") {
                    layoutWrapChildren(child, childContentArea, results)
                } else if (childLayoutMode == "Full") {
                    child.children.forEach { grandchild ->
                        calculateElementBounds(grandchild, childContentArea, results)
                    }
                }
            } else {
                val childPadding = readPadding(child)
                val childContentArea = constrainedRect.inset(childPadding)
                child.children.forEach { grandchild ->
                    calculateElementBounds(grandchild, childContentArea, results)
                }
            }

            currentOffset += childSize + afterMargin
            if (spacing > 0f) currentOffset += spacing
        }

        // Pass 3: calculate alignment offsets and shift descendants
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
            val childBounds = element.children.mapNotNull { results[it]?.bounds }
            if (childBounds.isEmpty()) {
                0f
            } else if (isVertical) {
                val minX = childBounds.minOf { it.x }
                val maxX = childBounds.maxOf { it.right }
                val currentCenter = (minX + maxX) / 2f
                val desiredCenter = contentArea.x + contentArea.width / 2f
                desiredCenter - currentCenter
            } else {
                val minY = childBounds.minOf { it.y }
                val maxY = childBounds.maxOf { it.bottom }
                val currentCenter = (minY + maxY) / 2f
                val desiredCenter = contentArea.y + contentArea.height / 2f
                desiredCenter - currentCenter
            }
        } else {
            0f
        }

        val dx = if (isVertical) crossOffset else primaryOffset
        val dy = if (isVertical) primaryOffset else crossOffset

        if (dx != 0f || dy != 0f) {
            element.children.forEach { child ->
                shiftBoundsRecursive(child, dx, dy, results)
            }
        }
    }

    /**
     * Layout children in LeftCenterWrap mode: horizontal flow with row wrapping.
     * Children flow left-to-right. When total width exceeds container, wrap to next row.
     * Each row is vertically centered.
     */
    private fun layoutWrapChildren(
        element: UIElement,
        contentArea: Rect,
        results: MutableMap<UIElement, ElementBounds>
    ) {
        // Measure all children first
        data class ChildMeasure(val child: UIElement, val width: Float, val height: Float)
        val measured = element.children.map { child ->
            val childAnchor = child.getProperty("Anchor") as? PropertyValue.Anchor
            val w = childAnchor?.anchor?.width?.let {
                when (it) { is AnchorDimension.Absolute -> it.pixels; is AnchorDimension.Relative -> it.ratio * contentArea.width }
            } ?: 0f
            val h = childAnchor?.anchor?.height?.let {
                when (it) { is AnchorDimension.Absolute -> it.pixels; is AnchorDimension.Relative -> it.ratio * contentArea.height }
            } ?: 0f
            ChildMeasure(child, w, h)
        }

        // Group into rows
        val rows = mutableListOf<MutableList<ChildMeasure>>()
        var currentRow = mutableListOf<ChildMeasure>()
        var currentRowWidth = 0f

        for (cm in measured) {
            if (currentRowWidth + cm.width > contentArea.width && currentRow.isNotEmpty()) {
                rows.add(currentRow)
                currentRow = mutableListOf()
                currentRowWidth = 0f
            }
            currentRow.add(cm)
            currentRowWidth += cm.width
        }
        if (currentRow.isNotEmpty()) rows.add(currentRow)

        // Position rows, vertically centering each child within its row
        var currentY = contentArea.y
        for (row in rows) {
            val rowHeight = row.maxOfOrNull { it.height } ?: 0f
            var currentX = contentArea.x
            for (cm in row) {
                val childY = currentY + (rowHeight - cm.height) / 2f
                calculateElementBounds(cm.child, Rect(currentX, childY, cm.width, cm.height), results)
                currentX += cm.width
            }
            currentY += rowHeight
        }
    }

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

    /**
     * Fallback: try converting a Tuple property to a PropertyValue.Anchor.
     * Handles cases where spread syntax (e.g., ...@Anchor) prevented the parser
     * from creating a proper Anchor during initial parse.
     */
    private fun tryConvertTupleToAnchor(prop: PropertyValue?): PropertyValue.Anchor? {
        val tuple = prop as? PropertyValue.Tuple ?: return null
        val anchorKeys = setOf("Left", "Top", "Right", "Bottom", "Width", "Height", "Horizontal", "Vertical")
        if (!tuple.values.keys.any { it in anchorKeys }) return null

        fun getDim(key: String): AnchorDimension? = when (val v = tuple.values[key]) {
            is PropertyValue.Number -> AnchorDimension.Absolute(v.value.toFloat())
            is PropertyValue.Percent -> AnchorDimension.Relative(v.ratio.toFloat())
            else -> null
        }
        fun getFill(key: String): AnchorDimension? = when (val v = tuple.values[key]) {
            is PropertyValue.Number -> AnchorDimension.Relative(v.value.toFloat().coerceIn(0f, 1f))
            is PropertyValue.Percent -> AnchorDimension.Relative(v.ratio.toFloat().coerceIn(0f, 1f))
            else -> null
        }

        return PropertyValue.Anchor(AnchorValue(
            left = getDim("Left"), top = getDim("Top"),
            right = getDim("Right"), bottom = getDim("Bottom"),
            width = getDim("Width") ?: getFill("Horizontal"),
            height = getDim("Height") ?: getFill("Vertical")
        ))
    }

    private fun resolveMargin(dimension: AnchorDimension?, totalSize: Float): Float {
        return when (dimension) {
            is AnchorDimension.Absolute -> dimension.pixels
            is AnchorDimension.Relative -> dimension.ratio * totalSize
            null -> 0f
        }
    }

    private fun extractFlowMargins(anchor: AnchorValue?, isVertical: Boolean, contentArea: Rect): Pair<Float, Float> {
        if (anchor == null) return 0f to 0f
        return if (isVertical) {
            resolveMargin(anchor.top, contentArea.height) to resolveMargin(anchor.bottom, contentArea.height)
        } else {
            resolveMargin(anchor.left, contentArea.width) to resolveMargin(anchor.right, contentArea.width)
        }
    }

    private fun crossAxisOnlyAnchor(anchor: AnchorValue?, isVertical: Boolean): AnchorValue {
        if (anchor == null) return AnchorValue()
        return if (isVertical) {
            anchor.copy(top = null, bottom = null, height = null)
        } else {
            anchor.copy(left = null, right = null, width = null)
        }
    }

    companion object {
        /** Set of layout mode values that manage child positioning */
        val MANAGED_MODES = MANAGED_LAYOUT_MODES

        /** Set of flow layout modes where children flow in a direction */
        val FLOW_MODES = FLOW_LAYOUT_MODES
    }
}
