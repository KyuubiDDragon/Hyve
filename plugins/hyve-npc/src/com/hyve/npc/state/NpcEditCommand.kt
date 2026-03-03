package com.hyve.npc.state

import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole

/**
 * A reversible edit operation on an NpcRole.
 *
 * execute returns the updated role, or null if the operation cannot be applied.
 * undo returns the role before the operation, or null if it cannot be reversed.
 */
interface NpcEditCommand {
    fun execute(role: NpcRole): NpcRole?
    fun undo(role: NpcRole): NpcRole?
    fun canMergeWith(other: NpcEditCommand): Boolean = false
    fun mergeWith(other: NpcEditCommand): NpcEditCommand? = null
}

/**
 * Replaces the instruction at path with a new value.
 *
 * Consecutive edits to the same path can be merged so that undo skips
 * intermediate states and returns to the original value.
 */
data class ReplaceInstructionCommand(
    val path: InstructionPath,
    val oldInstruction: Instruction,
    val newInstruction: Instruction,
    val label: String
) : NpcEditCommand {

    override fun execute(role: NpcRole): NpcRole = NpcTreeOps.replace(role, path, newInstruction)

    override fun undo(role: NpcRole): NpcRole = NpcTreeOps.replace(role, path, oldInstruction)

    override fun canMergeWith(other: NpcEditCommand): Boolean =
        other is ReplaceInstructionCommand && other.path == path

    override fun mergeWith(other: NpcEditCommand): NpcEditCommand? {
        if (other !is ReplaceInstructionCommand || other.path != path) return null
        return copy(newInstruction = other.newInstruction, label = other.label)
    }
}

/**
 * Sets a single scalar field on the NpcRole via a typed setter function.
 *
 * The setter receives the role and the new value and returns the updated role.
 * oldValue and newValue are stored so undo can restore the prior state.
 */
data class SetRoleFieldCommand<T>(
    val fieldName: String,
    val oldValue: T,
    val newValue: T,
    val setter: (NpcRole, T) -> NpcRole
) : NpcEditCommand {

    override fun execute(role: NpcRole): NpcRole = setter(role, newValue)

    override fun undo(role: NpcRole): NpcRole = setter(role, oldValue)
}
