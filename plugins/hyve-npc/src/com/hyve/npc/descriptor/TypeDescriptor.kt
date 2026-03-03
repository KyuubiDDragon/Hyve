package com.hyve.npc.descriptor

/**
 * Metadata for a single NPC type (sensor, action, motion, etc.)
 * loaded from npc_descriptors.json.
 *
 * Provides attribute definitions, validators, documentation,
 * and deprecation state for editor palette display, inline editing,
 * and validation.
 */
data class TypeDescriptor(
    val name: String,
    val category: String,
    val state: String = "Active",
    val shortDescription: String = "",
    val longDescription: String = "",
    val attributes: List<AttributeDescriptor> = emptyList(),
    val tags: List<String> = emptyList()
) {
    val isDeprecated: Boolean get() = state.equals("Deprecated", ignoreCase = true)
}

/**
 * Definition of a single attribute on an NPC type descriptor.
 */
data class AttributeDescriptor(
    val name: String,
    val type: String,
    val required: String = "OPTIONAL",
    val computable: Boolean = false,
    val state: String? = null,
    val shortDescription: String = "",
    val longDescription: String = "",
    val defaultValue: String? = null,
    val domain: String? = null,
    val minSize: Int? = null,
    val maxSize: Int? = null,
    val validator: AttributeValidator? = null,
    val flagDescriptions: List<FlagDescription> = emptyList()
) {
    val isRequired: Boolean get() = required.equals("REQUIRED", ignoreCase = true)
}

/**
 * Attribute validation rules parsed from descriptor JSON.
 */
sealed class AttributeValidator {
    data object StringNotEmpty : AttributeValidator()
    data object StringNullOrNotEmpty : AttributeValidator()
    data object ArrayNotEmpty : AttributeValidator()

    data class IntRange(
        val lower: Int,
        val upper: Int,
        val relationLower: String = "GreaterEqual",
        val relationUpper: String = "LessEqual"
    ) : AttributeValidator()

    data class DoubleRange(
        val lower: Double,
        val upper: Double,
        val relationLower: String = "GreaterEqual",
        val relationUpper: String = "LessEqual"
    ) : AttributeValidator()

    data class EnumValues(val values: List<String>) : AttributeValidator()

    /** Fallback for unrecognized validator types. */
    data class Other(val type: String, val raw: Map<String, Any?> = emptyMap()) : AttributeValidator()
}

data class FlagDescription(val value: String, val description: String)

/**
 * Standard category names used in npc_descriptors.json.
 */
object DescriptorCategory {
    const val SENSOR = "Sensor"
    const val ACTION = "Action"
    const val BODY_MOTION = "BodyMotion"
    const val HEAD_MOTION = "HeadMotion"
}
