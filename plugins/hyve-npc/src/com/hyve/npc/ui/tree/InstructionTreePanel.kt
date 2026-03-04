package com.hyve.npc.ui.tree

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import org.jetbrains.jewel.ui.component.Text

/**
 * Left panel containing the instruction tree as a flat LazyColumn.
 * Handles keyboard navigation, expand/collapse, and selection.
 */
@Composable
fun InstructionTreePanel(
    role: NpcRole,
    editorState: NpcEditorState,
    treeState: InstructionTreeState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val selectedPath by editorState.selectedPath

    // Flatten tree reactively
    val flatNodes = remember(role, treeState) { treeState.flatten(role) }

    // Drag state
    var draggedNode by remember { mutableStateOf<FlatNode?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }

    Box(modifier = modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.midnight)
                .onKeyEvent { event -> handleTreeKeyEvent(event, flatNodes, selectedPath, editorState, treeState, role) }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = HyveSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Main instructions header
                item(key = "header-main") {
                    RootHeader("Instructions", role.instructions.size)
                }

                // Main instruction nodes
                val mainNodes = flatNodes.filter { it.root == InstructionRoot.MAIN }
                itemsIndexed(mainNodes, key = { _, node -> "main-${node.path}" }) { _, node ->
                    InstructionSlot(
                        node = node,
                        isSelected = node.path == selectedPath,
                        onSelect = { editorState.selectInstruction(node.path) },
                        onToggleExpand = { treeState.toggleExpanded(node.path) },
                        onDragStart = { offset -> draggedNode = node; dragOffset = offset },
                        onDrag = { offset -> dragOffset = offset },
                        onDragEnd = {
                            // TODO: execute move command based on drop target
                            draggedNode = null
                        },
                        modifier = Modifier.padding(horizontal = HyveSpacing.xs)
                    )
                }

                // Interaction root (if present)
                if (role.interactionInstruction != null) {
                    item(key = "header-interaction") {
                        Spacer(Modifier.height(HyveSpacing.sm))
                        RootHeader("Interaction", null)
                    }
                    val interactionNodes = flatNodes.filter { it.root == InstructionRoot.INTERACTION }
                    itemsIndexed(interactionNodes, key = { _, node -> "interaction-${node.path}" }) { _, node ->
                        InstructionSlot(
                            node = node,
                            isSelected = node.path == selectedPath,
                            onSelect = { editorState.selectInstruction(node.path) },
                            onToggleExpand = { treeState.toggleExpanded(node.path) },
                            onDragStart = { offset -> draggedNode = node; dragOffset = offset },
                            onDrag = { offset -> dragOffset = offset },
                            onDragEnd = { draggedNode = null },
                            modifier = Modifier.padding(horizontal = HyveSpacing.xs)
                        )
                    }
                }

                // Death root (if present)
                if (role.deathInstruction != null) {
                    item(key = "header-death") {
                        Spacer(Modifier.height(HyveSpacing.sm))
                        RootHeader("Death", null)
                    }
                    val deathNodes = flatNodes.filter { it.root == InstructionRoot.DEATH }
                    itemsIndexed(deathNodes, key = { _, node -> "death-${node.path}" }) { _, node ->
                        InstructionSlot(
                            node = node,
                            isSelected = node.path == selectedPath,
                            onSelect = { editorState.selectInstruction(node.path) },
                            onToggleExpand = { treeState.toggleExpanded(node.path) },
                            onDragStart = { offset -> draggedNode = node; dragOffset = offset },
                            onDrag = { offset -> dragOffset = offset },
                            onDragEnd = { draggedNode = null },
                            modifier = Modifier.padding(horizontal = HyveSpacing.xs)
                        )
                    }
                }
            }
        }

        // Drag preview overlay
        val dragged = draggedNode
        if (dragged != null) {
            DragPreview(
                instruction = dragged.instruction,
                offset = dragOffset
            )
        }
    }
}

@Composable
private fun RootHeader(title: String, count: Int?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
    ) {
        Text(
            text = title,
            style = HyveTypography.sectionHeader,
            modifier = Modifier.weight(1f)
        )
        if (count != null) {
            Text(
                text = "$count",
                style = HyveTypography.badge
            )
        }
    }
}

private fun handleTreeKeyEvent(
    event: KeyEvent,
    flatNodes: List<FlatNode>,
    selectedPath: InstructionPath?,
    editorState: NpcEditorState,
    treeState: InstructionTreeState,
    role: NpcRole
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false

    val currentIndex = if (selectedPath != null) {
        flatNodes.indexOfFirst { it.path == selectedPath }
    } else -1

    return when {
        // Arrow navigation
        event.key == Key.DirectionDown && !event.isAltPressed -> {
            val next = if (currentIndex < flatNodes.lastIndex) currentIndex + 1 else currentIndex
            if (next >= 0) editorState.selectInstruction(flatNodes[next].path)
            true
        }
        event.key == Key.DirectionUp && !event.isAltPressed -> {
            val prev = if (currentIndex > 0) currentIndex - 1 else 0
            if (flatNodes.isNotEmpty()) editorState.selectInstruction(flatNodes[prev].path)
            true
        }
        event.key == Key.DirectionRight -> {
            if (currentIndex >= 0) {
                val node = flatNodes[currentIndex]
                if (node.hasChildren && !node.isExpanded) {
                    treeState.toggleExpanded(node.path)
                } else if (node.hasChildren && node.isExpanded) {
                    val childIndex = currentIndex + 1
                    if (childIndex < flatNodes.size) editorState.selectInstruction(flatNodes[childIndex].path)
                }
            }
            true
        }
        event.key == Key.DirectionLeft -> {
            if (currentIndex >= 0) {
                val node = flatNodes[currentIndex]
                if (node.isExpanded) {
                    treeState.toggleExpanded(node.path)
                } else {
                    node.path.parent?.let { editorState.selectInstruction(it) }
                }
            }
            true
        }
        event.key == Key.Enter -> {
            if (currentIndex >= 0) treeState.toggleExpanded(flatNodes[currentIndex].path)
            true
        }

        // Delete
        event.key == Key.Delete -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                editorState.executeCommand(RemoveInstructionCommand(selectedPath, inst))
                val adjIndex = (currentIndex).coerceAtMost(flatNodes.size - 2).coerceAtLeast(0)
                if (flatNodes.size > 1) editorState.selectInstruction(flatNodes[adjIndex].path)
                else editorState.selectInstruction(null)
            }
            true
        }

        // Copy (Ctrl+C)
        event.key == Key.C && event.isCtrlPressed -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                editorState.clipboard.copy(ClipboardContent.InstructionContent(inst))
            }
            true
        }

        // Paste (Ctrl+V)
        event.key == Key.V && event.isCtrlPressed -> {
            if (selectedPath != null && editorState.clipboard.canPaste(ClipboardContentType.INSTRUCTION)) {
                val content = editorState.clipboard.paste() as? ClipboardContent.InstructionContent ?: return false
                val parentPath = selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
                val insertIndex = selectedPath.lastIndex + 1
                editorState.executeCommand(InsertInstructionCommand(parentPath, insertIndex, content.instruction))
            }
            true
        }

        // Cut (Ctrl+X)
        event.key == Key.X && event.isCtrlPressed -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                editorState.clipboard.copy(ClipboardContent.InstructionContent(inst))
                editorState.executeCommand(RemoveInstructionCommand(selectedPath, inst))
            }
            true
        }

        // Duplicate (Ctrl+D)
        event.key == Key.D && event.isCtrlPressed -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                val parentPath = selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
                val insertIndex = selectedPath.lastIndex + 1
                editorState.executeCommand(InsertInstructionCommand(parentPath, insertIndex, inst))
            }
            true
        }

        // Undo (Ctrl+Z)
        event.key == Key.Z && event.isCtrlPressed && !event.isShiftPressed -> {
            editorState.undo()
            true
        }

        // Redo (Ctrl+Shift+Z)
        event.key == Key.Z && event.isCtrlPressed && event.isShiftPressed -> {
            editorState.redo()
            true
        }

        // Move up (Alt+Up)
        event.key == Key.DirectionUp && event.isAltPressed -> {
            if (selectedPath != null && selectedPath.lastIndex > 0) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                val parentPath = selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
                val newIndex = selectedPath.lastIndex - 1
                editorState.executeCommand(MoveInstructionCommand(selectedPath, parentPath, newIndex, inst))
                editorState.selectInstruction(InstructionPath(selectedPath.root, selectedPath.indices.dropLast(1) + newIndex))
            }
            true
        }

        // Move down (Alt+Down)
        event.key == Key.DirectionDown && event.isAltPressed -> {
            if (selectedPath != null) {
                val inst = NpcTreeOps.get(role, selectedPath) ?: return false
                val parentPath = selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
                val siblingCount = if (parentPath.indices.isEmpty() && parentPath.root == InstructionRoot.MAIN) {
                    role.instructions.size
                } else {
                    NpcTreeOps.get(role, parentPath)?.instructions?.size ?: return false
                }
                if (selectedPath.lastIndex < siblingCount - 1) {
                    val newIndex = selectedPath.lastIndex + 1
                    editorState.executeCommand(MoveInstructionCommand(selectedPath, parentPath, newIndex, inst))
                    editorState.selectInstruction(InstructionPath(selectedPath.root, selectedPath.indices.dropLast(1) + newIndex))
                }
            }
            true
        }

        // New instruction (Ctrl+N)
        event.key == Key.N && event.isCtrlPressed -> {
            val parentPath = if (selectedPath != null) {
                selectedPath.parent ?: InstructionPath(selectedPath.root, emptyList())
            } else {
                InstructionPath(InstructionRoot.MAIN, emptyList())
            }
            val insertIndex = if (selectedPath != null) selectedPath.lastIndex + 1 else role.instructions.size
            editorState.executeCommand(InsertInstructionCommand(parentPath, insertIndex, Instruction()))
            true
        }

        else -> false
    }
}
