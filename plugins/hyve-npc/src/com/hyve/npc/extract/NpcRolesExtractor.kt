package com.hyve.npc.extract

import com.intellij.openapi.progress.ProgressIndicator
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipInputStream

data class ExtractionResult(
    val extractedCount: Int,
    val skippedCount: Int,
    val errors: List<String>
)

object NpcRolesExtractor {

    private const val NPC_ROLES_PREFIX = "Server/NPC/Roles/"

    /**
     * Extracts NPC role JSON files from Assets.zip to the target directory.
     *
     * Scans for entries under Server/NPC/Roles/, strips the prefix, and writes
     * to targetDirectory preserving subdirectory structure. Existing files are
     * skipped unless forceOverwrite is true.
     */
    fun extract(
        assetsZipPath: Path,
        targetDirectory: Path,
        forceOverwrite: Boolean = false,
        progressIndicator: ProgressIndicator? = null
    ): ExtractionResult {
        if (!Files.exists(assetsZipPath)) {
            return ExtractionResult(0, 0, listOf("Assets.zip not found: $assetsZipPath"))
        }

        var extracted = 0
        var skipped = 0
        val errors = mutableListOf<String>()

        try {
            val totalEntries = countNpcEntries(assetsZipPath)
            var processed = 0

            Files.newInputStream(assetsZipPath).buffered().use { fileStream ->
                ZipInputStream(fileStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/')
                        if (!entry.isDirectory &&
                            name.startsWith(NPC_ROLES_PREFIX) &&
                            name.endsWith(".json", ignoreCase = true)
                        ) {
                            val relativePath = name.removePrefix(NPC_ROLES_PREFIX)
                            val targetFile = targetDirectory.resolve(relativePath)

                            if (!forceOverwrite && Files.exists(targetFile)) {
                                skipped++
                            } else {
                                try {
                                    Files.createDirectories(targetFile.parent)
                                    Files.newOutputStream(targetFile).use { out ->
                                        zip.copyTo(out)
                                    }
                                    extracted++
                                } catch (e: Exception) {
                                    errors.add("Failed to extract $relativePath: ${e.message}")
                                }
                            }

                            processed++
                            if (totalEntries > 0) {
                                progressIndicator?.fraction = processed.toDouble() / totalEntries
                            }
                            progressIndicator?.text2 = relativePath
                        }
                        entry = zip.nextEntry
                    }
                }
            }
        } catch (e: Exception) {
            errors.add("Failed to read ZIP: ${e.message}")
        }

        return ExtractionResult(extracted, skipped, errors)
    }

    private fun countNpcEntries(zipPath: Path): Int {
        var count = 0
        Files.newInputStream(zipPath).buffered().use { fs ->
            ZipInputStream(fs).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')
                    if (!entry.isDirectory &&
                        name.startsWith(NPC_ROLES_PREFIX) &&
                        name.endsWith(".json", ignoreCase = true)
                    ) {
                        count++
                    }
                    entry = zip.nextEntry
                }
            }
        }
        return count
    }
}
