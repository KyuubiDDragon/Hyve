// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.psi

import com.intellij.lexer.LexerBase
import com.intellij.psi.tree.IElementType
import com.kyuubisoft.hytaleui.parser.lexer.Lexer
import com.kyuubisoft.hytaleui.parser.lexer.Token
import com.kyuubisoft.hytaleui.parser.lexer.TokenType

/**
 * Adapter that drives the existing pure-Kotlin [Lexer] from IntelliJ's
 * `LexerBase` contract. Splits the source into tokens once at `start()`
 * and walks the list — the existing lexer is whole-buffer, not streaming.
 *
 * Mapping from [TokenType] to PSI [IElementType] lives here; we keep a
 * tight bijection where possible. The lexer's `WHITESPACE` and `COMMENT`
 * are still emitted (rather than skipped) so the PSI tree carries them
 * for formatting/folding.
 */
class HytaleUILexerAdapter : LexerBase() {
    private var buffer: CharSequence = ""
    private var startOffset = 0
    private var endOffset = 0
    private var tokens: List<Token> = emptyList()
    private var index = 0

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        this.buffer = buffer
        this.startOffset = startOffset
        this.endOffset = endOffset
        val text = buffer.subSequence(startOffset, endOffset).toString()
        tokens = Lexer(text).tokenize()
        index = 0
    }

    override fun getState(): Int = 0

    override fun getTokenType(): IElementType? {
        if (index >= tokens.size) return null
        val tok = tokens[index]
        if (tok.type == TokenType.EOF) return null
        return mapTokenType(tok.type)
    }

    override fun getTokenStart(): Int {
        if (index >= tokens.size) return endOffset
        return startOffset + tokens[index].position.offset
    }

    override fun getTokenEnd(): Int {
        if (index >= tokens.size) return endOffset
        val tok = tokens[index]
        return startOffset + tok.position.offset + tok.lexeme.length
    }

    override fun advance() {
        if (index < tokens.size) index++
    }

    override fun getBufferSequence(): CharSequence = buffer

    override fun getBufferEnd(): Int = endOffset

    private fun mapTokenType(t: TokenType): IElementType = when (t) {
        TokenType.IDENTIFIER -> HytaleUITokenTypes.IDENTIFIER
        TokenType.STRING -> HytaleUITokenTypes.STRING
        TokenType.NUMBER -> HytaleUITokenTypes.NUMBER
        TokenType.PERCENT -> HytaleUITokenTypes.PERCENT
        TokenType.COLOR -> HytaleUITokenTypes.COLOR
        TokenType.BOOLEAN -> HytaleUITokenTypes.IDENTIFIER  // booleans are keyword-identifiers in the PSI surface
        TokenType.LOCALIZED_KEY -> HytaleUITokenTypes.STRING
        TokenType.DOLLAR -> HytaleUITokenTypes.DOLLAR
        TokenType.AT -> HytaleUITokenTypes.AT
        TokenType.HASH -> HytaleUITokenTypes.HASH
        TokenType.DOT -> HytaleUITokenTypes.PERIOD
        TokenType.COMMA -> HytaleUITokenTypes.COMMA
        TokenType.COLON -> HytaleUITokenTypes.COLON
        TokenType.SEMICOLON -> HytaleUITokenTypes.SEMICOLON
        TokenType.EQUALS -> HytaleUITokenTypes.EQUALS
        TokenType.SPREAD -> HytaleUITokenTypes.SPREAD
        TokenType.MINUS -> HytaleUITokenTypes.MINUS
        TokenType.PLUS -> HytaleUITokenTypes.PLUS
        TokenType.STAR -> HytaleUITokenTypes.MULTIPLY
        TokenType.SLASH -> HytaleUITokenTypes.DIVIDE
        TokenType.LEFT_PAREN -> HytaleUITokenTypes.LPAREN
        TokenType.RIGHT_PAREN -> HytaleUITokenTypes.RPAREN
        TokenType.LEFT_BRACE -> HytaleUITokenTypes.LBRACE
        TokenType.RIGHT_BRACE -> HytaleUITokenTypes.RBRACE
        TokenType.LEFT_BRACKET -> HytaleUITokenTypes.LBRACKET
        TokenType.RIGHT_BRACKET -> HytaleUITokenTypes.RBRACKET
        TokenType.COMMENT -> HytaleUITokenTypes.COMMENT
        TokenType.WHITESPACE -> HytaleUITokenTypes.WHITESPACE
        TokenType.EOF -> HytaleUITokenTypes.EOF
        TokenType.ERROR -> HytaleUITokenTypes.BAD_CHARACTER
    }
}
