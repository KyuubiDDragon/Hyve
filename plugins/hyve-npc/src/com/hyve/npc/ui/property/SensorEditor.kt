package com.hyve.npc.ui.property

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.Sensor
import com.hyve.npc.ui.components.CollapsibleGroup
import com.hyve.npc.ui.fields.DescriptorField
import com.hyve.npc.ui.fields.HyveTextInput
import kotlinx.serialization.json.JsonElement
import org.jetbrains.jewel.ui.component.Text

/**
 * Property panel editor for a sensor.
 * Shows type selector (from TypeRegistry) and descriptor-driven attribute fields.
 */
@Composable
fun SensorEditor(
    sensor: Sensor?,
    typeRegistry: TypeRegistry,
    onSensorChanged: (Sensor?) -> Unit,
    modifier: Modifier = Modifier
) {
    val sensorTypes = remember(typeRegistry) {
        listOf("(none)", "State", "And", "Or", "Not", "Reference") +
            typeRegistry.getActiveByCategory("Sensor").map { it.name }
    }

    CollapsibleGroup("Sensor", modifier = modifier) {
        // Type selector
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Type", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
            Spacer(Modifier.width(HyveSpacing.xs))

            val currentType = sensor?.type ?: "(none)"
            TypeSelector(
                types = sensorTypes,
                selected = currentType,
                onSelected = { t ->
                    val newSensor = when (t) {
                        "(none)" -> null
                        "State" -> Sensor.State(state = "")
                        "And" -> Sensor.And(sensors = emptyList())
                        "Or" -> Sensor.Or(sensors = emptyList())
                        "Not" -> Sensor.Not(sensor = Sensor.State(state = ""))
                        "Reference" -> Sensor.Reference(reference = "")
                        else -> Sensor.Generic(type = t)
                    }
                    onSensorChanged(newSensor)
                }
            )
        }

        // Type-specific fields
        when (sensor) {
            is Sensor.State -> {
                StateField(sensor.state) { newState ->
                    onSensorChanged(sensor.copy(state = newState))
                }
                GenericProperties(sensor.type, sensor.properties, typeRegistry) { newProps ->
                    onSensorChanged(sensor.copy(properties = newProps))
                }
            }
            is Sensor.Reference -> {
                ReferenceField(sensor.reference) { newRef ->
                    onSensorChanged(sensor.copy(reference = newRef))
                }
            }
            is Sensor.Generic -> {
                GenericProperties(sensor.type, sensor.properties, typeRegistry) { newProps ->
                    onSensorChanged(sensor.copy(properties = newProps))
                }
            }
            is Sensor.And, is Sensor.Or, is Sensor.Not -> {
                Text(
                    text = "Compound sensor editing (${sensor.type})",
                    style = HyveTypography.caption
                )
            }
            null -> {}
        }
    }
}

@Composable
private fun StateField(state: String, onChanged: (String) -> Unit) {
    var text by remember(state) { mutableStateOf(state) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("State", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
        Spacer(Modifier.width(HyveSpacing.xs))
        HyveTextInput(
            value = text,
            onValueChange = { text = it; onChanged(it) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ReferenceField(reference: String, onChanged: (String) -> Unit) {
    var text by remember(reference) { mutableStateOf(reference) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Reference", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
        Spacer(Modifier.width(HyveSpacing.xs))
        HyveTextInput(
            value = text,
            onValueChange = { text = it; onChanged(it) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Reusable popup-based type selector for sensor/action/motion types. */
@Composable
fun TypeSelector(
    types: List<String>,
    selected: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var showPopup by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Text(
            text = selected,
            style = HyveTypography.itemTitle,
            modifier = Modifier
                .fillMaxWidth()
                .clip(HyveShapes.input)
                .border(1.dp, colors.slate, HyveShapes.input)
                .background(colors.midnight, HyveShapes.input)
                .clickable { showPopup = true }
                .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.inputVPad)
        )

        if (showPopup) {
            Popup(onDismissRequest = { showPopup = false }) {
                Column(
                    modifier = Modifier
                        .width(200.dp)
                        .shadow(4.dp, HyveShapes.dialog)
                        .clip(HyveShapes.dialog)
                        .border(1.dp, colors.slate, HyveShapes.dialog)
                        .background(colors.deepNight)
                ) {
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(types) { t ->
                            val isSelected = t == selected
                            Text(
                                text = t,
                                style = HyveTypography.itemTitle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSelected) colors.npcSensor.copy(alpha = 0.15f) else colors.deepNight)
                                    .clickable { onSelected(t); showPopup = false }
                                    .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Render descriptor-driven fields for a generic sensor/action/motion type. */
@Composable
fun GenericProperties(
    typeName: String,
    properties: Map<String, JsonElement>,
    typeRegistry: TypeRegistry,
    onPropertiesChanged: (Map<String, JsonElement>) -> Unit
) {
    val descriptor = typeRegistry.getByName(typeName) ?: return

    for (attr in descriptor.attributes) {
        DescriptorField(
            descriptor = attr,
            value = properties[attr.name],
            onValueChanged = { newValue ->
                onPropertiesChanged(properties + (attr.name to newValue))
            }
        )
    }
}
