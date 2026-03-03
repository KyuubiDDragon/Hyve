package com.hyve.npc.editor

import com.hyve.npc.model.NpcRole
import com.hyve.npc.model.RoleType
import org.junit.Assert.*
import org.junit.Test

class NpcDocumentSyncTest {

    private val sync = NpcDocumentSync()

    private val validJson = """{
  "Type": "Abstract",
  "StartState": "Idle",
  "Instructions": []
}"""

    @Test
    fun `parseContent returns NpcRole on valid JSON`() {
        val result = sync.parseContent(validJson)
        assertTrue(result.isSuccess)
        assertEquals(RoleType.ABSTRACT, result.getOrThrow().type)
    }

    @Test
    fun `parseContent returns failure on invalid JSON`() {
        val result = sync.parseContent("not json")
        assertTrue(result.isFailure)
    }

    @Test
    fun `parseContent returns failure on empty string`() {
        val result = sync.parseContent("")
        assertTrue(result.isFailure)
    }

    @Test
    fun `parseContent returns failure on JSON without Type`() {
        val result = sync.parseContent("""{"Name": "Bear"}""")
        assertTrue(result.isFailure)
    }

    @Test
    fun `serializeRole produces valid JSON`() {
        val role = sync.parseContent(validJson).getOrThrow()
        val json = sync.serializeRole(role)
        assertTrue(json.contains("\"Type\": \"Abstract\""))
        assertTrue(json.contains("\"StartState\": \"Idle\""))
    }

    @Test
    fun `round-trip preserves content`() {
        val role = sync.parseContent(validJson).getOrThrow()
        val serialized = sync.serializeRole(role)
        val reparsed = sync.parseContent(serialized).getOrThrow()
        assertEquals(role.type, reparsed.type)
        assertEquals(role.startState, reparsed.startState)
    }

    @Test
    fun `parseContent preserves Variant reference`() {
        val json = """{"Type": "Variant", "Reference": "Roles/BaseBear"}"""
        val result = sync.parseContent(json)
        assertTrue(result.isSuccess)
        assertEquals("Roles/BaseBear", result.getOrThrow().reference)
    }
}
