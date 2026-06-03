// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.state

import androidx.compose.ui.geometry.Offset
import com.kyuubisoft.hytaleui.canvas.CanvasState

/**
 * Read-only snapshot of the viewport slice of [com.kyuubisoft.hytaleui.canvas.CanvasState].
 * Phase E2 foundation: lets callers depend on the viewport surface alone
 * without dragging the full 2-KLoC state class along, and gives the
 * eventual extracted `ViewportState` something to mirror.
 */
data class ViewportStateSnapshot(
    val zoom: Float,
    val pan: Offset,
    val showGrid: Boolean,
    val darkCanvas: Boolean,
    val rulersVisible: Boolean,
    val snapGuidesEnabled: Boolean,
    val pixelSnapEnabled: Boolean,
    val activeTool: CanvasState.Tool,
) {
    companion object {
        /** Sample the current viewport from [state] — pure read, no side effects. */
        fun of(state: CanvasState): ViewportStateSnapshot = ViewportStateSnapshot(
            zoom = state.zoom.value,
            pan = state.panOffset.value,
            showGrid = state.showGrid.value,
            darkCanvas = state.darkCanvas.value,
            rulersVisible = state.rulersVisible.value,
            snapGuidesEnabled = state.snapGuidesEnabled.value,
            pixelSnapEnabled = state.pixelSnapEnabled.value,
            activeTool = state.activeTool.value,
        )
    }
}
