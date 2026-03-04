package com.hyve.npc.ui.property

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveSpacing
import com.hyve.common.compose.HyveTypography
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.BodyMotion
import com.hyve.npc.model.HeadMotion
import com.hyve.npc.ui.components.CollapsibleGroup
import org.jetbrains.jewel.ui.component.Text

/** Property editor for body motion. */
@Composable
fun BodyMotionEditor(
    motion: BodyMotion?,
    typeRegistry: TypeRegistry,
    onChanged: (BodyMotion?) -> Unit,
    modifier: Modifier = Modifier
) {
    val motionTypes = remember(typeRegistry) {
        listOf("(none)", "Nothing") +
            typeRegistry.getActiveByCategory("BodyMotion").map { it.name }
    }

    CollapsibleGroup("Body Motion", modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Type", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
            Spacer(Modifier.width(HyveSpacing.xs))

            val currentType = motion?.type ?: "(none)"
            TypeSelector(
                types = motionTypes,
                selected = currentType,
                onSelected = { t ->
                    val newMotion = when (t) {
                        "(none)" -> null
                        "Nothing" -> BodyMotion.Nothing
                        else -> BodyMotion.Generic(type = t)
                    }
                    onChanged(newMotion)
                }
            )
        }

        if (motion is BodyMotion.Generic) {
            GenericProperties(motion.type, motion.properties, typeRegistry) { newProps ->
                onChanged(motion.copy(properties = newProps))
            }
        }
    }
}

/** Property editor for head motion. */
@Composable
fun HeadMotionEditor(
    motion: HeadMotion?,
    typeRegistry: TypeRegistry,
    onChanged: (HeadMotion?) -> Unit,
    modifier: Modifier = Modifier
) {
    val motionTypes = remember(typeRegistry) {
        listOf("(none)", "Nothing") +
            typeRegistry.getActiveByCategory("HeadMotion").map { it.name }
    }

    CollapsibleGroup("Head Motion", modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Type", style = HyveTypography.caption, modifier = Modifier.width(100.dp))
            Spacer(Modifier.width(HyveSpacing.xs))

            val currentType = motion?.type ?: "(none)"
            TypeSelector(
                types = motionTypes,
                selected = currentType,
                onSelected = { t ->
                    val newMotion = when (t) {
                        "(none)" -> null
                        "Nothing" -> HeadMotion.Nothing
                        else -> HeadMotion.Generic(type = t)
                    }
                    onChanged(newMotion)
                }
            )
        }

        if (motion is HeadMotion.Generic) {
            GenericProperties(motion.type, motion.properties, typeRegistry) { newProps ->
                onChanged(motion.copy(properties = newProps))
            }
        }
    }
}
