// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.colorpicker

import androidx.compose.runtime.mutableStateListOf

/**
 * Project-wide palette: every `PropertyValue.Color` found in the currently
 * open document. Refreshed by the editor on document load and after each
 * applied edit (debounced upstream). One-tap restores a colour in the picker.
 *
 * Editor-wide singleton mirroring [RecentColors] — both are read by the
 * [ColorPicker] popup. Deduped case-insensitively, capped at [MAX_PALETTE]
 * entries to keep the strip scrollable but bounded.
 */
object ProjectColorPalette {
    private const val MAX_PALETTE = 64

    val entries = mutableStateListOf<String>()

    /**
     * Replace the palette with the colours collected from one document walk.
     * Input order is preserved (first occurrence wins); blanks are ignored.
     */
    fun setFromDocument(colors: Collection<String>) {
        val seen = LinkedHashSet<String>()
        for (raw in colors) {
            val c = raw.trim()
            if (c.isEmpty()) continue
            seen.add(c.lowercase())
        }
        entries.clear()
        entries.addAll(seen.take(MAX_PALETTE))
    }

    fun clear() {
        entries.clear()
    }
}
