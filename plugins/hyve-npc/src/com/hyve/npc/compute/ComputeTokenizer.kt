package com.hyve.npc.compute

/**
 * Tokenizes compute expression strings into a list of typed tokens.
 *
 * Handles Hytale's compute expression syntax: identifiers, numbers (including
 * scientific notation), strings (single and double quoted), boolean keywords,
 * arithmetic/comparison/logical/bitwise operators, and delimiters.
 */
object ComputeTokenizer {

    fun tokenize(input: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var pos = 0

        while (pos < input.length) {
            val c = input[pos]

            // Skip whitespace
            if (c.isWhitespace()) { pos++; continue }

            // Numbers: digits or leading dot followed by digit
            if (c.isDigit() || (c == '.' && pos + 1 < input.length && input[pos + 1].isDigit())) {
                val start = pos
                pos = readNumber(input, pos)
                tokens.add(Token(TokenType.NUMBER, input.substring(start, pos), start, pos))
                continue
            }

            // Strings
            if (c == '"' || c == '\'') {
                val start = pos
                val (value, end) = readString(input, pos, c)
                tokens.add(Token(TokenType.STRING, value, start, end))
                pos = end
                continue
            }

            // Identifiers and keywords
            if (c.isLetter() || c == '_') {
                val start = pos
                while (pos < input.length && (input[pos].isLetterOrDigit() || input[pos] == '_')) pos++
                val text = input.substring(start, pos)
                val type = when (text) {
                    "true", "false" -> TokenType.BOOLEAN
                    else -> TokenType.IDENTIFIER
                }
                tokens.add(Token(type, text, start, pos))
                continue
            }

            // Two-character operators (check before single-char)
            if (pos + 1 < input.length) {
                val two = input.substring(pos, pos + 2)
                val twoType = TWO_CHAR_OPS[two]
                if (twoType != null) {
                    tokens.add(Token(twoType, two, pos, pos + 2))
                    pos += 2
                    continue
                }
            }

            // Single-character operators and delimiters
            val oneType = ONE_CHAR_OPS[c]
            if (oneType != null) {
                tokens.add(Token(oneType, c.toString(), pos, pos + 1))
                pos++
                continue
            }

            throw ComputeTokenError("Unexpected character '$c' at position $pos")
        }

        tokens.add(Token(TokenType.EOF, "", input.length, input.length))
        return tokens
    }

    private fun readNumber(input: String, start: Int): Int {
        var pos = start
        // Integer or decimal part
        while (pos < input.length && input[pos].isDigit()) pos++
        if (pos < input.length && input[pos] == '.') {
            pos++
            while (pos < input.length && input[pos].isDigit()) pos++
        }
        // Scientific notation
        if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
            pos++
            if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
            while (pos < input.length && input[pos].isDigit()) pos++
        }
        return pos
    }

    private fun readString(input: String, start: Int, quote: Char): Pair<String, Int> {
        var pos = start + 1
        val sb = StringBuilder()
        while (pos < input.length && input[pos] != quote) {
            if (input[pos] == '\\' && pos + 1 < input.length) {
                pos++
                sb.append(
                    when (input[pos]) {
                        'n' -> '\n'; 't' -> '\t'; '\\' -> '\\'; '\'' -> '\''; '"' -> '"'
                        else -> input[pos]
                    }
                )
            } else {
                sb.append(input[pos])
            }
            pos++
        }
        if (pos < input.length) pos++ // consume closing quote
        return sb.toString() to pos
    }

    private val TWO_CHAR_OPS = mapOf(
        "**" to TokenType.EXPONENT,
        ">=" to TokenType.GREATER_EQUAL,
        "<=" to TokenType.LESS_EQUAL,
        "==" to TokenType.EQUAL,
        "!=" to TokenType.NOT_EQUAL,
        "&&" to TokenType.LOGICAL_AND,
        "||" to TokenType.LOGICAL_OR
    )

    private val ONE_CHAR_OPS = mapOf(
        '+' to TokenType.PLUS,
        '-' to TokenType.MINUS,
        '*' to TokenType.MULTIPLY,
        '/' to TokenType.DIVIDE,
        '%' to TokenType.REMAINDER,
        '>' to TokenType.GREATER,
        '<' to TokenType.LESS,
        '!' to TokenType.LOGICAL_NOT,
        '~' to TokenType.BITWISE_NOT,
        '&' to TokenType.BITWISE_AND,
        '|' to TokenType.BITWISE_OR,
        '^' to TokenType.BITWISE_XOR,
        '(' to TokenType.OPEN_PAREN,
        ')' to TokenType.CLOSE_PAREN,
        '[' to TokenType.OPEN_BRACKET,
        ']' to TokenType.CLOSE_BRACKET,
        ',' to TokenType.COMMA
    )
}

/** Thrown when the tokenizer encounters an unrecognized character. */
class ComputeTokenError(message: String) : RuntimeException(message)
