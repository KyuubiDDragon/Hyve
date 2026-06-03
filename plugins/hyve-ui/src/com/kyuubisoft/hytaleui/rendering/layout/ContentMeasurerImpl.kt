package com.kyuubisoft.hytaleui.rendering.layout

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue
import com.kyuubisoft.hytaleui.rendering.painter.resolveStyleToTuple
import com.kyuubisoft.hytaleui.schema.SchemaRegistry

/**
 * Measures intrinsic content size for UI elements using Compose TextMeasurer
 * and game fonts loaded from Assets.zip.
 *
 * Layout operates in game pixel space (zoom = 1). CanvasPainter applies
 * zoom during rendering only.
 */
class ContentMeasurerImpl(
    private val textMeasurer: TextMeasurer,
    private val fontResolver: (fontName: String, bold: Boolean) -> FontFamily
) : ContentMeasurer {

    override fun measureIntrinsicSize(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
        val typeName = element.type.value.lowercase()
        return when {
            typeName == "label" || typeName == "hotkeylabel" -> measureLabel(element, axis, crossAxisSize)
            typeName == "itemgrid" -> measureItemGrid(element, axis)
            typeName in INPUT_ELEMENT_TYPES -> measureInputElement(element, axis)
            element.children.isNotEmpty() -> measureContainer(element, axis, crossAxisSize)
            else -> 0f
        }
    }

    /** Input elements have default intrinsic heights matching the game's UI conventions. */
    private fun measureInputElement(element: UIElement, axis: Axis): Float {
        if (axis == Axis.VERTICAL) return DEFAULT_INPUT_HEIGHT
        return 0f // Width is typically explicit via Anchor
    }

    /** Measure an ItemGrid's intrinsic size from SlotsPerRow, SlotSize, SlotSpacing. */
    private fun measureItemGrid(element: UIElement, axis: Axis): Float {
        val styleTuple = resolveStyleToTuple(element.getProperty("Style"))
        val style = styleTuple?.values

        val slotSize = (style?.get("SlotSize") as? PropertyValue.Number)?.value?.toFloat() ?: 72f
        val slotSpacing = (style?.get("SlotSpacing") as? PropertyValue.Number)?.value?.toFloat() ?: 4f
        val slotsPerRow = (element.getProperty("SlotsPerRow") as? PropertyValue.Number)?.value?.toInt() ?: 4

        return when (axis) {
            Axis.HORIZONTAL -> slotsPerRow * slotSize + (slotsPerRow - 1).coerceAtLeast(0) * slotSpacing
            Axis.VERTICAL -> 0f // Row count depends on runtime slot data — can't measure
        }
    }

    /**
     * Measure a container's intrinsic size using bottom-up aggregation.
     *
     * Instead of laying out in unconstrained space (which fails because children
     * fill the unconstrained bound), compute sizes directly from children:
     * - Flow direction: sum of children's sizes + margins + spacing
     * - Cross direction: max of children's intrinsic sizes
     */
    private fun measureContainer(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
        val layoutMode = resolveLayoutMode(element) ?: return 0f
        if (element.children.isEmpty()) return 0f

        val isFlowVertical = VERTICAL_FLOW_MODES.contains(layoutMode)
        val isFlowHorizontal = HORIZONTAL_FLOW_MODES.contains(layoutMode)
        if (!isFlowVertical && !isFlowHorizontal) return 0f

        val padding = readPaddingValues(element)

        val measuringFlowAxis = (axis == Axis.VERTICAL && isFlowVertical) ||
                (axis == Axis.HORIZONTAL && isFlowHorizontal)

        if (measuringFlowAxis) {
            // Measuring along the flow direction: sum children's sizes + margins + spacing
            val spacing = (resolveProperty(element, "Spacing") as? PropertyValue.Number)
                ?.value?.toFloat() ?: 0f
            var total = 0f
            element.children.forEachIndexed { index, child ->
                val childAnchor = (child.getProperty("Anchor") as? PropertyValue.Anchor)?.anchor
                val childSize = childSizeOnAxis(child, childAnchor, axis, crossAxisSize)
                val (before, after) = childFlowMargins(childAnchor, axis)
                total += before + childSize + after
                if (index < element.children.size - 1 && spacing > 0f) total += spacing
            }
            return total + paddingOnAxis(padding, axis)
        } else {
            // Measuring cross-axis: max of children's intrinsic sizes on this axis
            var maxSize = 0f
            for (child in element.children) {
                val childAnchor = (child.getProperty("Anchor") as? PropertyValue.Anchor)?.anchor
                val childSize = childSizeOnAxis(child, childAnchor, axis, crossAxisSize)
                if (childSize > maxSize) maxSize = childSize
            }
            return maxSize + paddingOnAxis(padding, axis)
        }
    }

    /** Get a child's size on an axis: explicit anchor dimension, or recursive intrinsic measurement. */
    private fun childSizeOnAxis(
        child: UIElement, anchor: com.kyuubisoft.hytaleui.core.domain.anchor.AnchorValue?,
        axis: Axis, crossAxisSize: Float
    ): Float {
        // Check for explicit size in anchor
        val dim = if (axis == Axis.HORIZONTAL) anchor?.width else anchor?.height
        if (dim != null) {
            return when (dim) {
                is com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension.Absolute -> dim.pixels
                is com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension.Relative -> dim.ratio * crossAxisSize
            }
        }
        // Check for FlexWeight — flex children don't contribute fixed intrinsic size
        val flex = (child.getProperty("FlexWeight") as? PropertyValue.Number)?.value?.toFloat() ?: 0f
        if (flex > 0f) return 0f
        // Recurse into content measurement
        return measureIntrinsicSize(child, axis, crossAxisSize)
    }

    /** Extract flow-direction margins as deltas. */
    private fun childFlowMargins(
        anchor: com.kyuubisoft.hytaleui.core.domain.anchor.AnchorValue?, axis: Axis
    ): Pair<Float, Float> {
        if (anchor == null) return 0f to 0f
        val (beforeDim, afterDim) = if (axis == Axis.HORIZONTAL) {
            anchor.left to anchor.right
        } else {
            anchor.top to anchor.bottom
        }
        return marginDelta(beforeDim) to marginDelta(afterDim)
    }

    private fun marginDelta(dim: com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension?): Float = when (dim) {
        is com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension.Absolute -> dim.pixels
        is com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension.Relative -> 0f // relative margins need parent size, skip
        null -> 0f
    }

    private fun resolveLayoutMode(element: UIElement): String? {
        (element.getProperty("LayoutMode") as? PropertyValue.Text)?.let { return it.value }
        val styleTuple = resolveStyleToTuple(element.getProperty("Style"))
        return (styleTuple?.values?.get("LayoutMode") as? PropertyValue.Text)?.value
    }

    private fun resolveProperty(element: UIElement, name: String): PropertyValue? {
        element.getProperty(name)?.let { return it }
        val styleTuple = resolveStyleToTuple(element.getProperty("Style"))
        return styleTuple?.values?.get(name)
    }

    private data class PaddingVals(val left: Float, val right: Float, val top: Float, val bottom: Float)

    private fun readPaddingValues(element: UIElement): PaddingVals {
        val padding = resolveStyleToTuple(resolveProperty(element, "Padding")) ?: return PaddingVals(0f, 0f, 0f, 0f)
        val values = padding.values
        fun f(key: String): Float? = values.entries.find { it.key.equals(key, ignoreCase = true) }
            ?.value?.let { (it as? PropertyValue.Number)?.value?.toFloat() }
        val full = f("Full")
        if (full != null) return PaddingVals(full, full, full, full)
        val h = f("Horizontal") ?: 0f
        val v = f("Vertical") ?: 0f
        return PaddingVals(f("Left") ?: h, f("Right") ?: h, f("Top") ?: v, f("Bottom") ?: v)
    }

    private fun paddingOnAxis(p: PaddingVals, axis: Axis): Float = when (axis) {
        Axis.HORIZONTAL -> p.left + p.right
        Axis.VERTICAL -> p.top + p.bottom
    }

    companion object {
        private val HORIZONTAL_FLOW_MODES = setOf(
            "Left", "Center", "Right", "CenterMiddle", "LeftScrolling", "RightScrolling"
        )
        private val VERTICAL_FLOW_MODES = setOf(
            "Top", "Middle", "Bottom", "MiddleCenter", "TopScrolling", "BottomScrolling"
        )

        /** Element types with default intrinsic heights (input controls). */
        private val INPUT_ELEMENT_TYPES = setOf(
            "numberfield", "textfield", "compacttextfield",
            "dropdown", "checkbox", "slider",
            "slidernumberfield", "floatslidernumberfield",
            "codeeditor", "multilinetextfield",
            "colorpicker", "colorpickerdropdown",
            "blockselector", "floatslider"
        )

        /** Default height for input elements (matches game's typical input field height). */
        private const val DEFAULT_INPUT_HEIGHT = 25f
    }

    private fun measureLabel(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
        val text = (element.getProperty("Text") as? PropertyValue.Text)?.value
            ?: return 0f
        if (text.isEmpty()) return 0f

        val styleTuple = resolveStyleToTuple(element.getProperty("Style"))
        val style = styleTuple?.values

        val fontSize = (style?.get("FontSize") as? PropertyValue.Number)?.value?.toFloat() ?: 14f
        val renderBold = (style?.get("RenderBold") as? PropertyValue.Boolean)?.value ?: false
        val renderItalic = (style?.get("RenderItalics") as? PropertyValue.Boolean)?.value ?: false
        val renderUppercase = (style?.get("RenderUppercase") as? PropertyValue.Boolean)?.value ?: false
        val fontName = (style?.get("FontName") as? PropertyValue.Text)?.value ?: ""
        val letterSpacing = (style?.get("LetterSpacing") as? PropertyValue.Number)?.value?.toFloat()

        val displayText = if (renderUppercase) text.uppercase() else text
        val fontFamily = fontResolver(fontName, renderBold)

        val textStyle = TextStyle(
            fontSize = fontSize.sp,
            fontFamily = fontFamily,
            fontWeight = if (renderBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (renderItalic) FontStyle.Italic else FontStyle.Normal,
            letterSpacing = if (letterSpacing != null) letterSpacing.sp
                else androidx.compose.ui.unit.TextUnit.Unspecified
        )

        val constraints = when (axis) {
            Axis.HORIZONTAL -> Constraints(maxWidth = Int.MAX_VALUE)
            Axis.VERTICAL -> Constraints(maxWidth = crossAxisSize.toInt().coerceAtLeast(1))
        }

        val result = textMeasurer.measure(displayText, textStyle, constraints = constraints)

        return when (axis) {
            Axis.HORIZONTAL -> result.size.width.toFloat()
            Axis.VERTICAL -> result.size.height.toFloat()
        }
    }
}
