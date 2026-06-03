// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.highlight

import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/**
 * Factory that provides [KyuubiSoftHytaleUISyntaxHighlighter] for .ui files.
 */
class KyuubiSoftHytaleUISyntaxHighlighterFactory : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter {
        return KyuubiSoftHytaleUISyntaxHighlighter()
    }
}
