package com.hyve.npc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.NpcEditorState
import com.hyve.npc.ui.palette.PalettePanel
import com.hyve.npc.ui.property.PropertyPanel
import org.jetbrains.jewel.ui.component.Text

private enum class RightTab(val label: String) {
    PROPERTIES("Properties"),
    PALETTE("Palette")
}

/**
 * Right sidebar with tabbed container for Properties and Palette panels.
 */
@Composable
fun RightSidebarTabs(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var activeTab by remember { mutableStateOf(RightTab.PROPERTIES) }

    Column(modifier = modifier.fillMaxHeight().background(colors.deepNight)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (tab in RightTab.entries) {
                val isActive = tab == activeTab
                Text(
                    text = tab.label,
                    style = HyveTypography.caption,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) colors.textPrimary else colors.textSecondary,
                    modifier = Modifier
                        .clickable { activeTab = tab }
                        .background(if (isActive) colors.midnight else colors.deepNight)
                        .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.xs)
                )
            }
        }

        when (activeTab) {
            RightTab.PROPERTIES -> {
                PropertyPanel(
                    role = role,
                    editorState = editorState,
                    typeRegistry = typeRegistry,
                    modifier = Modifier.fillMaxSize()
                )
            }
            RightTab.PALETTE -> {
                PalettePanel(
                    typeRegistry = typeRegistry,
                    editorState = editorState,
                    role = role,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
