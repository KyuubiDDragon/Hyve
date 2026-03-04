package com.hyve.npc.ui.fields

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.*
import com.hyve.npc.compute.ComputeAutocomplete
import com.hyve.npc.compute.ComputeValidator
import com.hyve.npc.compute.CompletionItem
import com.hyve.npc.model.ComputeValue
import org.jetbrains.jewel.ui.component.Text

/**
 * Input field for ComputeValue<T> properties.
 *
 * Supports:
 * - Literal mode: typed input (string, number, boolean)
 * - Compute mode: monospace expression input with validation and autocomplete
 * - Toggle button to switch modes
 */
@Composable
fun <T> ComputeField(
    value: ComputeValue<T>,
    onChanged: (ComputeValue<T>) -> Unit,
    availableParameters: Set<String>,
    modifier: Modifier = Modifier,
    literalToString: (T) -> String = { it.toString() },
    stringToLiteral: ((String) -> T?)? = null
) {
    val colors = HyveThemeColors.colors
    val isCompute = value is ComputeValue.Compute

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isCompute) {
            ComputeExpressionInput(
                expression = (value as ComputeValue.Compute).expression,
                onChanged = { @Suppress("UNCHECKED_CAST") onChanged(ComputeValue.Compute<T>(it) as ComputeValue<T>) },
                availableParameters = availableParameters,
                modifier = Modifier.weight(1f)
            )
        } else {
            val literal = value as ComputeValue.Literal
            LiteralInput(
                value = literalToString(literal.value),
                onChanged = { text ->
                    if (stringToLiteral != null) {
                        stringToLiteral(text)?.let {
                            @Suppress("UNCHECKED_CAST")
                            onChanged(ComputeValue.Literal(it) as ComputeValue<T>)
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.width(HyveSpacing.xs))

        // Compute toggle
        Text(
            text = "\u26A1",
            fontSize = 12.sp,
            color = if (isCompute) colors.accent else colors.textDisabled,
            modifier = Modifier
                .clip(HyveShapes.small)
                .clickable {
                    if (isCompute) {
                        @Suppress("UNCHECKED_CAST")
                        stringToLiteral?.invoke("")?.let { onChanged(ComputeValue.Literal(it) as ComputeValue<T>) }
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        onChanged(ComputeValue.Compute<T>("") as ComputeValue<T>)
                    }
                }
                .padding(HyveSpacing.xs)
        )
    }
}

@Composable
private fun ComputeExpressionInput(
    expression: String,
    onChanged: (String) -> Unit,
    availableParameters: Set<String>,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var text by remember(expression) { mutableStateOf(expression) }
    var showAutocomplete by remember { mutableStateOf(false) }
    var autocompleteItems by remember { mutableStateOf<List<CompletionItem>>(emptyList()) }
    var selectedAutocompleteIndex by remember { mutableStateOf(0) }
    var isFocused by remember { mutableStateOf(false) }

    // Validation
    val validationResult = remember(text, availableParameters) {
        if (text.isBlank()) null
        else ComputeValidator.validate(text, availableParameters)
    }
    val isValid = validationResult?.valid ?: true
    val borderColor = when {
        !isValid -> colors.error
        isFocused -> colors.npcSensor
        else -> colors.slate
    }

    Column(modifier = modifier) {
        Box {
            BasicTextField(
                value = text,
                onValueChange = { newText ->
                    text = newText
                    onChanged(newText)
                    // Update autocomplete
                    val items = ComputeAutocomplete.complete(newText, newText.length, availableParameters)
                    autocompleteItems = items
                    showAutocomplete = items.isNotEmpty() && isFocused
                    selectedAutocompleteIndex = 0
                },
                textStyle = HyveTypography.itemTitle,
                cursorBrush = SolidColor(colors.honey),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(HyveShapes.input)
                    .border(1.dp, borderColor, HyveShapes.input)
                    .background(colors.midnight, HyveShapes.input)
                    .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.inputVPad)
                    .onFocusChanged { focusState ->
                        isFocused = focusState.isFocused
                        if (!focusState.isFocused) showAutocomplete = false
                    }
                    .onKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                        when {
                            // Ctrl+Space trigger
                            event.key == Key.Spacebar && event.isCtrlPressed -> {
                                val items = ComputeAutocomplete.complete(text, text.length, availableParameters)
                                autocompleteItems = items
                                showAutocomplete = items.isNotEmpty()
                                selectedAutocompleteIndex = 0
                                true
                            }
                            showAutocomplete && event.key == Key.DirectionDown -> {
                                selectedAutocompleteIndex = (selectedAutocompleteIndex + 1).coerceAtMost(autocompleteItems.lastIndex)
                                true
                            }
                            showAutocomplete && event.key == Key.DirectionUp -> {
                                selectedAutocompleteIndex = (selectedAutocompleteIndex - 1).coerceAtLeast(0)
                                true
                            }
                            showAutocomplete && (event.key == Key.Enter || event.key == Key.Tab) -> {
                                acceptCompletion(autocompleteItems, selectedAutocompleteIndex, text) { newText ->
                                    text = newText
                                    onChanged(newText)
                                }
                                showAutocomplete = false
                                true
                            }
                            showAutocomplete && event.key == Key.Escape -> {
                                showAutocomplete = false
                                true
                            }
                            else -> false
                        }
                    }
            )

            if (showAutocomplete) {
                AutocompletePopup(
                    items = autocompleteItems,
                    selectedIndex = selectedAutocompleteIndex,
                    onSelect = { item ->
                        acceptCompletionItem(item, text) { newText ->
                            text = newText
                            onChanged(newText)
                        }
                        showAutocomplete = false
                    },
                    onDismiss = { showAutocomplete = false }
                )
            }
        }

        // Error tooltip
        if (!isValid && validationResult != null) {
            Text(
                text = validationResult.errors.firstOrNull() ?: "Invalid expression",
                fontSize = 10.sp,
                color = colors.error,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun LiteralInput(
    value: String,
    onChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by remember(value) { mutableStateOf(value) }
    HyveTextInput(
        value = text,
        onValueChange = { text = it; onChanged(it) },
        modifier = modifier.fillMaxWidth()
    )
}

private fun acceptCompletion(
    items: List<CompletionItem>,
    index: Int,
    currentText: String,
    onResult: (String) -> Unit
) {
    val item = items.getOrNull(index) ?: return
    acceptCompletionItem(item, currentText, onResult)
}

private fun acceptCompletionItem(
    item: CompletionItem,
    currentText: String,
    onResult: (String) -> Unit
) {
    val prefix = ComputeAutocomplete.extractPrefix(currentText, currentText.length)
    val insertText = item.insertText ?: item.label
    val newText = currentText.dropLast(prefix.length) + insertText
    onResult(newText)
}
