// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasGuidesTest {

    @Test
    fun `add appends a guide with a fresh id`() {
        val g = CanvasGuides()
        val a = g.add(CanvasGuides.Axis.HORIZONTAL, 100f)
        val b = g.add(CanvasGuides.Axis.VERTICAL, 200f)
        assertEquals(2, g.entries.size)
        assertTrue(b.id > a.id)
    }

    @Test
    fun `move updates position only`() {
        val g = CanvasGuides()
        val a = g.add(CanvasGuides.Axis.HORIZONTAL, 100f)
        g.move(a.id, 250f)
        assertEquals(250f, g.entries.single().position)
        assertEquals(CanvasGuides.Axis.HORIZONTAL, g.entries.single().axis)
    }

    @Test
    fun `move on unknown id is no-op`() {
        val g = CanvasGuides()
        g.add(CanvasGuides.Axis.HORIZONTAL, 50f)
        g.move(99999L, 200f)
        assertEquals(50f, g.entries.single().position)
    }

    @Test
    fun `remove drops the matching guide`() {
        val g = CanvasGuides()
        val a = g.add(CanvasGuides.Axis.HORIZONTAL, 10f)
        g.add(CanvasGuides.Axis.VERTICAL, 20f)
        g.remove(a.id)
        assertEquals(1, g.entries.size)
        assertEquals(CanvasGuides.Axis.VERTICAL, g.entries.single().axis)
    }

    @Test
    fun `horizontals and verticals filter by axis`() {
        val g = CanvasGuides()
        g.add(CanvasGuides.Axis.HORIZONTAL, 1f)
        g.add(CanvasGuides.Axis.HORIZONTAL, 2f)
        g.add(CanvasGuides.Axis.VERTICAL, 10f)
        assertEquals(listOf(1f, 2f), g.horizontals())
        assertEquals(listOf(10f), g.verticals())
    }
}
