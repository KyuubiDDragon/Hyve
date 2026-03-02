package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/**
 * An NPC parameter declaration with default value and metadata.
 *
 * Parameters are an open key-value map on NPC roles. Each parameter has a default
 * value and description, with optional type hints and validation constraints.
 */
data class Parameter(
    val value: JsonElement? = null,
    val description: String? = null,
    val typeHint: String? = null,
    val private: Boolean = false,
    val validate: JsonElement? = null,
    val confine: JsonElement? = null,
    /** Catch-all for unknown fields. */
    val extra: Map<String, JsonElement> = emptyMap()
)

/**
 * The _ImportStates convention — declares which parent states a component can read.
 */
data class ImportStates(val states: List<String>)

/**
 * The _ExportStates convention — declares which parent states a component can transition to.
 */
data class ExportStates(val states: List<String>)
