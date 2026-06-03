// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.dialogs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Asset2xFoldingTest {

    @Test
    fun `stripHiDpiSuffix removes exact @2x suffix before extension`() {
        assertEquals("Tex.png", Asset2xFolding.stripHiDpiSuffix("Tex@2x.png"))
        assertEquals("path/Tex.png", Asset2xFolding.stripHiDpiSuffix("path/Tex@2x.png"))
    }

    @Test
    fun `stripHiDpiSuffix leaves non-matching paths alone`() {
        assertEquals("Tex.png", Asset2xFolding.stripHiDpiSuffix("Tex.png"))
        // Must be exactly `@2x` immediately before the dot — `@2xish` is unrelated.
        assertEquals("Tex@2xish.png", Asset2xFolding.stripHiDpiSuffix("Tex@2xish.png"))
        // No extension → no change
        assertEquals("README", Asset2xFolding.stripHiDpiSuffix("README"))
    }

    @Test
    fun `fold collapses companion pairs and reports HiDPI`() {
        val folded = Asset2xFolding.fold(listOf("Tex.png", "Tex@2x.png", "Other.png"))
        assertEquals(2, folded.size)
        assertEquals("Tex.png", folded[0].basePath)
        assertTrue(folded[0].hasHiDpi)
        assertEquals("Other.png", folded[1].basePath)
        assertFalse(folded[1].hasHiDpi)
    }

    @Test
    fun `fold preserves first-occurrence order`() {
        val folded = Asset2xFolding.fold(listOf("B.png", "A@2x.png", "A.png", "C.png"))
        assertEquals(listOf("B.png", "A.png", "C.png"), folded.map { it.basePath })
    }

    @Test
    fun `standalone @2x without base shows as base with HiDPI`() {
        val folded = Asset2xFolding.fold(listOf("Solo@2x.png"))
        assertEquals(1, folded.size)
        assertEquals("Solo.png", folded[0].basePath)
        assertTrue(folded[0].hasHiDpi)
    }
}
