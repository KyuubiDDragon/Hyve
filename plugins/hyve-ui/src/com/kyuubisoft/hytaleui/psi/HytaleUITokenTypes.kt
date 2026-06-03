// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.psi

import com.intellij.psi.tree.IElementType
import com.kyuubisoft.hytaleui.KyuubiSoftHytaleUILanguage

/**
 * Token types shared by the lexer and PSI builder. Mirrors the kinds the
 * existing [com.kyuubisoft.hytaleui.parser.lexer.Lexer] already produces;
 * IntelliJ wants its own `IElementType` instances so the highlighter,
 * folding, and brace matcher can pattern-match against them.
 *
 * Phase E3 stub: the lexer-to-IElementType bridge in
 * [HytaleUILexerAdapter] maps the existing token enum onto these so
 * downstream PSI builders can run without rewriting the lexer.
 */
object HytaleUITokenTypes {
    private fun tok(name: String) = IElementType(name, KyuubiSoftHytaleUILanguage.INSTANCE)

    val IDENTIFIER = tok("IDENTIFIER")
    val NUMBER = tok("NUMBER")
    val STRING = tok("STRING")
    val COLOR = tok("COLOR")
    val PERCENT = tok("PERCENT")
    val LBRACE = tok("LBRACE")
    val RBRACE = tok("RBRACE")
    val LPAREN = tok("LPAREN")
    val RPAREN = tok("RPAREN")
    val LBRACKET = tok("LBRACKET")
    val RBRACKET = tok("RBRACKET")
    val COMMA = tok("COMMA")
    val SEMICOLON = tok("SEMICOLON")
    val COLON = tok("COLON")
    val EQUALS = tok("EQUALS")
    val AT = tok("AT")
    val DOLLAR = tok("DOLLAR")
    val HASH = tok("HASH")
    val PERIOD = tok("PERIOD")
    val SPREAD = tok("SPREAD")
    val PLUS = tok("PLUS")
    val MINUS = tok("MINUS")
    val MULTIPLY = tok("MULTIPLY")
    val DIVIDE = tok("DIVIDE")
    val COMMENT = tok("COMMENT")
    val WHITESPACE = tok("WHITESPACE")
    val EOF = tok("EOF")
    val BAD_CHARACTER = tok("BAD_CHARACTER")
}
