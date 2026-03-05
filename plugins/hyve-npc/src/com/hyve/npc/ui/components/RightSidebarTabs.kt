package com.hyve.npc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import com.hyve.npc.ui.palette.PalettePanel
import com.hyve.npc.ui.panels.IssuesPanel
import com.hyve.npc.ui.panels.StatesPanel
import com.hyve.npc.ui.property.PropertyPanel
import com.hyve.npc.ui.tree.InstructionTreeState
import org.jetbrains.jewel.ui.component.Text

enum class RightTab(val label: String) {
    PROPERTIES("Props"),
    PALETTE("Palette"),
    STATES("States"),
    ISSUES("Issues")
}

/** Pure logic for tab badge indicators, testable without Compose. */
object RightSidebarTabsLogic {

    fun issueBadgeSeverity(issues: List<ValidationIssue>): IssueSeverity? {
        if (issues.isEmpty()) return null
        return if (issues.any { it.severity == IssueSeverity.ERROR }) IssueSeverity.ERROR
        else IssueSeverity.WARNING
    }
}

/**
 * Right sidebar with tabbed container for Properties, Palette, States, and Issues panels.
 */
@Composable
fun RightSidebarTabs(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    treeState: InstructionTreeState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var activeTab by remember { mutableStateOf(RightTab.PROPERTIES) }
    val issues by editorState.validationIssues
    val badgeSeverity = remember(issues) { RightSidebarTabsLogic.issueBadgeSeverity(issues) }

    val onNavigate: (InstructionPath) -> Unit = { path ->
        editorState.selectInstruction(path)
        treeState.expandTo(path)
    }

    Column(modifier = modifier.fillMaxHeight().background(colors.deepNight)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (tab in RightTab.entries) {
                val isActive = tab == activeTab
                Row(
                    modifier = Modifier
                        .clickable { activeTab = tab }
                        .background(if (isActive) colors.midnight else colors.deepNight)
                        .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = tab.label,
                        style = HyveTypography.caption,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        color = if (isActive) colors.textPrimary else colors.textSecondary
                    )
                    // Badge dot on Issues tab
                    if (tab == RightTab.ISSUES && badgeSeverity != null) {
                        val dotColor = when (badgeSeverity) {
                            IssueSeverity.ERROR -> colors.error
                            IssueSeverity.WARNING -> colors.warning
                        }
                        Box(modifier = Modifier.size(6.dp).background(dotColor, shape = CircleShape))
                    }
                }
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
            RightTab.STATES -> {
                StatesPanel(
                    editorState = editorState,
                    onNavigateToInstruction = onNavigate,
                    modifier = Modifier.fillMaxSize()
                )
            }
            RightTab.ISSUES -> {
                IssuesPanel(
                    editorState = editorState,
                    onNavigateToInstruction = onNavigate,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
