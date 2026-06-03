// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.editor

import com.kyuubisoft.hytaleui.KyuubiSoftHytaleUIFileType
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/**
 * Provides the KyuubiSoftHytaleUI visual editor for .ui files.
 *
 * This provider creates [KyuubiSoftHytaleUIEditor] instances as the preview component
 * for [KyuubiSoftHytaleUITextEditorWithPreviewProvider]. It is not registered in plugin.xml
 * separately -- only the wrapper provider is registered.
 */
class KyuubiSoftHytaleUIEditorProvider : FileEditorProvider, DumbAware {

    override fun accept(project: Project, file: VirtualFile): Boolean {
        return file.extension?.equals("ui", ignoreCase = true) == true
    }

    override fun createEditor(project: Project, file: VirtualFile): FileEditor {
        return KyuubiSoftHytaleUIEditor(project, file)
    }

    override fun getEditorTypeId(): String = EDITOR_TYPE_ID

    override fun getPolicy(): FileEditorPolicy = FileEditorPolicy.HIDE_DEFAULT_EDITOR

    companion object {
        const val EDITOR_TYPE_ID = "kyuubisoft-hytale-ui-visual-editor"
    }
}
