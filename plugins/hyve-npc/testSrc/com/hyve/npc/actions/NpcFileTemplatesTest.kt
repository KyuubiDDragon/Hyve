package com.hyve.npc.actions

import com.hyve.npc.model.RoleType
import com.hyve.npc.parser.NpcJsonParser
import org.junit.Assert.*
import org.junit.Test

class NpcFileTemplatesTest {

    private val parser = NpcJsonParser()

    @Test
    fun `variant template parses as VARIANT role type`() {
        val json = NpcFileTemplates.forType(RoleType.VARIANT)
        val role = parser.parse(json)
        assertEquals(RoleType.VARIANT, role.type)
    }

    @Test
    fun `abstract template parses as ABSTRACT role type`() {
        val json = NpcFileTemplates.forType(RoleType.ABSTRACT)
        val role = parser.parse(json)
        assertEquals(RoleType.ABSTRACT, role.type)
    }

    @Test
    fun `generic template parses as GENERIC role type`() {
        val json = NpcFileTemplates.forType(RoleType.GENERIC)
        val role = parser.parse(json)
        assertEquals(RoleType.GENERIC, role.type)
    }

    @Test
    fun `component template parses as COMPONENT role type`() {
        val json = NpcFileTemplates.forType(RoleType.COMPONENT)
        val role = parser.parse(json)
        assertEquals(RoleType.COMPONENT, role.type)
    }
}
