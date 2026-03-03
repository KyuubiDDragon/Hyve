package com.hyve.npc.editor

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/**
 * Provides the NPC visual editor for JSON files that are NPC role files.
 *
 * Creates NpcVisualEditor instances as the preview component for
 * NpcTextEditorWithPreviewProvider. Not registered in plugin.xml
 * separately — only the wrapper provider is registered.
 *
 * File acceptance checks both path pattern (Server/NPC/Roles/{name}.json)
 * and content sniffing (top-level "Type" field with recognized value).
 */
class NpcEditorProvider : FileEditorProvider, DumbAware {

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

    override fun createEditor(project: Project, file: VirtualFile): FileEditor {
        return NpcVisualEditor(project, file)
    }

    override fun getEditorTypeId(): String = EDITOR_TYPE_ID

    override fun getPolicy(): FileEditorPolicy = FileEditorPolicy.HIDE_DEFAULT_EDITOR

    companion object {
        const val EDITOR_TYPE_ID = "hyve-npc-visual-editor"
    }
}
