package com.hyve.npc.state

import com.hyve.common.undo.UndoableCommand
import com.hyve.npc.model.NpcRole

/** Marker interface for all NPC editor commands. */
sealed interface NpcEditCommand : UndoableCommand<NpcRole> {
    /** The instruction path affected by this command, or null for role-level changes. */
    val affectedPath: InstructionPath? get() = null
}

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

    override val affectedPath: InstructionPath get() = path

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

/** Add a new parameter to the role. */
data class AddParameterCommand(
    val name: String,
    val parameter: com.hyve.npc.model.Parameter
) : NpcEditCommand {
    override val description: String get() = "Add parameter '$name'"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(parameters = state.parameters + (name to parameter))
    override fun undo(state: NpcRole): NpcRole =
        state.copy(parameters = state.parameters - name)
}

/** Remove a parameter from the role. Captures the removed parameter for undo. */
data class RemoveParameterCommand(
    val name: String,
    val removedParameter: com.hyve.npc.model.Parameter
) : NpcEditCommand {
    override val description: String get() = "Remove parameter '$name'"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(parameters = state.parameters - name)
    override fun undo(state: NpcRole): NpcRole =
        state.copy(parameters = state.parameters + (name to removedParameter))
}

/** Update a parameter's value. Merge support coalesces rapid edits. */
data class UpdateParameterCommand(
    val name: String,
    val oldParameter: com.hyve.npc.model.Parameter,
    val newParameter: com.hyve.npc.model.Parameter
) : NpcEditCommand {
    override val description: String get() = "Update parameter '$name'"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(parameters = state.parameters + (name to newParameter))
    override fun undo(state: NpcRole): NpcRole =
        state.copy(parameters = state.parameters + (name to oldParameter))
    override fun canMergeWith(other: UndoableCommand<NpcRole>): Boolean =
        other is UpdateParameterCommand && other.name == name
    override fun mergeWith(other: UndoableCommand<NpcRole>): UndoableCommand<NpcRole>? {
        if (other !is UpdateParameterCommand || other.name != name) return null
        return copy(newParameter = other.newParameter)
    }
}

/** Rename a parameter key. */
data class RenameParameterCommand(
    val oldName: String,
    val newName: String,
    val parameter: com.hyve.npc.model.Parameter
) : NpcEditCommand {
    override val description: String get() = "Rename parameter '$oldName' to '$newName'"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(parameters = (state.parameters - oldName) + (newName to parameter))
    override fun undo(state: NpcRole): NpcRole =
        state.copy(parameters = (state.parameters - newName) + (oldName to parameter))
}
