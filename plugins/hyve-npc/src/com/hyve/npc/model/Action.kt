package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/** An action node — the effect part of an instruction. */
sealed class Action {
    abstract val type: String
    open val extra: Map<String, JsonElement> get() = emptyMap()

    data class State(
        val state: String,
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Action() {
        override val type: String get() = "State"
    }

    data class ParentState(
        val state: String,
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Action() {
        override val type: String get() = "ParentState"
    }

    data class Generic(
        override val type: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Action()
}
