package com.hyve.npc.ui.fields

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.hyve.common.compose.*
import com.hyve.npc.compute.CompletionItem
import com.hyve.npc.compute.CompletionKind
import org.jetbrains.jewel.ui.component.Text

/**
 * Floating autocomplete suggestion list for compute expressions.
 * Shows functions, variables, and constants with kind icons.
 */
@Composable
fun AutocompletePopup(
    items: List<CompletionItem>,
    selectedIndex: Int,
    onSelect: (CompletionItem) -> Unit,
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) return

    val colors = HyveThemeColors.colors

    Popup(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(280.dp)
                .shadow(4.dp, HyveShapes.dialog)
                .clip(HyveShapes.dialog)
                .border(1.dp, colors.slate, HyveShapes.dialog)
                .background(colors.deepNight)
        ) {
            LazyColumn(
                modifier = Modifier.heightIn(max = 200.dp)
            ) {
                itemsIndexed(items) { index, item ->
                    val isSelected = index == selectedIndex
                    val bgColor = if (isSelected) colors.npcSensor.copy(alpha = 0.15f) else colors.deepNight

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bgColor)
                            .clickable { onSelect(item) }
                            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Kind icon
                        val kindLabel = when (item.kind) {
                            CompletionKind.FUNCTION -> "fn"
                            CompletionKind.VARIABLE -> "var"
                            CompletionKind.CONSTANT -> "const"
                        }
                        val kindColor = when (item.kind) {
                            CompletionKind.FUNCTION -> colors.npcSensor
                            CompletionKind.VARIABLE -> colors.npcAction
                            CompletionKind.CONSTANT -> colors.accent
                        }
                        Text(
                            text = kindLabel,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = kindColor,
                            modifier = Modifier.width(32.dp)
                        )

                        // Label
                        Text(
                            text = item.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            fontFamily = FontFamily.Monospace
                        )

                        Spacer(Modifier.weight(1f))

                        // Detail
                        if (item.detail != null) {
                            Text(
                                text = item.detail,
                                fontSize = 10.sp,
                                color = colors.textDisabled
                            )
                        }
                    }
                }
            }
        }
    }
}
