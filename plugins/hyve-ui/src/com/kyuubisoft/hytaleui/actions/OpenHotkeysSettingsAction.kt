// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.actions

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.kyuubisoft.hytaleui.settings.HotkeysSettings

/**
 * Open the Compose-based hotkey customisation dialog. Registered in
 * `hyve-ui.xml` so users can reach it through the Find Action popup
 * (`Customize KyuubiSoftHytaleUI shortcuts`). Toggle-state is driven by
 * the singleton [HotkeysSettingsDialogState] so a second click closes the
 * popup rather than spawning a duplicate.
 */
class OpenHotkeysSettingsAction : AnAction(
    "Customize KyuubiSoftHytaleUI Shortcuts",
    "Rebind editor shortcuts and review conflicts",
    null,
) {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(e: AnActionEvent) {
        // Eager-load the service so subsequent edits persist on first use.
        HotkeysSettings.instance()
        HotkeysSettingsDialogState.setOpen(true)
    }
}

/**
 * Cross-component signal so any editor that bundles
 * [com.kyuubisoft.hytaleui.settings.HotkeysSettingsDialog] knows to render
 * it. Read/written from the EDT — Compose state suffices.
 */
object HotkeysSettingsDialogState {
    private val openState = androidx.compose.runtime.mutableStateOf(false)
    val isOpen: androidx.compose.runtime.State<Boolean> = openState
    fun setOpen(value: Boolean) { openState.value = value }
}
