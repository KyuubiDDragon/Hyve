package com.hyve.npc.editor

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Determines whether a file is an NPC role file by content or path.
 *
 * Content detection checks for a top-level "Type" field with one of the
 * four recognized role types. Path detection checks for the canonical
 * Server/NPC/Roles/ directory pattern with a .json extension.
 */
object NpcFileDetector {

    private val ROLE_TYPES = setOf("Variant", "Abstract", "Component", "Generic")

    /**
     * Returns true if the JSON string has a top-level "Type" field
     * with a recognized NPC role type value.
     */
    fun isNpcRoleJson(content: String): Boolean {
        if (content.isBlank()) return false
        return try {
            val root = Json.parseToJsonElement(content)
            val type = root.jsonObject["Type"]?.jsonPrimitive?.content
            type in ROLE_TYPES
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns true if the file path matches the canonical NPC role
     * directory pattern: Server/NPC/Roles/{name}.json
     */
    fun isNpcRolePath(path: String): Boolean {
        val normalized = path.replace('\\', '/')
        return normalized.endsWith(".json", ignoreCase = true) &&
            normalized.contains("Server/NPC/Roles/")
    }
}
