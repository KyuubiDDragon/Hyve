// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.settings

import androidx.compose.ui.input.key.Key
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HotkeyConflictsTest {

    @Before
    fun setup() {
        HotkeyDefaults.restore()
    }

    @After
    fun teardown() {
        HotkeyDefaults.restore()
    }

    @Test
    fun `setBindingByName updates the singleton binding`() {
        val original = Hotkeys.save
        Hotkeys.setBindingByName("Save", Hotkeys.HotkeyBinding(Key.F1, ctrl = true, description = "Save"))
        assertEquals(Key.F1, Hotkeys.save.key)
        Hotkeys.save = original
    }

    @Test
    fun `unknown name in setBindingByName is silently ignored`() {
        Hotkeys.setBindingByName("Bogus", Hotkeys.HotkeyBinding(Key.A))
        // No exception, no field changed
    }

    @Test
    fun `findConflicts spots same-modifier-and-key pairs`() {
        // Rebind two arbitrary actions to the same combo
        val originalSave = Hotkeys.save
        val originalGrid = Hotkeys.toggleGrid
        Hotkeys.setBindingByName("Save", Hotkeys.HotkeyBinding(Key.J, ctrl = true, description = "Save"))
        Hotkeys.setBindingByName("Toggle Grid", Hotkeys.HotkeyBinding(Key.J, ctrl = true, description = "Toggle Grid"))
        val conflicts = Hotkeys.findConflicts()
        assertTrue(conflicts.any { (a, b) ->
            (a == "Save" && b == "Toggle Grid") || (a == "Toggle Grid" && b == "Save")
        })
        Hotkeys.save = originalSave
        Hotkeys.toggleGrid = originalGrid
    }

    @Test
    fun `bindings that differ in modifier are not flagged`() {
        // Same key, different ctrl-modifier — not a conflict
        Hotkeys.setBindingByName("Save", Hotkeys.HotkeyBinding(Key.X, ctrl = true, description = "Save"))
        Hotkeys.setBindingByName("Toggle Grid", Hotkeys.HotkeyBinding(Key.X, ctrl = false, description = "Toggle Grid"))
        val conflicts = Hotkeys.findConflicts()
        assertTrue(conflicts.none { (a, b) -> (a == "Save" && b == "Toggle Grid") })
    }

    @Test
    fun `alias bindings are excluded from conflict detection`() {
        // The default keymap legitimately has Redo + Redo (alternative) on
        // different combos, but if they collided we should not flag it.
        Hotkeys.setBindingByName("Redo", Hotkeys.HotkeyBinding(Key.Z, ctrl = true, shift = true, description = "Redo"))
        Hotkeys.setBindingByName("Redo (alternative)", Hotkeys.HotkeyBinding(Key.Z, ctrl = true, shift = true, description = "Redo alt"))
        val conflicts = Hotkeys.findConflicts()
        // "Redo (alternative)" contains "alt" so any pairing involving it is suppressed
        assertTrue(conflicts.none { (a, b) -> a.contains("(alt", ignoreCase = true) || b.contains("(alt", ignoreCase = true) })
    }
}
