package com.hyve.npc.ui.editors

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hyve.common.compose.HyveSpacing
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Instruction
import com.hyve.npc.ui.property.*

/**
 * Editor for a single instruction. Reuses PropertyPanel's sub-editors
 * without requiring an InstructionPath or NpcEditorState.
 */
@Composable
fun SingleInstructionEditor(
    instruction: Instruction,
    typeRegistry: TypeRegistry,
    availableParameters: Set<String>,
    onChanged: (Instruction) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = HyveSpacing.xs)
    ) {
        InstructionPropertyGroup(
            instruction = instruction,
            availableParameters = availableParameters,
            onChanged = onChanged
        )

        InstructionFlagsGroup(
            instruction = instruction,
            onChanged = onChanged
        )

        SensorEditor(
            sensor = instruction.sensor,
            typeRegistry = typeRegistry,
            onSensorChanged = { newSensor -> onChanged(instruction.copy(sensor = newSensor)) }
        )

        ActionListEditor(
            actions = instruction.actions,
            typeRegistry = typeRegistry,
            onActionsChanged = { newActions -> onChanged(instruction.copy(actions = newActions)) }
        )

        BodyMotionEditor(
            motion = instruction.bodyMotion,
            typeRegistry = typeRegistry,
            onChanged = { newMotion -> onChanged(instruction.copy(bodyMotion = newMotion)) }
        )

        HeadMotionEditor(
            motion = instruction.headMotion,
            typeRegistry = typeRegistry,
            onChanged = { newMotion -> onChanged(instruction.copy(headMotion = newMotion)) }
        )
    }
}
