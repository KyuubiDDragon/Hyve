// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.state

import com.kyuubisoft.hytaleui.canvas.CanvasState
import com.kyuubisoft.hytaleui.core.domain.elements.UIElement

/**
 * Read-only snapshot of the selection slice of [CanvasState]. Phase E2
 * foundation; merges with the eventual extracted `SelectionState` once
 * `SelectionManager`'s API surface is consolidated (the two have a
 * duplicated `state.selection.select` / `state.selectElement` surface today).
 */
data class SelectionStateSnapshot(
    val selectedElements: Set<UIElement>,
    val activePrimary: UIElement?,
) {
    val isEmpty: Boolean get() = selectedElements.isEmpty()
    val isMulti: Boolean get() = selectedElements.size > 1

    companion object {
        fun of(state: CanvasState): SelectionStateSnapshot = SelectionStateSnapshot(
            selectedElements = state.selectedElements.value,
            activePrimary = state.selectedElements.value.firstOrNull(),
        )
    }
}
