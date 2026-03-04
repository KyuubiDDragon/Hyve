package com.hyve.npc.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveThemeColors
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot
import com.hyve.npc.state.NpcTreeOps
import com.hyve.npc.ui.tree.InstructionSummary
import org.jetbrains.jewel.ui.component.Text

data class BreadcrumbSegment(
    val label: String,
    val path: InstructionPath?
)

fun buildBreadcrumbSegments(role: NpcRole, selectedPath: InstructionPath?): List<BreadcrumbSegment> {
    if (selectedPath == null) return emptyList()

    val segments = mutableListOf<BreadcrumbSegment>()

    // Root label
    val rootLabel = when (selectedPath.root) {
        InstructionRoot.MAIN -> "Instructions"
        InstructionRoot.INTERACTION -> "Interaction"
        InstructionRoot.DEATH -> "Death"
    }
    segments.add(BreadcrumbSegment(rootLabel, null))

    // For INTERACTION/DEATH with empty indices, the root instruction itself is selected
    if (selectedPath.root != InstructionRoot.MAIN && selectedPath.indices.isEmpty()) {
        return segments
    }

    // Build ancestor paths
    for (i in selectedPath.indices.indices) {
        val ancestorIndices = selectedPath.indices.take(i + 1)
        val ancestorPath = InstructionPath(selectedPath.root, ancestorIndices)
        val inst = NpcTreeOps.get(role, ancestorPath)
        if (inst != null) {
            val title = InstructionSummary.title(inst)
            val index = ancestorIndices.last()
            segments.add(BreadcrumbSegment("[$index] $title", ancestorPath))
        }
    }

    return segments
}

/** Horizontal breadcrumb bar with clickable segments separated by "›". */
@Composable
fun BreadcrumbBar(
    role: NpcRole,
    selectedPath: InstructionPath?,
    onNavigate: (InstructionPath?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val segments = buildBreadcrumbSegments(role, selectedPath)

    if (segments.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for ((index, segment) in segments.withIndex()) {
            if (index > 0) {
                Text(
                    text = " \u203A ",
                    fontSize = 11.sp,
                    color = colors.textDisabled
                )
            }
            val isLast = index == segments.lastIndex
            Text(
                text = segment.label,
                style = HyveTypography.caption.copy(
                    color = if (isLast) colors.textPrimary else colors.textSecondary
                ),
                modifier = if (!isLast && segment.path != null) {
                    Modifier.clickable { onNavigate(segment.path) }
                } else {
                    Modifier
                }
            )
        }
    }
}
