// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.editor

import com.intellij.openapi.fileEditor.FileDocumentManagerListener
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditorWithPreview
import com.intellij.openapi.project.ProjectManager

/**
 * Hooks into IntelliJ's "Save All" (Ctrl+S) to save modified KyuubiSoftHytaleUIEditors.
 *
 * Custom FileEditors that are not backed by an IntelliJ [com.intellij.openapi.editor.Document]
 * are invisible to the default save mechanism. This listener bridges that gap by finding
 * all open [KyuubiSoftHytaleUIEditor] instances and calling [KyuubiSoftHytaleUIEditor.saveDocument] when IntelliJ
 * triggers a save-all operation.
 *
 * Handles both direct KyuubiSoftHytaleUIEditor instances and those wrapped inside
 * [TextEditorWithPreview] by [KyuubiSoftHytaleUITextEditorWithPreviewProvider].
 */
class KyuubiSoftHytaleUIEditorSaveHandler : FileDocumentManagerListener {

    override fun beforeAllDocumentsSaving() {
        for (project in ProjectManager.getInstance().openProjects) {
            if (project.isDisposed) continue
            val fem = FileEditorManager.getInstance(project)
            for (editor in fem.allEditors) {
                val hyveEditor = when {
                    editor is KyuubiSoftHytaleUIEditor -> editor
                    editor is TextEditorWithPreview && editor.previewEditor is KyuubiSoftHytaleUIEditor ->
                        editor.previewEditor as KyuubiSoftHytaleUIEditor
                    else -> null
                }

                if (hyveEditor != null && hyveEditor.isModified) {
                    hyveEditor.saveDocument()
                }
            }
        }
    }
}
