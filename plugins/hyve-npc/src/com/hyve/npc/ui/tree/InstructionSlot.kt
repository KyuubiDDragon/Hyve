package com.hyve.npc.ui.tree

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.*
import com.hyve.npc.ui.components.CategoryIndicator
import com.hyve.npc.ui.components.FlagBadge
import org.jetbrains.jewel.ui.component.Text

/**
 * A single row in the instruction tree LazyColumn.
 * Shows category indicator, index, expand toggle, content summary, and outcome.
 */
@Composable
fun InstructionSlot(
    node: FlatNode,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onToggleExpand: () -> Unit,
    onDragStart: (Offset) -> Unit = {},
    onDrag: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val category = InstructionSummary.category(node.instruction)
    val title = InstructionSummary.title(node.instruction)
    val actionsSummary = InstructionSummary.actionsSummary(node.instruction)
    val outcome = InstructionSummary.outcomeState(node.instruction)
    val flags = InstructionSummary.flagLabels(node.instruction)

    val bgColor = when {
        isSelected -> colors.npcSensor.copy(alpha = 0.08f)
        isHovered -> colors.slateLight.copy(alpha = 0.3f)
        else -> colors.midnight
    }
    val borderColor = when {
        isSelected -> colors.npcSensor.copy(alpha = 0.5f)
        isHovered -> colors.slate
        else -> colors.slate.copy(alpha = 0.5f)
    }

    val indexLabel = if (node.path.lastIndex >= 0) "${node.path.lastIndex}" else ""

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = (node.depth * 24).dp)
            .border(1.dp, borderColor, HyveShapes.card)
            .background(bgColor, HyveShapes.card)
            .hoverable(interactionSource)
            .clickable { onSelect() }
            .pointerInput(node.path) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset -> onDragStart(offset) },
                    onDrag = { change, _ -> onDrag(change.position) },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                )
            }
            .padding(vertical = HyveSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Category indicator
        CategoryIndicator(category)

        // Index
        Text(
            text = indexLabel,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textDisabled,
            modifier = Modifier.width(28.dp).padding(start = HyveSpacing.xs)
        )

        // Expand toggle
        if (node.hasChildren) {
            Text(
                text = if (node.isExpanded) "\u25BE" else "\u25B8",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textSecondary,
                modifier = Modifier
                    .clickable { onToggleExpand() }
                    .padding(horizontal = 2.dp)
            )
        } else {
            Spacer(Modifier.width(14.dp))
        }

        Spacer(Modifier.width(HyveSpacing.xs))

        // Content area
        Column(modifier = Modifier.weight(1f)) {
            // Line 1: title
            Text(
                text = title,
                style = HyveTypography.itemTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Line 2: actions summary
            if (actionsSummary != null) {
                Text(
                    text = "Actions: $actionsSummary",
                    style = HyveTypography.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Flag badges
            if (flags.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    for (flag in flags) {
                        FlagBadge(flag)
                    }
                }
            }
        }

        // Outcome state
        if (outcome != null) {
            Text(
                text = "\u2192 $outcome",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.npcOutcome,
                modifier = Modifier.padding(horizontal = HyveSpacing.sm)
            )
        }
    }
}
