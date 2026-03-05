package com.hyve.npc.state

import com.hyve.common.undo.UndoableCommand
import com.hyve.npc.model.NpcRole
import com.hyve.npc.model.SerializableOffset

/**
 * Updates the $NodeEditorMetadata position for a state node on the canvas.
 * Merge support coalesces rapid drag events during a single gesture.
 */
class SetNodePositionCommand(
    val stateName: String,
    val newPosition: SerializableOffset
) : NpcEditCommand {

    override val description: String get() = "Move state node '$stateName'"
    override val affectedPath: InstructionPath? get() = null
    val mergeKey: String get() = "node-position:$stateName"

    private var previousPosition: SerializableOffset? = null

    override fun execute(state: NpcRole): NpcRole {
        val current = NodeEditorMetadataParser.parse(state.metadata.nodeEditorMetadata)
        previousPosition = current.statePositions[stateName]
        val updated = current.copy(
            statePositions = current.statePositions + (stateName to newPosition)
        )
        return state.copy(
            metadata = state.metadata.copy(
                nodeEditorMetadata = NodeEditorMetadataParser.serialize(updated)
            )
        )
    }

    override fun undo(state: NpcRole): NpcRole {
        val current = NodeEditorMetadataParser.parse(state.metadata.nodeEditorMetadata)
        val restored = if (previousPosition != null) {
            current.copy(statePositions = current.statePositions + (stateName to previousPosition!!))
        } else {
            current.copy(statePositions = current.statePositions - stateName)
        }
        return state.copy(
            metadata = state.metadata.copy(
                nodeEditorMetadata = NodeEditorMetadataParser.serialize(restored)
            )
        )
    }

    override fun canMergeWith(other: UndoableCommand<NpcRole>): Boolean =
        other is SetNodePositionCommand && other.stateName == stateName

    override fun mergeWith(other: UndoableCommand<NpcRole>): UndoableCommand<NpcRole>? {
        if (other !is SetNodePositionCommand || other.stateName != stateName) return null
        val merged = SetNodePositionCommand(stateName, other.newPosition)
        merged.previousPosition = this.previousPosition
        return merged
    }
}
