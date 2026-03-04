package com.hyve.npc.ui.tree

import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot
import com.hyve.npc.state.NpcTreeOps

/**
 * View-only state for the instruction tree UI.
 * Manages expansion state, flattening, and path validation.
 * Not part of undo/redo — purely visual concerns.
 */
class InstructionTreeState {

    private val expanded = mutableSetOf<InstructionPath>()

    fun isExpanded(path: InstructionPath): Boolean = path in expanded

    fun toggleExpanded(path: InstructionPath) {
        if (path in expanded) expanded.remove(path) else expanded.add(path)
    }

    fun setExpanded(path: InstructionPath, value: Boolean) {
        if (value) expanded.add(path) else expanded.remove(path)
    }

    /** Expand all ancestors of the given path so it becomes visible. */
    fun expandTo(path: InstructionPath) {
        var current = path.parent
        while (current != null) {
            expanded.add(current)
            current = current.parent
        }
    }

    /** Remove expansion entries that no longer resolve to valid instructions. */
    fun clearStalePaths(role: NpcRole) {
        expanded.removeAll { NpcTreeOps.get(role, it) == null }
    }

    /** Flatten the instruction tree into a list for LazyColumn rendering. */
    fun flatten(role: NpcRole): List<FlatNode> {
        val result = mutableListOf<FlatNode>()

        // Main instructions
        flattenList(role.instructions, InstructionRoot.MAIN, emptyList(), 0, result)

        // Interaction root (if present)
        role.interactionInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.INTERACTION, emptyList())
            val isExp = isExpanded(path)
            result.add(FlatNode(inst, path, 0, inst.instructions.isNotEmpty(), isExp, InstructionRoot.INTERACTION))
            if (isExp) {
                flattenList(inst.instructions, InstructionRoot.INTERACTION, emptyList(), 1, result)
            }
        }

        // Death root (if present)
        role.deathInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.DEATH, emptyList())
            val isExp = isExpanded(path)
            result.add(FlatNode(inst, path, 0, inst.instructions.isNotEmpty(), isExp, InstructionRoot.DEATH))
            if (isExp) {
                flattenList(inst.instructions, InstructionRoot.DEATH, emptyList(), 1, result)
            }
        }

        return result
    }

    private fun flattenList(
        instructions: List<Instruction>,
        root: InstructionRoot,
        parentIndices: List<Int>,
        depth: Int,
        result: MutableList<FlatNode>
    ) {
        for ((index, inst) in instructions.withIndex()) {
            val indices = parentIndices + index
            val path = InstructionPath(root, indices)
            val hasChildren = inst.instructions.isNotEmpty()
            val isExp = isExpanded(path)
            result.add(FlatNode(inst, path, depth, hasChildren, isExp, root))
            if (hasChildren && isExp) {
                flattenList(inst.instructions, root, indices, depth + 1, result)
            }
        }
    }
}
