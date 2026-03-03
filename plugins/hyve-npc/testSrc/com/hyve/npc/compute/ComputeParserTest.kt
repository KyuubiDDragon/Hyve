package com.hyve.npc.compute

import org.junit.Assert.*
import org.junit.Test

class ComputeParserTest {

    private fun parse(input: String): ComputeNode = ComputeParser.parse(input)

    // --- Primaries ---

    @Test
    fun `parse integer literal`() {
        val node = parse("42") as ComputeNode.NumberLiteral
        assertEquals(42.0, node.value, 0.0)
    }

    @Test
    fun `parse decimal literal`() {
        val node = parse("3.14") as ComputeNode.NumberLiteral
        assertEquals(3.14, node.value, 0.001)
    }

    @Test
    fun `parse string literal`() {
        val node = parse("\"hello\"") as ComputeNode.StringLiteral
        assertEquals("hello", node.value)
    }

    @Test
    fun `parse boolean true`() {
        val node = parse("true") as ComputeNode.BooleanLiteral
        assertTrue(node.value)
    }

    @Test
    fun `parse boolean false`() {
        val node = parse("false") as ComputeNode.BooleanLiteral
        assertFalse(node.value)
    }

    @Test
    fun `parse identifier`() {
        val node = parse("ViewRange") as ComputeNode.Identifier
        assertEquals("ViewRange", node.name)
    }

    @Test
    fun `parse parenthesized expression`() {
        val node = parse("(42)") as ComputeNode.NumberLiteral
        assertEquals(42.0, node.value, 0.0)
    }

    @Test
    fun `parse empty array literal`() {
        val node = parse("[]") as ComputeNode.ArrayLiteral
        assertTrue(node.elements.isEmpty())
    }

    @Test
    fun `parse array literal with elements`() {
        val node = parse("[1, 2, 3]") as ComputeNode.ArrayLiteral
        assertEquals(3, node.elements.size)
        assertEquals(1.0, (node.elements[0] as ComputeNode.NumberLiteral).value, 0.0)
    }

    @Test(expected = ComputeParseError::class)
    fun `parse empty string throws`() {
        parse("")
    }

    @Test(expected = ComputeParseError::class)
    fun `parse unmatched paren throws`() {
        parse("(42")
    }

    // --- Arithmetic operators ---

    @Test
    fun `parse addition`() {
        val node = parse("a + 1") as ComputeNode.BinaryOp
        assertEquals("+", node.operator)
        assertEquals("a", (node.left as ComputeNode.Identifier).name)
        assertEquals(1.0, (node.right as ComputeNode.NumberLiteral).value, 0.0)
    }

    @Test
    fun `parse multiplication binds tighter than addition`() {
        // a + b * c => a + (b * c)
        val node = parse("a + b * c") as ComputeNode.BinaryOp
        assertEquals("+", node.operator)
        val right = node.right as ComputeNode.BinaryOp
        assertEquals("*", right.operator)
    }

    @Test
    fun `parse exponentiation is right-associative`() {
        // 2 ** 3 ** 4 => 2 ** (3 ** 4)
        val node = parse("2 ** 3 ** 4") as ComputeNode.BinaryOp
        assertEquals("**", node.operator)
        val right = node.right as ComputeNode.BinaryOp
        assertEquals("**", right.operator)
    }

    // --- Comparison operators ---

    @Test
    fun `parse comparison operators`() {
        for (op in listOf(">", ">=", "<", "<=", "==", "!=")) {
            val node = parse("a $op b") as ComputeNode.BinaryOp
            assertEquals(op, node.operator)
        }
    }

    // --- Logical operators ---

    @Test
    fun `logical AND binds tighter than OR`() {
        // a || b && c => a || (b && c)
        val node = parse("a || b && c") as ComputeNode.BinaryOp
        assertEquals("||", node.operator)
        val right = node.right as ComputeNode.BinaryOp
        assertEquals("&&", right.operator)
    }

    // --- Unary operators ---

    @Test
    fun `parse unary negation`() {
        val node = parse("-42") as ComputeNode.UnaryOp
        assertEquals("-", node.operator)
        assertEquals(42.0, (node.operand as ComputeNode.NumberLiteral).value, 0.0)
    }

    @Test
    fun `parse logical not`() {
        val node = parse("!x") as ComputeNode.UnaryOp
        assertEquals("!", node.operator)
        assertEquals("x", (node.operand as ComputeNode.Identifier).name)
    }

    @Test
    fun `parse bitwise not`() {
        val node = parse("~x") as ComputeNode.UnaryOp
        assertEquals("~", node.operator)
    }

    // --- Real Hytale expressions ---

    @Test
    fun `parse HearingRange + 1`() {
        val node = parse("HearingRange + 1") as ComputeNode.BinaryOp
        assertEquals("+", node.operator)
        assertEquals("HearingRange", (node.left as ComputeNode.Identifier).name)
    }

    @Test
    fun `parse AlertedRange * 2`() {
        val node = parse("AlertedRange * 2") as ComputeNode.BinaryOp
        assertEquals("*", node.operator)
        assertEquals("AlertedRange", (node.left as ComputeNode.Identifier).name)
        assertEquals(2.0, (node.right as ComputeNode.NumberLiteral).value, 0.0)
    }

    @Test
    fun `parse ViewRange divided by DistractedPenalty`() {
        val node = parse("ViewRange / DistractedPenalty") as ComputeNode.BinaryOp
        assertEquals("/", node.operator)
    }

    @Test
    fun `parse negated function call — !isEmptyStringArray(FlockArray)`() {
        val node = parse("!isEmptyStringArray(FlockArray)") as ComputeNode.UnaryOp
        assertEquals("!", node.operator)
        val call = node.operand as ComputeNode.FunctionCall
        assertEquals("isEmptyStringArray", call.name)
        assertEquals(1, call.args.size)
        assertEquals("FlockArray", (call.args[0] as ComputeNode.Identifier).name)
    }

    @Test
    fun `parse function call with two args`() {
        val node = parse("max(a, b)") as ComputeNode.FunctionCall
        assertEquals("max", node.name)
        assertEquals(2, node.args.size)
    }
}
