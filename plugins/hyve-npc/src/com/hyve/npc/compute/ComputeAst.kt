package com.hyve.npc.compute

/**
 * AST nodes produced by the compute expression parser.
 *
 * Represents the structure of compute expressions for validation
 * and autocomplete. No evaluation — the game engine handles that.
 */
sealed class ComputeNode {

    data class NumberLiteral(val value: Double) : ComputeNode()

    data class StringLiteral(val value: String) : ComputeNode()

    data class BooleanLiteral(val value: Boolean) : ComputeNode()

    data class Identifier(val name: String) : ComputeNode()

    data class UnaryOp(val operator: String, val operand: ComputeNode) : ComputeNode()

    data class BinaryOp(val operator: String, val left: ComputeNode, val right: ComputeNode) : ComputeNode()

    data class FunctionCall(val name: String, val args: List<ComputeNode>) : ComputeNode()

    data class ArrayLiteral(val elements: List<ComputeNode>) : ComputeNode()

    data class IndexAccess(val target: ComputeNode, val index: ComputeNode) : ComputeNode()
}
