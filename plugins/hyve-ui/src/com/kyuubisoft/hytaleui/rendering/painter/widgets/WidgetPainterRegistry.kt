// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.rendering.painter.widgets

/**
 * Lookup table for per-widget [WidgetPainter] implementations. The legacy
 * [com.kyuubisoft.hytaleui.rendering.painter.CanvasPainter] consults this
 * registry before falling back to its own monolithic dispatch — widgets
 * that have been migrated win, everything else keeps working unchanged.
 *
 * Register an implementation at construction time of the CanvasPainter or
 * via [register]; nothing here is composable-bound.
 *
 * Process-wide singleton. There's no scenario where two CanvasPainters
 * would want different widget renderers — they all read the same UI tree.
 */
object WidgetPainterRegistry {
    private val painters = mutableMapOf<String, WidgetPainter>()

    fun register(painter: WidgetPainter) {
        painters[painter.widgetType] = painter
    }

    fun get(widgetType: String): WidgetPainter? = painters[widgetType]

    fun clear() {
        painters.clear()
    }

    /** Convenience: register a batch of painters in one call. */
    fun registerAll(vararg list: WidgetPainter) {
        for (p in list) register(p)
    }
}
