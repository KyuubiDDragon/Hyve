package com.hyve.npc.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveThemeColors
import com.hyve.common.compose.HyveTypography
import org.jetbrains.jewel.ui.component.Text

/**
 * Collapsible section for the property panel.
 * Header with expand/collapse toggle, content hidden when collapsed.
 */
@Composable
fun CollapsibleGroup(
    title: String,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val colors = HyveThemeColors.colors

    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (expanded) "\u25BE" else "\u25B8",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textSecondary
            )
            Spacer(Modifier.width(HyveSpacing.xs))
            Text(
                text = title,
                style = HyveTypography.sectionHeader
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = HyveSpacing.lg, end = HyveSpacing.sm, bottom = HyveSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(HyveSpacing.xs),
                content = content
            )
        }
    }
}
