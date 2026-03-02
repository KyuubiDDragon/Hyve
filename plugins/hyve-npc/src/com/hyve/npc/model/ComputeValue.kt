package com.hyve.npc.model

/**
 * A value that is either a concrete literal or a Compute expression string.
 * Any NPC field that supports {"Compute": "expr"} polymorphism uses this type.
 */
sealed class ComputeValue<out T> {

    abstract val isCompute: Boolean

    /** The literal value if this is a Literal, null if Compute. */
    abstract val literalOrNull: T?

    data class Literal<T>(val value: T) : ComputeValue<T>() {
        override val isCompute: Boolean get() = false
        override val literalOrNull: T get() = value
    }

    data class Compute<T>(val expression: String) : ComputeValue<T>() {
        override val isCompute: Boolean get() = true
        override val literalOrNull: T? get() = null
    }
}
