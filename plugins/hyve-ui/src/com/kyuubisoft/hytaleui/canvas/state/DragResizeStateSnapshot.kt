// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.state

import androidx.compose.ui.geometry.Offset
import com.kyuubisoft.hytaleui.canvas.CanvasState
import com.kyuubisoft.hytaleui.canvas.SnapGuide
import com.kyuubisoft.hytaleui.rendering.layout.Rect

/**
 * Read-only snapshot of the drag/resize/marquee slice of [CanvasState].
 * Phase E2 foundation; the eventual `DragResizeState` will own all the
 * mutable members behind one object so undo/redo doesn't have to know
 * the difference between a drag-pending state and a resize-pending one.
 */
data class DragResizeStateSnapshot(
    val isDragging: Boolean,
    val isResizing: Boolean,
    val dragOffset: Offset,
    val activeSnapGuides: List<SnapGuide>,
    val marqueeRect: Rect?,
) {
    companion object {
        fun of(state: CanvasState): DragResizeStateSnapshot = DragResizeStateSnapshot(
            isDragging = state.isDragging.value,
            isResizing = state.isResizing.value,
            dragOffset = state.dragOffset.value,
            activeSnapGuides = state.activeSnapGuides.value,
            marqueeRect = state.marqueeRect,
        )
    }
}
