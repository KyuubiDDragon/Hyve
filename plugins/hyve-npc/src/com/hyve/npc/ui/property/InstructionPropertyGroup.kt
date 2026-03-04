package com.hyve.npc.ui.property

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.model.Instruction
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.ComputeField
import com.hyve.npc.ui.fields.HyveTextInput
import org.jetbrains.jewel.ui.component.Text

/** Core instruction properties: name, tag, enabled, weight. */
@Composable
fun InstructionPropertyGroup(
    instruction: Instruction,
    availableParameters: Set<String>,
    onChanged: (Instruction) -> Unit,
    modifier: Modifier = Modifier
) {
    CollapsibleGroup("Instruction", modifier = modifier) {
        // Name
        PropertyRow("Name") {
            var name by remember(instruction.name) { mutableStateOf(instruction.name ?: "") }
            HyveTextInput(
                value = name,
                onValueChange = { name = it; onChanged(instruction.copy(name = it.ifBlank { null })) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Tag
        PropertyRow("Tag") {
            var tag by remember(instruction.tag) { mutableStateOf(instruction.tag ?: "") }
            HyveTextInput(
                value = tag,
                onValueChange = { tag = it; onChanged(instruction.copy(tag = it.ifBlank { null })) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Enabled (ComputeValue<Boolean>)
        PropertyRow("Enabled") {
            ComputeField(
                value = instruction.enabled,
                onChanged = { onChanged(instruction.copy(enabled = it)) },
                availableParameters = availableParameters,
                literalToString = { it.toString() },
                stringToLiteral = { it.toBooleanStrictOrNull() }
            )
        }

        // Weight
        PropertyRow("Weight") {
            var weight by remember(instruction.weight) { mutableStateOf(instruction.weight?.toString() ?: "") }
            HyveTextInput(
                value = weight,
                onValueChange = { text ->
                    weight = text
                    onChanged(instruction.copy(weight = text.toDoubleOrNull()))
                },
                modifier = Modifier.width(80.dp)
            )
        }
    }
}

@Composable
fun PropertyRow(
    label: String,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = HyveTypography.caption, modifier = Modifier.width(100.dp))
        Spacer(Modifier.width(HyveSpacing.xs))
        content()
    }
}
