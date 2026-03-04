package com.hyve.npc.ui.property

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveThemeColors
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Action
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import org.jetbrains.jewel.ui.component.Text

/**
 * Ordered list of actions with add/remove. Each action shows type + key field.
 */
@Composable
fun ActionListEditor(
    actions: List<Action>,
    typeRegistry: TypeRegistry,
    onActionsChanged: (List<Action>) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors

    CollapsibleGroup("Actions", modifier = modifier) {
        for ((index, action) in actions.withIndex()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "[$index]",
                    style = HyveTypography.badge,
                    modifier = Modifier.width(24.dp)
                )

                Text(
                    text = action.type,
                    style = HyveTypography.itemTitle,
                    modifier = Modifier.weight(1f)
                )

                // State value for State/ParentState actions
                when (action) {
                    is Action.State -> {
                        var state by remember(action.state) { mutableStateOf(action.state) }
                        HyveTextInput(
                            value = state,
                            onValueChange = { newState ->
                                state = newState
                                val newActions = actions.toMutableList()
                                newActions[index] = action.copy(state = newState)
                                onActionsChanged(newActions)
                            },
                            modifier = Modifier.width(120.dp)
                        )
                    }
                    is Action.ParentState -> {
                        var state by remember(action.state) { mutableStateOf(action.state) }
                        HyveTextInput(
                            value = state,
                            onValueChange = { newState ->
                                state = newState
                                val newActions = actions.toMutableList()
                                newActions[index] = action.copy(state = newState)
                                onActionsChanged(newActions)
                            },
                            modifier = Modifier.width(120.dp)
                        )
                    }
                    is Action.Generic -> {
                        GenericProperties(action.type, action.properties, typeRegistry) { newProps ->
                            val newActions = actions.toMutableList()
                            newActions[index] = action.copy(properties = newProps)
                            onActionsChanged(newActions)
                        }
                    }
                }

                Spacer(Modifier.width(HyveSpacing.xs))

                // Remove button
                Text(
                    text = "\u00D7",
                    color = colors.error,
                    modifier = Modifier.clickable {
                        onActionsChanged(actions.toMutableList().apply { removeAt(index) })
                    }
                )
            }
        }

        // Add action button
        AddActionButton(typeRegistry) { newAction ->
            onActionsChanged(actions + newAction)
        }
    }
}

@Composable
private fun AddActionButton(typeRegistry: TypeRegistry, onAdd: (Action) -> Unit) {
    val colors = HyveThemeColors.colors
    val actionTypes = remember(typeRegistry) {
        listOf("State", "ParentState") +
            typeRegistry.getActiveByCategory("Action").map { it.name }
    }

    TypeSelector(
        types = actionTypes,
        selected = "+ Add Action",
        onSelected = { t ->
            val action = when (t) {
                "State" -> Action.State(state = "")
                "ParentState" -> Action.ParentState(state = "")
                else -> Action.Generic(type = t)
            }
            onAdd(action)
        }
    )
}
