// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.highlight

import com.intellij.lexer.Lexer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.colors.TextAttributesKey.createTextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.psi.tree.IElementType

/**
 * Syntax highlighter for Hytale .ui files.
 *
 * Maps [KyuubiSoftHytaleUIElementTypes] to [TextAttributesKey] instances that fall back
 * to IntelliJ's [DefaultLanguageHighlighterColors], ensuring good defaults
 * in any color scheme while allowing customization via the color settings page.
 */
class KyuubiSoftHytaleUISyntaxHighlighter : SyntaxHighlighterBase() {

    override fun getHighlightingLexer(): Lexer = KyuubiSoftHytaleUILexerAdapter()

    override fun getTokenHighlights(tokenType: IElementType): Array<TextAttributesKey> {
        return pack(ATTRIBUTES[tokenType])
    }

    companion object {
        // --- TextAttributesKey definitions ---
        // Each key falls back to a sensible IntelliJ default.

        // Element type names in declarations (Group {, Label #Title {)
        val ELEMENT_TYPE_NAME = createTextAttributesKey(
            "HYTALE_UI_ELEMENT_TYPE_NAME", DefaultLanguageHighlighterColors.KEYWORD
        )

        // Other identifiers (property names, values)
        val IDENTIFIER = createTextAttributesKey(
            "HYTALE_UI_IDENTIFIER", DefaultLanguageHighlighterColors.CLASS_NAME
        )

        // String literals ("Hello World")
        val STRING = createTextAttributesKey(
            "HYTALE_UI_STRING", DefaultLanguageHighlighterColors.STRING
        )

        // Numeric literals (42, 3.14)
        val NUMBER = createTextAttributesKey(
            "HYTALE_UI_NUMBER", DefaultLanguageHighlighterColors.NUMBER
        )

        // Percentage values (100%, 50%)
        val PERCENT = createTextAttributesKey(
            "HYTALE_UI_PERCENT", DefaultLanguageHighlighterColors.NUMBER
        )

        // Color literals (#ffffff, #ff0000)
        val COLOR = createTextAttributesKey(
            "HYTALE_UI_COLOR", DefaultLanguageHighlighterColors.NUMBER
        )

        // Boolean keywords (true, false)
        val BOOLEAN = createTextAttributesKey(
            "HYTALE_UI_BOOLEAN", DefaultLanguageHighlighterColors.KEYWORD
        )

        // Localization keys (%client.assetEditor.mode.editor)
        val LOCALIZED_KEY = createTextAttributesKey(
            "HYTALE_UI_LOCALIZED_KEY", DefaultLanguageHighlighterColors.METADATA
        )

        // $ prefix (import alias / variable reference)
        val VARIABLE_PREFIX = createTextAttributesKey(
            "HYTALE_UI_VARIABLE_PREFIX", DefaultLanguageHighlighterColors.GLOBAL_VARIABLE
        )

        // @ prefix (style name)
        val STYLE_PREFIX = createTextAttributesKey(
            "HYTALE_UI_STYLE_PREFIX", DefaultLanguageHighlighterColors.METADATA
        )

        // # prefix (element ID)
        val ID_PREFIX = createTextAttributesKey(
            "HYTALE_UI_ID_PREFIX", DefaultLanguageHighlighterColors.OPERATION_SIGN
        )

        // Comments (// and /* */)
        val COMMENT = createTextAttributesKey(
            "HYTALE_UI_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT
        )

        // Operators and punctuation
        val OPERATOR = createTextAttributesKey(
            "HYTALE_UI_OPERATOR", DefaultLanguageHighlighterColors.OPERATION_SIGN
        )
        val COLON = createTextAttributesKey(
            "HYTALE_UI_COLON", DefaultLanguageHighlighterColors.OPERATION_SIGN
        )
        val SEMICOLON = createTextAttributesKey(
            "HYTALE_UI_SEMICOLON", DefaultLanguageHighlighterColors.SEMICOLON
        )
        val COMMA = createTextAttributesKey(
            "HYTALE_UI_COMMA", DefaultLanguageHighlighterColors.COMMA
        )
        val DOT = createTextAttributesKey(
            "HYTALE_UI_DOT", DefaultLanguageHighlighterColors.DOT
        )

        // Braces, brackets, parens
        val BRACES = createTextAttributesKey(
            "HYTALE_UI_BRACES", DefaultLanguageHighlighterColors.BRACES
        )
        val BRACKETS = createTextAttributesKey(
            "HYTALE_UI_BRACKETS", DefaultLanguageHighlighterColors.BRACKETS
        )
        val PARENTHESES = createTextAttributesKey(
            "HYTALE_UI_PARENTHESES", DefaultLanguageHighlighterColors.PARENTHESES
        )

        // Bad character / error token
        val BAD_CHARACTER = createTextAttributesKey(
            "HYTALE_UI_BAD_CHARACTER", HighlighterColors.BAD_CHARACTER
        )

        private val ATTRIBUTES = mapOf<IElementType, TextAttributesKey>(
            KyuubiSoftHytaleUIElementTypes.ELEMENT_TYPE_NAME to ELEMENT_TYPE_NAME,
            KyuubiSoftHytaleUIElementTypes.IDENTIFIER to IDENTIFIER,
            KyuubiSoftHytaleUIElementTypes.STRING to STRING,
            KyuubiSoftHytaleUIElementTypes.NUMBER to NUMBER,
            KyuubiSoftHytaleUIElementTypes.PERCENT to PERCENT,
            KyuubiSoftHytaleUIElementTypes.COLOR to COLOR,
            KyuubiSoftHytaleUIElementTypes.BOOLEAN to BOOLEAN,
            KyuubiSoftHytaleUIElementTypes.LOCALIZED_KEY to LOCALIZED_KEY,
            KyuubiSoftHytaleUIElementTypes.DOLLAR to VARIABLE_PREFIX,
            KyuubiSoftHytaleUIElementTypes.AT to STYLE_PREFIX,
            KyuubiSoftHytaleUIElementTypes.HASH to ID_PREFIX,
            KyuubiSoftHytaleUIElementTypes.DOT to DOT,
            KyuubiSoftHytaleUIElementTypes.COMMA to COMMA,
            KyuubiSoftHytaleUIElementTypes.COLON to COLON,
            KyuubiSoftHytaleUIElementTypes.SEMICOLON to SEMICOLON,
            KyuubiSoftHytaleUIElementTypes.EQUALS to OPERATOR,
            KyuubiSoftHytaleUIElementTypes.SPREAD to OPERATOR,
            KyuubiSoftHytaleUIElementTypes.MINUS to OPERATOR,
            KyuubiSoftHytaleUIElementTypes.PLUS to OPERATOR,
            KyuubiSoftHytaleUIElementTypes.STAR to OPERATOR,
            KyuubiSoftHytaleUIElementTypes.SLASH to OPERATOR,
            KyuubiSoftHytaleUIElementTypes.LEFT_PAREN to PARENTHESES,
            KyuubiSoftHytaleUIElementTypes.RIGHT_PAREN to PARENTHESES,
            KyuubiSoftHytaleUIElementTypes.LEFT_BRACE to BRACES,
            KyuubiSoftHytaleUIElementTypes.RIGHT_BRACE to BRACES,
            KyuubiSoftHytaleUIElementTypes.LEFT_BRACKET to BRACKETS,
            KyuubiSoftHytaleUIElementTypes.RIGHT_BRACKET to BRACKETS,
            KyuubiSoftHytaleUIElementTypes.COMMENT to COMMENT,
            KyuubiSoftHytaleUIElementTypes.ERROR to BAD_CHARACTER,
        )
    }
}
