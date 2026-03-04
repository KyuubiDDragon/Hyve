package com.hyve.npc.ui.property

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hyve.npc.model.Instruction
import com.hyve.npc.ui.components.CollapsibleGroup
import org.jetbrains.jewel.ui.component.Checkbox

/** Boolean flag toggles for the instruction. */
@Composable
fun InstructionFlagsGroup(
    instruction: Instruction,
    onChanged: (Instruction) -> Unit,
    modifier: Modifier = Modifier
) {
    CollapsibleGroup("Flags", modifier = modifier) {
        FlagRow("Continue Eval", instruction.continueEval) {
            onChanged(instruction.copy(continueEval = it))
        }
        FlagRow("Tree Mode", instruction.treeMode) {
            onChanged(instruction.copy(treeMode = it))
        }
        FlagRow("Invert Result", instruction.invertTreeModeResult) {
            onChanged(instruction.copy(invertTreeModeResult = it))
        }
        FlagRow("Actions Blocking", instruction.actionsBlocking) {
            onChanged(instruction.copy(actionsBlocking = it))
        }
        FlagRow("Actions Atomic", instruction.actionsAtomic) {
            onChanged(instruction.copy(actionsAtomic = it))
        }
        FlagRow("Reset On State", instruction.resetOnStateChange) {
            onChanged(instruction.copy(resetOnStateChange = it))
        }
    }
}

@Composable
private fun FlagRow(label: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    PropertyRow(label) {
        Checkbox(checked = checked, onCheckedChange = { onChanged(it) })
    }
}
