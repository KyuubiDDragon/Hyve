package com.hyve.npc.compute

import org.junit.Assert.*
import org.junit.Test

class ComputeParserEdgeCaseTest {

    private fun parse(input: String) = ComputeParser.parse(input)

    @Test
    fun `function call with no args`() {
        val node = parse("random()") as ComputeNode.FunctionCall
        assertEquals("random", node.name)
        assertTrue(node.args.isEmpty())
    }

    @Test
    fun `nested function calls`() {
        val node = parse("max(min(a, b), c)") as ComputeNode.FunctionCall
        assertEquals("max", node.name)
        val inner = node.args[0] as ComputeNode.FunctionCall
        assertEquals("min", inner.name)
    }

    @Test
    fun `index access on identifier`() {
        val node = parse("arr[0]") as ComputeNode.IndexAccess
        assertEquals("arr", (node.target as ComputeNode.Identifier).name)
        assertEquals(0.0, (node.index as ComputeNode.NumberLiteral).value, 0.0)
    }

    @Test
    fun `array literal with expressions`() {
        val node = parse("[a + 1, b * 2]") as ComputeNode.ArrayLiteral
        assertEquals(2, node.elements.size)
        assertTrue(node.elements[0] is ComputeNode.BinaryOp)
    }

    @Test
    fun `parenthesized override precedence`() {
        // (a + b) * c => * at top
        val node = parse("(a + b) * c") as ComputeNode.BinaryOp
        assertEquals("*", node.operator)
        val left = node.left as ComputeNode.BinaryOp
        assertEquals("+", left.operator)
    }

    @Test
    fun `tryParse returns success`() {
        val result = ComputeParser.tryParse("a + 1")
        assertTrue(result is ComputeParseResult.Success)
    }

    @Test
    fun `tryParse returns failure on bad input`() {
        val result = ComputeParser.tryParse("@bad")
        assertTrue(result is ComputeParseResult.Failure)
    }

    @Test
    fun `tryParse failure has position`() {
        val result = ComputeParser.tryParse("(a +") as ComputeParseResult.Failure
        assertTrue(result.position >= 0)
    }
}
