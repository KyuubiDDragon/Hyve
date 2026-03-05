package com.hyve.npc.state

import androidx.compose.ui.geometry.Offset

/**
 * Computes canvas positions for state graph nodes via BFS layered layout.
 *
 * Start state at layer 0, each reachable state one layer further.
 * Unreachable states appended to the rightmost layer + 1.
 * Sub-states positioned vertically within their parent group.
 */
object StateGraphLayout {

    private const val LAYER_SPACING = 280f
    private const val NODE_SPACING = 120f
    private const val INITIAL_X = 60f
    private const val INITIAL_Y = 60f

    fun layout(graph: StateGraph, savedPositions: Map<String, Offset>): Map<String, Offset> {
        if (graph.nodes.isEmpty()) return emptyMap()

        val result = mutableMapOf<String, Offset>()

        // Pass through saved positions
        for (node in graph.nodes) {
            val saved = savedPositions[node.name]
            if (saved != null && saved != Offset.Zero) {
                result[node.name] = saved
            }
        }

        // Find nodes that need auto-layout
        val needsLayout = graph.nodes.filter { it.name !in result }
        if (needsLayout.isEmpty()) return result

        // BFS from start state to assign layers
        val layers = assignLayers(graph)

        // Position nodes by layer
        val layerGroups = needsLayout.groupBy { layers[it.name] ?: Int.MAX_VALUE }
        val sortedLayers = layerGroups.keys.sorted()

        for (layer in sortedLayers) {
            val nodesInLayer = layerGroups[layer] ?: continue
            // Sort: top-level states first, then sub-states grouped under parent
            val sorted = nodesInLayer.sortedWith(
                compareBy<StateGraphNode> { it.parentGroup ?: "" }
                    .thenBy { it.name }
            )
            val x = INITIAL_X + layer * LAYER_SPACING
            sorted.forEachIndexed { i, node ->
                val y = INITIAL_Y + i * NODE_SPACING
                result[node.name] = Offset(x, y)
            }
        }

        return result
    }

    private fun assignLayers(graph: StateGraph): Map<String, Int> {
        val layers = mutableMapOf<String, Int>()

        // Find start state
        val startNode = graph.nodes.firstOrNull { it.isStartState }
        if (startNode == null) {
            // No start state — assign layers sequentially by name
            graph.nodes.sortedBy { it.name }.forEachIndexed { i, node ->
                layers[node.name] = i
            }
            return layers
        }

        // BFS from start state
        val queue = ArrayDeque<String>()
        queue.add(startNode.name)
        layers[startNode.name] = 0

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val currentLayer = layers[current]!!
            val neighbors = graph.edges
                .filter { it.fromState == current }
                .map { it.toState }
                .distinct()

            for (neighbor in neighbors) {
                if (neighbor !in layers) {
                    layers[neighbor] = currentLayer + 1
                    queue.add(neighbor)
                }
            }
        }

        // Assign unreachable nodes to max layer + 1
        val maxLayer = layers.values.maxOrNull() ?: 0
        for (node in graph.nodes) {
            if (node.name !in layers) {
                layers[node.name] = maxLayer + 1
            }
        }

        // Collapse sub-states within the same parent group to the minimum layer in the group
        for ((_, children) in graph.groups) {
            val childNames = children.map { it.name }
            val minLayer = childNames.mapNotNull { layers[it] }.minOrNull() ?: continue
            for (name in childNames) {
                layers[name] = minLayer
            }
        }

        return layers
    }
}
