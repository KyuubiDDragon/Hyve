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
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.jewel.ui.component.Text

/**
 * Center panel editor for Variant NPC files.
 * Shows reference picker, modify overrides, and parameters.
 */
@Composable
fun VariantEditor(
    role: NpcRole,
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
        CollapsibleGroup("Reference") {
            var ref by remember(role.reference) { mutableStateOf(role.reference ?: "") }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Template", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
                Spacer(Modifier.width(HyveSpacing.xs))
                HyveTextInput(
                    value = ref,
                    onValueChange = { newRef ->
                        ref = newRef
                        editorState.executeCommand(SetRoleFieldCommand(
                            "reference", role.reference, newRef.ifBlank { null }
                        ) { r, v -> r.copy(reference = v) })
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        CollapsibleGroup("Modify Overrides") {
            for ((key, value) in role.modify) {
                ModifyOverrideRow(
                    key = key,
                    value = value,
                    onKeyChanged = { newKey ->
                        val newModify = role.modify.toMutableMap()
                        newModify.remove(key)
                        newModify[newKey] = value
                        editorState.executeCommand(SetRoleFieldCommand(
                            "modify", role.modify, newModify.toMap()
                        ) { r, v -> r.copy(modify = v) })
                    },
                    onValueChanged = { newValue ->
                        val newModify = role.modify + (key to newValue)
                        editorState.executeCommand(SetRoleFieldCommand(
                            "modify", role.modify, newModify
                        ) { r, v -> r.copy(modify = v) })
                    },
                    onRemove = {
                        val newModify = role.modify - key
                        editorState.executeCommand(SetRoleFieldCommand(
                            "modify", role.modify, newModify
                        ) { r, v -> r.copy(modify = v) })
                    }
                )
            }

            Text(
                text = "+ Add Override",
                style = HyveTypography.caption,
                color = colors.accent,
                modifier = Modifier.clickable {
                    val newModify = role.modify + ("NewProperty" to JsonPrimitive(""))
                    editorState.executeCommand(SetRoleFieldCommand(
                        "modify", role.modify, newModify
                    ) { r, v -> r.copy(modify = v) })
                }
            )
        }

        ParameterTableEditor(
            parameters = role.parameters,
            onAddParameter = { name, param -> editorState.executeCommand(AddParameterCommand(name, param)) },
            onRemoveParameter = { name, param -> editorState.executeCommand(RemoveParameterCommand(name, param)) },
            onUpdateParameter = { name, old, new -> editorState.executeCommand(UpdateParameterCommand(name, old, new)) },
            onRenameParameter = { oldName, newName, param -> editorState.executeCommand(RenameParameterCommand(oldName, newName, param)) }
        )
    }
}

@Composable
private fun ModifyOverrideRow(
    key: String,
    value: JsonElement,
    onKeyChanged: (String) -> Unit,
    onValueChanged: (JsonElement) -> Unit,
    onRemove: () -> Unit
) {
    val colors = HyveThemeColors.colors

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        var keyText by remember(key) { mutableStateOf(key) }
        HyveTextInput(
            value = keyText,
            onValueChange = { newKey ->
                keyText = newKey
                if (newKey.isNotBlank() && newKey != key) onKeyChanged(newKey)
            },
            modifier = Modifier.width(140.dp)
        )

        Spacer(Modifier.width(HyveSpacing.xs))

        var valueText by remember(value) { mutableStateOf(value.toString().removeSurrounding("\"")) }
        HyveTextInput(
            value = valueText,
            onValueChange = { newVal ->
                valueText = newVal
                onValueChanged(JsonPrimitive(newVal))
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
}
