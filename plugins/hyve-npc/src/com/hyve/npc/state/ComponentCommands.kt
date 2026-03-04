package com.hyve.npc.state

import com.hyve.common.undo.UndoableCommand
import com.hyve.npc.model.NpcRole
import kotlinx.serialization.json.JsonObject

/** Change a component's Class field and reset its Content. */
data class SetComponentClassCommand(
    val oldClass: String,
    val newClass: String,
    val oldContent: JsonObject?
) : NpcEditCommand {
    override val description: String get() = "Set component class to $newClass"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(componentClass = newClass, content = null)
    override fun undo(state: NpcRole): NpcRole =
        state.copy(componentClass = oldClass, content = oldContent)
}

/** Replace a component's Content JsonObject. */
data class SetComponentContentCommand(
    val oldContent: JsonObject?,
    val newContent: JsonObject?
) : NpcEditCommand {
    override val description: String get() = "Update component content"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(content = newContent)
    override fun undo(state: NpcRole): NpcRole =
        state.copy(content = oldContent)
    override fun canMergeWith(other: UndoableCommand<NpcRole>): Boolean =
        other is SetComponentContentCommand
    override fun mergeWith(other: UndoableCommand<NpcRole>): UndoableCommand<NpcRole>? {
        if (other !is SetComponentContentCommand) return null
        return copy(newContent = other.newContent)
    }
}
