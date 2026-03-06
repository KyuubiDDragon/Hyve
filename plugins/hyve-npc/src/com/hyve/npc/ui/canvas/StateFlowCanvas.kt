package com.hyve.npc.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.state.*
import org.jetbrains.jewel.ui.component.Text

/**
 * Full-width canvas showing the implicit state machine as a navigable node graph.
 * Switchable center panel view alongside the instruction tree in TemplateEditor.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun StateFlowCanvas(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    onNavigateToInstruction: (InstructionPath) -> Unit,
    onSwitchToInstructions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val issues by editorState.validationIssues

    val viewState = remember { StateGraphViewState() }
    val textMeasurer = rememberTextMeasurer()

    val painter = remember(colors) {
        StateGraphPainter(
            textMeasurer = textMeasurer,
            nodeColor = colors.midnight,
            startNodeColor = colors.success.copy(alpha = 0.3f),
            busyNodeColor = colors.warning.copy(alpha = 0.3f),
            edgeColor = colors.textSecondary,
            textColor = colors.textPrimary,
            selectedColor = colors.accent,
            hoverColor = colors.slate,
            errorColor = colors.error,
            warningColor = colors.warning,
            successColor = colors.success,
            surfaceColor = colors.deepNight,
            groupBgColor = colors.midnight.copy(alpha = 0.5f)
        )
    }

    // Derive graph from role
    val savedPositions = remember(role.metadata.nodeEditorMetadata) {
        val meta = NodeEditorMetadataParser.parse(role.metadata.nodeEditorMetadata)
        meta.statePositions.mapValues { (_, offset) -> Offset(offset.x, offset.y) }
    }

    val graph = remember(role, issues, savedPositions) {
        val disc = StateDiscovery.discover(role)
        StateGraphBuilder.build(role, disc, issues, savedPositions)
    }

    // Auto-layout for unsaved positions
    val positions = remember(graph, savedPositions) {
        StateGraphLayout.layout(graph, savedPositions)
    }

    // Apply layout positions to graph nodes
    val layoutGraph = remember(graph, positions) {
        graph.copy(nodes = graph.nodes.map { node ->
            val pos = positions[node.name] ?: node.position
            node.copy(position = pos)
        })
    }

    Column(modifier = modifier.fillMaxSize().background(colors.deepNight)) {
        // Toolbar
        CanvasToolbar(
            viewState = viewState,
            onFitToView = {
                val bounds = painter.computeBounds(layoutGraph, viewState)
                viewState.fitToView(bounds, 800f, 600f)
            },
            onRelayout = {
                // Trigger full re-layout by clearing saved positions
                val allPositions = StateGraphLayout.layout(layoutGraph, emptyMap())
                for ((name, pos) in allPositions) {
                    editorState.executeCommand(
                        SetNodePositionCommand(name, SerializableOffset(pos.x, pos.y))
                    )
                }
            }
        )

        // Canvas
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(layoutGraph) {
                        detectTapGestures(
                            onTap = { offset ->
                                // Hit-test nodes first, then edges
                                val node = StateGraphHitTest.nodeAtPoint(
                                    offset, layoutGraph.nodes, viewState.zoom, viewState.panOffset
                                )
                                if (node != null) {
                                    viewState.selectedNode = node.name
                                    val path = editorState.findStateInstructionPath(node.name)
                                    if (path != null) {
                                        onNavigateToInstruction(path)
                                        onSwitchToInstructions()
                                    }
                                    return@detectTapGestures
                                }

                                val nodePositions = layoutGraph.nodes.associate { it.name to it.position }
                                val visibleEdges = StateGraphViewState.filterEdges(
                                    layoutGraph.edges, viewState.edgeFilter, viewState.selectedNode
                                )
                                val edge = StateGraphHitTest.edgeAtPoint(
                                    offset, visibleEdges, nodePositions,
                                    viewState.zoom, viewState.panOffset
                                )
                                if (edge != null) {
                                    onNavigateToInstruction(edge.sourcePath)
                                    onSwitchToInstructions()
                                    return@detectTapGestures
                                }

                                // Background click — deselect
                                viewState.selectedNode = null
                            }
                        )
                    }
                    .pointerInput(layoutGraph) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val node = StateGraphHitTest.nodeAtPoint(
                                    offset, layoutGraph.nodes, viewState.zoom, viewState.panOffset
                                )
                                if (node != null) {
                                    viewState.isDragging = true
                                    viewState.dragTarget = node.name
                                    viewState.dragOffset = Offset.Zero
                                } else {
                                    // Background drag = pan
                                    viewState.isDragging = false
                                    viewState.dragTarget = null
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (viewState.dragTarget != null) {
                                    viewState.dragOffset += dragAmount / viewState.zoom
                                } else {
                                    viewState.panOffset += dragAmount
                                }
                            },
                            onDragEnd = {
                                val target = viewState.dragTarget
                                if (target != null && viewState.dragOffset != Offset.Zero) {
                                    val node = layoutGraph.nodeByName(target)
                                    if (node != null) {
                                        val newPos = node.position + viewState.dragOffset
                                        editorState.executeCommand(
                                            SetNodePositionCommand(target, SerializableOffset(newPos.x, newPos.y))
                                        )
                                    }
                                }
                                viewState.isDragging = false
                                viewState.dragTarget = null
                                viewState.dragOffset = Offset.Zero
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                when (event.type) {
                                    PointerEventType.Scroll -> {
                                        val scrollDelta = event.changes.firstOrNull()?.scrollDelta ?: continue
                                        val position = event.changes.firstOrNull()?.position ?: continue
                                        val zoomFactor = if (scrollDelta.y > 0) 0.9f else 1.1f
                                        viewState.applyZoom(viewState.zoom * zoomFactor, position)
                                        event.changes.forEach { it.consume() }
                                    }
                                    PointerEventType.Move -> {
                                        val position = event.changes.firstOrNull()?.position ?: continue
                                        viewState.hoveredNode = StateGraphHitTest.nodeAtPoint(
                                            position, layoutGraph.nodes, viewState.zoom, viewState.panOffset
                                        )?.name
                                        if (viewState.hoveredNode == null) {
                                            val nodePositions = layoutGraph.nodes.associate { it.name to it.position }
                                            val visibleEdges = StateGraphViewState.filterEdges(
                                                layoutGraph.edges, viewState.edgeFilter, viewState.selectedNode
                                            )
                                            viewState.hoveredEdge = StateGraphHitTest.edgeAtPoint(
                                                position, visibleEdges, nodePositions,
                                                viewState.zoom, viewState.panOffset
                                            )
                                        } else {
                                            viewState.hoveredEdge = null
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                painter.draw(this, layoutGraph, viewState)
            }

            // Empty state overlay
            if (layoutGraph.nodes.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No states discovered",
                        style = HyveTypography.placeholder,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun CanvasToolbar(
    viewState: StateGraphViewState,
    onFitToView: () -> Unit,
    onRelayout: () -> Unit
) {
    val colors = HyveThemeColors.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.midnight)
            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Zoom controls
        ToolbarButton("+") { viewState.applyZoom(viewState.zoom * 1.2f, Offset.Zero) }
        ToolbarButton("\u2212") { viewState.applyZoom(viewState.zoom * 0.8f, Offset.Zero) }
        ToolbarButton("Fit", onClick = onFitToView)

        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(1.dp).height(16.dp).background(colors.slate))
        Spacer(Modifier.width(8.dp))

        // Edge filter toggle group
        for (filter in EdgeFilter.entries) {
            val label = when (filter) {
                EdgeFilter.ALL -> "All"
                EdgeFilter.CROSS_GROUP -> "Cross"
                EdgeFilter.SELECTED_ONLY -> "Selected"
            }
            val isActive = viewState.edgeFilter == filter
            Text(
                text = label,
                style = HyveTypography.caption,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = if (isActive) colors.accent else colors.textSecondary,
                modifier = Modifier
                    .clickable { viewState.edgeFilter = filter }
                    .background(if (isActive) colors.deepNight else colors.midnight)
                    .padding(horizontal = HyveSpacing.xs, vertical = 2.dp)
            )
        }

        Spacer(Modifier.weight(1f))

        // Re-layout button
        ToolbarButton("Re-layout", onClick = onRelayout)
    }
}

@Composable
private fun ToolbarButton(label: String, onClick: () -> Unit) {
    val colors = HyveThemeColors.colors
    Text(
        text = label,
        style = HyveTypography.caption,
        color = colors.textSecondary,
        modifier = Modifier
            .clickable(onClick = onClick)
            .background(colors.deepNight)
            .padding(horizontal = HyveSpacing.xs, vertical = 2.dp)
    )
}
