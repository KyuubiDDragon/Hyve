package com.hyve.npc.state

import com.hyve.common.undo.UndoableCommand
import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole

/** Insert an instruction as child of [parentPath] at [index]. */
data class InsertInstructionCommand(
    val parentPath: InstructionPath,
    val index: Int,
    val instruction: Instruction
) : NpcEditCommand {

    override val affectedPath: InstructionPath get() = parentPath.child(index)
    override val description: String get() = "Add instruction"

    override fun execute(state: NpcRole): NpcRole =
        NpcTreeOps.insertChild(state, parentPath, index, instruction)

    override fun undo(state: NpcRole): NpcRole {
        val insertedPath = if (parentPath.indices.isEmpty() && parentPath.root == InstructionRoot.MAIN) {
            InstructionPath(parentPath.root, listOf(index))
        } else {
            parentPath.child(index)
        }
        return NpcTreeOps.remove(state, insertedPath).first
    }
}

/** Remove the instruction at [path]. Captures removed instruction for undo. */
data class RemoveInstructionCommand(
    val path: InstructionPath,
    val removedInstruction: Instruction
) : NpcEditCommand {

    override val affectedPath: InstructionPath? get() = path.parent
    override val description: String get() = "Remove instruction"

    override fun execute(state: NpcRole): NpcRole =
        NpcTreeOps.remove(state, path).first

    override fun undo(state: NpcRole): NpcRole {
        val parentPath = path.parent ?: InstructionPath(path.root, emptyList())
        val index = path.lastIndex
        return NpcTreeOps.insertChild(state, parentPath, index, removedInstruction)
    }
}

/**
 * Move an instruction from [fromPath] to [toParentPath] at [toIndex].
 * Handles index adjustment when source and destination are in the same list.
 */
data class MoveInstructionCommand(
    val fromPath: InstructionPath,
    val toParentPath: InstructionPath,
    val toIndex: Int,
    val movedInstruction: Instruction
) : NpcEditCommand {

    override val description: String get() = "Move instruction"

    override fun execute(state: NpcRole): NpcRole {
        val (afterRemove, _) = NpcTreeOps.remove(state, fromPath)
        return NpcTreeOps.insertChild(afterRemove, toParentPath, toIndex, movedInstruction)
    }

    override fun undo(state: NpcRole): NpcRole {
        // The instruction sits at toParentPath/toIndex after execute
        val currentPath = toParentPath.child(toIndex)
        val (afterRemove, _) = NpcTreeOps.remove(state, currentPath)
        val restoreParent = fromPath.parent ?: InstructionPath(fromPath.root, emptyList())
        return NpcTreeOps.insertChild(afterRemove, restoreParent, fromPath.lastIndex, movedInstruction)
    }
}
