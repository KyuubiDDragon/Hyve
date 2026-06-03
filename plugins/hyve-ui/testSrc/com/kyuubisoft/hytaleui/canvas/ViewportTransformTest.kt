// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.kyuubisoft.hytaleui.rendering.layout.Rect
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.data.Offset.offset
import org.junit.Test

/**
 * Pan/zoom math that powers the editor viewport. Critical invariants:
 *
 *  - Zoom-to-cursor pins the canvas point under the mouse, so content does
 *    not yank away while zooming.
 *  - `pan()` clamps against the *actual* editor pane size, not the legacy
 *    1920x1080 fallback that lets users push content off-screen when the
 *    pane is wider or narrower than the in-game viewport.
 *  - `fitToScreen` / `fitToBounds` centre what they fit.
 */
class ViewportTransformTest {

    private fun freshState(): CanvasState = CanvasState().also {
        it.setViewportSize(IntSize(1600, 900))
    }

    @Test
    fun `setZoomAt keeps the canvas point under the cursor pinned`() {
        val state = freshState()
        // Move the canvas so origin (0,0) renders at screen (100, 50).
        state.setPanOffset(Offset(100f, 50f))
        // The canvas point that is under screen (400, 300) is at canvas (300, 250)
        // because at zoom=1 there is no scaling.
        val cursorScreenX = 400f
        val cursorScreenY = 300f
        val canvasUnderCursorX = (cursorScreenX - state.panOffset.value.x) / state.zoom.value
        val canvasUnderCursorY = (cursorScreenY - state.panOffset.value.y) / state.zoom.value

        state.setZoomAt(2.0f, cursorScreenX, cursorScreenY)

        // Re-derive what is now under the cursor — must still be the same canvas point.
        val canvasUnderCursorAfterX = (cursorScreenX - state.panOffset.value.x) / state.zoom.value
        val canvasUnderCursorAfterY = (cursorScreenY - state.panOffset.value.y) / state.zoom.value
        assertThat(canvasUnderCursorAfterX).isCloseTo(canvasUnderCursorX, offset(0.01f))
        assertThat(canvasUnderCursorAfterY).isCloseTo(canvasUnderCursorY, offset(0.01f))
    }

    @Test
    fun `setZoomAt clamps to MIN_ZOOM and MAX_ZOOM`() {
        val state = freshState()
        state.setZoomAt(100f, 800f, 450f)
        assertThat(state.zoom.value).isEqualTo(CanvasState.MAX_ZOOM)
        state.setZoomAt(-100f, 800f, 450f)
        assertThat(state.zoom.value).isEqualTo(CanvasState.MIN_ZOOM)
    }

    @Test
    fun `pan defaults to the measured viewport size, not the legacy 1920x1080 fallback`() {
        // A narrow editor pane: 600px wide. Without measured size, clamp uses 1920px
        // and lets the user push canvas content far beyond the visible area.
        val state = CanvasState()
        state.setViewportSize(IntSize(600, 400))
        state.pan(Offset(1_000_000f, 0f)) // try to pan way past the right edge
        // Clamp keeps at least 20% of the pane (120px) showing canvas content;
        // the exact bound depends on canvas size, but it is FAR less than the
        // unclamped 1_000_000 — and crucially, far less than would be the case
        // if pan() had defaulted to the legacy 1920x1080 viewport size
        // (which would have allowed pan ≈ 3720px).
        assertThat(state.panOffset.value.x).isLessThan(3000f)
    }

    @Test
    fun `fitToScreen centers the in-game viewport`() {
        val state = freshState()
        state.fitToScreen(padding = 0f)
        // After fit, the in-game viewport (1920x1080) should be centred in 1600x900.
        val z = state.zoom.value
        val screenCenterFromCanvasOrigin = Offset(
            CanvasState.VIEWPORT_WIDTH * z / 2f + state.panOffset.value.x,
            CanvasState.VIEWPORT_HEIGHT * z / 2f + state.panOffset.value.y
        )
        assertThat(screenCenterFromCanvasOrigin.x).isCloseTo(800f, offset(1f))
        assertThat(screenCenterFromCanvasOrigin.y).isCloseTo(450f, offset(1f))
    }

    @Test
    fun `fitToBounds centers the given canvas rect in the viewport`() {
        val state = freshState()
        state.fitToBounds(Rect(100f, 100f, 200f, 200f), padding = 0f)
        // The centre of (100,100,200,200) is (200,200). After fit, that canvas point
        // should map to the centre of the 1600x900 screen → (800, 450).
        val z = state.zoom.value
        val mappedCenterX = 200f * z + state.panOffset.value.x
        val mappedCenterY = 200f * z + state.panOffset.value.y
        assertThat(mappedCenterX).isCloseTo(800f, offset(1f))
        assertThat(mappedCenterY).isCloseTo(450f, offset(1f))
    }

    @Test
    fun `shouldPanForLeftDrag is true when hand tool active OR space held`() {
        val state = freshState()
        assertThat(state.shouldPanForLeftDrag(spacePressed = false)).isFalse()
        assertThat(state.shouldPanForLeftDrag(spacePressed = true)).isTrue()
        state.setActiveTool(CanvasState.Tool.HAND)
        assertThat(state.shouldPanForLeftDrag(spacePressed = false)).isTrue()
        state.setActiveTool(CanvasState.Tool.SELECT)
        assertThat(state.shouldPanForLeftDrag(spacePressed = false)).isFalse()
    }
}
