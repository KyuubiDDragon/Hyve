package com.hyve.npc.editor

import java.nio.file.Files
import java.nio.file.Path

/** Recursive tree node for the NPC file browser. */
sealed class FileTreeNode {
    abstract val name: String
    abstract val path: Path

    data class Directory(
        override val name: String,
        override val path: Path,
        val children: List<FileTreeNode>
    ) : FileTreeNode()

    data class NpcFile(
        override val name: String,
        override val path: Path,
        val roleType: String?
    ) : FileTreeNode()
}

/** Scans a directory for NPC JSON files and builds a FileTreeNode tree. */
object NpcFileScanner {

    fun scan(rootDir: Path): FileTreeNode {
        return scanDirectory(rootDir.fileName?.toString() ?: "NPC Roles", rootDir)
    }

    private fun scanDirectory(name: String, dir: Path): FileTreeNode.Directory {
        val children = mutableListOf<FileTreeNode>()

        Files.list(dir).sorted().use { stream ->
            stream.forEach { child ->
                if (Files.isDirectory(child)) {
                    val subDir = scanDirectory(child.fileName.toString(), child)
                    if (subDir.children.isNotEmpty()) {
                        children.add(subDir)
                    }
                } else if (child.fileName.toString().endsWith(".json", ignoreCase = true)) {
                    val roleType = NpcRolesPath.sniffRoleType(child)
                    children.add(
                        FileTreeNode.NpcFile(
                            name = child.fileName.toString(),
                            path = child,
                            roleType = roleType
                        )
                    )
                }
            }
        }

        children.sortWith(compareBy<FileTreeNode> { it !is FileTreeNode.Directory }.thenBy { it.name })

        return FileTreeNode.Directory(name = name, path = dir, children = children)
    }

    /** Filter a tree by filename substring. Returns null if no matches. */
    fun filter(node: FileTreeNode, query: String): FileTreeNode? {
        if (query.isBlank()) return node

        return when (node) {
            is FileTreeNode.NpcFile -> {
                if (node.name.contains(query, ignoreCase = true)) node else null
            }
            is FileTreeNode.Directory -> {
                val filteredChildren = node.children.mapNotNull { filter(it, query) }
                if (filteredChildren.isEmpty()) null
                else node.copy(children = filteredChildren)
            }
        }
    }
}
