package com.hyve.npc.compute

/**
 * Token types produced by the compute expression tokenizer.
 *
 * Operators match Hytale's compute expression language:
 * arithmetic, comparison, logical, and bitwise operators.
 */
enum class TokenType {
    // Literals
    NUMBER,
    STRING,
    BOOLEAN,
    IDENTIFIER,

    // Arithmetic
    PLUS,           // +
    MINUS,          // -
    MULTIPLY,       // *
    DIVIDE,         // /
    REMAINDER,      // %
    EXPONENT,       // **

    // Comparison
    GREATER,        // >
    GREATER_EQUAL,  // >=
    LESS,           // <
    LESS_EQUAL,     // <=
    EQUAL,          // ==
    NOT_EQUAL,      // !=

    // Logical
    LOGICAL_AND,    // &&
    LOGICAL_OR,     // ||
    LOGICAL_NOT,    // !

    // Bitwise
    BITWISE_AND,    // &
    BITWISE_OR,     // |
    BITWISE_XOR,    // ^
    BITWISE_NOT,    // ~

    // Delimiters
    OPEN_PAREN,     // (
    CLOSE_PAREN,    // )
    OPEN_BRACKET,   // [
    CLOSE_BRACKET,  // ]
    COMMA,          // ,

    // Control
    EOF
}

/**
 * A single token from the compute expression tokenizer.
 *
 * @param type The token classification.
 * @param value The source text of the token.
 * @param start The 0-based start offset in the source string.
 * @param end The 0-based end offset (exclusive) in the source string.
 */
data class Token(
    val type: TokenType,
    val value: String,
    val start: Int,
    val end: Int
) {
    override fun toString(): String = "$type($value)[$start..$end]"
}
