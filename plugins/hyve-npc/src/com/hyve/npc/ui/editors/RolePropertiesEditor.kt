package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.model.ComputeValue
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.NpcEditorState
import com.hyve.npc.state.SetRoleFieldCommand
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import org.jetbrains.jewel.ui.component.Text

/**
 * Editor for top-level role fields: startState, busyStates, appearance,
 * maxHealth, nameTranslationKey, debug.
 */
@Composable
fun RolePropertiesEditor(
    role: NpcRole,
    editorState: NpcEditorState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HyveSpacing.sm)
    ) {
        CollapsibleGroup("Role Properties") {
            ComputeStringField(
                label = "StartState",
                value = role.startState,
                onChanged = { newValue ->
                    editorState.executeCommand(SetRoleFieldCommand(
                        "startState", role.startState, newValue
                    ) { r, v -> r.copy(startState = v) })
                }
            )

            StringListField(
                label = "BusyStates",
                values = role.busyStates,
                onChanged = { newValues ->
                    editorState.executeCommand(SetRoleFieldCommand(
                        "busyStates", role.busyStates, newValues
                    ) { r, v -> r.copy(busyStates = v) })
                }
            )

            ComputeStringField(
                label = "Appearance",
                value = role.appearance,
                onChanged = { newValue ->
                    editorState.executeCommand(SetRoleFieldCommand(
                        "appearance", role.appearance, newValue
                    ) { r, v -> r.copy(appearance = v) })
                }
            )

            ComputeStringField(
                label = "MaxHealth",
                value = role.maxHealth?.let { cv ->
                    when (cv) {
                        is ComputeValue.Literal -> ComputeValue.Literal(cv.value.toString())
                        is ComputeValue.Compute -> ComputeValue.Compute(cv.expression)
                    }
                },
                onChanged = { newValue ->
                    val numericValue: ComputeValue<Number>? = when (newValue) {
                        null -> null
                        is ComputeValue.Literal -> {
                            val num = newValue.value.toDoubleOrNull() ?: 0.0
                            ComputeValue.Literal(num)
                        }
                        is ComputeValue.Compute -> ComputeValue.Compute(newValue.expression)
                    }
                    editorState.executeCommand(SetRoleFieldCommand(
                        "maxHealth", role.maxHealth, numericValue
                    ) { r, v -> r.copy(maxHealth = v) })
                }
            )

            ComputeStringField(
                label = "NameTranslationKey",
                value = role.nameTranslationKey,
                onChanged = { newValue ->
                    editorState.executeCommand(SetRoleFieldCommand(
                        "nameTranslationKey", role.nameTranslationKey, newValue
                    ) { r, v -> r.copy(nameTranslationKey = v) })
                }
            )

            var debug by remember(role.debug) { mutableStateOf(role.debug ?: "") }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Debug", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
                Spacer(Modifier.width(HyveSpacing.xs))
                HyveTextInput(
                    value = debug,
                    onValueChange = { newDebug ->
                        debug = newDebug
                        editorState.executeCommand(SetRoleFieldCommand(
                            "debug", role.debug, newDebug.ifBlank { null }
                        ) { r, v -> r.copy(debug = v) })
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ComputeStringField(
    label: String,
    value: ComputeValue<String>?,
    onChanged: (ComputeValue<String>?) -> Unit
) {
    var text by remember(value) {
        mutableStateOf(
            when (value) {
                is ComputeValue.Literal -> value.value
                is ComputeValue.Compute -> value.expression
                null -> ""
            }
        )
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = HyveTypography.caption, modifier = Modifier.width(100.dp))
        Spacer(Modifier.width(HyveSpacing.xs))
        HyveTextInput(
            value = text,
            onValueChange = { newText ->
                text = newText
                onChanged(if (newText.isBlank()) null else ComputeValue.Literal(newText))
            },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StringListField(
    label: String,
    values: List<String>,
    onChanged: (List<String>) -> Unit
) {
    val colors = HyveThemeColors.colors

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = HyveTypography.caption)
        values.forEachIndexed { index, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                var text by remember(value) { mutableStateOf(value) }
                HyveTextInput(
                    value = text,
                    onValueChange = { newText ->
                        text = newText
                        onChanged(values.toMutableList().apply { set(index, newText) })
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(HyveSpacing.xs))
                Text(
                    text = "\u00D7",
                    color = colors.error,
                    modifier = Modifier.clickable {
                        onChanged(values.toMutableList().apply { removeAt(index) })
                    }
                )
            }
        }
        Text(
            text = "+ Add",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier.clickable { onChanged(values + "") }
        )
    }
}
