package com.hyve.npc.compute

import org.junit.Assert.*
import org.junit.Test

class ComputeValidatorTest {

    @Test
    fun `valid simple parameter reference`() {
        val result = ComputeValidator.validate("ViewRange", setOf("ViewRange"))
        assertTrue(result.valid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `valid arithmetic expression`() {
        val result = ComputeValidator.validate("ViewRange + 1", setOf("ViewRange"))
        assertTrue(result.valid)
    }

    @Test
    fun `unknown identifier flagged`() {
        val result = ComputeValidator.validate("UnknownParam", setOf("ViewRange"))
        assertFalse(result.valid)
        assertTrue(result.unresolvedVariables.contains("UnknownParam"))
    }

    @Test
    fun `builtin function is not flagged`() {
        val result = ComputeValidator.validate("max(a, b)", setOf("a", "b"))
        assertTrue(result.valid)
    }

    @Test
    fun `builtin constant PI is not flagged`() {
        val result = ComputeValidator.validate("PI", emptySet())
        assertTrue(result.valid)
    }

    @Test
    fun `syntax error detected`() {
        val result = ComputeValidator.validate("a +", emptySet())
        assertFalse(result.valid)
        assertTrue(result.errors.any { it.contains("error", ignoreCase = true) || it.contains("Unexpected", ignoreCase = true) })
    }

    @Test
    fun `referenced variables extracted`() {
        val result = ComputeValidator.validate("ViewRange / DistractedPenalty", setOf("ViewRange", "DistractedPenalty"))
        assertEquals(setOf("ViewRange", "DistractedPenalty"), result.referencedVariables)
    }

    @Test
    fun `function arity mismatch detected`() {
        val result = ComputeValidator.validate("max(a)", setOf("a"))
        assertFalse(result.valid)
        assertTrue(result.errors.any { it.contains("argument", ignoreCase = true) })
    }

    @Test
    fun `negated function call is valid`() {
        val result = ComputeValidator.validate("!isEmptyStringArray(FlockArray)", setOf("FlockArray"))
        assertTrue(result.valid)
    }

    @Test
    fun `empty expression is invalid`() {
        val result = ComputeValidator.validate("", emptySet())
        assertFalse(result.valid)
    }
}
