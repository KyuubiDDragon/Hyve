package com.hyve.npc.state

import com.hyve.common.undo.UndoableCommand
import com.hyve.npc.model.NpcRole

/** Marker interface for all NPC editor commands. */
sealed interface NpcEditCommand : UndoableCommand<NpcRole>

/**
 * Replaces an instruction at [path] with a new version. Handles all in-place
 * modifications: sensor change, action add/remove, flag toggle, property edit, etc.
 * The caller captures old and new instruction states.
 */
data class ReplaceInstructionCommand(
    val path: InstructionPath,
    val oldInstruction: com.hyve.npc.model.Instruction,
    val newInstruction: com.hyve.npc.model.Instruction,
    override val description: String
) : NpcEditCommand {

    override fun execute(state: NpcRole): NpcRole = NpcTreeOps.replace(state, path, newInstruction)

    override fun undo(state: NpcRole): NpcRole = NpcTreeOps.replace(state, path, oldInstruction)

    override fun canMergeWith(other: UndoableCommand<NpcRole>): Boolean =
        other is ReplaceInstructionCommand && other.path == path

    override fun mergeWith(other: UndoableCommand<NpcRole>): UndoableCommand<NpcRole>? {
        if (other !is ReplaceInstructionCommand || other.path != path) return null
        return copy(newInstruction = other.newInstruction, description = other.description)
    }
}

/**
 * Sets a top-level NpcRole field. The [setter] lambda applies the value to the role.
 * Merge support coalesces rapid edits to the same field.
 */
class SetRoleFieldCommand<T>(
    val fieldName: String,
    val oldValue: T,
    val newValue: T,
    private val setter: (NpcRole, T) -> NpcRole
) : NpcEditCommand {

    override val description: String get() = "Set $fieldName"

    override fun execute(state: NpcRole): NpcRole = setter(state, newValue)

    override fun undo(state: NpcRole): NpcRole = setter(state, oldValue)

    override fun canMergeWith(other: UndoableCommand<NpcRole>): Boolean =
        other is SetRoleFieldCommand<*> && other.fieldName == fieldName

    override fun mergeWith(other: UndoableCommand<NpcRole>): UndoableCommand<NpcRole>? {
        if (other !is SetRoleFieldCommand<*> || other.fieldName != fieldName) return null
        @Suppress("UNCHECKED_CAST")
        return SetRoleFieldCommand(fieldName, oldValue, (other as SetRoleFieldCommand<T>).newValue, setter)
    }
}
