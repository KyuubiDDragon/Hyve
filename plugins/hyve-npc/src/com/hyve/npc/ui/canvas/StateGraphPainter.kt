package com.hyve.npc.ui.canvas

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import com.hyve.npc.state.*
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the state flow graph onto a Compose Canvas.
 *
 * Draw order: edges -> group backgrounds -> nodes -> labels -> badges.
 * Selected elements draw last to appear on top.
 */
class StateGraphPainter(
    private val textMeasurer: TextMeasurer,
    private val nodeColor: Color,
    private val startNodeColor: Color,
    private val busyNodeColor: Color,
    private val edgeColor: Color,
    private val textColor: Color,
    private val selectedColor: Color,
    private val hoverColor: Color,
    private val errorColor: Color,
    private val warningColor: Color,
    private val successColor: Color,
    private val surfaceColor: Color,
    private val groupBgColor: Color
) {

    fun draw(scope: DrawScope, graph: StateGraph, viewState: StateGraphViewState) {
        with(scope) {
            // Apply camera transform
            drawContext.transform.translate(viewState.panOffset.x, viewState.panOffset.y)
            drawContext.transform.scale(viewState.zoom, viewState.zoom)

            // 1. Draw edges
            val visibleEdges = StateGraphViewState.filterEdges(
                graph.edges, viewState.edgeFilter, viewState.selectedNode
            )
            val positions = graph.nodes.associate { it.name to resolvePosition(it, viewState) }
            for (edge in visibleEdges) {
                val isHovered = viewState.hoveredEdge == edge
                drawEdge(edge, positions, isHovered)
            }

            // 2. Draw group backgrounds
            for ((groupName, children) in graph.groups) {
                drawGroupBackground(groupName, children, viewState)
            }

            // 3. Draw nodes
            for (node in graph.nodes) {
                val isSelected = node.name == viewState.selectedNode
                val isHovered = node.name == viewState.hoveredNode
                val isDragging = node.name == viewState.dragTarget
                drawNode(node, viewState, isSelected, isHovered, isDragging)
            }

            // Reset transform
            drawContext.transform.scale(1f / viewState.zoom, 1f / viewState.zoom)
            drawContext.transform.translate(-viewState.panOffset.x, -viewState.panOffset.y)
        }
    }

    /** Compute the bounding rect of all nodes for fit-to-view. */
    fun computeBounds(graph: StateGraph, viewState: StateGraphViewState): Rect {
        if (graph.nodes.isEmpty()) return Rect.Zero
        val positions = graph.nodes.map { resolvePosition(it, viewState) }
        val minX = positions.minOf { it.x }
        val minY = positions.minOf { it.y }
        val maxX = positions.maxOf { it.x + StateGraphHitTest.NODE_WIDTH }
        val maxY = positions.maxOf { it.y + StateGraphHitTest.NODE_HEIGHT }
        return Rect(minX, minY, maxX, maxY)
    }

    private fun resolvePosition(node: StateGraphNode, viewState: StateGraphViewState): Offset {
        if (viewState.isDragging && node.name == viewState.dragTarget) {
            return node.position + viewState.dragOffset
        }
        return node.position
    }

    private fun DrawScope.drawNode(
        node: StateGraphNode,
        viewState: StateGraphViewState,
        isSelected: Boolean,
        isHovered: Boolean,
        isDragging: Boolean
    ) {
        val pos = resolvePosition(node, viewState)
        val width = StateGraphHitTest.NODE_WIDTH
        val height = StateGraphHitTest.NODE_HEIGHT

        // Background
        val bgColor = when {
            node.isStartState -> startNodeColor
            node.isBusyState -> busyNodeColor
            else -> nodeColor
        }
        val alpha = if (isDragging) 0.8f else 1.0f

        drawRoundRect(
            color = if (isHovered) hoverColor else bgColor,
            topLeft = pos,
            size = Size(width, height),
            cornerRadius = CornerRadius(8f, 8f),
            alpha = alpha
        )

        // Selection border
        if (isSelected) {
            drawRoundRect(
                color = selectedColor,
                topLeft = pos,
                size = Size(width, height),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(width = 2f)
            )
        }

        // Name label
        val nameLayout = textMeasurer.measure(
            text = node.name,
            style = TextStyle(color = textColor, fontSize = 13.sp)
        )
        drawText(
            textLayoutResult = nameLayout,
            topLeft = Offset(
                pos.x + (width - nameLayout.size.width) / 2,
                pos.y + (height - nameLayout.size.height) / 2
            )
        )

        // Badges (top-right corner)
        var badgeX = pos.x + width - 16f
        if (node.isStartState) {
            val starLayout = textMeasurer.measure("\u2605", TextStyle(fontSize = 10.sp, color = warningColor))
            drawText(starLayout, topLeft = Offset(badgeX, pos.y + 4f))
            badgeX -= 14f
        }
        if (node.isBusyState) {
            val boltLayout = textMeasurer.measure("\u26A1", TextStyle(fontSize = 10.sp, color = warningColor))
            drawText(boltLayout, topLeft = Offset(badgeX, pos.y + 4f))
            badgeX -= 14f
        }

        // Validation dot
        val validationColor = when {
            node.issues.any { it.severity == IssueSeverity.ERROR } -> errorColor
            node.issues.any { it.severity == IssueSeverity.WARNING } -> warningColor
            else -> successColor
        }
        drawCircle(
            color = validationColor,
            radius = 4f,
            center = Offset(pos.x + width - 8f, pos.y + height - 8f)
        )
    }

    private fun DrawScope.drawEdge(
        edge: StateGraphEdge,
        positions: Map<String, Offset>,
        isHovered: Boolean
    ) {
        val fromPos = positions[edge.fromState] ?: return
        val toPos = positions[edge.toState] ?: return

        val nodeWidth = StateGraphHitTest.NODE_WIDTH
        val nodeHeight = StateGraphHitTest.NODE_HEIGHT

        val start = Offset(fromPos.x + nodeWidth, fromPos.y + nodeHeight / 2)
        val end = Offset(toPos.x, toPos.y + nodeHeight / 2)

        // Cubic bezier control points
        val dx = (end.x - start.x) * 0.4f
        val cp1 = Offset(start.x + dx, start.y)
        val cp2 = Offset(end.x - dx, end.y)

        val path = Path().apply {
            moveTo(start.x, start.y)
            cubicTo(cp1.x, cp1.y, cp2.x, cp2.y, end.x, end.y)
        }

        val strokeWidth = if (isHovered) 2.5f else 1.5f
        val pathEffect = if (edge.isInternal) PathEffect.dashPathEffect(floatArrayOf(8f, 4f)) else null

        drawPath(
            path = path,
            color = edgeColor,
            style = Stroke(width = strokeWidth, pathEffect = pathEffect)
        )

        // Arrowhead
        drawArrowhead(end, cp2, edgeColor)

        // Label at midpoint
        val mid = Offset((start.x + end.x) / 2, (start.y + end.y) / 2)
        val labelLayout = textMeasurer.measure(
            edge.label,
            TextStyle(color = textColor, fontSize = 10.sp)
        )
        val pillRect = Rect(
            mid.x - labelLayout.size.width / 2f - 4f,
            mid.y - labelLayout.size.height / 2f - 2f,
            mid.x + labelLayout.size.width / 2f + 4f,
            mid.y + labelLayout.size.height / 2f + 2f
        )
        drawRoundRect(
            color = surfaceColor,
            topLeft = Offset(pillRect.left, pillRect.top),
            size = Size(pillRect.width, pillRect.height),
            cornerRadius = CornerRadius(4f, 4f),
            alpha = if (isHovered) 1f else 0.85f
        )
        drawText(
            textLayoutResult = labelLayout,
            topLeft = Offset(mid.x - labelLayout.size.width / 2f, mid.y - labelLayout.size.height / 2f)
        )
    }

    private fun DrawScope.drawArrowhead(tip: Offset, control: Offset, color: Color) {
        val angle = atan2(tip.y - control.y, tip.x - control.x)
        val arrowSize = 8f
        val a1 = angle + Math.toRadians(150.0).toFloat()
        val a2 = angle - Math.toRadians(150.0).toFloat()
        val p1 = Offset(tip.x + arrowSize * cos(a1), tip.y + arrowSize * sin(a1))
        val p2 = Offset(tip.x + arrowSize * cos(a2), tip.y + arrowSize * sin(a2))
        val arrowPath = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            close()
        }
        drawPath(arrowPath, color = color)
    }

    private fun DrawScope.drawGroupBackground(
        groupName: String,
        children: List<StateGraphNode>,
        viewState: StateGraphViewState
    ) {
        if (children.isEmpty()) return
        val positions = children.map { resolvePosition(it, viewState) }
        val padding = 20f
        val minX = positions.minOf { it.x } - padding
        val minY = positions.minOf { it.y } - padding - 24f // extra for header
        val maxX = positions.maxOf { it.x + StateGraphHitTest.NODE_WIDTH } + padding
        val maxY = positions.maxOf { it.y + StateGraphHitTest.NODE_HEIGHT } + padding

        drawRoundRect(
            color = groupBgColor,
            topLeft = Offset(minX, minY),
            size = Size(maxX - minX, maxY - minY),
            cornerRadius = CornerRadius(12f, 12f)
        )

        val headerLayout = textMeasurer.measure(
            groupName,
            TextStyle(color = textColor, fontSize = 11.sp)
        )
        drawText(headerLayout, topLeft = Offset(minX + padding, minY + 6f))
    }
}
