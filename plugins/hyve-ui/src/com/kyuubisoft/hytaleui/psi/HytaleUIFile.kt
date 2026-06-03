// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.psi

import com.intellij.extapi.psi.PsiFileBase
import com.intellij.openapi.fileTypes.FileType
import com.intellij.psi.FileViewProvider
import com.kyuubisoft.hytaleui.KyuubiSoftHytaleUIFileType
import com.kyuubisoft.hytaleui.KyuubiSoftHytaleUILanguage

/**
 * PSI root for `.ui` files. Created by IntelliJ once
 * [HytaleUIParserDefinition] is registered for the language. Phase E3
 * skeleton — the tree it backs is currently flat (lexer-token-per-leaf);
 * a real `PsiBuilder`-driven AST grows from here once block/property
 * elements get their own [com.intellij.psi.tree.IElementType] grammar.
 */
class HytaleUIFile(viewProvider: FileViewProvider)
    : PsiFileBase(viewProvider, KyuubiSoftHytaleUILanguage.INSTANCE) {

    override fun getFileType(): FileType = KyuubiSoftHytaleUIFileType

    override fun toString(): String = "Hytale UI File"
}
