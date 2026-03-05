package com.hyve.npc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.common.settings.HytaleInstallPath
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.editor.NpcRolesPath
import com.hyve.npc.model.NpcRole
import com.hyve.npc.model.RoleType
import com.hyve.npc.state.NpcEditorState
import com.hyve.npc.ui.components.RightSidebarTabs
import com.hyve.npc.ui.editors.*
import com.hyve.npc.ui.sidebar.FileTreePanel
import com.hyve.npc.ui.sidebar.FileTreeState
import com.hyve.npc.ui.tree.InstructionTreeState
import org.jetbrains.jewel.ui.component.Text
import java.nio.file.Path

/**
 * Top-level editor content composable.
 * Three-panel layout: FileTree (left) | Center Editor (routed by RoleType) | Right Sidebar (Properties + Palette).
 */
@Composable
fun NpcEditorContent(
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier,
    onOpenFile: ((Path) -> Unit)? = null
) {
    val colors = HyveThemeColors.colors
    val isLoading by editorState.isLoading
    val error by editorState.error
    val role by editorState.role

    val treeState = remember { InstructionTreeState() }
    val fileTreeState = remember { FileTreeState() }

    LaunchedEffect(Unit) {
        val rolesDir = NpcRolesPath.resolveFrom(HytaleInstallPath.get())
        if (rolesDir != null) {
            fileTreeState.loadTree(rolesDir)
        }
    }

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
            Row(modifier.fillMaxSize().background(colors.deepNight)) {
                // Left: File tree sidebar
                FileTreePanel(
                    fileTreeState = fileTreeState,
                    onFileSelected = { path -> onOpenFile?.invoke(path) },
                    onRefresh = {
                        val rolesDir = NpcRolesPath.resolveFrom(HytaleInstallPath.get())
                        if (rolesDir != null) fileTreeState.loadTree(rolesDir)
                    },
                    modifier = Modifier.width(220.dp)
                )

                Box(Modifier.width(1.dp).fillMaxHeight().background(colors.slate))

                // Center: Editor routed by RoleType
                CenterEditor(
                    role = role!!,
                    editorState = editorState,
                    typeRegistry = typeRegistry,
                    treeState = treeState,
                    modifier = Modifier.weight(1f)
                )

                Box(Modifier.width(1.dp).fillMaxHeight().background(colors.slate))

                // Right: Properties + Palette + States + Issues tabs
                RightSidebarTabs(
                    role = role!!,
                    editorState = editorState,
                    typeRegistry = typeRegistry,
                    treeState = treeState,
                    modifier = Modifier.width(300.dp)
                )
            }
        }
    }
}

@Composable
private fun CenterEditor(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    treeState: InstructionTreeState,
    modifier: Modifier = Modifier
) {
    when (role.type) {
        RoleType.VARIANT -> VariantEditor(
            role = role,
            editorState = editorState,
            modifier = modifier
        )
        RoleType.ABSTRACT, RoleType.GENERIC -> TemplateEditor(
            role = role,
            editorState = editorState,
            typeRegistry = typeRegistry,
            treeState = treeState,
            modifier = modifier
        )
        RoleType.COMPONENT -> ComponentEditor(
            role = role,
            editorState = editorState,
            typeRegistry = typeRegistry,
            modifier = modifier
        )
    }
}
