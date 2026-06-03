// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hyve.common.compose.HyveShapes
import com.hyve.common.compose.HyveSpacing
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text

/**
 * Compose-based dialog for rebinding [Hotkeys]. Opens from the editor's
 * "Customise shortcuts…" action. Each row shows the action name, current
 * binding, and a "Press a key…" capture button; pressing a key+modifier
 * combination while the row is armed rebinds and persists immediately via
 * [HotkeysSettings].
 *
 * Conflict detection from [Hotkeys.findConflicts] is shown in the header
 * banner; users can ignore it (the conflict still fires both bindings).
 */
@Composable
fun HotkeysSettingsDialog(
    onDismiss: () -> Unit,
) {
    val settings = remember { HotkeysSettings.instance() }
    // Re-trigger composition after every save so the binding cells refresh
    // with the new key string.
    var revision by remember { mutableStateOf(0) }
    val all = remember(revision) { Hotkeys.getAllBindings() }
    val conflicts = remember(revision) { Hotkeys.findConflicts() }
    var armedRow by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .width(640.dp)
                .heightIn(min = 400.dp, max = 720.dp)
                .background(JewelTheme.globalColors.panelBackground, HyveShapes.dialog)
                .padding(HyveSpacing.md)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(HyveSpacing.sm)) {
                Text(
                    text = "Customize Shortcuts",
                    style = JewelTheme.defaultTextStyle.copy(fontSize = 16.sp())
                )

                if (conflicts.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(JewelTheme.globalColors.outlines.warning.copy(alpha = 0.15f), HyveShapes.card)
                            .padding(HyveSpacing.sm)
                    ) {
                        Column {
                            Text(text = "${conflicts.size} conflict${if (conflicts.size == 1) "" else "s"} detected:")
                            for ((a, b) in conflicts.take(4)) {
                                Text(text = "  • $a  ⇆  $b", color = JewelTheme.globalColors.text.info)
                            }
                            if (conflicts.size > 4) {
                                Text(text = "  …and ${conflicts.size - 4} more", color = JewelTheme.globalColors.text.info)
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for ((category, bindings) in all) {
                        item(key = "header-$category") {
                            Text(
                                text = category,
                                color = JewelTheme.globalColors.text.info,
                                modifier = Modifier.padding(top = HyveSpacing.sm),
                            )
                        }
                        items(bindings, key = { it.first }) { (name, binding) ->
                            HotkeyRow(
                                name = name,
                                binding = binding,
                                isArmed = armedRow == name,
                                onArm = { armedRow = name },
                                onCapture = { newBinding ->
                                    settings.update(name, newBinding)
                                    armedRow = null
                                    revision++
                                },
                                onCancelArm = { armedRow = null },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(onClick = {
                        settings.resetAll()
                        revision++
                    }) { Text("Reset all") }
                    Spacer(Modifier.width(HyveSpacing.sm))
                    DefaultButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    }
}

@Composable
private fun HotkeyRow(
    name: String,
    binding: Hotkeys.HotkeyBinding,
    isArmed: Boolean,
    onArm: () -> Unit,
    onCapture: (Hotkeys.HotkeyBinding) -> Unit,
    onCancelArm: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = name, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .widthIn(min = 160.dp)
                .background(
                    color = if (isArmed) JewelTheme.globalColors.outlines.focused.copy(alpha = 0.2f) else JewelTheme.globalColors.panelBackground,
                    shape = HyveShapes.card,
                )
                .padding(horizontal = HyveSpacing.sm, vertical = 4.dp)
                .onPreviewKeyEvent { ev ->
                    if (!isArmed) return@onPreviewKeyEvent false
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (ev.key == Key.Escape) {
                        onCancelArm()
                        return@onPreviewKeyEvent true
                    }
                    // Skip pure-modifier presses — we want the action key.
                    if (ev.key in setOf(Key.CtrlLeft, Key.CtrlRight, Key.ShiftLeft, Key.ShiftRight, Key.AltLeft, Key.AltRight)) {
                        return@onPreviewKeyEvent false
                    }
                    onCapture(
                        Hotkeys.HotkeyBinding(
                            key = ev.key,
                            ctrl = ev.isCtrlPressed,
                            shift = ev.isShiftPressed,
                            alt = ev.isAltPressed,
                            description = name,
                        )
                    )
                    true
                }
        ) {
            Text(
                text = if (isArmed) "Press a key…" else binding.displayString(),
                color = JewelTheme.globalColors.text.normal,
            )
        }
        Spacer(Modifier.width(HyveSpacing.sm))
        OutlinedButton(onClick = { if (isArmed) onCancelArm() else onArm() }) {
            Text(if (isArmed) "Cancel" else "Edit")
        }
    }
}

private fun Int.sp(): androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)
