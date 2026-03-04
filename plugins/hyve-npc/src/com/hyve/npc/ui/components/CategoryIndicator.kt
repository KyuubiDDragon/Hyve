package com.hyve.npc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveShapes
import com.hyve.common.compose.HyveThemeColors
import com.hyve.npc.ui.tree.InstructionCategory

/** 3dp vertical color bar indicating the instruction's dominant category. */
@Composable
fun CategoryIndicator(
    category: InstructionCategory,
    modifier: Modifier = Modifier
) {
    val color = categoryColor(category)
    Box(
        modifier
            .width(3.dp)
            .fillMaxHeight()
            .clip(HyveShapes.accentBar)
            .background(color)
    )
}

@Composable
fun categoryColor(category: InstructionCategory): Color {
    val colors = HyveThemeColors.colors
    return when (category) {
        InstructionCategory.SENSOR -> colors.npcSensor
        InstructionCategory.ACTION -> colors.npcAction
        InstructionCategory.BODY_MOTION -> colors.npcBodyMotion
        InstructionCategory.HEAD_MOTION -> colors.npcHeadMotion
        InstructionCategory.REFERENCE -> colors.npcReference
        InstructionCategory.DEFAULT -> colors.slate
    }
}
