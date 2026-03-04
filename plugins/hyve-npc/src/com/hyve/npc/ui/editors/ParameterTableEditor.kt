package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.model.Parameter
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.jewel.ui.component.Text

/**
 * Editable parameter table shared across all file-type editors.
 * Shows name, value, description per parameter with add/remove/rename support.
 */
@Composable
fun ParameterTableEditor(
    parameters: Map<String, Parameter>,
    onAddParameter: (String, Parameter) -> Unit,
    onRemoveParameter: (String, Parameter) -> Unit,
    onUpdateParameter: (String, Parameter, Parameter) -> Unit,
    onRenameParameter: (String, String, Parameter) -> Unit,
    modifier: Modifier = Modifier
) {
    CollapsibleGroup("Parameters", modifier = modifier) {
        for ((name, param) in parameters) {
            ParameterRow(
                name = name,
                parameter = param,
                onUpdate = { newParam -> onUpdateParameter(name, param, newParam) },
                onRemove = { onRemoveParameter(name, param) },
                onRename = { newName -> onRenameParameter(name, newName, param) }
            )
        }
        AddParameterButton { name -> onAddParameter(name, Parameter()) }
    }
}

@Composable
private fun ParameterRow(
    name: String,
    parameter: Parameter,
    onUpdate: (Parameter) -> Unit,
    onRemove: () -> Unit,
    onRename: (String) -> Unit
) {
    val colors = HyveThemeColors.colors

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            var editName by remember(name) { mutableStateOf(name) }
            HyveTextInput(
                value = editName,
                onValueChange = { editName = it },
                modifier = Modifier.width(140.dp)
            )
            LaunchedEffect(editName) {
                if (editName != name && editName.isNotBlank()) {
                    onRename(editName)
                }
            }

            Spacer(Modifier.width(HyveSpacing.xs))

            var valueText by remember(parameter.value) {
                mutableStateOf(parameter.value?.toString()?.removeSurrounding("\"") ?: "")
            }
            HyveTextInput(
                value = valueText,
                onValueChange = { newValue ->
                    valueText = newValue
                    onUpdate(parameter.copy(value = JsonPrimitive(newValue)))
                },
                modifier = Modifier.weight(1f)
            )

            Spacer(Modifier.width(HyveSpacing.xs))

            Text(
                text = "\u00D7",
                color = colors.error,
                modifier = Modifier.clickable { onRemove() }
            )
        }

        if (parameter.description != null) {
            var desc by remember(parameter.description) { mutableStateOf(parameter.description ?: "") }
            HyveTextInput(
                value = desc,
                onValueChange = { newDesc ->
                    desc = newDesc
                    onUpdate(parameter.copy(description = newDesc.ifBlank { null }))
                },
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp)
            )
        }
    }
}

@Composable
private fun AddParameterButton(onAdd: (String) -> Unit) {
    var showInput by remember { mutableStateOf(false) }
    val colors = HyveThemeColors.colors

    if (showInput) {
        var name by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            HyveTextInput(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(HyveSpacing.xs))
            Text(
                text = "\u2713",
                color = colors.success,
                modifier = Modifier.clickable {
                    if (name.isNotBlank()) {
                        onAdd(name)
                        name = ""
                        showInput = false
                    }
                }
            )
            Spacer(Modifier.width(HyveSpacing.xs))
            Text(
                text = "\u00D7",
                color = colors.error,
                modifier = Modifier.clickable { showInput = false }
            )
        }
    } else {
        Text(
            text = "+ Add Parameter",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier.clickable { showInput = true }
        )
    }
}
