package com.hyve.npc.state

import com.hyve.npc.model.NpcRole

/**
 * Batches multiple NpcEditCommands into a single undoable unit.
 * Execute applies commands in order; undo reverses them.
 */
data class CompositeCommand(
    override val description: String,
    val commands: List<NpcEditCommand>
) : NpcEditCommand {

    override fun execute(state: NpcRole): NpcRole? {
        var current: NpcRole = state
        for (cmd in commands) {
            current = cmd.execute(current) ?: return null
        }
        return current
    }

    override fun undo(state: NpcRole): NpcRole? {
        var current: NpcRole = state
        for (cmd in commands.reversed()) {
            current = cmd.undo(current) ?: return null
        }
        return current
    }
}
