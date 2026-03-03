package com.hyve.npc.compute

import org.junit.Assert.*
import org.junit.Test

class ComputeTokenizerTest {

    private fun tokenize(input: String): List<Token> = ComputeTokenizer.tokenize(input)
    private fun types(input: String): List<TokenType> = tokenize(input).map { it.type }

    @Test
    fun `tokenize integer`() {
        val tokens = tokenize("42")
        assertEquals(listOf(TokenType.NUMBER, TokenType.EOF), types("42"))
        assertEquals("42", tokens[0].value)
    }

    @Test
    fun `tokenize decimal`() {
        assertEquals("3.14", tokenize("3.14")[0].value)
        assertEquals(".5", tokenize(".5")[0].value)
    }

    @Test
    fun `tokenize scientific notation`() {
        assertEquals("1e5", tokenize("1e5")[0].value)
        assertEquals("3.14e-2", tokenize("3.14e-2")[0].value)
    }

    @Test
    fun `tokenize double-quoted string`() {
        val tokens = tokenize("\"hello\"")
        assertEquals(TokenType.STRING, tokens[0].type)
        assertEquals("hello", tokens[0].value)
    }

    @Test
    fun `tokenize single-quoted string`() {
        val tokens = tokenize("'world'")
        assertEquals(TokenType.STRING, tokens[0].type)
        assertEquals("world", tokens[0].value)
    }

    @Test
    fun `tokenize boolean keywords`() {
        assertEquals(listOf(TokenType.BOOLEAN, TokenType.EOF), types("true"))
        assertEquals(listOf(TokenType.BOOLEAN, TokenType.EOF), types("false"))
        assertEquals("true", tokenize("true")[0].value)
    }

    @Test
    fun `tokenize identifier`() {
        val tokens = tokenize("ViewRange")
        assertEquals(TokenType.IDENTIFIER, tokens[0].type)
        assertEquals("ViewRange", tokens[0].value)
    }

    @Test
    fun `tokenize identifier with underscore`() {
        assertEquals("_private", tokenize("_private")[0].value)
        assertEquals("view_range", tokenize("view_range")[0].value)
    }

    @Test
    fun `tokenize all single-char operators`() {
        val input = "+ - * / % > < ! ~ & | ^ ( ) [ ] ,"
        val expected = listOf(
            TokenType.PLUS, TokenType.MINUS, TokenType.MULTIPLY, TokenType.DIVIDE,
            TokenType.REMAINDER, TokenType.GREATER, TokenType.LESS, TokenType.LOGICAL_NOT,
            TokenType.BITWISE_NOT, TokenType.BITWISE_AND, TokenType.BITWISE_OR,
            TokenType.BITWISE_XOR, TokenType.OPEN_PAREN, TokenType.CLOSE_PAREN,
            TokenType.OPEN_BRACKET, TokenType.CLOSE_BRACKET, TokenType.COMMA, TokenType.EOF
        )
        assertEquals(expected, types(input))
    }

    @Test
    fun `tokenize two-char operators`() {
        assertEquals(listOf(TokenType.EXPONENT, TokenType.EOF), types("**"))
        assertEquals(listOf(TokenType.GREATER_EQUAL, TokenType.EOF), types(">="))
        assertEquals(listOf(TokenType.LESS_EQUAL, TokenType.EOF), types("<="))
        assertEquals(listOf(TokenType.EQUAL, TokenType.EOF), types("=="))
        assertEquals(listOf(TokenType.NOT_EQUAL, TokenType.EOF), types("!="))
        assertEquals(listOf(TokenType.LOGICAL_AND, TokenType.EOF), types("&&"))
        assertEquals(listOf(TokenType.LOGICAL_OR, TokenType.EOF), types("||"))
    }

    @Test
    fun `tokenize real expression — arithmetic`() {
        val expected = listOf(
            TokenType.IDENTIFIER, TokenType.PLUS, TokenType.NUMBER, TokenType.EOF
        )
        assertEquals(expected, types("HearingRange + 1"))
    }

    @Test
    fun `tokenize real expression — function call`() {
        val expected = listOf(
            TokenType.LOGICAL_NOT, TokenType.IDENTIFIER, TokenType.OPEN_PAREN,
            TokenType.IDENTIFIER, TokenType.CLOSE_PAREN, TokenType.EOF
        )
        assertEquals(expected, types("!isEmptyStringArray(FlockArray)"))
    }

    @Test
    fun `tracks token positions`() {
        val tokens = tokenize("a + b")
        assertEquals(0, tokens[0].start); assertEquals(1, tokens[0].end) // a
        assertEquals(2, tokens[1].start); assertEquals(3, tokens[1].end) // +
        assertEquals(4, tokens[2].start); assertEquals(5, tokens[2].end) // b
    }

    @Test
    fun `whitespace is skipped`() {
        assertEquals(types("a+b"), types("a + b"))
    }

    @Test
    fun `empty string produces EOF`() {
        assertEquals(listOf(TokenType.EOF), types(""))
    }

    @Test(expected = ComputeTokenError::class)
    fun `unknown character throws`() {
        tokenize("@")
    }
}
