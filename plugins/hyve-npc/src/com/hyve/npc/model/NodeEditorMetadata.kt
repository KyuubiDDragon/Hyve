package com.hyve.npc.model

/**
 * Typed representation of $NodeEditorMetadata.StatePositions from NPC JSON files.
 * Stores canvas positions for state graph nodes.
 */
data class NodeEditorMetadata(
    val statePositions: Map<String, SerializableOffset> = emptyMap()
)

data class SerializableOffset(
    val x: Float,
    val y: Float
)
