// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.kyuubisoft.hytaleui.rendering.layout.Rect
import kotlin.math.max
import kotlin.math.min

/**
 * Bottom-right corner overlay showing the canvas's full extents in a tiny
 * preview rect, with the current viewport drawn as a movable highlight.
 * Click-or-drag inside the mini-map recentres the main viewport on the
 * corresponding canvas point.
 *
 * Phase E4 foundation: ships as a standalone composable. Wiring it into
 * `CanvasView` is a one-line `MiniMap(state, modifier=Modifier.align(...))`
 * — left out of this drop so the wider canvas surface keeps its current
 * z-order rules until we settle on placement (above scale indicator? in
 * its place?).
 */
@Composable
fun MiniMap(state: CanvasState, modifier: Modifier = Modifier) {
    val zoom by state.zoom
    val pan by state.panOffset
    val root by state.rootElement
    val viewportSize by state.viewportSize
    val miniSize = 140.dp

    Canvas(
        modifier = modifier
            .size(miniSize)
            .background(Color(0xCC1A1A1A))
            .pointerInput(zoom, pan, root) {
                detectTapGestures { offset ->
                    panToMiniMapPoint(state, offset, Size(size.width.toFloat(), size.height.toFloat()), root)
                }
            }
            .pointerInput(zoom, pan, root) {
                detectDragGestures { change, _ ->
                    panToMiniMapPoint(state, change.position, Size(size.width.toFloat(), size.height.toFloat()), root)
                }
            }
    ) {
        val rootBounds = state.calculatedLayout.value[root]?.bounds ?: return@Canvas
        if (rootBounds.width <= 0f || rootBounds.height <= 0f) return@Canvas

        // Scale so the root bounds fit inside the mini-map with a 4-px margin
        val margin = 4f
        val sx = (size.width - margin * 2) / rootBounds.width
        val sy = (size.height - margin * 2) / rootBounds.height
        val s = min(sx, sy)

        // Draw root background
        val rootScreen = Offset(margin, margin)
        val rootScreenSize = Size(rootBounds.width * s, rootBounds.height * s)
        drawRect(color = Color(0xFF3A3A3A), topLeft = rootScreen, size = rootScreenSize)

        // Draw each element as a faint rect so layout structure reads through
        root?.visitDescendants { el ->
            if (el === root) return@visitDescendants
            val b = state.calculatedLayout.value[el]?.bounds ?: return@visitDescendants
            drawRect(
                color = Color(0xFF6080A0),
                topLeft = Offset(margin + (b.x - rootBounds.x) * s, margin + (b.y - rootBounds.y) * s),
                size = Size(b.width * s, b.height * s),
            )
        }

        // Draw viewport indicator — corresponds to the visible canvas region
        // back-projected from the main view's pan/zoom and viewport size.
        val vpW = max(viewportSize.width.toFloat(), 1f) / zoom
        val vpH = max(viewportSize.height.toFloat(), 1f) / zoom
        val vpX = -pan.x / zoom
        val vpY = -pan.y / zoom
        drawRect(
            color = Color(0xFFFFB400),
            topLeft = Offset(margin + (vpX - rootBounds.x) * s, margin + (vpY - rootBounds.y) * s),
            size = Size(vpW * s, vpH * s),
            style = Stroke(width = 1.5f),
        )
    }
}

private fun panToMiniMapPoint(
    state: CanvasState,
    offsetInMiniMap: Offset,
    miniMapSize: Size,
    root: com.kyuubisoft.hytaleui.core.domain.elements.UIElement?,
) {
    val rootBounds = state.calculatedLayout.value[root]?.bounds ?: return
    if (rootBounds.width <= 0f || rootBounds.height <= 0f) return
    val margin = 4f
    val s = min(
        (miniMapSize.width - margin * 2) / rootBounds.width,
        (miniMapSize.height - margin * 2) / rootBounds.height,
    )
    val canvasX = rootBounds.x + (offsetInMiniMap.x - margin) / s
    val canvasY = rootBounds.y + (offsetInMiniMap.y - margin) / s
    // Centre the main viewport on (canvasX, canvasY) — i.e. set pan so that
    // canvas-coord (cx, cy) maps to the centre of the viewport.
    val zoom = state.zoom.value
    val vp = state.viewportSize.value
    val newPanX = vp.width / 2f - canvasX * zoom
    val newPanY = vp.height / 2f - canvasY * zoom
    state.setPanOffset(Offset(newPanX, newPanY))
}
