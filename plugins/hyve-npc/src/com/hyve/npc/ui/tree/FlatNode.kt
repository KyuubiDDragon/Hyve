package com.hyve.npc.ui.tree

import com.hyve.npc.model.Instruction
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot

/**
 * A flattened instruction node for rendering in a LazyColumn.
 * Produced by DFS walk of the instruction tree with expansion state.
 */
data class FlatNode(
    val instruction: Instruction,
    val path: InstructionPath,
    val depth: Int,
    val hasChildren: Boolean,
    val isExpanded: Boolean,
    val root: InstructionRoot
)
