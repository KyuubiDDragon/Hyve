package com.hyve.npc.ui.sidebar

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.hyve.npc.editor.FileTreeNode
import com.hyve.npc.editor.NpcFileScanner
import java.nio.file.Path

/**
 * View state for the FileTree sidebar.
 * Manages expansion, filtering, and the loaded tree data.
 */
class FileTreeState {
    private val _tree = mutableStateOf<FileTreeNode.Directory?>(null)
    val tree get() = _tree.value

    private val _filterQuery = mutableStateOf("")
    val filterQuery get() = _filterQuery.value

    private val _filteredTree = mutableStateOf<FileTreeNode.Directory?>(null)
    val filteredTree get() = _filteredTree.value

    private val expansionState = mutableStateMapOf<Path, Boolean>()

    val selectedFilePath = mutableStateOf<Path?>(null)

    fun loadTree(rootDir: Path) {
        val scanned = NpcFileScanner.scan(rootDir) as? FileTreeNode.Directory
        _tree.value = scanned
        applyFilter()
    }

    fun setFilter(query: String) {
        _filterQuery.value = query
        applyFilter()
    }

    fun isExpanded(path: Path): Boolean = expansionState[path] ?: true

    fun toggleExpanded(path: Path) {
        expansionState[path] = !(expansionState[path] ?: true)
    }

    fun selectFile(path: Path) {
        selectedFilePath.value = path
    }

    private fun applyFilter() {
        val root = _tree.value ?: return
        _filteredTree.value = if (_filterQuery.value.isBlank()) root
        else NpcFileScanner.filter(root, _filterQuery.value) as? FileTreeNode.Directory
    }
}
