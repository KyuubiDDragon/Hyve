// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.highlight

import com.kyuubisoft.hytaleui.KyuubiSoftHytaleUILanguage
import com.kyuubisoft.hytaleui.parser.lexer.TokenType
import com.intellij.psi.tree.IElementType

/**
 * IElementType instances for each .ui token type.
 * Maps the hand-written lexer's [TokenType] enum to IntelliJ's PSI element types.
 */
object KyuubiSoftHytaleUIElementTypes {

    // Literals
    @JvmField val IDENTIFIER = IElementType("HYTALE_UI_IDENTIFIER", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val STRING = IElementType("HYTALE_UI_STRING", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val NUMBER = IElementType("HYTALE_UI_NUMBER", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val PERCENT = IElementType("HYTALE_UI_PERCENT", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val COLOR = IElementType("HYTALE_UI_COLOR", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val BOOLEAN = IElementType("HYTALE_UI_BOOLEAN", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val LOCALIZED_KEY = IElementType("HYTALE_UI_LOCALIZED_KEY", KyuubiSoftHytaleUILanguage.INSTANCE)

    // Symbols
    @JvmField val DOLLAR = IElementType("HYTALE_UI_DOLLAR", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val AT = IElementType("HYTALE_UI_AT", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val HASH = IElementType("HYTALE_UI_HASH", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val DOT = IElementType("HYTALE_UI_DOT", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val COMMA = IElementType("HYTALE_UI_COMMA", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val COLON = IElementType("HYTALE_UI_COLON", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val SEMICOLON = IElementType("HYTALE_UI_SEMICOLON", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val EQUALS = IElementType("HYTALE_UI_EQUALS", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val SPREAD = IElementType("HYTALE_UI_SPREAD", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val MINUS = IElementType("HYTALE_UI_MINUS", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val PLUS = IElementType("HYTALE_UI_PLUS", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val STAR = IElementType("HYTALE_UI_STAR", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val SLASH = IElementType("HYTALE_UI_SLASH", KyuubiSoftHytaleUILanguage.INSTANCE)

    // Brackets
    @JvmField val LEFT_PAREN = IElementType("HYTALE_UI_LEFT_PAREN", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val RIGHT_PAREN = IElementType("HYTALE_UI_RIGHT_PAREN", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val LEFT_BRACE = IElementType("HYTALE_UI_LEFT_BRACE", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val RIGHT_BRACE = IElementType("HYTALE_UI_RIGHT_BRACE", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val LEFT_BRACKET = IElementType("HYTALE_UI_LEFT_BRACKET", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val RIGHT_BRACKET = IElementType("HYTALE_UI_RIGHT_BRACKET", KyuubiSoftHytaleUILanguage.INSTANCE)

    // Special
    @JvmField val COMMENT = IElementType("HYTALE_UI_COMMENT", KyuubiSoftHytaleUILanguage.INSTANCE)
    @JvmField val WHITESPACE = IElementType("HYTALE_UI_WHITESPACE", KyuubiSoftHytaleUILanguage.INSTANCE)

    // Contextual (resolved by lexer adapter lookahead, not the raw lexer)
    @JvmField val ELEMENT_TYPE_NAME = IElementType("HYTALE_UI_ELEMENT_TYPE_NAME", KyuubiSoftHytaleUILanguage.INSTANCE)

    // Error
    @JvmField val ERROR = IElementType("HYTALE_UI_ERROR", KyuubiSoftHytaleUILanguage.INSTANCE)

    private val mapping = mapOf(
        TokenType.IDENTIFIER to IDENTIFIER,
        TokenType.STRING to STRING,
        TokenType.NUMBER to NUMBER,
        TokenType.PERCENT to PERCENT,
        TokenType.COLOR to COLOR,
        TokenType.BOOLEAN to BOOLEAN,
        TokenType.LOCALIZED_KEY to LOCALIZED_KEY,
        TokenType.DOLLAR to DOLLAR,
        TokenType.AT to AT,
        TokenType.HASH to HASH,
        TokenType.DOT to DOT,
        TokenType.COMMA to COMMA,
        TokenType.COLON to COLON,
        TokenType.SEMICOLON to SEMICOLON,
        TokenType.EQUALS to EQUALS,
        TokenType.SPREAD to SPREAD,
        TokenType.MINUS to MINUS,
        TokenType.PLUS to PLUS,
        TokenType.STAR to STAR,
        TokenType.SLASH to SLASH,
        TokenType.LEFT_PAREN to LEFT_PAREN,
        TokenType.RIGHT_PAREN to RIGHT_PAREN,
        TokenType.LEFT_BRACE to LEFT_BRACE,
        TokenType.RIGHT_BRACE to RIGHT_BRACE,
        TokenType.LEFT_BRACKET to LEFT_BRACKET,
        TokenType.RIGHT_BRACKET to RIGHT_BRACKET,
        TokenType.COMMENT to COMMENT,
        TokenType.WHITESPACE to WHITESPACE,
        TokenType.ERROR to ERROR,
    )

    fun fromTokenType(tokenType: TokenType): IElementType = mapping[tokenType] ?: ERROR
}
