// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.rendering.painter.widgets

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.kyuubisoft.hytaleui.canvas.CanvasState
import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue
import com.kyuubisoft.hytaleui.rendering.layout.ElementBounds
import com.kyuubisoft.hytaleui.rendering.painter.PainterStyles

/**
 * First fully-extracted [WidgetPainter] — paints `Divider` elements as a
 * 1-px line in the element's foreground colour (defaults to
 * [PainterStyles.DEFAULT_BORDER]). Demonstrates the migration shape that
 * the rest of the widget zoo will follow:
 *  - reads only from `element.getProperty(...)` (no painter-private state),
 *  - reaches into [WidgetPainterContext] for shared services,
 *  - emits draw calls against the supplied [androidx.compose.ui.geometry.Offset]/
 *    [androidx.compose.ui.geometry.Size] in *screen space* (caller projects
 *    canvas → screen).
 */
class DividerWidgetPainter : WidgetPainter {
    override val widgetType: String = "Divider"

    override fun DrawScope.draw(
        element: UIElement,
        bounds: ElementBounds,
        state: CanvasState,
        context: WidgetPainterContext,
    ) {
        val zoom = state.zoom.value
        val pan = state.panOffset.value
        val sx = bounds.x * zoom + pan.x
        val sy = bounds.y * zoom + pan.y
        val sw = bounds.width * zoom
        val sh = bounds.height * zoom

        val colorProp = element.getProperty("Color")
        val color = when (colorProp) {
            is PropertyValue.Color -> com.kyuubisoft.hytaleui.components.colorpicker.parseHexColor(
                colorProp.hex,
                PainterStyles.DEFAULT_BORDER,
            ).copy(alpha = colorProp.alpha ?: 1f)
            else -> PainterStyles.DEFAULT_BORDER
        }

        // Decide orientation: tall + thin → vertical; wide + short → horizontal.
        if (sh > sw) {
            val x = sx + sw / 2f
            drawLine(color, Offset(x, sy), Offset(x, sy + sh), strokeWidth = 1f)
        } else {
            val y = sy + sh / 2f
            drawLine(color, Offset(sx, y), Offset(sx + sw, y), strokeWidth = 1f)
        }

        // Avoid an "unused param" warning while keeping the type in the signature
        // — future widgets need `Size` for non-line drawing.
        @Suppress("UNUSED_VARIABLE") val _hint: Size = Size(sw, sh)
    }
}
