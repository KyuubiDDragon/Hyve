package com.hyve.npc.ui.fields

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.AttributeDescriptor
import com.hyve.npc.descriptor.AttributeValidator
import kotlinx.serialization.json.*
import org.jetbrains.jewel.ui.component.Checkbox
import org.jetbrains.jewel.ui.component.Text

/**
 * Renders an input widget based on an AttributeDescriptor's type and validator.
 * Handles string, int, number, boolean, enum, and fallback text editing.
 */
@Composable
fun DescriptorField(
    descriptor: AttributeDescriptor,
    value: JsonElement?,
    onValueChanged: (JsonElement) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Label
        Text(
            text = descriptor.name,
            style = HyveTypography.caption,
            modifier = Modifier.width(100.dp)
        )

        Spacer(Modifier.width(HyveSpacing.xs))

        // Value input
        when {
            descriptor.validator is AttributeValidator.EnumValues -> {
                EnumField(
                    values = (descriptor.validator as AttributeValidator.EnumValues).values,
                    selected = value?.jsonPrimitive?.contentOrNull,
                    onSelected = { onValueChanged(JsonPrimitive(it)) }
                )
            }
            descriptor.type.equals("boolean", ignoreCase = true) -> {
                BooleanField(
                    checked = value?.jsonPrimitive?.booleanOrNull ?: false,
                    onChanged = { onValueChanged(JsonPrimitive(it)) }
                )
            }
            descriptor.type.equals("int", ignoreCase = true) ||
            descriptor.type.equals("number", ignoreCase = true) ||
            descriptor.type.equals("double", ignoreCase = true) ||
            descriptor.type.equals("float", ignoreCase = true) -> {
                NumberField(
                    value = value?.jsonPrimitive?.contentOrNull ?: "",
                    onChanged = { text ->
                        text.toDoubleOrNull()?.let { onValueChanged(JsonPrimitive(it)) }
                    }
                )
            }
            else -> {
                StringField(
                    value = value?.jsonPrimitive?.contentOrNull ?: "",
                    onChanged = { onValueChanged(JsonPrimitive(it)) }
                )
            }
        }
    }
}

/** Styled text input using BasicTextField with Hyve theme. */
@Composable
fun HyveTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = HyveTypography.itemTitle,
        cursorBrush = SolidColor(colors.honey),
        modifier = modifier
            .clip(HyveShapes.input)
            .border(1.dp, colors.slate, HyveShapes.input)
            .background(colors.midnight, HyveShapes.input)
            .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.inputVPad)
    )
}

@Composable
private fun StringField(value: String, onChanged: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    HyveTextInput(
        value = text,
        onValueChange = { text = it; onChanged(it) },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun NumberField(value: String, onChanged: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    HyveTextInput(
        value = text,
        onValueChange = { newText ->
            if (newText.isEmpty() || newText == "-" || newText == "." || newText.toDoubleOrNull() != null) {
                text = newText
                onChanged(newText)
            }
        },
        modifier = Modifier.width(80.dp)
    )
}

@Composable
private fun BooleanField(checked: Boolean, onChanged: (Boolean) -> Unit) {
    Checkbox(
        checked = checked,
        onCheckedChange = { onChanged(it) }
    )
}

@Composable
private fun EnumField(values: List<String>, selected: String?, onSelected: (String) -> Unit) {
    val colors = HyveThemeColors.colors
    var showPopup by remember { mutableStateOf(false) }

    Box {
        Text(
            text = selected ?: "(none)",
            style = HyveTypography.itemTitle,
            modifier = Modifier
                .fillMaxWidth()
                .clip(HyveShapes.input)
                .border(1.dp, colors.slate, HyveShapes.input)
                .background(colors.midnight, HyveShapes.input)
                .clickable { showPopup = true }
                .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.inputVPad)
        )

        if (showPopup) {
            Popup(onDismissRequest = { showPopup = false }) {
                Column(
                    modifier = Modifier
                        .width(200.dp)
                        .shadow(4.dp, HyveShapes.dialog)
                        .clip(HyveShapes.dialog)
                        .border(1.dp, colors.slate, HyveShapes.dialog)
                        .background(colors.deepNight)
                ) {
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(values) { v ->
                            val isSelected = v == selected
                            Text(
                                text = v,
                                style = HyveTypography.itemTitle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSelected) colors.npcSensor.copy(alpha = 0.15f) else colors.deepNight)
                                    .clickable { onSelected(v); showPopup = false }
                                    .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
                            )
                        }
                    }
                }
            }
        }
    }
}
