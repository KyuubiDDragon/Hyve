// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.settings

import androidx.compose.ui.input.key.Key
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.util.xmlb.XmlSerializerUtil

/**
 * Persisted user customisation of [Hotkeys] bindings.
 *
 * Stored in IDE-level config (`KyuubiSoftHytaleUI.xml`) so a remap survives
 * project switches. On IDE startup [loadInto] is invoked from the plugin
 * activator; any persisted binding overrides the default, while missing
 * entries keep the original default.
 *
 * Conflict detection lives in [Hotkeys.findConflicts] — the settings UI
 * surfaces the result; this component only persists.
 */
@State(
    name = "KyuubiSoftHytaleUI.Hotkeys",
    storages = [Storage("KyuubiSoftHytaleUI.xml")],
)
@Service(Service.Level.APP)
class HotkeysSettings : PersistentStateComponent<HotkeysSettings.State> {
    /**
     * XML-serialisable state. `entries` is the public field — JetBrains'
     * XmlSerializer reads/writes public mutables, so structure matters.
     */
    data class State(
        var entries: MutableList<Entry> = mutableListOf(),
    )

    /** Single rebinding row — `name` matches [Hotkeys.allBindingsFlat]'s key. */
    data class Entry(
        var name: String = "",
        var keyCode: Long = 0L,
        var ctrl: Boolean = false,
        var shift: Boolean = false,
        var alt: Boolean = false,
    )

    private var myState = State()

    override fun getState(): State = myState

    override fun loadState(state: State) {
        XmlSerializerUtil.copyBean(state, myState)
    }

    /** Snapshot all defaults from [Hotkeys] into the persisted state. */
    fun snapshotCurrent() {
        val flat = Hotkeys.allBindingsFlat()
        myState.entries = flat.map { (name, b) ->
            Entry(name = name, keyCode = b.key.keyCode, ctrl = b.ctrl, shift = b.shift, alt = b.alt)
        }.toMutableList()
    }

    /** Apply every persisted entry back to [Hotkeys]. Unknown names ignored. */
    fun applyTo() {
        for (e in myState.entries) {
            Hotkeys.setBindingByName(
                e.name,
                Hotkeys.HotkeyBinding(
                    key = Key(e.keyCode),
                    ctrl = e.ctrl,
                    shift = e.shift,
                    alt = e.alt,
                    description = e.name,
                )
            )
        }
    }

    /** Update one persisted entry (creates it if absent). */
    fun update(name: String, binding: Hotkeys.HotkeyBinding) {
        val idx = myState.entries.indexOfFirst { it.name == name }
        val entry = Entry(name, binding.key.keyCode, binding.ctrl, binding.shift, binding.alt)
        if (idx >= 0) myState.entries[idx] = entry else myState.entries.add(entry)
        Hotkeys.setBindingByName(name, binding)
    }

    /** Reset everything to source-of-truth defaults from [HotkeyDefaults]. */
    fun resetAll() {
        myState.entries.clear()
        HotkeyDefaults.restore()
    }

    companion object {
        fun instance(): HotkeysSettings = service()
    }
}
