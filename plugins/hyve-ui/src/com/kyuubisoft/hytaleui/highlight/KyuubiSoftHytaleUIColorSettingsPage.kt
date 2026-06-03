// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.highlight

import com.kyuubisoft.hytaleui.KyuubiSoftHytaleUIFileType
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import javax.swing.Icon

/**
 * Color settings page for Hytale UI syntax highlighting.
 * Accessible at Settings > Editor > Color Scheme > Hytale UI.
 */
class KyuubiSoftHytaleUIColorSettingsPage : ColorSettingsPage {

    override fun getIcon(): Icon = KyuubiSoftHytaleUIFileType.icon

    override fun getHighlighter(): SyntaxHighlighter = KyuubiSoftHytaleUISyntaxHighlighter()

    override fun getDemoText(): String = DEMO_TEXT

    override fun getAdditionalHighlightingTagToDescriptorMap(): Map<String, TextAttributesKey>? = null

    override fun getAttributeDescriptors(): Array<AttributesDescriptor> = DESCRIPTORS

    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY

    override fun getDisplayName(): String = "Hytale UI"

    companion object {
        private val DESCRIPTORS = arrayOf(
            AttributesDescriptor("Identifiers//Element type declaration", KyuubiSoftHytaleUISyntaxHighlighter.ELEMENT_TYPE_NAME),
            AttributesDescriptor("Identifiers//Identifier", KyuubiSoftHytaleUISyntaxHighlighter.IDENTIFIER),
            AttributesDescriptor("Literals//String", KyuubiSoftHytaleUISyntaxHighlighter.STRING),
            AttributesDescriptor("Literals//Number", KyuubiSoftHytaleUISyntaxHighlighter.NUMBER),
            AttributesDescriptor("Literals//Percentage", KyuubiSoftHytaleUISyntaxHighlighter.PERCENT),
            AttributesDescriptor("Literals//Color", KyuubiSoftHytaleUISyntaxHighlighter.COLOR),
            AttributesDescriptor("Literals//Boolean", KyuubiSoftHytaleUISyntaxHighlighter.BOOLEAN),
            AttributesDescriptor("Literals//Localization key", KyuubiSoftHytaleUISyntaxHighlighter.LOCALIZED_KEY),
            AttributesDescriptor("Prefixes//Variable ($)", KyuubiSoftHytaleUISyntaxHighlighter.VARIABLE_PREFIX),
            AttributesDescriptor("Prefixes//Style (@)", KyuubiSoftHytaleUISyntaxHighlighter.STYLE_PREFIX),
            AttributesDescriptor("Prefixes//ID (#)", KyuubiSoftHytaleUISyntaxHighlighter.ID_PREFIX),
            AttributesDescriptor("Comments", KyuubiSoftHytaleUISyntaxHighlighter.COMMENT),
            AttributesDescriptor("Operators//Operator", KyuubiSoftHytaleUISyntaxHighlighter.OPERATOR),
            AttributesDescriptor("Operators//Colon", KyuubiSoftHytaleUISyntaxHighlighter.COLON),
            AttributesDescriptor("Punctuation//Semicolon", KyuubiSoftHytaleUISyntaxHighlighter.SEMICOLON),
            AttributesDescriptor("Punctuation//Comma", KyuubiSoftHytaleUISyntaxHighlighter.COMMA),
            AttributesDescriptor("Punctuation//Dot", KyuubiSoftHytaleUISyntaxHighlighter.DOT),
            AttributesDescriptor("Braces and brackets//Braces", KyuubiSoftHytaleUISyntaxHighlighter.BRACES),
            AttributesDescriptor("Braces and brackets//Brackets", KyuubiSoftHytaleUISyntaxHighlighter.BRACKETS),
            AttributesDescriptor("Braces and brackets//Parentheses", KyuubiSoftHytaleUISyntaxHighlighter.PARENTHESES),
            AttributesDescriptor("Bad character", KyuubiSoftHytaleUISyntaxHighlighter.BAD_CHARACTER),
        )

        private val DEMO_TEXT = """
// Main menu screen layout
${'$'}Common = "../../Common.ui";

/* Define reusable styles */
@HeaderStyle = (FontSize: 24, RenderBold: true);
@SubtitleStyle = (FontSize: 16, Color: #8A8A9A);

Group #MainMenu {
    LayoutMode: Top;
    BackgroundColor: #1A1A2E;
    Width: 100%;
    Height: 100%;
    Visible: true;

    Label #Title {
        Text: "Welcome to Hytale";
        ...HeaderStyle;
        Color: #F7A800;
        Alignment: Center;
        PaddingTop: 48;
    }

    Label #Subtitle {
        Text: %client.menu.subtitle;
        ...SubtitleStyle;
        Alignment: Center;
        PaddingTop: 8;
    }

    Group #ButtonContainer {
        LayoutMode: Top;
        Width: 300;
        Alignment: Center;
        PaddingTop: 32;
        Spacing: [0, 12];

        Button #PlayButton {
            Text: "Play";
            Width: 100%;
            Height: 48;
            Enabled: true;
        }

        Button #SettingsButton {
            Text: "Settings";
            Width: 100%;
            Height: 48;
        }
    }
}
""".trimIndent()
    }
}
