// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.psi

import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiParser
import com.intellij.lexer.Lexer
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

/**
 * Bridge between IntelliJ's parser pipeline and the existing
 * `com.kyuubisoft.hytaleui.parser.UIParser`. Phase E3 skeleton:
 *  - Lexer adapter is wired up.
 *  - The PSI parser is a no-op that just consumes every token; the AST
 *    is therefore flat (one PSI leaf per token).
 *  - Whitespace/comment token sets are populated so the editor highlights
 *    them correctly and folding/structure-view extensions can iterate
 *    the tree without false hits.
 *
 * The bridge is enough to register the file type with IntelliJ as a real
 * `Language` (vs. a plain `FileType`), enabling all downstream extensions
 * (`*Annotator`, `RenameProcessor`, `CompletionContributor`) to attach.
 * A grammar-aware PSI parser is the next layer; the API in this file is
 * what every E3 follow-up will extend.
 */
class HytaleUIParserDefinition : ParserDefinition {
    override fun createLexer(project: Project?): Lexer = HytaleUILexerAdapter()

    override fun createParser(project: Project?): PsiParser = HytaleUIPsiParser()

    override fun getFileNodeType(): IFileElementType = HYTALE_UI_FILE

    override fun getCommentTokens(): TokenSet = COMMENT_TOKENS

    override fun getStringLiteralElements(): TokenSet = STRING_TOKENS

    override fun createElement(node: ASTNode): PsiElement = HytaleUIPsiElement(node)

    override fun createFile(viewProvider: FileViewProvider): PsiFile = HytaleUIFile(viewProvider)

    companion object {
        val WHITE_SPACES: TokenSet = TokenSet.create(TokenType.WHITE_SPACE, HytaleUITokenTypes.WHITESPACE)
        val COMMENT_TOKENS: TokenSet = TokenSet.create(HytaleUITokenTypes.COMMENT)
        val STRING_TOKENS: TokenSet = TokenSet.create(HytaleUITokenTypes.STRING)
    }
}
