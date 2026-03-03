package com.hyve.npc.compute

import org.junit.Assert.*
import org.junit.Test

class TokenTest {

    @Test
    fun `TokenType enum has all operator types`() {
        val ops = listOf(
            TokenType.PLUS, TokenType.MINUS, TokenType.MULTIPLY, TokenType.DIVIDE,
            TokenType.REMAINDER, TokenType.EXPONENT,
            TokenType.GREATER, TokenType.GREATER_EQUAL, TokenType.LESS, TokenType.LESS_EQUAL,
            TokenType.EQUAL, TokenType.NOT_EQUAL,
            TokenType.LOGICAL_AND, TokenType.LOGICAL_OR, TokenType.LOGICAL_NOT,
            TokenType.BITWISE_AND, TokenType.BITWISE_OR, TokenType.BITWISE_XOR, TokenType.BITWISE_NOT
        )
        assertEquals(19, ops.size)
    }

    @Test
    fun `TokenType enum has literal and structural types`() {
        val types = listOf(
            TokenType.NUMBER, TokenType.STRING, TokenType.BOOLEAN, TokenType.IDENTIFIER,
            TokenType.OPEN_PAREN, TokenType.CLOSE_PAREN,
            TokenType.OPEN_BRACKET, TokenType.CLOSE_BRACKET,
            TokenType.COMMA, TokenType.EOF
        )
        assertEquals(10, types.size)
    }

    @Test
    fun `Token holds type, value, and position`() {
        val token = Token(TokenType.NUMBER, "42", 0, 2)
        assertEquals(TokenType.NUMBER, token.type)
        assertEquals("42", token.value)
        assertEquals(0, token.start)
        assertEquals(2, token.end)
    }

    @Test
    fun `Token toString is readable`() {
        val token = Token(TokenType.IDENTIFIER, "ViewRange", 0, 9)
        val str = token.toString()
        assertTrue(str.contains("IDENTIFIER"))
        assertTrue(str.contains("ViewRange"))
    }

    @Test
    fun `TokenType has all 29 entries`() {
        assertEquals(29, TokenType.entries.size)
    }
}
