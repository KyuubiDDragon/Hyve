package com.hyve.npc.compute

/**
 * Recursive descent parser for compute expressions with Pratt operator precedence.
 *
 * Produces a [ComputeNode] AST. No evaluation — the game engine handles that.
 * This parser is used for validation and autocomplete.
 */
object ComputeParser {

    fun parse(input: String): ComputeNode {
        val tokens = ComputeTokenizer.tokenize(input)
        val state = ParserState(tokens)
        val result = parseExpression(state, 0)
        if (state.current().type != TokenType.EOF) {
            throw ComputeParseError("Unexpected token: ${state.current()}", state.current().start)
        }
        return result
    }

    /**
     * Parses with result wrapping errors with position info.
     * Returns the AST on success, or a [ComputeParseResult.Failure] on error.
     */
    fun tryParse(input: String): ComputeParseResult {
        return try {
            ComputeParseResult.Success(parse(input))
        } catch (e: ComputeParseError) {
            ComputeParseResult.Failure(e.message ?: "Parse error", e.position)
        } catch (e: ComputeTokenError) {
            ComputeParseResult.Failure(e.message ?: "Token error", -1)
        }
    }

    // --- Precedence table ---
    // Higher number = tighter binding

    private fun infixPrecedence(type: TokenType): Int? = when (type) {
        TokenType.LOGICAL_OR -> 10
        TokenType.LOGICAL_AND -> 20
        TokenType.BITWISE_OR -> 30
        TokenType.BITWISE_XOR -> 40
        TokenType.BITWISE_AND -> 50
        TokenType.EQUAL, TokenType.NOT_EQUAL -> 60
        TokenType.GREATER, TokenType.GREATER_EQUAL, TokenType.LESS, TokenType.LESS_EQUAL -> 70
        TokenType.PLUS, TokenType.MINUS -> 90
        TokenType.MULTIPLY, TokenType.DIVIDE, TokenType.REMAINDER -> 100
        TokenType.EXPONENT -> 110
        else -> null
    }

    private fun isRightAssociative(type: TokenType): Boolean = type == TokenType.EXPONENT

    private const val PREFIX_PRECEDENCE = 120

    // --- Parsing ---

    internal fun parseExpression(state: ParserState, minPrec: Int): ComputeNode {
        var left = parsePrimary(state)

        // Postfix: function calls and index access
        left = parsePostfix(state, left)

        // Infix operators with precedence climbing
        while (true) {
            val token = state.current()
            val prec = infixPrecedence(token.type) ?: break
            if (prec < minPrec) break

            state.advance()
            val nextMinPrec = if (isRightAssociative(token.type)) prec else prec + 1
            val right = parseExpression(state, nextMinPrec)
            left = ComputeNode.BinaryOp(token.value, left, right)

            // Re-check for postfix after binary
            left = parsePostfix(state, left)
        }

        return left
    }

    private fun parsePrimary(state: ParserState): ComputeNode {
        val token = state.current()

        return when (token.type) {
            TokenType.NUMBER -> {
                state.advance()
                ComputeNode.NumberLiteral(token.value.toDouble())
            }

            TokenType.STRING -> {
                state.advance()
                ComputeNode.StringLiteral(token.value)
            }

            TokenType.BOOLEAN -> {
                state.advance()
                ComputeNode.BooleanLiteral(token.value == "true")
            }

            TokenType.IDENTIFIER -> {
                state.advance()
                ComputeNode.Identifier(token.value)
            }

            TokenType.OPEN_PAREN -> {
                state.advance()
                val expr = parseExpression(state, 0)
                state.expect(TokenType.CLOSE_PAREN, "Expected ')'")
                expr
            }

            TokenType.OPEN_BRACKET -> {
                state.advance()
                val elements = mutableListOf<ComputeNode>()
                if (state.current().type != TokenType.CLOSE_BRACKET) {
                    elements.add(parseExpression(state, 0))
                    while (state.current().type == TokenType.COMMA) {
                        state.advance()
                        elements.add(parseExpression(state, 0))
                    }
                }
                state.expect(TokenType.CLOSE_BRACKET, "Expected ']'")
                ComputeNode.ArrayLiteral(elements)
            }

            // Unary prefix operators
            TokenType.MINUS, TokenType.LOGICAL_NOT, TokenType.BITWISE_NOT -> {
                state.advance()
                val operand = parseExpression(state, PREFIX_PRECEDENCE)
                ComputeNode.UnaryOp(token.value, operand)
            }

            TokenType.PLUS -> {
                // Unary plus is identity — parse but discard the operator
                state.advance()
                parseExpression(state, PREFIX_PRECEDENCE)
            }

            TokenType.EOF -> throw ComputeParseError("Unexpected end of expression", token.start)

            else -> throw ComputeParseError("Unexpected token: ${token.value}", token.start)
        }
    }

    private fun parsePostfix(state: ParserState, node: ComputeNode): ComputeNode {
        var result = node
        while (true) {
            result = when (state.current().type) {
                // Function call: identifier followed by (
                TokenType.OPEN_PAREN -> {
                    if (result !is ComputeNode.Identifier) break
                    state.advance()
                    val args = mutableListOf<ComputeNode>()
                    if (state.current().type != TokenType.CLOSE_PAREN) {
                        args.add(parseExpression(state, 0))
                        while (state.current().type == TokenType.COMMA) {
                            state.advance()
                            args.add(parseExpression(state, 0))
                        }
                    }
                    state.expect(TokenType.CLOSE_PAREN, "Expected ')' after function arguments")
                    ComputeNode.FunctionCall(result.name, args)
                }

                // Index access: expr[index]
                TokenType.OPEN_BRACKET -> {
                    state.advance()
                    val index = parseExpression(state, 0)
                    state.expect(TokenType.CLOSE_BRACKET, "Expected ']'")
                    ComputeNode.IndexAccess(result, index)
                }

                else -> break
            }
        }
        return result
    }
}

/** Mutable state for tracking position in the token list. */
internal class ParserState(private val tokens: List<Token>) {
    private var pos = 0

    fun current(): Token = if (pos < tokens.size) tokens[pos] else tokens.last()

    fun advance(): Token {
        val t = current()
        if (pos < tokens.size - 1) pos++
        return t
    }

    fun expect(type: TokenType, message: String): Token {
        val t = current()
        if (t.type != type) throw ComputeParseError("$message, got ${t.value}", t.start)
        advance()
        return t
    }
}

/** Parse error with position info for underline display. */
class ComputeParseError(message: String, val position: Int = -1) : RuntimeException(message)

/** Result wrapper for non-throwing parse attempts. */
sealed class ComputeParseResult {
    data class Success(val ast: ComputeNode) : ComputeParseResult()
    data class Failure(val error: String, val position: Int) : ComputeParseResult()
}
