package com.hyve.npc.ui.property

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import org.jetbrains.jewel.ui.component.Text

/**
 * Right panel showing editable properties for the selected instruction.
 * Assembles InstructionPropertyGroup, Flags, SensorEditor, ActionListEditor, and MotionEditors.
 */
@Composable
fun PropertyPanel(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val selectedPath by editorState.selectedPath

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.deepNight)
    ) {
        // Header
        Text(
            text = "Properties",
            style = HyveTypography.sectionHeader,
            modifier = Modifier.padding(HyveSpacing.sm)
        )

        val path = selectedPath
        val instruction = if (path != null) NpcTreeOps.get(role, path) else null

        if (instruction == null) {
            EmptyState("Select an instruction to view properties")
            return@Column
        }

        val availableParameters = remember(role) { role.parameters.keys }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = HyveSpacing.xs)
        ) {
            // Instruction properties
            InstructionPropertyGroup(
                instruction = instruction,
                availableParameters = availableParameters,
                onChanged = { newInst -> commitChange(editorState, path!!, instruction, newInst) }
            )

            // Flags
            InstructionFlagsGroup(
                instruction = instruction,
                onChanged = { newInst -> commitChange(editorState, path!!, instruction, newInst) }
            )

            // Sensor
            SensorEditor(
                sensor = instruction.sensor,
                typeRegistry = typeRegistry,
                onSensorChanged = { newSensor ->
                    commitChange(editorState, path!!, instruction, instruction.copy(sensor = newSensor))
                }
            )

            // Actions
            ActionListEditor(
                actions = instruction.actions,
                typeRegistry = typeRegistry,
                onActionsChanged = { newActions ->
                    commitChange(editorState, path!!, instruction, instruction.copy(actions = newActions))
                }
            )

            // Body Motion
            BodyMotionEditor(
                motion = instruction.bodyMotion,
                typeRegistry = typeRegistry,
                onChanged = { newMotion ->
                    commitChange(editorState, path!!, instruction, instruction.copy(bodyMotion = newMotion))
                }
            )

            // Head Motion
            HeadMotionEditor(
                motion = instruction.headMotion,
                typeRegistry = typeRegistry,
                onChanged = { newMotion ->
                    commitChange(editorState, path!!, instruction, instruction.copy(headMotion = newMotion))
                }
            )
        }
    }
}

private fun commitChange(
    editorState: NpcEditorState,
    path: InstructionPath,
    old: Instruction,
    new: Instruction
) {
    if (old == new) return
    editorState.executeCommand(
        ReplaceInstructionCommand(path, old, new, "Edit instruction")
    )
}
