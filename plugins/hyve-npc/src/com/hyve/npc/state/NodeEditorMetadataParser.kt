package com.hyve.npc.state

import com.hyve.npc.model.NodeEditorMetadata
import com.hyve.npc.model.SerializableOffset
import kotlinx.serialization.json.*

/**
 * Converts between the raw JsonElement stored in EditorMetadata.nodeEditorMetadata
 * and the typed NodeEditorMetadata model. PascalCase keys match Hytale conventions.
 */
object NodeEditorMetadataParser {

    fun parse(json: JsonElement?): NodeEditorMetadata {
        if (json == null || json !is JsonObject) return NodeEditorMetadata()
        val positionsObj = json["StatePositions"]
        if (positionsObj == null || positionsObj !is JsonObject) return NodeEditorMetadata()

        val positions = mutableMapOf<String, SerializableOffset>()
        for ((name, value) in positionsObj) {
            if (value !is JsonObject) continue
            val x = value["X"]?.jsonPrimitive?.floatOrNull ?: continue
            val y = value["Y"]?.jsonPrimitive?.floatOrNull ?: continue
            positions[name] = SerializableOffset(x, y)
        }
        return NodeEditorMetadata(statePositions = positions)
    }

    fun serialize(metadata: NodeEditorMetadata): JsonElement {
        return buildJsonObject {
            putJsonObject("StatePositions") {
                for ((name, offset) in metadata.statePositions) {
                    putJsonObject(name) {
                        put("X", offset.x.toDouble())
                        put("Y", offset.y.toDouble())
                    }
                }
            }
        }
    }
}
