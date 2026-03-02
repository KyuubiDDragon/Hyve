package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/**
 * Editor-only metadata stored in $-prefixed fields. Preserved in the file
 * but ignored by the Hytale engine.
 */
data class EditorMetadata(
    val comment: String? = null,
    val todo: String? = null,
    val title: String? = null,
    val author: String? = null,
    val nodeId: String? = null,
    val nodeEditorMetadata: JsonElement? = null,
    /** Any other $-prefixed fields not explicitly modeled. */
    val extra: Map<String, JsonElement> = emptyMap()
)
