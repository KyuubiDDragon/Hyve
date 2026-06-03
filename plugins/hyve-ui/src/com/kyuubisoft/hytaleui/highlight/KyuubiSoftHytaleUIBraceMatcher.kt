// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.highlight

import com.intellij.lang.BracePair
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType

/**
 * Brace matching for Hytale .ui files.
 * Highlights matching pairs of braces, brackets, and parentheses.
 */
class KyuubiSoftHytaleUIBraceMatcher : PairedBraceMatcher {

    override fun getPairs(): Array<BracePair> = PAIRS

    override fun isPairedBracesAllowedBeforeType(lbraceType: IElementType, contextType: IElementType?): Boolean = true

    override fun getCodeConstructStart(file: PsiFile?, openingBraceOffset: Int): Int = openingBraceOffset

    companion object {
        private val PAIRS = arrayOf(
            BracePair(KyuubiSoftHytaleUIElementTypes.LEFT_BRACE, KyuubiSoftHytaleUIElementTypes.RIGHT_BRACE, true),
            BracePair(KyuubiSoftHytaleUIElementTypes.LEFT_BRACKET, KyuubiSoftHytaleUIElementTypes.RIGHT_BRACKET, false),
            BracePair(KyuubiSoftHytaleUIElementTypes.LEFT_PAREN, KyuubiSoftHytaleUIElementTypes.RIGHT_PAREN, false),
        )
    }
}
