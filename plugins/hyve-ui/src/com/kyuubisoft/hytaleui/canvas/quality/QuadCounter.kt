// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.quality

import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue

/**
 * Approximate per-element quad cost for the Hytale UI renderer. The
 * engine has a hard 32768-quad ceiling per page (pitfall
 * `quad-limit-pages`); when authoring a complex HUD/inventory the user
 * has no visible signal as they approach that ceiling. This counter is
 * what drives the "X / 32 768 quads" performance-budget chip in the
 * canvas chrome.
 *
 * Heuristic, not a true GL counter:
 *  - 1 quad per visible Group, Label, Button, etc.
 *  - +N for ItemGrid (cells)
 *  - +1 per character if Text property present and FontSize > 0
 *  - +N for nine-slice (border patches = +9)
 *
 * Counts upper-bound — engineers will calibrate against profiler output
 * over time. The point is to flag "you just doubled the count" not to
 * predict GL draws to single-quad precision.
 */
object QuadCounter {
    const val PITFALL_LIMIT: Int = 32768

    /** Sum of approximate quad cost across every visible descendant of [root]. */
    fun estimate(root: UIElement?): Int {
        if (root == null) return 0
        var total = 0
        root.visitDescendants { el ->
            if (!el.metadata.visible) return@visitDescendants
            total += quadCost(el)
        }
        return total
    }

    private fun quadCost(el: UIElement): Int {
        var n = 1  // background quad
        // Text contributes one quad per glyph
        val text = el.getProperty("Text")
        if (text is PropertyValue.Text) {
            n += text.value.length
        } else if (text is PropertyValue.LocalizedText) {
            // Localised strings aren't resolved at edit time; use a flat estimate.
            n += 16
        }
        // Nine-slice background — count 9 patches instead of 1
        val bg = el.getProperty("Background")
        if (bg is PropertyValue.Tuple && bg.values.containsKey("Border")) n += 8
        // ItemGrid rows × cols
        if (el.type.value == "ItemGrid") {
            val rows = (el.getProperty("Rows") as? PropertyValue.Number)?.value?.toInt() ?: 0
            val cols = (el.getProperty("Columns") as? PropertyValue.Number)?.value?.toInt() ?: 0
            n += rows * cols
        }
        return n
    }
}
