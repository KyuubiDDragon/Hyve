package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/** A body motion node — physical movement behavior. */
sealed class BodyMotion {
    abstract val type: String
    open val extra: Map<String, JsonElement> get() = emptyMap()

    data object Nothing : BodyMotion() {
        override val type: String get() = "Nothing"
    }

    data class Generic(
        override val type: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : BodyMotion()
}

/** A head motion node — head orientation behavior. */
sealed class HeadMotion {
    abstract val type: String
    open val extra: Map<String, JsonElement> get() = emptyMap()

    data object Nothing : HeadMotion() {
        override val type: String get() = "Nothing"
    }

    data class Generic(
        override val type: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : HeadMotion()
}
