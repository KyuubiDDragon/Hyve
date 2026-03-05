package com.hyve.npc.state

import com.hyve.npc.model.*

/**
 * Renames a state across all sensors, actions, state transitions, startState,
 * and busyStates in the NPC role. Undo reverses by renaming back.
 */
class RenameStateCommand(
    val oldName: String,
    val newName: String
) : NpcEditCommand {

    override val description: String get() = "Rename state '$oldName' to '$newName'"
    override val affectedPath: InstructionPath? get() = null

    override fun execute(state: NpcRole): NpcRole = renameInRole(state, oldName, newName)

    override fun undo(state: NpcRole): NpcRole = renameInRole(state, newName, oldName)

    private fun renameInRole(role: NpcRole, from: String, to: String): NpcRole {
        return role.copy(
            startState = renameInCompute(role.startState, from, to),
            busyStates = role.busyStates.map { if (it == from) to else it },
            instructions = role.instructions.map { renameInInstruction(it, from, to) },
            interactionInstruction = role.interactionInstruction?.let { renameInInstruction(it, from, to) },
            deathInstruction = role.deathInstruction?.let { renameInInstruction(it, from, to) },
            stateTransitions = role.stateTransitions.map { renameInTransition(it, from, to) }
        )
    }

    private fun renameInInstruction(inst: Instruction, from: String, to: String): Instruction {
        return inst.copy(
            sensor = inst.sensor?.let { renameInSensor(it, from, to) },
            actions = inst.actions.map { renameInAction(it, from, to) },
            instructions = inst.instructions.map { renameInInstruction(it, from, to) }
        )
    }

    private fun renameInSensor(sensor: Sensor, from: String, to: String): Sensor = when (sensor) {
        is Sensor.State -> if (sensor.state == from) sensor.copy(state = to) else sensor
        is Sensor.And -> sensor.copy(sensors = sensor.sensors.map { renameInSensor(it, from, to) })
        is Sensor.Or -> sensor.copy(sensors = sensor.sensors.map { renameInSensor(it, from, to) })
        is Sensor.Not -> sensor.copy(sensor = renameInSensor(sensor.sensor, from, to))
        else -> sensor
    }

    private fun renameInAction(action: Action, from: String, to: String): Action = when (action) {
        is Action.State -> if (action.state == from) action.copy(state = to) else action
        is Action.ParentState -> if (action.state == from) action.copy(state = to) else action
        else -> action
    }

    private fun renameInTransition(transition: StateTransition, from: String, to: String): StateTransition {
        return transition.copy(
            states = transition.states.map { entry ->
                entry.copy(
                    from = if (entry.from == from) to else entry.from,
                    to = if (entry.to == from) to else entry.to
                )
            },
            actions = transition.actions.map { renameInAction(it, from, to) }
        )
    }

    private fun renameInCompute(value: ComputeValue<String>?, from: String, to: String): ComputeValue<String>? {
        if (value == null) return null
        return when (value) {
            is ComputeValue.Literal -> if (value.value == from) ComputeValue.Literal(to) else value
            is ComputeValue.Compute -> value
        }
    }
}
