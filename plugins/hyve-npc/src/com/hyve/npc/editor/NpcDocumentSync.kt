package com.hyve.npc.editor

import com.hyve.npc.model.NpcRole
import com.hyve.npc.parser.NpcJsonParser
import com.hyve.npc.parser.NpcJsonSerializer

/**
 * Bridges JSON text content and the NpcRole domain model.
 *
 * Wraps NpcJsonParser and NpcJsonSerializer with Result-based error
 * handling for the text/visual sync protocol. Parse failures are
 * returned as Result.failure rather than thrown.
 */
class NpcDocumentSync {

    private val parser = NpcJsonParser()
    private val serializer = NpcJsonSerializer()

    /**
     * Parse JSON text into an NpcRole. Returns Result.failure if the
     * content is blank, not valid JSON, or missing a recognized Type field.
     */
    fun parseContent(content: String): Result<NpcRole> {
        if (content.isBlank()) {
            return Result.failure(IllegalArgumentException("Empty content"))
        }
        return try {
            Result.success(parser.parse(content))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Serialize an NpcRole to Hytale-compatible JSON text.
     */
    fun serializeRole(role: NpcRole): String {
        return serializer.serialize(role)
    }
}
