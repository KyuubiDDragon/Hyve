package com.hyve.npc.editor

import com.hyve.common.settings.HytaleInstallPath
import com.hyve.npc.extract.NpcRolesExtractTask
import com.hyve.npc.settings.NpcSettings
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import java.util.function.Function

/**
 * Shows a setup banner in the NPC editor when the roles directory is not configured.
 * Offers quick actions to extract from Assets.zip or configure the path manually.
 */
class NpcSetupNotificationProvider : EditorNotificationProvider {

    @Volatile
    private var dismissed = false

    override fun collectNotificationData(
        project: Project,
        file: VirtualFile
    ): Function<in FileEditor, out EditorNotificationPanel?>? {
        if (dismissed) return null

        // Only show for NPC role files
        if (!file.extension.equals("json", ignoreCase = true)) return null
        if (!NpcFileDetector.isNpcRolePath(file.path)) {
            val content = try {
                String(file.contentsToByteArray(false), Charsets.UTF_8)
            } catch (_: Exception) {
                return null
            }
            if (!NpcFileDetector.isNpcRoleJson(content)) return null
        }

        // Don't show if roles directory is configured and exists
        val rolesDir = NpcSettings.getInstance().resolveRolesDirectory()
        if (rolesDir != null) return null

        return Function { _ ->
            EditorNotificationPanel().apply {
                text = "NPC roles directory not found."

                // Extract from Assets.zip action
                val assetsZip = HytaleInstallPath.assetsZipPath()
                if (assetsZip != null && assetsZip.toFile().exists()) {
                    createActionLabel("Extract from Assets.zip") {
                        val targetDir = HytaleInstallPath.npcRolesPath()
                        if (targetDir != null) {
                            NpcRolesExtractTask(
                                project = project,
                                assetsZipPath = assetsZip,
                                targetDirectory = targetDir,
                                onComplete = { /* Banner auto-hides on next check */ }
                            ).queue()
                        }
                    }
                }

                createActionLabel("Configure Path") {
                    ShowSettingsUtil.getInstance().showSettingsDialog(
                        project, "Hyve"
                    )
                }

                createActionLabel("Dismiss") {
                    dismissed = true
                    com.intellij.openapi.fileEditor.FileEditorManager.getInstance(project)
                        .allEditors
                        .forEach { editor ->
                            com.intellij.ui.EditorNotifications.getInstance(project)
                                .updateNotifications(editor.file)
                        }
                }
            }
        }
    }
}
