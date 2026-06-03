// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import androidx.compose.runtime.mutableStateListOf

/**
 * Per-document user-placed guides. Dragged out of the rulers and persisted
 * in editor sidecar metadata. One instance per [CanvasState] (not a global
 * singleton) so two open documents don't pollute each other's guide lanes.
 *
 * Position is in canvas pixels — same coordinate space as element bounds.
 */
class CanvasGuides {
    enum class Axis { HORIZONTAL, VERTICAL }

    /** A single user guide. ID is stable across rerenders so drag-to-move can target one. */
    data class Guide(val id: Long, val axis: Axis, val position: Float)

    val entries = mutableStateListOf<Guide>()
    private var nextId: Long = 1L

    fun add(axis: Axis, position: Float): Guide {
        val g = Guide(nextId++, axis, position)
        entries.add(g)
        return g
    }

    fun move(id: Long, newPosition: Float) {
        val idx = entries.indexOfFirst { it.id == id }
        if (idx >= 0) entries[idx] = entries[idx].copy(position = newPosition)
    }

    fun remove(id: Long) {
        entries.removeAll { it.id == id }
    }

    fun clear() {
        entries.clear()
    }

    fun horizontals(): List<Float> = entries.asSequence().filter { it.axis == Axis.HORIZONTAL }.map { it.position }.toList()
    fun verticals(): List<Float> = entries.asSequence().filter { it.axis == Axis.VERTICAL }.map { it.position }.toList()
}
