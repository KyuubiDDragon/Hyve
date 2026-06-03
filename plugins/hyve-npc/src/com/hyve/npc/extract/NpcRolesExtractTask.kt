package com.hyve.npc.extract

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import java.nio.file.Path

/**
 * Background task that extracts NPC role files from Assets.zip.
 * Shows progress in the IDE status bar and a balloon notification on completion.
 */
class NpcRolesExtractTask(
    project: Project,
    private val assetsZipPath: Path,
    private val targetDirectory: Path,
    private val forceOverwrite: Boolean = false,
    private val onComplete: ((ExtractionResult) -> Unit)? = null
) : Task.Backgroundable(project, "Extracting NPC Roles", true) {

    override fun run(indicator: ProgressIndicator) {
        indicator.text = "Extracting NPC roles from Assets.zip..."
        indicator.isIndeterminate = false

        val result = NpcRolesExtractor.extract(
            assetsZipPath = assetsZipPath,
            targetDirectory = targetDirectory,
            forceOverwrite = forceOverwrite,
            progressIndicator = indicator
        )

        val message = buildString {
            append("Extracted ${result.extractedCount} files")
            if (result.skippedCount > 0) append(", skipped ${result.skippedCount} existing")
            if (result.errors.isNotEmpty()) append(", ${result.errors.size} errors")
        }

        val type = if (result.errors.isEmpty()) NotificationType.INFORMATION else NotificationType.WARNING

        NotificationGroupManager.getInstance()
            .getNotificationGroup("KyuubiSoft NPC Editor")
            .createNotification("NPC Roles Extraction", message, type)
            .notify(project)

        onComplete?.invoke(result)
    }
}
