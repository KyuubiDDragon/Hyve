package com.hyve.npc.compute

import org.junit.Assert.*
import org.junit.Test

class ComputeAstTest {

    @Test
    fun `NumberLiteral holds value`() {
        val node = ComputeNode.NumberLiteral(42.0)
        assertEquals(42.0, node.value, 0.0)
    }

    @Test
    fun `BinaryOp holds operator and children`() {
        val left = ComputeNode.Identifier("a")
        val right = ComputeNode.NumberLiteral(1.0)
        val node = ComputeNode.BinaryOp("+", left, right)
        assertEquals("+", node.operator)
        assertSame(left, node.left)
        assertSame(right, node.right)
    }

    @Test
    fun `FunctionCall holds name and args`() {
        val arg = ComputeNode.Identifier("x")
        val node = ComputeNode.FunctionCall("max", listOf(arg, ComputeNode.NumberLiteral(10.0)))
        assertEquals("max", node.name)
        assertEquals(2, node.args.size)
    }

    @Test
    fun `all node types are sealed subclasses`() {
        val nodes: List<ComputeNode> = listOf(
            ComputeNode.NumberLiteral(1.0),
            ComputeNode.StringLiteral("hi"),
            ComputeNode.BooleanLiteral(true),
            ComputeNode.Identifier("x"),
            ComputeNode.UnaryOp("!", ComputeNode.BooleanLiteral(false)),
            ComputeNode.BinaryOp("+", ComputeNode.NumberLiteral(1.0), ComputeNode.NumberLiteral(2.0)),
            ComputeNode.FunctionCall("f", emptyList()),
            ComputeNode.ArrayLiteral(emptyList()),
            ComputeNode.IndexAccess(ComputeNode.Identifier("arr"), ComputeNode.NumberLiteral(0.0))
        )
        assertEquals(9, nodes.size)
    }
}
