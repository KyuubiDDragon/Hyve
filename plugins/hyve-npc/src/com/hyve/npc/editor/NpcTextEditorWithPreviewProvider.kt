package com.hyve.npc.editor

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.fileEditor.TextEditorWithPreview
import com.intellij.openapi.fileEditor.TextEditorWithPreviewProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/**
 * Provider for NPC role file editor with text/visual toggle.
 *
 * Creates a TextEditorWithPreview wrapping:
 * - IntelliJ's JSON text editor (left/text mode)
 * - NpcVisualEditor (right/visual mode)
 *
 * Toolbar provides 3-mode toggle: text-only, split, visual-only.
 * Defaults to visual-only (SHOW_PREVIEW).
 */
class NpcTextEditorWithPreviewProvider : TextEditorWithPreviewProvider(
    NpcEditorProvider()
), DumbAware {

    override fun createSplitEditor(
        firstEditor: TextEditor,
        secondEditor: FileEditor
    ): TextEditorWithPreview {
        return NpcSplitEditor(firstEditor, secondEditor as NpcVisualEditor)
    }

    override fun accept(project: Project, file: VirtualFile): Boolean {
        if (!file.extension.equals("json", ignoreCase = true)) return false
        if (NpcFileDetector.isNpcRolePath(file.path)) return true
        return try {
            val content = String(file.contentsToByteArray(false), Charsets.UTF_8)
            NpcFileDetector.isNpcRoleJson(content)
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * TextEditorWithPreview subclass that syncs the visual editor's domain
 * model to the text Document when switching from visual to text mode.
 */
class NpcSplitEditor(
    textEditor: TextEditor,
    private val visualEditor: NpcVisualEditor
) : TextEditorWithPreview(
    textEditor,
    visualEditor,
    "NPC Behavior Editor",
    Layout.SHOW_PREVIEW
) {

    override fun setLayout(layout: Layout) {
        // Sync visual -> text whenever text becomes visible
        if (layout == Layout.SHOW_EDITOR || layout == Layout.SHOW_EDITOR_AND_PREVIEW) {
            visualEditor.syncToDocument()
        }
        super.setLayout(layout)
    }
}
