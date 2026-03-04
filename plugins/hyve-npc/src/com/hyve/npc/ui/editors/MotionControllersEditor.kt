package com.hyve.npc.ui.editors

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.MotionController
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import com.hyve.npc.ui.property.GenericProperties
import org.jetbrains.jewel.ui.component.Text

/**
 * Editor for the MotionControllerList on Abstract/Generic roles.
 */
@Composable
fun MotionControllersEditor(
    controllers: List<MotionController>,
    typeRegistry: TypeRegistry,
    editorState: NpcEditorState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HyveSpacing.sm)
    ) {
        if (controllers.isEmpty()) {
            EmptyState("No motion controllers defined")
        }

        controllers.forEachIndexed { index, mc ->
            CollapsibleGroup("${mc.type} Controller") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Type", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
                    Spacer(Modifier.width(HyveSpacing.xs))
                    var typeText by remember(mc.type) { mutableStateOf(mc.type) }
                    HyveTextInput(
                        value = typeText,
                        onValueChange = { newType ->
                            typeText = newType
                            editorState.executeCommand(
                                UpdateMotionControllerCommand(index, mc, mc.copy(type = newType))
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                GenericProperties(mc.type, mc.properties, typeRegistry) { newProps ->
                    editorState.executeCommand(
                        UpdateMotionControllerCommand(index, mc, mc.copy(properties = newProps))
                    )
                }

                Text(
                    text = "Remove Controller",
                    color = colors.error,
                    style = HyveTypography.caption,
                    modifier = Modifier.clickable {
                        editorState.executeCommand(RemoveMotionControllerCommand(index, mc))
                    }
                )
            }
        }

        Text(
            text = "+ Add Motion Controller",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier
                .padding(top = HyveSpacing.sm)
                .clickable {
                    editorState.executeCommand(AddMotionControllerCommand(MotionController(type = "Walk")))
                }
        )
    }
}
