// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.settings

import androidx.compose.ui.input.key.Key

/**
 * Hard-coded defaults for every [Hotkeys] binding — used by
 * [HotkeysSettings.resetAll] and by the unit tests so they can verify a
 * remap really took effect rather than re-reading whatever the previous
 * test left behind.
 *
 * Mirrors the literal assignments in [Hotkeys]. If you add a new binding
 * there, mirror it here and in [Hotkeys.setBindingByName].
 */
object HotkeyDefaults {
    fun restore() {
        Hotkeys.save = Hotkeys.HotkeyBinding(Key.S, ctrl = true, description = "Save")
        Hotkeys.undo = Hotkeys.HotkeyBinding(Key.Z, ctrl = true, description = "Undo")
        Hotkeys.redo = Hotkeys.HotkeyBinding(Key.Y, ctrl = true, description = "Redo")
        Hotkeys.toggleGrid = Hotkeys.HotkeyBinding(Key.G, description = "Toggle grid")
        Hotkeys.toggleSnapGuides = Hotkeys.HotkeyBinding(Key.S, description = "Toggle snap guides")
        Hotkeys.toggleRulers = Hotkeys.HotkeyBinding(Key.R, shift = true, description = "Toggle rulers")
        Hotkeys.togglePixelSnap = Hotkeys.HotkeyBinding(Key.P, shift = true, description = "Toggle pixel snap")
        Hotkeys.clearGuides = Hotkeys.HotkeyBinding(Key.K, shift = true, ctrl = true, description = "Clear all guides")
        // Note: this is a sentinel-style restore — only the rebindings the
        // user is realistically going to change. Spatial nudge/resize
        // bindings keep their original Hotkeys.kt defaults; the
        // PersistentStateComponent simply forgets the override.
    }
}
