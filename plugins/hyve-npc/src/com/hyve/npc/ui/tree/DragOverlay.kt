package com.hyve.npc.ui.tree

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.model.Instruction
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.ui.components.CategoryIndicator
import org.jetbrains.jewel.ui.component.Text

sealed class DropTarget {
    data class Between(val parentPath: InstructionPath?, val index: Int) : DropTarget()
    data class Into(val targetPath: InstructionPath) : DropTarget()
}

/** Floating compact preview shown during drag. */
@Composable
fun DragPreview(
    instruction: Instruction,
    offset: Offset,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val category = InstructionSummary.category(instruction)
    val title = InstructionSummary.title(instruction)
    val outcome = InstructionSummary.outcomeState(instruction)

    Box(
        modifier = modifier.offset { IntOffset(offset.x.toInt(), offset.y.toInt()) }
    ) {
        Row(
            modifier = Modifier
                .width(200.dp)
                .shadow(4.dp, HyveShapes.card)
                .clip(HyveShapes.card)
                .border(1.dp, colors.npcSensor, HyveShapes.card)
                .background(colors.midnight)
                .padding(HyveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIndicator(category, Modifier.height(24.dp))
            Spacer(Modifier.width(HyveSpacing.xs))
            Text(
                text = title,
                style = HyveTypography.itemTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (outcome != null) {
                Text(
                    text = "\u2192 $outcome",
                    style = HyveTypography.caption.copy(color = colors.npcOutcome)
                )
            }
        }
    }
}

/** Thin blue bar between instruction slots indicating drop position. */
@Composable
fun DropIndicator(modifier: Modifier = Modifier) {
    val colors = HyveThemeColors.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(colors.npcSensor)
    )
}
