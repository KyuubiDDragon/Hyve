// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import com.kyuubisoft.hytaleui.rendering.layout.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SnapGuideEngineExtraTest {

    @Test
    fun `custom vertical guide pulls the rect by its left edge`() {
        // Rect at x=100 with width 50, snap candidate at x=98 (within 5px threshold)
        val moving = Rect(100f, 0f, 50f, 50f)
        val result = calculateSnap(
            movingBounds = moving,
            targetBounds = emptyList(),
            customVertical = listOf(98f),
        )
        assertEquals(-2f, result.snapDelta.x, 0.0001f)
        assertEquals(0f, result.snapDelta.y, 0.0001f)
        assertEquals(1, result.guides.size)
        val g = result.guides.single()
        assertEquals(SnapAxis.VERTICAL, g.axis)
        assertEquals(98f, g.position, 0.0001f)
        assertTrue("custom guide spans whole viewport", !g.spanStart.isFinite())
    }

    @Test
    fun `parent padding snap aligns to inner edges`() {
        // Moving rect would land at left=502, parent left at 500 → snap to 500
        val moving = Rect(502f, 502f, 100f, 100f)
        val parent = Rect(500f, 500f, 1000f, 1000f)
        val result = calculateSnap(
            movingBounds = moving,
            targetBounds = emptyList(),
            parentRect = parent,
        )
        assertEquals(-2f, result.snapDelta.x, 0.0001f)
        assertEquals(-2f, result.snapDelta.y, 0.0001f)
    }

    @Test
    fun `equalDistributionSnapX kicks in when gaps are near-equal`() {
        // left target right edge at 0, right target left edge at 200, moving
        // currently at x=80 width=20 — gapL=80, gapR=100. equal would be 90 each.
        // deltaToEqual = (100-80)/2 = 10 → within threshold
        val left = Rect(-50f, 0f, 50f, 50f)   // right = 0
        val right = Rect(200f, 0f, 50f, 50f)  // left = 200
        val moving = Rect(80f, 0f, 20f, 50f)  // centerX = 90
        val result = equalDistributionSnapX(moving, listOf(left, right), threshold = 15f)
        assertEquals(10f, result.snapDelta.x, 0.0001f)
        // Three guides emitted: two distance markers + a centre marker
        assertEquals(3, result.guides.size)
        // The two outer ones carry distance == equalGap == 90
        val withDist = result.guides.mapNotNull { it.distance }
        withDist.forEach { assertEquals(90f, it, 0.0001f) }
    }

    @Test
    fun `equalDistributionSnapX returns NONE when no flanking targets`() {
        val moving = Rect(0f, 0f, 100f, 100f)
        val result = equalDistributionSnapX(moving, listOf(Rect(500f, 0f, 50f, 50f)))
        assertEquals(SnapResult.NONE, result)
    }

    @Test
    fun `distance is populated on edge-aligned guides`() {
        // Target right at 100, moving left at 105 → snap delta -5, gap 0 after snap
        val moving = Rect(105f, 0f, 50f, 50f)
        val target = Rect(0f, 0f, 100f, 50f)
        val result = calculateSnap(moving, listOf(target), threshold = 10f)
        // After snap, left of moving == right of target → distance = 0; guide present
        assertTrue(result.guides.isNotEmpty())
        // Distance is computed from the PRE-snap rects, which is fine for display
        // (Figma shows the gap that's about to vanish).
        val gv = result.guides.first { it.axis == SnapAxis.VERTICAL }
        assertNotNull(gv.distance)
    }

    @Test
    fun `pixelSnap rounds when enabled, no-op otherwise`() {
        assertEquals(10f, pixelSnap(10.4f, enabled = true), 0.0001f)
        assertEquals(11f, pixelSnap(10.6f, enabled = true), 0.0001f)
        assertEquals(10.4f, pixelSnap(10.4f, enabled = false), 0.0001f)
    }

    @Test
    fun `ruler step adapts so labels stay readable across zoom`() {
        // At zoom 1, a 60-pixel target means step >= 60 → next nice value 100 (since 1·100>=60)
        // … or actually the loop walks 1,2,5 of magnitude 10 → 10,20,50 all < 60 → fallback 100.
        assertEquals(100f, chooseMajorStep(1f), 0.0001f)
        // At zoom 0.1 the screen is 10× smaller; need step ≥ 600 canvas → 1000 (10·100)
        assertEquals(1000f, chooseMajorStep(0.1f), 0.0001f)
    }
}
