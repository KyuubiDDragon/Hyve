// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.rendering.painter.widgets

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import com.kyuubisoft.hytaleui.canvas.CanvasState
import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.rendering.layout.ElementBounds
import com.kyuubisoft.hytaleui.services.assets.AssetLoader
import com.kyuubisoft.hytaleui.services.assets.GameFontLoader
import com.kyuubisoft.hytaleui.services.items.ItemRegistry

/**
 * Per-widget render dispatch interface. Each widget kind (Label, Image, …)
 * gets one implementation that paints itself given canvas-space bounds plus
 * the [WidgetPainterContext] for shared services (font/asset/item resolution
 * + the text measurer cache).
 *
 * Phase E1 introduces this interface as the foundation for splitting the
 * 3.8 KLoC [com.kyuubisoft.hytaleui.rendering.painter.CanvasPainter] into
 * ~15 widget-sized files. The legacy painter remains the authority for
 * widgets that haven't been migrated yet — see
 * [com.kyuubisoft.hytaleui.rendering.painter.CanvasPainter.draw] for the
 * dispatch table that prefers a [WidgetPainter] when one exists.
 */
interface WidgetPainter {
    /** Identifier used to look this painter up in the dispatch table. */
    val widgetType: String

    fun DrawScope.draw(
        element: UIElement,
        bounds: ElementBounds,
        state: CanvasState,
        context: WidgetPainterContext,
    )
}

/**
 * Shared services injected into every [WidgetPainter]. Mirrors the
 * constructor arguments of the legacy [com.kyuubisoft.hytaleui.rendering.painter.CanvasPainter]
 * so a per-widget extraction can drop in without touching call-sites.
 */
data class WidgetPainterContext(
    val textMeasurer: TextMeasurer,
    val assetLoader: AssetLoader? = null,
    val itemRegistry: ItemRegistry? = null,
    val gameFontLoader: GameFontLoader? = null,
)
