package com.hyve.npc.descriptor

import kotlinx.serialization.json.*

/**
 * Loads TypeDescriptor objects from npc_descriptors.json content.
 *
 * The JSON format is an array of objects with PascalCase keys matching
 * the Hytale NPC descriptor schema.
 */
object DescriptorLoader {

    fun load(jsonString: String): List<TypeDescriptor> {
        val array = Json.parseToJsonElement(jsonString).jsonArray
        return array.map { parseDescriptor(it.jsonObject) }
    }

    private fun parseDescriptor(obj: JsonObject): TypeDescriptor {
        return TypeDescriptor(
            name = obj["Name"]?.jsonPrimitive?.content ?: "",
            category = obj["Category"]?.jsonPrimitive?.content ?: "",
            state = obj["State"]?.jsonPrimitive?.content ?: "Active",
            shortDescription = obj["ShortDescription"]?.jsonPrimitive?.content ?: "",
            longDescription = obj["LongDescription"]?.jsonPrimitive?.content ?: "",
            attributes = obj["Attributes"]?.jsonArray?.map { parseAttribute(it.jsonObject) } ?: emptyList(),
            tags = obj["Tags"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
        )
    }

    private fun parseAttribute(obj: JsonObject): AttributeDescriptor {
        return AttributeDescriptor(
            name = obj["Name"]?.jsonPrimitive?.content ?: "",
            type = obj["Type"]?.jsonPrimitive?.content ?: "String",
            required = obj["Required"]?.jsonPrimitive?.content ?: "OPTIONAL",
            computable = obj["Computable"]?.jsonPrimitive?.booleanOrNull ?: false,
            state = obj["State"]?.jsonPrimitive?.contentOrNull,
            shortDescription = obj["ShortDescription"]?.jsonPrimitive?.content ?: "",
            longDescription = obj["LongDescription"]?.jsonPrimitive?.content ?: "",
            defaultValue = obj["DefaultValue"]?.jsonPrimitive?.contentOrNull,
            domain = obj["Domain"]?.jsonPrimitive?.contentOrNull,
            minSize = obj["MinSize"]?.jsonPrimitive?.intOrNull,
            maxSize = obj["MaxSize"]?.jsonPrimitive?.intOrNull,
            validator = obj["Validator"]?.jsonObject?.let { parseValidator(it) },
            flagDescriptions = obj["FlagDescriptions"]?.jsonArray?.map { parseFlagDescription(it.jsonObject) } ?: emptyList()
        )
    }

    private fun parseValidator(obj: JsonObject): AttributeValidator {
        val type = obj["Type"]?.jsonPrimitive?.content ?: return AttributeValidator.Other("Unknown")
        return when (type) {
            "StringNotEmpty" -> AttributeValidator.StringNotEmpty
            "StringNullOrNotEmpty" -> AttributeValidator.StringNullOrNotEmpty
            "ArrayNotEmpty" -> AttributeValidator.ArrayNotEmpty
            "IntRange" -> AttributeValidator.IntRange(
                lower = obj["Lower"]?.jsonPrimitive?.int ?: 0,
                upper = obj["Upper"]?.jsonPrimitive?.int ?: Int.MAX_VALUE,
                relationLower = obj["RelationLower"]?.jsonPrimitive?.content ?: "GreaterEqual",
                relationUpper = obj["RelationUpper"]?.jsonPrimitive?.content ?: "LessEqual"
            )
            "DoubleRange" -> AttributeValidator.DoubleRange(
                lower = obj["Lower"]?.jsonPrimitive?.double ?: 0.0,
                upper = obj["Upper"]?.jsonPrimitive?.double ?: Double.MAX_VALUE,
                relationLower = obj["RelationLower"]?.jsonPrimitive?.content ?: "GreaterEqual",
                relationUpper = obj["RelationUpper"]?.jsonPrimitive?.content ?: "LessEqual"
            )
            "Enum" -> AttributeValidator.EnumValues(
                values = obj["Values"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
            )
            else -> {
                val raw = obj.filterKeys { it != "Type" }.mapValues { (_, v) ->
                    when {
                        v is JsonPrimitive && v.isString -> v.content
                        v is JsonPrimitive -> v.content
                        else -> v.toString()
                    }
                }
                AttributeValidator.Other(type, raw)
            }
        }
    }

    private fun parseFlagDescription(obj: JsonObject): FlagDescription {
        return FlagDescription(
            value = obj["Value"]?.jsonPrimitive?.content ?: "",
            description = obj["Description"]?.jsonPrimitive?.content ?: ""
        )
    }
}
