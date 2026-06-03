// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.psi

import com.intellij.lang.ASTNode
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.psi.tree.IElementType

/**
 * Trivial PSI parser — drains the token stream into a single root marker.
 * The result is a flat AST: one leaf per token under the file root.
 *
 * Phase E3 skeleton; the goal is to plug in a real grammar that emits
 * `HytaleUIElement`, `HytaleUIPropertyAssignment`, `HytaleUIImportStmt`,
 * etc. once the grammar grows. Doing this in one PR risks introducing
 * AST-shape regressions that ripple through the highlighter; we get
 * the registration boilerplate online first, then iterate.
 */
class HytaleUIPsiParser : PsiParser {
    override fun parse(root: IElementType, builder: PsiBuilder): ASTNode {
        val rootMarker = builder.mark()
        while (!builder.eof()) {
            builder.advanceLexer()
        }
        rootMarker.done(root)
        return builder.treeBuilt
    }
}
