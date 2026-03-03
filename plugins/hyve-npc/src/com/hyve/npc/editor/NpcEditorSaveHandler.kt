package com.hyve.npc.editor

import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileDocumentManagerListener
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditorWithPreview
import com.intellij.openapi.project.ProjectManager

/**
 * Syncs NpcVisualEditor content to the Document before save.
 *
 * When the user saves (Ctrl+S or auto-save), this listener finds any
 * open NpcVisualEditor for the document's file and calls syncToDocument()
 * so the serialized JSON is written to disk.
 */
class NpcEditorSaveHandler : FileDocumentManagerListener {

    override fun beforeDocumentSaving(document: Document) {
        val file = FileDocumentManager.getInstance().getFile(document) ?: return

        for (project in ProjectManager.getInstance().openProjects) {
            if (project.isDisposed) continue
            val fileEditorManager = FileEditorManager.getInstance(project)
            for (editor in fileEditorManager.allEditors) {
                val visualEditor = when (editor) {
                    is NpcVisualEditor -> editor
                    is TextEditorWithPreview -> editor.previewEditor as? NpcVisualEditor
                    else -> null
                }
                if (visualEditor != null && visualEditor.file == file) {
                    visualEditor.syncToDocument()
                    visualEditor.markSaved()
                    return
                }
            }
        }
    }
}
