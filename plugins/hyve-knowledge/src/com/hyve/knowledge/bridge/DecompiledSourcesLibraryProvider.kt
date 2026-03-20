// Copyright 2026 Hyve. All rights reserved.
package com.hyve.knowledge.bridge

import com.hyve.knowledge.settings.KnowledgeSettings
import com.intellij.navigation.ItemPresentation
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.AdditionalLibraryRootsProvider
import com.intellij.openapi.roots.SyntheticLibrary
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import java.io.File
import javax.swing.Icon

class DecompiledSourcesLibraryProvider : AdditionalLibraryRootsProvider() {

    override fun getAdditionalProjectLibraries(project: Project): Collection<SyntheticLibrary> {
        val settings = KnowledgeSettings.getInstance()
        val decompileDir = settings.resolvedDecompilePath()
        val root = resolveLibraryRoot(decompileDir) ?: return emptyList()

        val name = presentationName(
            activeVersion = settings.state.activeVersion,
            customPath = settings.state.decompileOutputPath,
        )

        return listOf(DecompiledSourcesLibrary(root, name))
    }

    private class DecompiledSourcesLibrary(
        private val root: VirtualFile,
        private val displayName: String,
    ) : SyntheticLibrary(), ItemPresentation {

        override fun getSourceRoots(): Collection<VirtualFile> = listOf(root)
        override fun getPresentableText(): String = displayName
        override fun getIcon(unused: Boolean): Icon? = null

        override fun equals(other: Any?): Boolean =
            other is DecompiledSourcesLibrary && root == other.root

        override fun hashCode(): Int = root.hashCode()
    }

    companion object {
        fun presentationName(activeVersion: String, customPath: String): String {
            if (customPath.isNotBlank() || activeVersion.isBlank()) {
                return "Hytale Decompiled Sources"
            }
            return "Hytale Decompiled Sources ($activeVersion)"
        }

        private fun resolveLibraryRoot(decompileDir: File): VirtualFile? {
            if (!decompileDir.isDirectory) return null
            return LocalFileSystem.getInstance()
                .refreshAndFindFileByPath(decompileDir.absolutePath.replace('\\', '/'))
        }
    }
}
