// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.state

import com.kyuubisoft.hytaleui.canvas.CanvasState
import com.kyuubisoft.hytaleui.core.domain.elements.UIElement

/**
 * Read-only snapshot of the document-edit slice of [CanvasState] — the
 * portion that eventually becomes its own `DocumentEditController` once
 * the command bus + EditDeltaTracker are lifted out. Phase E2 foundation.
 */
data class DocumentControllerSnapshot(
    val root: UIElement?,
    val treeVersion: Long,
    val canUndo: Boolean,
    val canRedo: Boolean,
) {
    companion object {
        fun of(state: CanvasState): DocumentControllerSnapshot = DocumentControllerSnapshot(
            root = state.rootElement.value,
            treeVersion = state.treeVersion.value,
            canUndo = state.undoManager.canUndo.value,
            canRedo = state.undoManager.canRedo.value,
        )
    }
}
