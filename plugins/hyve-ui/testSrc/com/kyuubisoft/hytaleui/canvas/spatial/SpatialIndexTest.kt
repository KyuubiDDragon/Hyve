// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.spatial

import com.kyuubisoft.hytaleui.rendering.layout.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialIndexTest {

    @Test
    fun `empty index returns empty hits`() {
        val ix = SpatialIndex<String>()
        assertTrue(ix.isEmpty())
        assertEquals(emptyList<String>(), ix.query(10f, 10f))
    }

    @Test
    fun `query returns the indexed item whose rect contains the point`() {
        val ix = SpatialIndex<String>()
        ix.insert("a", Rect(0f, 0f, 100f, 100f))
        ix.insert("b", Rect(200f, 0f, 100f, 100f))
        assertEquals(listOf("a"), ix.query(50f, 50f))
        assertEquals(listOf("b"), ix.query(250f, 50f))
        assertEquals(emptyList<String>(), ix.query(150f, 150f))
    }

    @Test
    fun `query returns multiple items when their rects overlap the point`() {
        val ix = SpatialIndex<String>()
        ix.insert("outer", Rect(0f, 0f, 200f, 200f))
        ix.insert("inner", Rect(50f, 50f, 100f, 100f))
        val hits = ix.query(75f, 75f)
        assertTrue(hits.containsAll(listOf("outer", "inner")))
    }

    @Test
    fun `clear empties the index`() {
        val ix = SpatialIndex<String>()
        ix.insert("a", Rect(0f, 0f, 10f, 10f))
        assertEquals(1, ix.size())
        ix.clear()
        assertTrue(ix.isEmpty())
        assertEquals(emptyList<String>(), ix.query(5f, 5f))
    }

    @Test
    fun `rect spanning multiple buckets is hit-tested correctly`() {
        // bucketSize = 64; rect from (0,0) → (200,200) spans 4×4 buckets
        val ix = SpatialIndex<String>(bucketSize = 64f)
        ix.insert("wide", Rect(0f, 0f, 200f, 200f))
        for (x in listOf(10f, 80f, 150f, 199f)) {
            for (y in listOf(10f, 80f, 150f, 199f)) {
                assertEquals(listOf("wide"), ix.query(x, y))
            }
        }
        // Outside the rect → empty
        assertEquals(emptyList<String>(), ix.query(201f, 80f))
    }
}
