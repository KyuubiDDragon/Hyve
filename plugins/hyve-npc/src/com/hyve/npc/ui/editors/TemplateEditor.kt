package com.hyve.npc.ui.editors

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.BreadcrumbBar
import com.hyve.npc.ui.canvas.StateFlowCanvas
import com.hyve.npc.ui.tree.InstructionTreePanel
import com.hyve.npc.ui.tree.InstructionTreeState
import org.jetbrains.jewel.ui.component.Text

enum class CenterView { INSTRUCTIONS, STATE_GRAPH }

enum class TemplateTab(val label: String) {
    INSTRUCTIONS("Instructions"),
    INTERACTION("Interaction"),
    DEATH("Death"),
    TRANSITIONS("Transitions"),
    MOTION_CONTROLLERS("Motion Controllers"),
    PROPERTIES("Properties")
}

/**
 * Tabbed center panel for Abstract and Generic NPC files.
 */
@Composable
fun TemplateEditor(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    treeState: InstructionTreeState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var activeTab by remember { mutableStateOf(TemplateTab.INSTRUCTIONS) }
    var centerView by remember { mutableStateOf(CenterView.INSTRUCTIONS) }
    val selectedPath by editorState.selectedPath
    val discoveredStates by editorState.discoveredStates
    val availableParameters = remember(role) { role.parameters.keys }

    Column(modifier = modifier.fillMaxSize()) {
        // View toggle (Instructions vs State Graph)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.midnight)
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (view in CenterView.entries) {
                val label = when (view) {
                    CenterView.INSTRUCTIONS -> "Instructions"
                    CenterView.STATE_GRAPH -> "State Graph"
                }
                val isActive = view == centerView
                Text(
                    text = label,
                    style = HyveTypography.caption,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) colors.textPrimary else colors.textSecondary,
                    modifier = Modifier
                        .clickable { centerView = view }
                        .background(if (isActive) colors.deepNight else colors.midnight)
                        .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.xs)
                )
            }
        }

        when (centerView) {
            CenterView.STATE_GRAPH -> {
                StateFlowCanvas(
                    role = role,
                    editorState = editorState,
                    typeRegistry = typeRegistry,
                    onNavigateToInstruction = { path ->
                        editorState.selectInstruction(path)
                        treeState.expandTo(path)
                    },
                    onSwitchToInstructions = { centerView = CenterView.INSTRUCTIONS },
                    modifier = Modifier.fillMaxSize()
                )
            }
            CenterView.INSTRUCTIONS -> {
        // Tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.deepNight)
                .padding(horizontal = HyveSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (tab in TemplateTab.entries) {
                val isActive = tab == activeTab
                val badge = when (tab) {
                    TemplateTab.INTERACTION -> if (role.interactionInstruction != null) "\u2022" else null
                    TemplateTab.DEATH -> if (role.deathInstruction != null) "\u2022" else null
                    TemplateTab.TRANSITIONS -> if (role.stateTransitions.isNotEmpty()) "${role.stateTransitions.size}" else null
                    TemplateTab.MOTION_CONTROLLERS -> if (role.motionControllerList.isNotEmpty()) "${role.motionControllerList.size}" else null
                    else -> null
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { activeTab = tab }
                        .background(if (isActive) colors.midnight else colors.deepNight)
                        .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.xs)
                ) {
                    Text(
                        text = tab.label,
                        style = HyveTypography.caption,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        color = if (isActive) colors.textPrimary else colors.textSecondary
                    )
                    if (badge != null) {
                        Spacer(Modifier.width(4.dp))
                        Text(text = badge, style = HyveTypography.badge, color = colors.accent)
                    }
                }
            }
        }

        // Tab content
        when (activeTab) {
            TemplateTab.INSTRUCTIONS -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    BreadcrumbBar(
                        role = role,
                        selectedPath = selectedPath,
                        onNavigate = { path ->
                            editorState.selectInstruction(path)
                            if (path != null) treeState.expandTo(path)
                        }
                    )
                    InstructionTreePanel(
                        role = role,
                        editorState = editorState,
                        treeState = treeState,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            TemplateTab.INTERACTION -> {
                val inst = role.interactionInstruction
                if (inst != null) {
                    SingleInstructionEditor(
                        instruction = inst,
                        typeRegistry = typeRegistry,
                        availableParameters = availableParameters,
                        onChanged = { newInst ->
                            editorState.executeCommand(SetRoleFieldCommand(
                                "interactionInstruction", inst, newInst
                            ) { r, v -> r.copy(interactionInstruction = v) })
                        }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        EmptyState("No interaction instruction")
                        Spacer(Modifier.height(HyveSpacing.sm))
                        Text(
                            text = "+ Add Interaction Instruction",
                            style = HyveTypography.caption,
                            color = colors.accent,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clickable {
                                    editorState.executeCommand(SetRoleFieldCommand(
                                        "interactionInstruction", null, Instruction()
                                    ) { r, v -> r.copy(interactionInstruction = v) })
                                }
                        )
                    }
                }
            }

            TemplateTab.DEATH -> {
                val inst = role.deathInstruction
                if (inst != null) {
                    SingleInstructionEditor(
                        instruction = inst,
                        typeRegistry = typeRegistry,
                        availableParameters = availableParameters,
                        onChanged = { newInst ->
                            editorState.executeCommand(SetRoleFieldCommand(
                                "deathInstruction", inst, newInst
                            ) { r, v -> r.copy(deathInstruction = v) })
                        }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                        EmptyState("No death instruction")
                        Spacer(Modifier.height(HyveSpacing.sm))
                        Text(
                            text = "+ Add Death Instruction",
                            style = HyveTypography.caption,
                            color = colors.accent,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clickable {
                                    editorState.executeCommand(SetRoleFieldCommand(
                                        "deathInstruction", null, Instruction()
                                    ) { r, v -> r.copy(deathInstruction = v) })
                                }
                        )
                    }
                }
            }

            TemplateTab.TRANSITIONS -> {
                TransitionsEditor(
                    transitions = role.stateTransitions,
                    discoveredStates = discoveredStates,
                    typeRegistry = typeRegistry,
                    editorState = editorState
                )
            }

            TemplateTab.MOTION_CONTROLLERS -> {
                MotionControllersEditor(
                    controllers = role.motionControllerList,
                    typeRegistry = typeRegistry,
                    editorState = editorState
                )
            }

            TemplateTab.PROPERTIES -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    RolePropertiesEditor(role = role, editorState = editorState)
                    ParameterTableEditor(
                        parameters = role.parameters,
                        onAddParameter = { name, param -> editorState.executeCommand(AddParameterCommand(name, param)) },
                        onRemoveParameter = { name, param -> editorState.executeCommand(RemoveParameterCommand(name, param)) },
                        onUpdateParameter = { name, old, new -> editorState.executeCommand(UpdateParameterCommand(name, old, new)) },
                        onRenameParameter = { oldName, newName, param -> editorState.executeCommand(RenameParameterCommand(oldName, newName, param)) }
                    )
                }
            }
        }
            } // CenterView.INSTRUCTIONS
        } // when (centerView)
    }
}
