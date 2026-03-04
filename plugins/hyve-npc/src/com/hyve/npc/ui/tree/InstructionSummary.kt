package com.hyve.npc.ui.tree

import com.hyve.npc.model.*

enum class InstructionCategory {
    SENSOR, ACTION, BODY_MOTION, HEAD_MOTION, REFERENCE, DEFAULT
}

/**
 * Pure functions for generating display text from Instruction data.
 * No UI dependencies — used by both InstructionSlot and BreadcrumbBar.
 */
object InstructionSummary {

    fun sensorSummary(instruction: Instruction): String? {
        return when (val s = instruction.sensor) {
            null -> null
            is Sensor.State -> "State \"${s.state}\""
            is Sensor.And -> "And (${s.sensors.size} sensors)"
            is Sensor.Or -> "Or (${s.sensors.size} sensors)"
            is Sensor.Not -> "Not (${s.sensor.type})"
            is Sensor.Reference -> "Ref \"${s.reference}\""
            is Sensor.Generic -> s.type
        }
    }

    fun actionsSummary(instruction: Instruction): String? {
        if (instruction.actions.isEmpty()) return null
        return instruction.actions.joinToString(", ") { action ->
            when (action) {
                is Action.State -> "setState"
                is Action.ParentState -> "setParentState"
                is Action.Generic -> action.type
            }
        }
    }

    fun outcomeState(instruction: Instruction): String? {
        return instruction.actions.filterIsInstance<Action.State>().firstOrNull()?.state
            ?: instruction.actions.filterIsInstance<Action.ParentState>().firstOrNull()?.state
    }

    fun category(instruction: Instruction): InstructionCategory {
        return when {
            instruction.sensor != null -> InstructionCategory.SENSOR
            instruction.actions.isNotEmpty() -> InstructionCategory.ACTION
            instruction.reference != null -> InstructionCategory.REFERENCE
            instruction.bodyMotion != null -> InstructionCategory.BODY_MOTION
            instruction.headMotion != null -> InstructionCategory.HEAD_MOTION
            else -> InstructionCategory.DEFAULT
        }
    }

    fun title(instruction: Instruction): String {
        return instruction.name
            ?: sensorSummary(instruction)
            ?: instruction.reference?.let { ref ->
                val refName = when (val r = ref.reference) {
                    is ComputeValue.Literal -> r.value
                    is ComputeValue.Compute -> "{${r.expression}}"
                }
                "Ref \"$refName\""
            }
            ?: "Instruction"
    }

    fun flagLabels(instruction: Instruction): List<String> {
        val flags = mutableListOf<String>()
        if (instruction.continueEval) flags.add("continue")
        if (instruction.treeMode) flags.add("tree-mode")
        if (instruction.invertTreeModeResult) flags.add("invert")
        if (instruction.actionsBlocking) flags.add("blocking")
        if (instruction.actionsAtomic) flags.add("atomic")
        if (instruction.resetOnStateChange) flags.add("reset")
        return flags
    }
}
