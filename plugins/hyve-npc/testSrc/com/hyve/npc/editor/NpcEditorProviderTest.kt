package com.hyve.npc.editor

import org.junit.Assert.*
import org.junit.Test

/**
 * Tests NpcEditorProvider file acceptance logic.
 *
 * Uses NpcFileDetector directly since VirtualFile mocking requires
 * IntelliJ test infrastructure. The provider delegates to the detector,
 * so testing the detector covers the acceptance logic.
 */
class NpcEditorProviderTest {

    @Test
    fun `accepts Abstract role JSON by content`() {
        val json = """{
  "Type": "Abstract",
  "StartState": "Idle",
  "Instructions": []
}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `accepts Variant role JSON by content`() {
        val json = """{
  "Type": "Variant",
  "Reference": "Roles/BaseBear"
}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `rejects arbitrary JSON`() {
        val json = """{"version": "1.0", "settings": {}}"""
        assertFalse(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `accepts file by NPC role path`() {
        assertTrue(NpcFileDetector.isNpcRolePath("C:/Assets/Server/NPC/Roles/Bear.json"))
    }

    @Test
    fun `rejects file by non-NPC path`() {
        assertFalse(NpcFileDetector.isNpcRolePath("C:/project/settings.json"))
    }

    @Test
    fun `handles large NPC file content detection`() {
        val json = buildString {
            append("""{"Type": "Abstract", "Instructions": [""")
            repeat(100) { append("""{"Sensor": {"Type": "State", "State": "Idle"}},""") }
            append("""{"Sensor": {"Type": "State", "State": "End"}}""")
            append("]}")
        }
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }
}
