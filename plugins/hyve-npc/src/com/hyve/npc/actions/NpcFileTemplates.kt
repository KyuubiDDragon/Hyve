package com.hyve.npc.actions

import com.hyve.npc.model.RoleType

/**
 * Minimal valid JSON skeletons for each NPC role type.
 * These produce valid NpcRole objects when parsed by NpcJsonParser.
 */
object NpcFileTemplates {

    fun forType(type: RoleType): String = when (type) {
        RoleType.VARIANT -> VARIANT
        RoleType.ABSTRACT -> ABSTRACT
        RoleType.GENERIC -> GENERIC
        RoleType.COMPONENT -> COMPONENT
    }

    private val VARIANT = """
        {
          "Type": "Variant",
          "Extends": "",
          "Instructions": []
        }
    """.trimIndent()

    private val ABSTRACT = """
        {
          "Type": "Abstract",
          "Instructions": []
        }
    """.trimIndent()

    private val GENERIC = """
        {
          "Type": "Generic",
          "Instructions": []
        }
    """.trimIndent()

    private val COMPONENT = """
        {
          "Type": "Component",
          "Instructions": []
        }
    """.trimIndent()
}
