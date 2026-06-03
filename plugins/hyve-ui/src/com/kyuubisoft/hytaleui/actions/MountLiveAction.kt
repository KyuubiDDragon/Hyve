// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.actions

import com.intellij.notification.Notification
import com.intellij.notification.NotificationType
import com.intellij.notification.Notifications
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.vfs.VirtualFile

/**
 * Push the currently open `.ui` file to the running Hytale server so any
 * client mounting that file re-renders immediately — the editor side of the
 * "Mount Live" round-trip.
 *
 * The actual refresh happens server-side in `kyuubisoft-hytale-reload`:
 *  1. This action force-saves the file to disk (commits the in-memory IDE
 *     Document so the bytes on disk match what the editor shows).
 *  2. The server's asset monitor sees the change and, after a 500 ms
 *     settling delay, calls `hud.show()` on every HUD tagged with that
 *     `.ui` path via `HudRegistry.forSource(...)`.
 *  3. The user sees the change in-game within ~600 ms, without restarting
 *     the server or rejoining.
 *
 * Player-targeted push (`pushFor(uiPath, playerId)`) needs an IPC channel
 * we haven't built yet — for now the action is a force-save + toast.
 */
class MountLiveAction : AnAction(
    "Mount Live",
    "Save and push the current .ui to running Hytale clients (via kyuubisoft-hytale-reload)",
    null
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val file = currentUiFile(e)
        e.presentation.isEnabledAndVisible = file != null
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val file = currentUiFile(e) ?: return

        ApplicationManager.getApplication().invokeLater {
            // Force-save: flush the Document → bytes on disk, which fires the
            // asset-monitor event the reload plugin listens for.
            val fdm = FileDocumentManager.getInstance()
            val document = fdm.getDocument(file)
            if (document != null) {
                fdm.saveDocument(document)
            } else {
                // No Document (binary load?) — re-save via VFS so the asset
                // monitor still observes a modification timestamp.
                ApplicationManager.getApplication().runWriteAction {
                    file.refresh(false, false)
                }
            }
            Notifications.Bus.notify(
                Notification(
                    "KyuubiSoftHytaleUI",
                    "Mount Live",
                    "Pushed ${file.name} — reload plugin will refresh clients within ~600 ms.",
                    NotificationType.INFORMATION
                ),
                project
            )
        }
    }

    private fun currentUiFile(e: AnActionEvent): VirtualFile? {
        val direct = e.getData(CommonDataKeys.VIRTUAL_FILE)
        if (direct != null && direct.extension?.equals("ui", ignoreCase = true) == true) {
            return direct
        }
        // Fall back to the currently selected editor (covers the toolbar
        // invocation, where the action isn't attached to a file context).
        val project = e.project ?: return null
        val selected = FileEditorManager.getInstance(project).selectedFiles.firstOrNull()
        return selected?.takeIf { it.extension?.equals("ui", ignoreCase = true) == true }
    }
}
