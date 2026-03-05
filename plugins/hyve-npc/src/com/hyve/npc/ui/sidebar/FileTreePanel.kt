package com.hyve.npc.ui.sidebar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.editor.FileTreeNode
import com.hyve.npc.ui.fields.HyveTextInput
import org.jetbrains.jewel.ui.component.Text
import java.nio.file.Path

/**
 * Left sidebar file tree for browsing NPC role files.
 */
@Composable
fun FileTreePanel(
    fileTreeState: FileTreeState,
    onFileSelected: (Path) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val tree = fileTreeState.filteredTree
    val selectedFile = fileTreeState.selectedFilePath.value

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(colors.deepNight)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
        ) {
            Text(
                text = "NPC Roles",
                style = HyveTypography.sectionHeader,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "\u21BB",
                color = colors.textSecondary,
                modifier = Modifier.clickable { onRefresh() }
            )
        }

        var filter by remember { mutableStateOf("") }
        HyveTextInput(
            value = filter,
            onValueChange = { newFilter ->
                filter = newFilter
                fileTreeState.setFilter(newFilter)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
        )

        if (tree == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("No NPC roles directory configured", style = HyveTypography.placeholder)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = HyveSpacing.xs)
            ) {
                renderTreeNodes(tree.children, 0, fileTreeState, selectedFile, onFileSelected)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderTreeNodes(
    nodes: List<FileTreeNode>,
    depth: Int,
    state: FileTreeState,
    selectedFile: Path?,
    onFileSelected: (Path) -> Unit
) {
    for (node in nodes) {
        when (node) {
            is FileTreeNode.Directory -> {
                val isExpanded = state.isExpanded(node.path)
                item(key = "dir-${node.path}") {
                    DirectoryRow(
                        name = node.name,
                        depth = depth,
                        isExpanded = isExpanded,
                        onClick = { state.toggleExpanded(node.path) }
                    )
                }
                if (isExpanded) {
                    renderTreeNodes(node.children, depth + 1, state, selectedFile, onFileSelected)
                }
            }
            is FileTreeNode.NpcFile -> {
                item(key = "file-${node.path}") {
                    FileRow(
                        name = node.name,
                        roleType = node.roleType,
                        depth = depth,
                        isSelected = node.path == selectedFile,
                        onClick = {
                            state.selectFile(node.path)
                            onFileSelected(node.path)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectoryRow(name: String, depth: Int, isExpanded: Boolean, onClick: () -> Unit) {
    val colors = HyveThemeColors.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(start = (depth * 16 + 8).dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Text(
            text = if (isExpanded) "\u25BE" else "\u25B8",
            color = colors.textSecondary,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.width(4.dp))
        Text(text = name, style = HyveTypography.itemTitle, color = colors.textSecondary)
    }
}

@Composable
private fun FileRow(name: String, roleType: String?, depth: Int, isSelected: Boolean, onClick: () -> Unit) {
    val colors = HyveThemeColors.colors
    val bgColor = if (isSelected) colors.accent.copy(alpha = 0.15f) else colors.deepNight

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .clickable { onClick() }
            .padding(start = (depth * 16 + 20).dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Text(
            text = name,
            style = HyveTypography.itemTitle,
            modifier = Modifier.weight(1f)
        )
        if (roleType != null) {
            val badge = roleType.first().toString()
            val badgeColor = when (roleType) {
                "Variant" -> colors.npcReference
                "Abstract" -> colors.npcSensor
                "Component" -> colors.npcAction
                "Generic" -> colors.npcBodyMotion
                else -> colors.textSecondary
            }
            Text(
                text = badge,
                style = HyveTypography.badge,
                color = badgeColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
