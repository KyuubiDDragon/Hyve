package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/**
 * A sensor filter attached to a sensor node (e.g., LineOfSight).
 */
data class SensorFilter(
    val type: String,
    val properties: Map<String, JsonElement> = emptyMap()
)

/**
 * A sensor node — the condition part of an instruction.
 *
 * The sealed hierarchy has specific subclasses for structurally significant types:
 * - State: gates behavior by NPC state name
 * - And/Or/Not: compound boolean logic
 * - Reference: delegates to a component
 * - Generic: all other sensor types, driven dynamically by the TypeRegistry
 */
sealed class Sensor {

    abstract val type: String
    open val filters: List<SensorFilter> get() = emptyList()
    open val enabled: ComputeValue<Boolean> get() = ComputeValue.Literal(true)
    open val extra: Map<String, JsonElement> get() = emptyMap()

    data class State(
        val state: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "State"
    }

    data class And(
        val sensors: List<Sensor>,
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "And"
    }

    data class Or(
        val sensors: List<Sensor>,
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "Or"
    }

    data class Not(
        val sensor: Sensor,
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "Not"
    }

    data class Reference(
        val reference: String,
        val modify: Map<String, JsonElement> = emptyMap(),
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "Reference"
    }

    /**
     * Catch-all for all other sensor types (Mob, Beacon, Damage, Player, Block,
     * Leash, Time, Eval, etc.). Properties are driven by the TypeRegistry.
     */
    data class Generic(
        override val type: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor()
}
