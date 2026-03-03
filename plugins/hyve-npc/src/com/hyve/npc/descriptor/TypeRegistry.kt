package com.hyve.npc.descriptor

/**
 * In-memory index of NPC type descriptors loaded from npc_descriptors.json.
 *
 * Provides O(1) lookup by name, category filtering, and attribute access
 * for editor palette display, inline editing, validation, and autocomplete.
 */
class TypeRegistry private constructor(
    private val byName: Map<String, TypeDescriptor>,
    private val byCategory: Map<String, List<TypeDescriptor>>
) {
    val allTypes: List<TypeDescriptor> get() = byName.values.toList()

    val categories: Set<String> get() = byCategory.keys

    val isEmpty: Boolean get() = byName.isEmpty()

    fun getByName(name: String): TypeDescriptor? = byName[name]

    fun getByCategory(category: String): List<TypeDescriptor> = byCategory[category] ?: emptyList()

    fun getActiveByCategory(category: String): List<TypeDescriptor> =
        getByCategory(category).filter { !it.isDeprecated }

    fun getAttribute(typeName: String, attributeName: String): AttributeDescriptor? =
        getByName(typeName)?.attributes?.find { it.name == attributeName }

    companion object {
        fun fromDescriptors(descriptors: List<TypeDescriptor>): TypeRegistry {
            val byName = descriptors.associateBy { it.name }
            val byCategory = descriptors.groupBy { it.category }
            return TypeRegistry(byName, byCategory)
        }

        fun fromJson(json: String): TypeRegistry {
            val descriptors = DescriptorLoader.load(json)
            return fromDescriptors(descriptors)
        }

        fun empty(): TypeRegistry = TypeRegistry(emptyMap(), emptyMap())
    }
}
