// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.colorpicker

import androidx.compose.runtime.mutableStateListOf

/**
 * In-process recently-used colours, surfaced as a strip at the top of the
 * [ColorPicker]. Editor-wide singleton — picking a colour in one `.ui` makes
 * it available in the next file you open without round-tripping through any
 * persisted settings layer. Capped at [MAX_RECENT] entries; most recent first.
 */
object RecentColors {
    private const val MAX_RECENT = 12

    /** Mutable Compose state so the picker re-renders when new colours land. */
    val entries = mutableStateListOf<String>()

    /**
     * Push [color] to the front, deduping case-insensitively and trimming the
     * tail past [MAX_RECENT]. No-op on blank input.
     */
    fun push(color: String) {
        val normalized = color.trim()
        if (normalized.isEmpty()) return
        // Dedup: drop any existing entry that matches case-insensitively
        val idx = entries.indexOfFirst { it.equals(normalized, ignoreCase = true) }
        if (idx >= 0) entries.removeAt(idx)
        entries.add(0, normalized)
        while (entries.size > MAX_RECENT) entries.removeAt(entries.size - 1)
    }

    fun clear() {
        entries.clear()
    }
}
