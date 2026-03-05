package com.hyve.npc.ui.canvas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.hyve.npc.state.StateGraphEdge
import com.hyve.npc.state.StateGraphNode

enum class EdgeFilter { ALL, CROSS_GROUP, SELECTED_ONLY }

/**
 * Mutable state holder for all canvas interaction state.
 * Zoom, pan, selection, hover, drag, edge filter, context menu.
 */
class StateGraphViewState {

    var zoom: Float by mutableStateOf(1.0f)
    var panOffset: Offset by mutableStateOf(Offset.Zero)

    var selectedNode: String? by mutableStateOf(null)
    var hoveredNode: String? by mutableStateOf(null)
    var hoveredEdge: StateGraphEdge? by mutableStateOf(null)

    var isDragging: Boolean by mutableStateOf(false)
    var dragTarget: String? by mutableStateOf(null)
    var dragOffset: Offset by mutableStateOf(Offset.Zero)

    var edgeFilter: EdgeFilter by mutableStateOf(EdgeFilter.ALL)

    var contextMenuNode: String? by mutableStateOf(null)
    var contextMenuPosition: Offset by mutableStateOf(Offset.Zero)

    fun applyZoom(newZoom: Float, focusPoint: Offset) {
        val clamped = newZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (clamped == zoom) return
        // Adjust pan to keep the focus point stable
        val scale = clamped / zoom
        panOffset = focusPoint - (focusPoint - panOffset) * scale
        zoom = clamped
    }

    fun fitToView(bounds: Rect, canvasWidth: Float, canvasHeight: Float) {
        if (bounds == Rect.Zero || bounds.width <= 0f || bounds.height <= 0f) {
            zoom = 1.0f
            panOffset = Offset.Zero
            return
        }

        val padding = 80f
        val scaleX = (canvasWidth - padding * 2) / bounds.width
        val scaleY = (canvasHeight - padding * 2) / bounds.height
        val fitZoom = minOf(scaleX, scaleY).coerceIn(MIN_ZOOM, MAX_ZOOM)

        val centerX = (canvasWidth - bounds.width * fitZoom) / 2f - bounds.left * fitZoom
        val centerY = (canvasHeight - bounds.height * fitZoom) / 2f - bounds.top * fitZoom

        zoom = fitZoom
        panOffset = Offset(centerX, centerY)
    }

    companion object {
        const val MIN_ZOOM = 0.25f
        const val MAX_ZOOM = 3.0f

        fun filterEdges(
            edges: List<StateGraphEdge>,
            filter: EdgeFilter,
            selectedNode: String?
        ): List<StateGraphEdge> = when (filter) {
            EdgeFilter.ALL -> edges
            EdgeFilter.CROSS_GROUP -> edges.filter { !it.isInternal }
            EdgeFilter.SELECTED_ONLY -> {
                if (selectedNode == null) edges
                else edges.filter { it.fromState == selectedNode || it.toState == selectedNode }
            }
        }
    }
}

/** Pure hit-testing logic, separated from rendering for testability. */
object StateGraphHitTest {

    /** Standard node dimensions. */
    const val NODE_WIDTH = 180f
    const val NODE_HEIGHT = 60f

    fun nodeAtPoint(
        point: Offset,
        nodes: List<StateGraphNode>,
        zoom: Float,
        panOffset: Offset
    ): StateGraphNode? {
        // Transform screen point to canvas coordinates
        val canvasPoint = (point - panOffset) / zoom

        return nodes.lastOrNull { node ->
            val rect = Rect(
                node.position.x,
                node.position.y,
                node.position.x + NODE_WIDTH,
                node.position.y + NODE_HEIGHT
            )
            rect.contains(canvasPoint)
        }
    }

    fun edgeAtPoint(
        point: Offset,
        edges: List<StateGraphEdge>,
        nodePositions: Map<String, Offset>,
        zoom: Float,
        panOffset: Offset,
        threshold: Float = 6f
    ): StateGraphEdge? {
        val canvasPoint = (point - panOffset) / zoom

        return edges.firstOrNull { edge ->
            val from = nodePositions[edge.fromState] ?: return@firstOrNull false
            val to = nodePositions[edge.toState] ?: return@firstOrNull false

            // Approximate: check distance from point to line segment between node centers
            val start = Offset(from.x + NODE_WIDTH, from.y + NODE_HEIGHT / 2)
            val end = Offset(to.x, to.y + NODE_HEIGHT / 2)
            distanceToSegment(canvasPoint, start, end) < threshold / zoom
        }
    }

    private fun distanceToSegment(point: Offset, a: Offset, b: Offset): Float {
        val ab = b - a
        val ap = point - a
        val lengthSq = ab.x * ab.x + ab.y * ab.y
        if (lengthSq == 0f) return distance(point, a)

        val t = ((ap.x * ab.x + ap.y * ab.y) / lengthSq).coerceIn(0f, 1f)
        val projection = Offset(a.x + t * ab.x, a.y + t * ab.y)
        return distance(point, projection)
    }

    private fun distance(a: Offset, b: Offset): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}
