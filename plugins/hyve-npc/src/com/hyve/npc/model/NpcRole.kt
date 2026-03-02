package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The four NPC role file types. */
enum class RoleType(val jsonName: String) {
    VARIANT("Variant"),
    ABSTRACT("Abstract"),
    COMPONENT("Component"),
    GENERIC("Generic");

    companion object {
        fun fromJson(name: String): RoleType? =
            entries.firstOrNull { it.jsonName.equals(name, ignoreCase = true) }
    }
}

/** A motion controller entry in the MotionControllerList. */
data class MotionController(
    val type: String,
    val properties: Map<String, JsonElement> = emptyMap()
)

/** A single from/to state pair in a StateTransition. */
data class StateTransitionEntry(
    val from: String,
    val to: String
)

/** A state transition definition with triggering states and associated actions. */
data class StateTransition(
    val states: List<StateTransitionEntry> = emptyList(),
    val actions: List<Action> = emptyList(),
    val extra: Map<String, JsonElement> = emptyMap()
)

/**
 * Top-level NPC role file. Encompasses all four file types:
 * Variant, Abstract, Component, and Generic.
 *
 * Fields are nullable/optional because different types use different subsets.
 * Variant uses reference+modify. Abstract/Generic use instructions+states.
 * Component uses componentClass+content.
 */
data class NpcRole(
    val type: RoleType,

    // Variant fields
    val reference: String? = null,
    val modify: Map<String, JsonElement> = emptyMap(),

    // Component fields
    val componentClass: String? = null,
    val interfaceName: String? = null,
    val content: JsonObject? = null,

    // Template fields (Abstract/Generic)
    val startState: ComputeValue<String>? = null,
    val busyStates: List<String> = emptyList(),
    val appearance: ComputeValue<String>? = null,
    val maxHealth: ComputeValue<Number>? = null,
    val nameTranslationKey: ComputeValue<String>? = null,
    val debug: String? = null,

    // Behavior
    val instructions: List<Instruction> = emptyList(),
    val interactionInstruction: Instruction? = null,
    val deathInstruction: Instruction? = null,
    val stateTransitions: List<StateTransition> = emptyList(),
    val motionControllerList: List<MotionController> = emptyList(),

    // Parameters
    val parameters: Map<String, Parameter> = emptyMap(),
    val importStates: ImportStates? = null,
    val exportStates: ExportStates? = null,

    // Editor metadata ($-prefixed fields)
    val metadata: EditorMetadata = EditorMetadata(),

    // Catch-all for unknown fields
    val extra: Map<String, JsonElement> = emptyMap()
)
