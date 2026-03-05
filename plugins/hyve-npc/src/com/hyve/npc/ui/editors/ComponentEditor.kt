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
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.parser.NpcJsonParser
import com.hyve.npc.parser.NpcJsonSerializer
import com.hyve.npc.state.*
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.HyveTextInput
import com.hyve.npc.ui.property.*
import kotlinx.serialization.json.*
import org.jetbrains.jewel.ui.component.Text

private val COMPONENT_CLASSES = listOf("Instruction", "Sensor", "ActionList", "BodyMotion", "HeadMotion")

/**
 * Center panel editor for Component NPC files.
 * Routes content editing based on the Class field.
 */
@Composable
fun ComponentEditor(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val availableParameters = remember(role) { role.parameters.keys }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HyveSpacing.sm)
    ) {
        CollapsibleGroup("Component") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Class", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
                Spacer(Modifier.width(HyveSpacing.xs))
                TypeSelector(
                    types = COMPONENT_CLASSES,
                    selected = role.componentClass ?: "Instruction",
                    onSelected = { newClass ->
                        editorState.executeCommand(
                            SetComponentClassCommand(role.componentClass ?: "", newClass, role.content)
                        )
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Interface", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
                Spacer(Modifier.width(HyveSpacing.xs))
                var iface by remember(role.interfaceName) { mutableStateOf(role.interfaceName ?: "") }
                HyveTextInput(
                    value = iface,
                    onValueChange = { newIface ->
                        iface = newIface
                        editorState.executeCommand(SetRoleFieldCommand(
                            "interfaceName", role.interfaceName, newIface.ifBlank { null }
                        ) { r, v -> r.copy(interfaceName = v) })
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        ImportExportStatesEditor(role = role, editorState = editorState)

        ParameterTableEditor(
            parameters = role.parameters,
            onAddParameter = { name, param -> editorState.executeCommand(AddParameterCommand(name, param)) },
            onRemoveParameter = { name, param -> editorState.executeCommand(RemoveParameterCommand(name, param)) },
            onUpdateParameter = { name, old, new -> editorState.executeCommand(UpdateParameterCommand(name, old, new)) },
            onRenameParameter = { oldName, newName, param -> editorState.executeCommand(RenameParameterCommand(oldName, newName, param)) }
        )

        CollapsibleGroup("Content") {
            val content = role.content
            val componentClass = role.componentClass ?: "Instruction"

            when (componentClass) {
                "Instruction" -> {
                    if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        val instruction = remember(content) {
                            try { parser.parseInstruction(content) } catch (_: Exception) { Instruction() }
                        }
                        SingleInstructionEditor(
                            instruction = instruction,
                            typeRegistry = typeRegistry,
                            availableParameters = availableParameters,
                            onChanged = { newInst ->
                                val serializer = NpcJsonSerializer()
                                val json = Json.parseToJsonElement(serializer.serialize(
                                    NpcRole(type = RoleType.COMPONENT, instructions = listOf(newInst))
                                )).jsonObject["Instructions"]?.jsonArray?.firstOrNull()?.jsonObject
                                editorState.executeCommand(SetComponentContentCommand(content, json))
                            }
                        )
                    } else {
                        EmptyContentPlaceholder(editorState)
                    }
                }

                "Sensor" -> {
                    val sensor: Sensor? = if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        remember(content) {
                            try { parser.parseSensor(content) } catch (_: Exception) { null }
                        }
                    } else null

                    SensorEditor(
                        sensor = sensor,
                        typeRegistry = typeRegistry,
                        onSensorChanged = { newSensor ->
                            if (newSensor != null) {
                                val serializer = NpcJsonSerializer()
                                val dummyRole = NpcRole(
                                    type = RoleType.COMPONENT,
                                    instructions = listOf(Instruction(sensor = newSensor))
                                )
                                val json = Json.parseToJsonElement(serializer.serialize(dummyRole))
                                    .jsonObject["Instructions"]?.jsonArray?.firstOrNull()
                                    ?.jsonObject?.get("Sensor")?.jsonObject
                                editorState.executeCommand(SetComponentContentCommand(content, json))
                            } else {
                                editorState.executeCommand(SetComponentContentCommand(content, null))
                            }
                        }
                    )
                }

                "ActionList" -> {
                    val actions: List<Action> = if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        remember(content) {
                            try {
                                content["Actions"]?.jsonArray?.map { parser.parseAction(it.jsonObject) } ?: emptyList()
                            } catch (_: Exception) { emptyList() }
                        }
                    } else emptyList()

                    ActionListEditor(
                        actions = actions,
                        typeRegistry = typeRegistry,
                        onActionsChanged = { newActions ->
                            val serializer = NpcJsonSerializer()
                            val dummyRole = NpcRole(
                                type = RoleType.COMPONENT,
                                instructions = listOf(Instruction(actions = newActions))
                            )
                            val json = Json.parseToJsonElement(serializer.serialize(dummyRole))
                                .jsonObject["Instructions"]?.jsonArray?.firstOrNull()
                                ?.jsonObject?.let { obj ->
                                    buildJsonObject {
                                        obj["Actions"]?.let { put("Actions", it) }
                                    }
                                }
                            editorState.executeCommand(SetComponentContentCommand(content, json))
                        }
                    )
                }

                "BodyMotion" -> {
                    val motion: BodyMotion? = if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        remember(content) {
                            try { parser.parseBodyMotion(content) } catch (_: Exception) { null }
                        }
                    } else null

                    BodyMotionEditor(
                        motion = motion,
                        typeRegistry = typeRegistry,
                        onChanged = { newMotion ->
                            if (newMotion != null) {
                                val serializer = NpcJsonSerializer()
                                val dummyRole = NpcRole(
                                    type = RoleType.COMPONENT,
                                    instructions = listOf(Instruction(bodyMotion = newMotion))
                                )
                                val json = Json.parseToJsonElement(serializer.serialize(dummyRole))
                                    .jsonObject["Instructions"]?.jsonArray?.firstOrNull()
                                    ?.jsonObject?.get("BodyMotion")?.jsonObject
                                editorState.executeCommand(SetComponentContentCommand(content, json))
                            } else {
                                editorState.executeCommand(SetComponentContentCommand(content, null))
                            }
                        }
                    )
                }

                "HeadMotion" -> {
                    val motion: HeadMotion? = if (content != null) {
                        val parser = remember { NpcJsonParser() }
                        remember(content) {
                            try { parser.parseHeadMotion(content) } catch (_: Exception) { null }
                        }
                    } else null

                    HeadMotionEditor(
                        motion = motion,
                        typeRegistry = typeRegistry,
                        onChanged = { newMotion ->
                            if (newMotion != null) {
                                val serializer = NpcJsonSerializer()
                                val dummyRole = NpcRole(
                                    type = RoleType.COMPONENT,
                                    instructions = listOf(Instruction(headMotion = newMotion))
                                )
                                val json = Json.parseToJsonElement(serializer.serialize(dummyRole))
                                    .jsonObject["Instructions"]?.jsonArray?.firstOrNull()
                                    ?.jsonObject?.get("HeadMotion")?.jsonObject
                                editorState.executeCommand(SetComponentContentCommand(content, json))
                            } else {
                                editorState.executeCommand(SetComponentContentCommand(content, null))
                            }
                        }
                    )
                }

                else -> {
                    Text("Unknown component class: $componentClass", style = HyveTypography.caption)
                }
            }
        }
    }
}

@Composable
private fun EmptyContentPlaceholder(editorState: NpcEditorState) {
    val colors = HyveThemeColors.colors
    Text(
        text = "No content. Click to initialize.",
        style = HyveTypography.caption,
        color = colors.accent,
        modifier = Modifier.clickable {
            editorState.executeCommand(SetComponentContentCommand(null, buildJsonObject {}))
        }
    )
}

@Composable
private fun ImportExportStatesEditor(role: NpcRole, editorState: NpcEditorState) {
    val colors = HyveThemeColors.colors

    CollapsibleGroup("Import/Export States") {
        Text("Import States", style = HyveTypography.caption)
        val importStates = role.importStates?.states ?: emptyList()
        Row(modifier = Modifier.fillMaxWidth()) {
            for (state in importStates) {
                Text(
                    text = state,
                    style = HyveTypography.badge,
                    modifier = Modifier.padding(end = HyveSpacing.xs)
                )
            }
        }
        Text(
            text = "+ Add Import State",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier.clickable {
                val newStates = ImportStates(importStates + "")
                editorState.executeCommand(SetRoleFieldCommand(
                    "importStates", role.importStates, newStates
                ) { r, v -> r.copy(importStates = v) })
            }
        )

        Spacer(Modifier.height(HyveSpacing.xs))

        Text("Export States", style = HyveTypography.caption)
        val exportStates = role.exportStates?.states ?: emptyList()
        Row(modifier = Modifier.fillMaxWidth()) {
            for (state in exportStates) {
                Text(
                    text = state,
                    style = HyveTypography.badge,
                    modifier = Modifier.padding(end = HyveSpacing.xs)
                )
            }
        }
        Text(
            text = "+ Add Export State",
            style = HyveTypography.caption,
            color = colors.accent,
            modifier = Modifier.clickable {
                val newStates = ExportStates(exportStates + "")
                editorState.executeCommand(SetRoleFieldCommand(
                    "exportStates", role.exportStates, newStates
                ) { r, v -> r.copy(exportStates = v) })
            }
        )
    }
}
