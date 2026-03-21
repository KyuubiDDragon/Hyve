package com.hyve.ui.rendering.layout

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.hyve.ui.core.domain.elements.UIElement
import com.hyve.ui.core.domain.properties.PropertyValue
import com.hyve.ui.rendering.painter.resolveStyleToTuple
import com.hyve.ui.schema.SchemaRegistry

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
            // Container measurement disabled: the "unconstrained space" approach fails
            // when children fill parent on the measured axis (returns 100000px instead of
            // intrinsic size). Unsized containers fall back to implicit flex for now.
            else -> 0f
        }
    }

    private fun measureContainer(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
        val layoutMode = (element.getProperty("LayoutMode") as? PropertyValue.Text)?.value
            ?: run {
                val styleTuple = resolveStyleToTuple(element.getProperty("Style"))
                (styleTuple?.values?.get("LayoutMode") as? PropertyValue.Text)?.value
            }
        if (layoutMode == null) return 0f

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
