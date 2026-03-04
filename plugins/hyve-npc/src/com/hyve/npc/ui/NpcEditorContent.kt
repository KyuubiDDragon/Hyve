package com.hyve.npc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.NpcEditorState
import com.hyve.npc.ui.components.BreadcrumbBar
import com.hyve.npc.ui.property.PropertyPanel
import com.hyve.npc.ui.tree.InstructionTreePanel
import com.hyve.npc.ui.tree.InstructionTreeState
import org.jetbrains.jewel.ui.component.Text

/**
 * Top-level editor content composable.
 * Horizontal split: breadcrumbs + instruction tree (left) | property panel (right).
 */
@Composable
fun NpcEditorContent(
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val isLoading by editorState.isLoading
    val error by editorState.error
    val role by editorState.role
    val selectedPath by editorState.selectedPath

    val treeState = remember { InstructionTreeState() }

    when {
        isLoading -> {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading NPC role...", style = HyveTypography.placeholder)
            }
        }
        error != null -> {
            Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Error: $error", color = colors.error)
            }
        }
        role != null -> {
            Column(modifier.fillMaxSize().background(colors.deepNight)) {
                // Breadcrumb bar
                BreadcrumbBar(
                    role = role!!,
                    selectedPath = selectedPath,
                    onNavigate = { path ->
                        editorState.selectInstruction(path)
                        if (path != null) treeState.expandTo(path)
                    }
                )

                // Main split
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left: instruction tree
                    InstructionTreePanel(
                        role = role!!,
                        editorState = editorState,
                        treeState = treeState,
                        modifier = Modifier.weight(0.65f)
                    )

                    // Divider
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(colors.slate)
                    )

                    // Right: property panel
                    PropertyPanel(
                        role = role!!,
                        editorState = editorState,
                        typeRegistry = typeRegistry,
                        modifier = Modifier.weight(0.35f)
                    )
                }
            }
        }
    }
}
