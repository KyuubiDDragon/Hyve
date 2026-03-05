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

/** Pure logic for IssuesPanel, testable without Compose. */
object IssuesPanelLogic {

    fun filterIssues(
        issues: List<ValidationIssue>,
        category: IssueCategory?,
        errorsOnly: Boolean,
        searchText: String
    ): List<ValidationIssue> {
        return issues.filter { issue ->
            (category == null || issue.category == category) &&
            (!errorsOnly || issue.severity == IssueSeverity.ERROR) &&
            (searchText.isBlank() || issue.message.contains(searchText, ignoreCase = true))
        }
    }

    fun formatLocation(issue: ValidationIssue): String {
        val path = issue.path
        if (path != null) {
            val rootName = when (path.root) {
                InstructionRoot.MAIN -> "Instructions"
                InstructionRoot.INTERACTION -> "Interaction"
                InstructionRoot.DEATH -> "Death"
            }
            val indexChain = path.indices.joinToString("\u2192") { "[$it]" } // →
            val prefix = if (issue.attributeName != null) "${issue.attributeName} @ " else ""
            return "$prefix$rootName$indexChain"
        }
        if (issue.stateName != null) return "State: ${issue.stateName}"
        return "Role"
    }
}

/**
 * Right sidebar panel showing validation issues with filtering,
 * severity indicators, and click-to-navigate.
 */
@Composable
fun IssuesPanel(
    editorState: NpcEditorState,
    onNavigateToInstruction: (InstructionPath) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val allIssues by editorState.validationIssues

    var categoryFilter by remember { mutableStateOf<IssueCategory?>(null) }
    var errorsOnly by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }

    val filteredIssues = remember(allIssues, categoryFilter, errorsOnly, searchText) {
        IssuesPanelLogic.filterIssues(allIssues, categoryFilter, errorsOnly, searchText)
    }

    Column(modifier = modifier.fillMaxSize().background(colors.deepNight).padding(HyveSpacing.sm)) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HyveSpacing.xs)
        ) {
            Text(
                text = "Issues (${allIssues.size})",
                style = HyveTypography.sectionHeader,
                color = colors.textPrimary
            )

            // Category filter chips
            for (cat in listOf(null) + IssueCategory.entries) {
                val label = cat?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "All"
                val isActive = categoryFilter == cat
                Text(
                    text = label,
                    style = HyveTypography.caption,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) colors.textPrimary else colors.textSecondary,
                    modifier = Modifier
                        .clickable { categoryFilter = cat }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        Spacer(Modifier.height(HyveSpacing.xs))

        if (allIssues.isEmpty()) {
            EmptyState("\u2713 No issues found", Modifier.fillMaxWidth().padding(top = HyveSpacing.md))
        } else {
            val scrollState = rememberScrollState()
            Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                for (issue in filteredIssues) {
                    IssueRowItem(
                        issue = issue,
                        onClick = {
                            val path = issue.path ?: issue.stateName?.let {
                                editorState.findStateInstructionPath(it)
                            }
                            if (path != null) onNavigateToInstruction(path)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun IssueRowItem(
    issue: ValidationIssue,
    onClick: () -> Unit
) {
    val colors = HyveThemeColors.colors
    val severityColor = when (issue.severity) {
        IssueSeverity.ERROR -> colors.error
        IssueSeverity.WARNING -> colors.warning
    }
    val severityIcon = when (issue.severity) {
        IssueSeverity.ERROR -> "\u2717" // ✗
        IssueSeverity.WARNING -> "\u26A0" // ⚠
    }
    val severityLabel = when (issue.severity) {
        IssueSeverity.ERROR -> "ERROR"
        IssueSeverity.WARNING -> "WARN"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp)
    ) {
        // Line 1: severity + message
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = severityIcon, color = severityColor, style = HyveTypography.caption)
            Text(text = severityLabel, color = severityColor, style = HyveTypography.caption, fontWeight = FontWeight.Bold)
            Text(text = issue.message, style = HyveTypography.caption, color = colors.textPrimary)
        }
        // Line 2: location
        Text(
            text = IssuesPanelLogic.formatLocation(issue),
            style = HyveTypography.caption,
            color = colors.textSecondary,
            modifier = Modifier.padding(start = 20.dp)
        )
    }
}
