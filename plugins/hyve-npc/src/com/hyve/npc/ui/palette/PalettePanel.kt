package com.hyve.npc.ui.palette

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.DescriptorCategory
import com.hyve.npc.descriptor.TypeDescriptor
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.state.*
import com.hyve.npc.ui.fields.HyveTextInput
import org.jetbrains.jewel.ui.component.Text

private val PALETTE_CATEGORIES = listOf(
    DescriptorCategory.SENSOR,
    DescriptorCategory.ACTION,
    DescriptorCategory.BODY_MOTION,
    DescriptorCategory.HEAD_MOTION
)

/**
 * Searchable type catalog from TypeRegistry.
 * Click to insert into the currently selected instruction.
 */
@Composable
fun PalettePanel(
    typeRegistry: TypeRegistry,
    editorState: NpcEditorState,
    role: NpcRole?,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var filter by remember { mutableStateOf("") }
    val selectedPath by editorState.selectedPath

    Column(modifier = modifier.fillMaxHeight()) {
        Text(
            text = "Palette",
            style = HyveTypography.sectionHeader,
            modifier = Modifier.padding(HyveSpacing.sm)
        )

        HyveTextInput(
            value = filter,
            onValueChange = { filter = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = HyveSpacing.xs)
        ) {
            for (category in PALETTE_CATEGORIES) {
                val types = typeRegistry.getActiveByCategory(category)
                    .filter { filter.isBlank() || it.name.contains(filter, ignoreCase = true) }

                if (types.isEmpty()) continue

                item(key = "cat-$category") {
                    PaletteCategoryHeader(category = category, count = types.size)
                }

                items(types, key = { "type-${it.name}" }) { descriptor ->
                    PaletteItem(
                        descriptor = descriptor,
                        canInsert = selectedPath != null,
                        onInsert = {
                            if (role != null && selectedPath != null) {
                                insertFromPalette(category, descriptor, role, selectedPath!!, editorState)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PaletteCategoryHeader(category: String, count: Int) {
    val colors = HyveThemeColors.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
    ) {
        Text(
            text = category,
            style = HyveTypography.sectionHeader,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "($count)",
            style = HyveTypography.badge,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun PaletteItem(
    descriptor: TypeDescriptor,
    canInsert: Boolean,
    onInsert: () -> Unit
) {
    val colors = HyveThemeColors.colors
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (canInsert) onInsert() else expanded = !expanded }
            .padding(horizontal = HyveSpacing.lg, vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = descriptor.name,
                style = HyveTypography.itemTitle,
                color = if (canInsert) colors.textPrimary else colors.textSecondary
            )
            if (descriptor.shortDescription.isNotBlank()) {
                Spacer(Modifier.width(HyveSpacing.xs))
                Text(
                    text = descriptor.shortDescription,
                    style = HyveTypography.caption,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (expanded) {
            for (attr in descriptor.attributes) {
                Row(modifier = Modifier.padding(start = HyveSpacing.sm)) {
                    Text(
                        text = attr.name,
                        style = HyveTypography.caption,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(120.dp)
                    )
                    Text(
                        text = attr.type,
                        style = HyveTypography.caption,
                        color = colors.textSecondary
                    )
                    if (attr.isRequired) {
                        Spacer(Modifier.width(4.dp))
                        Text(text = "*", style = HyveTypography.badge, color = colors.error)
                    }
                }
            }
        }
    }
}

private fun insertFromPalette(
    category: String,
    descriptor: TypeDescriptor,
    role: NpcRole,
    selectedPath: InstructionPath,
    editorState: NpcEditorState
) {
    val instruction = NpcTreeOps.get(role, selectedPath) ?: return

    val newInstruction = when (category) {
        DescriptorCategory.SENSOR -> instruction.copy(sensor = Sensor.Generic(type = descriptor.name))
        DescriptorCategory.ACTION -> instruction.copy(actions = instruction.actions + Action.Generic(type = descriptor.name))
        DescriptorCategory.BODY_MOTION -> instruction.copy(bodyMotion = BodyMotion.Generic(type = descriptor.name))
        DescriptorCategory.HEAD_MOTION -> instruction.copy(headMotion = HeadMotion.Generic(type = descriptor.name))
        else -> return
    }

    editorState.executeCommand(
        ReplaceInstructionCommand(selectedPath, instruction, newInstruction, "Insert ${descriptor.name} from palette")
    )
}
