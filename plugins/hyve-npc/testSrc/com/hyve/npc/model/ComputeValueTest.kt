package com.hyve.npc.model

import org.junit.Assert.*
import org.junit.Test

class ComputeValueTest {

    @Test
    fun `literal wraps a concrete value`() {
        val lit = ComputeValue.Literal(42)
        assertEquals(42, lit.value)
        assertFalse(lit.isCompute)
    }

    @Test
    fun `compute wraps an expression string`() {
        val comp = ComputeValue.Compute<Int>("Health * 2")
        assertEquals("Health * 2", comp.expression)
        assertTrue(comp.isCompute)
    }

    @Test
    fun `literal equality by value`() {
        assertEquals(ComputeValue.Literal("hello"), ComputeValue.Literal("hello"))
        assertNotEquals(ComputeValue.Literal("hello"), ComputeValue.Literal("world"))
    }

    @Test
    fun `compute equality by expression`() {
        assertEquals(
            ComputeValue.Compute<Int>("a + b"),
            ComputeValue.Compute<Int>("a + b")
        )
    }

    @Test
    fun `literalOrNull returns value for literal`() {
        val lit = ComputeValue.Literal(3.14)
        assertEquals(3.14, lit.literalOrNull, 0.001)
    }

    @Test
    fun `literalOrNull returns null for compute`() {
        val comp = ComputeValue.Compute<Double>("PI")
        assertNull(comp.literalOrNull)
    }
}
