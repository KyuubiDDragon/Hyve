package com.hyve.npc.state

import com.hyve.npc.model.MotionController
import com.hyve.npc.model.NpcRole

/** Append a motion controller. */
data class AddMotionControllerCommand(
    val controller: MotionController
) : NpcEditCommand {
    override val description: String get() = "Add motion controller"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList + controller)
    override fun undo(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.dropLast(1))
}

/** Remove a motion controller by index. */
data class RemoveMotionControllerCommand(
    val index: Int,
    val removedController: MotionController
) : NpcEditCommand {
    override val description: String get() = "Remove motion controller"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.toMutableList().apply { removeAt(index) })
    override fun undo(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.toMutableList().apply { add(index, removedController) })
}

/** Replace a motion controller at index. */
data class UpdateMotionControllerCommand(
    val index: Int,
    val oldController: MotionController,
    val newController: MotionController
) : NpcEditCommand {
    override val description: String get() = "Update motion controller"
    override fun execute(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.toMutableList().apply { set(index, newController) })
    override fun undo(state: NpcRole): NpcRole =
        state.copy(motionControllerList = state.motionControllerList.toMutableList().apply { set(index, oldController) })
}
