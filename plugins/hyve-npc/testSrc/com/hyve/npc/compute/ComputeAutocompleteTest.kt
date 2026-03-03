package com.hyve.npc.compute

import org.junit.Assert.*
import org.junit.Test

class ComputeAutocompleteTest {

    @Test
    fun `complete empty prefix returns all items`() {
        val items = ComputeAutocomplete.complete("", 0, setOf("ViewRange", "Speed"))
        assertTrue(items.size >= 2) // at least the parameters
    }

    @Test
    fun `complete prefix filters by name`() {
        val items = ComputeAutocomplete.complete("Vi", 2, setOf("ViewRange", "ViewSector", "Speed"))
        assertTrue(items.all { it.label.startsWith("Vi", ignoreCase = true) })
        assertEquals(2, items.size)
    }

    @Test
    fun `complete includes builtin functions`() {
        val items = ComputeAutocomplete.complete("ma", 2, emptySet())
        assertTrue(items.any { it.label == "max" })
        assertTrue(items.any { it.label == "makeRange" })
    }

    @Test
    fun `complete includes PI constant`() {
        val items = ComputeAutocomplete.complete("P", 1, emptySet())
        assertTrue(items.any { it.label == "PI" })
    }

    @Test
    fun `function completion has detail with signature`() {
        val items = ComputeAutocomplete.complete("max", 3, emptySet())
        val maxItem = items.find { it.label == "max" }
        assertNotNull(maxItem)
        assertEquals(CompletionKind.FUNCTION, maxItem!!.kind)
        assertTrue(maxItem.detail!!.contains("number"))
    }

    @Test
    fun `parameter completion is VARIABLE kind`() {
        val items = ComputeAutocomplete.complete("View", 4, setOf("ViewRange"))
        val item = items.find { it.label == "ViewRange" }
        assertNotNull(item)
        assertEquals(CompletionKind.VARIABLE, item!!.kind)
    }

    @Test
    fun `extract prefix from cursor in expression`() {
        val prefix = ComputeAutocomplete.extractPrefix("ViewRange + Hea", 15)
        assertEquals("Hea", prefix)
    }

    @Test
    fun `extract prefix at start of expression`() {
        val prefix = ComputeAutocomplete.extractPrefix("Vi", 2)
        assertEquals("Vi", prefix)
    }
}
