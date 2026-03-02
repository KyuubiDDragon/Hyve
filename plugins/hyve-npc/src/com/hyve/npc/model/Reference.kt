package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/**
 * A reference to a reusable NPC component, with optional parameter overrides.
 * The reference name can be a literal string or a Compute expression.
 */
data class InstructionReference(
    val reference: ComputeValue<String>,
    val modify: Map<String, JsonElement> = emptyMap()
)
