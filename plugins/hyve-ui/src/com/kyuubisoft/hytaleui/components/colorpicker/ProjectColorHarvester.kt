// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.colorpicker

import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue

/**
 * Walks a UI element tree and reports every distinct colour value referenced
 * by any property — including colour values nested inside [PropertyValue.Tuple]
 * and [PropertyValue.List] (which is where `Background: (Color: #..., Texture: ...)`
 * patterns hide their picks from a flat scan).
 *
 * Output is stable: same input tree, same order. Caller pushes the result
 * into [ProjectColorPalette.setFromDocument].
 */
object ProjectColorHarvester {
    /**
     * Returns the collected colour strings in `#RRGGBB[AA]` form, deduped
     * case-insensitively while preserving first-seen order.
     */
    fun harvest(root: UIElement?): List<String> {
        if (root == null) return emptyList()
        val out = LinkedHashSet<String>()
        visit(root, out)
        return out.toList()
    }

    private fun visit(element: UIElement, sink: LinkedHashSet<String>) {
        for ((_, value) in element.properties.entries()) {
            collect(value, sink)
        }
        for (child in element.children) {
            visit(child, sink)
        }
    }

    private fun collect(value: PropertyValue, sink: LinkedHashSet<String>) {
        when (value) {
            is PropertyValue.Color -> {
                val alpha = value.alpha
                val hex = if (alpha == null || alpha >= 0.995f) {
                    value.hex.lowercase()
                } else {
                    val a = ((alpha * 255f) + 0.5f).toInt().coerceIn(0, 255)
                    value.hex.lowercase() + a.toString(16).padStart(2, '0')
                }
                sink.add(hex)
            }
            is PropertyValue.Tuple -> value.values.values.forEach { collect(it, sink) }
            is PropertyValue.List -> value.values.forEach { collect(it, sink) }
            is PropertyValue.Spread -> collect(value.value, sink)
            is PropertyValue.Expression -> {
                collect(value.left, sink)
                collect(value.right, sink)
            }
            else -> Unit
        }
    }
}
