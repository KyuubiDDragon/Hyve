package com.hyve.npc.settings

import org.junit.Assert.*
import org.junit.Test

class NpcSettingsTest {

    @Test
    fun `default state uses HYTALE_INSTALL mode`() {
        val state = NpcSettings.State()
        assertEquals(RolesMode.HYTALE_INSTALL, state.rolesMode)
    }

    @Test
    fun `default state has empty custom path`() {
        val state = NpcSettings.State()
        assertEquals("", state.customRolesPath)
    }

    @Test
    fun `RolesMode enum has two values`() {
        assertEquals(2, RolesMode.entries.size)
        assertNotNull(RolesMode.valueOf("HYTALE_INSTALL"))
        assertNotNull(RolesMode.valueOf("CUSTOM"))
    }

    @Test
    fun `state round-trips through load and get`() {
        val settings = NpcSettings()
        val original = NpcSettings.State().apply {
            rolesMode = RolesMode.CUSTOM
            customRolesPath = "/some/path"
        }
        settings.loadState(original)
        val retrieved = settings.state
        assertEquals(RolesMode.CUSTOM, retrieved.rolesMode)
        assertEquals("/some/path", retrieved.customRolesPath)
    }

    @Test
    fun `resolveRolesDirectory returns null for CUSTOM mode with empty path`() {
        val settings = NpcSettings()
        val state = NpcSettings.State().apply {
            rolesMode = RolesMode.CUSTOM
            customRolesPath = ""
        }
        settings.loadState(state)
        assertNull(settings.resolveRolesDirectory())
    }
}
