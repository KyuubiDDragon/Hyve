package com.hyve.npc.actions

import com.hyve.common.action.HyveProjectAction
import com.hyve.npc.settings.NpcSettings
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.runWriteAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile

/**
 * Action to create a new NPC role file from a skeleton template.
 * Registered in File > New > Hytale and the Tools menu.
 */
class NewNpcFileAction : HyveProjectAction(
    "New NPC Role File",
    "Create a new Hytale NPC role file",
    null
) {
    override fun performAction(project: Project, e: AnActionEvent) {
        val targetDir = getTargetDirectory(e) ?: run {
            NotificationGroupManager.getInstance()
                .getNotificationGroup("KyuubiSoft NPC Editor")
                .createNotification(
                    "NPC Roles",
                    "NPC roles directory is not configured. Configure it in Tools → Hyve → NPC.",
                    NotificationType.WARNING
                )
                .notify(project)
            return
        }

        val dialog = NewNpcFileDialog(project)
        if (!dialog.showAndGet()) return

        val fileName = dialog.fileName
        val template = NpcFileTemplates.forType(dialog.roleType)

        val created = runWriteAction {
            try {
                val file = targetDir.createChildData(this, fileName)
                file.setBinaryContent(template.toByteArray(Charsets.UTF_8))
                file
            } catch (ex: Exception) {
                NotificationGroupManager.getInstance()
                    .getNotificationGroup("KyuubiSoft NPC Editor")
                    .createNotification(
                        "NPC Roles",
                        "Failed to create file: ${ex.message}",
                        NotificationType.ERROR
                    )
                    .notify(project)
                null
            }
        }

        if (created != null) {
            FileEditorManager.getInstance(project).openFile(created, true)
        }
    }

    private fun getTargetDirectory(e: AnActionEvent): VirtualFile? {
        // Try selection context first
        val virtualFile = e.getData(CommonDataKeys.VIRTUAL_FILE)
        if (virtualFile != null) {
            return if (virtualFile.isDirectory) virtualFile else virtualFile.parent
        }

        // Fall back to configured roles directory
        val rolesDir = NpcSettings.getInstance().resolveRolesDirectory() ?: return null
        return LocalFileSystem.getInstance().findFileByNioFile(rolesDir)
    }
}
