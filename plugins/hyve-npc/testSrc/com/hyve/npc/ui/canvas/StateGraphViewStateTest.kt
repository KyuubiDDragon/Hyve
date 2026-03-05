package com.hyve.npc.ui.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.hyve.npc.state.*
import org.junit.Assert.*
import org.junit.Test

class StateGraphViewStateTest {

    @Test
    fun `zoom clamps to minimum`() {
        val state = StateGraphViewState()
        state.applyZoom(0.1f, Offset.Zero)
        assertEquals(StateGraphViewState.MIN_ZOOM, state.zoom, 0.01f)
    }

    @Test
    fun `zoom clamps to maximum`() {
        val state = StateGraphViewState()
        state.applyZoom(5.0f, Offset.Zero)
        assertEquals(StateGraphViewState.MAX_ZOOM, state.zoom, 0.01f)
    }

    @Test
    fun `fit to view computes correct zoom and pan`() {
        val state = StateGraphViewState()
        val bounds = Rect(100f, 100f, 500f, 400f) // 400x300 content
        state.fitToView(bounds, canvasWidth = 800f, canvasHeight = 600f)

        // Content is 400x300, canvas is 800x600
        // Zoom should fit content with padding
        assertTrue(state.zoom > 0.5f)
        assertTrue(state.zoom <= 2.0f)
    }

    @Test
    fun `fit to view empty bounds resets to default`() {
        val state = StateGraphViewState()
        state.zoom = 2.5f
        state.fitToView(Rect.Zero, canvasWidth = 800f, canvasHeight = 600f)

        assertEquals(1.0f, state.zoom, 0.01f)
        assertEquals(Offset.Zero, state.panOffset)
    }

    @Test
    fun `node hit test finds node at point`() {
        val node = StateGraphNode(
            name = "Idle", parentGroup = null,
            isStartState = true, isBusyState = false,
            hasGetter = true, hasSetter = true,
            position = Offset(100f, 100f),
            issues = emptyList()
        )
        val result = StateGraphHitTest.nodeAtPoint(
            point = Offset(150f, 120f),
            nodes = listOf(node),
            zoom = 1.0f,
            panOffset = Offset.Zero
        )
        assertEquals("Idle", result?.name)
    }

    @Test
    fun `node hit test misses when outside bounds`() {
        val node = StateGraphNode(
            name = "Idle", parentGroup = null,
            isStartState = true, isBusyState = false,
            hasGetter = true, hasSetter = true,
            position = Offset(100f, 100f),
            issues = emptyList()
        )
        val result = StateGraphHitTest.nodeAtPoint(
            point = Offset(500f, 500f),
            nodes = listOf(node),
            zoom = 1.0f,
            panOffset = Offset.Zero
        )
        assertNull(result)
    }

    @Test
    fun `node hit test accounts for zoom and pan`() {
        val node = StateGraphNode(
            name = "Idle", parentGroup = null,
            isStartState = true, isBusyState = false,
            hasGetter = true, hasSetter = true,
            position = Offset(100f, 100f),
            issues = emptyList()
        )
        // At 2x zoom with pan (50, 50), the node renders at (100*2+50, 100*2+50) = (250, 250)
        val result = StateGraphHitTest.nodeAtPoint(
            point = Offset(300f, 270f),
            nodes = listOf(node),
            zoom = 2.0f,
            panOffset = Offset(50f, 50f)
        )
        assertEquals("Idle", result?.name)
    }

    @Test
    fun `edge filter ALL returns all edges`() {
        val edges = listOf(
            makeEdge("A", "B", isInternal = false),
            makeEdge("C.X", "C.Y", isInternal = true)
        )
        val filtered = StateGraphViewState.filterEdges(edges, EdgeFilter.ALL, null)
        assertEquals(2, filtered.size)
    }

    @Test
    fun `edge filter CROSS_GROUP hides internal edges`() {
        val edges = listOf(
            makeEdge("A", "B", isInternal = false),
            makeEdge("C.X", "C.Y", isInternal = true)
        )
        val filtered = StateGraphViewState.filterEdges(edges, EdgeFilter.CROSS_GROUP, null)
        assertEquals(1, filtered.size)
        assertFalse(filtered[0].isInternal)
    }

    @Test
    fun `edge filter SELECTED_ONLY shows edges for selected node`() {
        val edges = listOf(
            makeEdge("A", "B", isInternal = false),
            makeEdge("B", "C", isInternal = false),
            makeEdge("C", "A", isInternal = false)
        )
        val filtered = StateGraphViewState.filterEdges(edges, EdgeFilter.SELECTED_ONLY, "B")
        assertEquals(2, filtered.size)
        assertTrue(filtered.all { it.fromState == "B" || it.toState == "B" })
    }

    private fun makeEdge(from: String, to: String, isInternal: Boolean) = StateGraphEdge(
        fromState = from,
        toState = to,
        label = "$from -> $to",
        sourcePath = InstructionPath(InstructionRoot.MAIN, listOf(0)),
        isInternal = isInternal
    )
}
