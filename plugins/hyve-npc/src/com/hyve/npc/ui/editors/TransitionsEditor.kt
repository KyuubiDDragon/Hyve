package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import com.hyve.npc.ui.property.ActionListEditor
import org.jetbrains.jewel.ui.component.Text

/**
 * Editor for the StateTransitions list on Abstract/Generic roles.
 */
@Composable
fun TransitionsEditor(
    transitions: List<StateTransition>,
    discoveredStates: List<DiscoveredState>,
    typeRegistry: TypeRegistry,
    editorState: NpcEditorState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HyveSpacing.sm)
    ) {
        if (transitions.isEmpty()) {
            EmptyState("No state transitions defined")
        }

        transitions.forEachIndexed { index, transition ->
            CollapsibleGroup("Transition ${index + 1}") {
                Text("States", style = HyveTypography.caption)
                transition.states.forEachIndexed { stateIdx, entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        var from by remember(entry.from) { mutableStateOf(entry.from) }
                        HyveTextInput(
                            value = from,
                            onValueChange = { newFrom ->
                                from = newFrom
                                val newStates = transition.states.toMutableList()
                                newStates[stateIdx] = entry.copy(from = newFrom)
                                editorState.executeCommand(
                                    UpdateTransitionCommand(index, transition, transition.copy(states = newStates))
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(" \u2192 ", style = HyveTypography.caption)
                        var to by remember(entry.to) { mutableStateOf(entry.to) }
                        HyveTextInput(
                            value = to,
                            onValueChange = { newTo ->
                                to = newTo
                                val newStates = transition.states.toMutableList()
                                newStates[stateIdx] = entry.copy(to = newTo)
                                editorState.executeCommand(
                                    UpdateTransitionCommand(index, transition, transition.copy(states = newStates))
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(HyveSpacing.xs))
                        Text(
                            text = "\u00D7",
                            color = colors.error,
                            modifier = Modifier.clickable {
                                val newStates = transition.states.toMutableList().apply { removeAt(stateIdx) }
                                editorState.executeCommand(
                                    UpdateTransitionCommand(index, transition, transition.copy(states = newStates))
                                )
                            }
                        )
                    }
                }
                Text(
                    text = "+ Add State Pair",
                    style = HyveTypography.caption,
                    color = colors.accent,
                    modifier = Modifier.clickable {
                        val newStates = transition.states + StateTransitionEntry("", "")
                        editorState.executeCommand(
                            UpdateTransitionCommand(index, transition, transition.copy(states = newStates))
                        )
                    }
                )

                Spacer(Modifier.height(HyveSpacing.xs))

                ActionListEditor(
                    actions = transition.actions,
                    typeRegistry = typeRegistry,
                    onActionsChanged = { newActions ->
                        editorState.executeCommand(
                            UpdateTransitionCommand(index, transition, transition.copy(actions = newActions))
                        )
                    }
                )

                Text(
                    text = "Remove Transition",
                    color = colors.error,
                    style = HyveTypography.caption,
                    modifier = Modifier.clickable {
                        editorState.executeCommand(RemoveTransitionCommand(index, transition))
                    }
                )
            }
        }

        Text(
            text = "+ Add Transition",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier
                .padding(top = HyveSpacing.sm)
                .clickable {
                    editorState.executeCommand(AddTransitionCommand(StateTransition()))
                }
        )
    }
}
