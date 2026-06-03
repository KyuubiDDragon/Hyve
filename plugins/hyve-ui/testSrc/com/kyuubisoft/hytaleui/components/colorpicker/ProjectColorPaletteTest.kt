// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.colorpicker

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectColorPaletteTest {

    @After
    fun reset() {
        ProjectColorPalette.clear()
    }

    @Test
    fun `setFromDocument lowercases and dedupes input`() {
        ProjectColorPalette.setFromDocument(listOf("#AABBCC", "#aabbcc", "#112233"))
        assertEquals(listOf("#aabbcc", "#112233"), ProjectColorPalette.entries.toList())
    }

    @Test
    fun `setFromDocument replaces previous contents`() {
        ProjectColorPalette.setFromDocument(listOf("#111111", "#222222"))
        ProjectColorPalette.setFromDocument(listOf("#333333"))
        assertEquals(listOf("#333333"), ProjectColorPalette.entries.toList())
    }

    @Test
    fun `blanks are skipped`() {
        ProjectColorPalette.setFromDocument(listOf("", "  ", "#aabbcc"))
        assertEquals(listOf("#aabbcc"), ProjectColorPalette.entries.toList())
    }

    @Test
    fun `cap is enforced at 64 entries`() {
        val many = (0 until 80).map { "#%06x".format(it) }
        ProjectColorPalette.setFromDocument(many)
        assertEquals(64, ProjectColorPalette.entries.size)
        // First-in wins
        assertEquals("#000000", ProjectColorPalette.entries.first())
    }
}
