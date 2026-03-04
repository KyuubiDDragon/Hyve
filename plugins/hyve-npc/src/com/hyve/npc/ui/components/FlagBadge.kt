package com.hyve.npc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.HyveExtendedColors
import com.hyve.common.compose.HyveShapes
import com.hyve.common.compose.HyveThemeColors
import org.jetbrains.jewel.ui.component.Text

/** Small rounded chip showing an instruction flag name. */
@Composable
fun FlagBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val (bgColor, textColor) = flagColors(label, colors)

    Text(
        text = label,
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        color = textColor,
        modifier = modifier
            .clip(HyveShapes.badge)
            .background(bgColor)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    )
}

private fun flagColors(label: String, colors: HyveExtendedColors): Pair<Color, Color> {
    return when (label) {
        "continue" -> colors.success.copy(alpha = 0.15f) to colors.success
        "tree-mode" -> colors.accent.copy(alpha = 0.15f) to colors.accent
        "blocking" -> colors.warning.copy(alpha = 0.15f) to colors.warning
        "atomic" -> colors.error.copy(alpha = 0.15f) to colors.error
        "invert" -> colors.info.copy(alpha = 0.15f) to colors.info
        "reset" -> colors.npcOutcome.copy(alpha = 0.15f) to colors.npcOutcome
        else -> colors.slate.copy(alpha = 0.3f) to colors.textSecondary
    }
}
