package com.hyve.npc.editor

import org.junit.Assert.*
import org.junit.Test

class NpcFileDetectorTest {

    @Test
    fun `detects Abstract type`() {
        val json = """{"Type": "Abstract", "Instructions": []}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `detects Variant type`() {
        val json = """{"Type": "Variant", "Reference": "Roles/Bear"}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `detects Component type`() {
        val json = """{"Type": "Component", "Class": "Instruction"}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `detects Generic type`() {
        val json = """{"Type": "Generic", "Instructions": []}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `rejects unknown Type value`() {
        val json = """{"Type": "SomethingElse", "Data": []}"""
        assertFalse(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `rejects JSON without Type field`() {
        val json = """{"Name": "Bear", "Health": 100}"""
        assertFalse(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `rejects non-JSON content`() {
        assertFalse(NpcFileDetector.isNpcRoleJson("not json at all"))
    }

    @Test
    fun `rejects empty string`() {
        assertFalse(NpcFileDetector.isNpcRoleJson(""))
    }

    @Test
    fun `rejects JSON array`() {
        assertFalse(NpcFileDetector.isNpcRoleJson("""[{"Type": "Abstract"}]"""))
    }

    @Test
    fun `Type check is case-sensitive`() {
        val json = """{"Type": "abstract"}"""
        assertFalse(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `detects NPC path pattern`() {
        assertTrue(NpcFileDetector.isNpcRolePath("Server/NPC/Roles/Bear.json"))
        assertTrue(NpcFileDetector.isNpcRolePath("Server/NPC/Roles/Combat/Bear.json"))
        assertTrue(NpcFileDetector.isNpcRolePath("path/to/Server/NPC/Roles/Bear.json"))
    }

    @Test
    fun `rejects non-NPC paths`() {
        assertFalse(NpcFileDetector.isNpcRolePath("Server/Config/settings.json"))
        assertFalse(NpcFileDetector.isNpcRolePath("package.json"))
        assertFalse(NpcFileDetector.isNpcRolePath("NPC/Roles/Bear.json")) // missing Server prefix
    }

    @Test
    fun `rejects non-json extension in path`() {
        assertFalse(NpcFileDetector.isNpcRolePath("Server/NPC/Roles/Bear.txt"))
    }
}
