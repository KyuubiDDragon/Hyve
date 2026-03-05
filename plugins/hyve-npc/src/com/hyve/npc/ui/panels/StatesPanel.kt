package com.hyve.npc.ui.panels

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.state.*
import org.jetbrains.jewel.ui.component.Text

/** Presentational data for a state row in the StatesPanel. */
data class StateRow(
    val state: DiscoveredState,
    val isSubState: Boolean
)

/** Pure logic for StatesPanel, testable without Compose. */
object StatesPanelLogic {

    /** Group and sort states: start state first, then alphabetical. Sub-states indented under parent. */
    fun groupStates(states: List<DiscoveredState>): List<StateRow> {
        val topLevel = states.filter { !it.name.contains('.') }
        val subStates = states.filter { it.name.contains('.') }

        val sorted = topLevel.sortedWith(
            compareByDescending<DiscoveredState> { it.isStartState }
                .thenBy { it.name }
        )

        val result = mutableListOf<StateRow>()
        for (parent in sorted) {
            result.add(StateRow(parent, isSubState = false))
            val children = subStates
                .filter { it.name.startsWith("${parent.name}.") }
                .sortedBy { it.name }
            for (child in children) {
                result.add(StateRow(child, isSubState = true))
            }
        }

        // Add any sub-states whose parent isn't in topLevel
        val placed = result.map { it.state.name }.toSet()
        for (orphan in subStates.filter { it.name !in placed }) {
            result.add(StateRow(orphan, isSubState = true))
        }

        return result
    }

    /** Get the worst severity for a state from the issue list, or null if clean. */
    fun validationStatusForState(stateName: String, issues: List<ValidationIssue>): IssueSeverity? {
        val stateIssues = issues.filter { it.stateName == stateName }
        if (stateIssues.isEmpty()) return null
        return if (stateIssues.any { it.severity == IssueSeverity.ERROR }) IssueSeverity.ERROR
        else IssueSeverity.WARNING
    }
}

/**
 * Right sidebar panel showing discovered states with validation badges
 * and click-to-navigate.
 */
@Composable
fun StatesPanel(
    editorState: NpcEditorState,
    onNavigateToInstruction: (InstructionPath) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val states by editorState.discoveredStates
    val issues by editorState.validationIssues

    Column(modifier = modifier.fillMaxSize().background(colors.deepNight).padding(HyveSpacing.sm)) {
        // Header
        Text(
            text = "States (${states.size})",
            style = HyveTypography.sectionHeader,
            color = colors.textPrimary
        )

        Spacer(Modifier.height(HyveSpacing.xs))

        if (states.isEmpty()) {
            EmptyState("No states discovered", Modifier.fillMaxWidth().padding(top = HyveSpacing.md))
        } else {
            val grouped = remember(states) { StatesPanelLogic.groupStates(states) }
            val scrollState = rememberScrollState()

            Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                for (row in grouped) {
                    StateRowItem(
                        row = row,
                        validationStatus = StatesPanelLogic.validationStatusForState(row.state.name, issues),
                        onClick = {
                            val path = editorState.findStateInstructionPath(row.state.name)
                            if (path != null) onNavigateToInstruction(path)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StateRowItem(
    row: StateRow,
    validationStatus: IssueSeverity?,
    onClick: () -> Unit
) {
    val colors = HyveThemeColors.colors
    val indent = if (row.isSubState) 16.dp else 0.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = indent, top = 2.dp, bottom = 2.dp, end = HyveSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Start/busy badge
        if (row.state.isStartState) {
            Text(text = "\u2605", color = colors.warning, style = HyveTypography.caption) // ★
        } else if (row.state.isBusyState) {
            Text(text = "\u26A1", color = colors.info, style = HyveTypography.caption) // ⚡
        }

        // State name
        Text(
            text = row.state.name,
            style = HyveTypography.caption,
            fontWeight = if (row.isSubState) FontWeight.Normal else FontWeight.Bold,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )

        // Getter/Setter chips
        Text(
            text = "G",
            style = HyveTypography.caption,
            color = if (row.state.hasGetter) colors.success else colors.textDisabled
        )
        Text(
            text = "S",
            style = HyveTypography.caption,
            color = if (row.state.hasSetter) colors.success else colors.textDisabled
        )

        // Validation status icon
        when (validationStatus) {
            IssueSeverity.ERROR -> Text(text = "\u2717", color = colors.error, style = HyveTypography.caption) // ✗
            IssueSeverity.WARNING -> Text(text = "\u26A0", color = colors.warning, style = HyveTypography.caption) // ⚠
            null -> Text(text = "\u2713", color = colors.success, style = HyveTypography.caption) // ✓
        }
    }
}
