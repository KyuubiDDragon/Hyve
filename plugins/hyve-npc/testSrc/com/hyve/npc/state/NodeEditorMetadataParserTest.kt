package com.hyve.npc.state

import com.hyve.npc.model.NodeEditorMetadata
import com.hyve.npc.model.SerializableOffset
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class NodeEditorMetadataParserTest {

    @Test
    fun `parse null returns empty metadata`() {
        val result = NodeEditorMetadataParser.parse(null)
        assertTrue(result.statePositions.isEmpty())
    }

    @Test
    fun `parse valid JSON extracts positions`() {
        val json = buildJsonObject {
            putJsonObject("StatePositions") {
                putJsonObject("Idle") {
                    put("X", 100.0)
                    put("Y", 200.0)
                }
                putJsonObject("Combat") {
                    put("X", 380.0)
                    put("Y", 200.0)
                }
            }
        }
        val result = NodeEditorMetadataParser.parse(json)
        assertEquals(2, result.statePositions.size)
        assertEquals(100f, result.statePositions["Idle"]!!.x, 0.01f)
        assertEquals(200f, result.statePositions["Idle"]!!.y, 0.01f)
        assertEquals(380f, result.statePositions["Combat"]!!.x, 0.01f)
    }

    @Test
    fun `serialize produces PascalCase JSON`() {
        val metadata = NodeEditorMetadata(
            statePositions = mapOf(
                "Idle" to SerializableOffset(100f, 200f),
                "Combat" to SerializableOffset(380f, 200f)
            )
        )
        val json = NodeEditorMetadataParser.serialize(metadata)
        val obj = json.jsonObject
        val positions = obj["StatePositions"]!!.jsonObject
        assertEquals(100.0, positions["Idle"]!!.jsonObject["X"]!!.jsonPrimitive.double, 0.01)
        assertEquals(200.0, positions["Idle"]!!.jsonObject["Y"]!!.jsonPrimitive.double, 0.01)
    }

    @Test
    fun `round-trip preserves positions`() {
        val original = NodeEditorMetadata(
            statePositions = mapOf(
                "Idle" to SerializableOffset(100f, 200f),
                "Combat.Chase" to SerializableOffset(380f, 320f)
            )
        )
        val json = NodeEditorMetadataParser.serialize(original)
        val parsed = NodeEditorMetadataParser.parse(json)
        assertEquals(original, parsed)
    }

    @Test
    fun `parse malformed JSON returns empty metadata`() {
        val json = JsonPrimitive("not an object")
        val result = NodeEditorMetadataParser.parse(json)
        assertTrue(result.statePositions.isEmpty())
    }

    @Test
    fun `parse JSON missing StatePositions returns empty`() {
        val json = buildJsonObject { put("Other", "stuff") }
        val result = NodeEditorMetadataParser.parse(json)
        assertTrue(result.statePositions.isEmpty())
    }
}
