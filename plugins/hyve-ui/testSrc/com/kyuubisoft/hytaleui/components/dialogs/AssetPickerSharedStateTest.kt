// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.dialogs

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssetPickerSharedStateTest {

    @After
    fun reset() {
        AssetPickerSharedState.clear()
    }

    @Test
    fun `pushRecent moves to front and dedups`() {
        AssetPickerSharedState.pushRecent(AssetPickerSharedState.Kind.TEXTURE, "Tex/A.png")
        AssetPickerSharedState.pushRecent(AssetPickerSharedState.Kind.TEXTURE, "Tex/B.png")
        AssetPickerSharedState.pushRecent(AssetPickerSharedState.Kind.TEXTURE, "Tex/A.png")
        val recent = AssetPickerSharedState.recent(AssetPickerSharedState.Kind.TEXTURE)
        assertEquals(listOf("Tex/A.png", "Tex/B.png"), recent)
    }

    @Test
    fun `recent caps at 16 entries`() {
        repeat(20) { i ->
            AssetPickerSharedState.pushRecent(AssetPickerSharedState.Kind.ASSET, "a$i.png")
        }
        assertEquals(16, AssetPickerSharedState.recent(AssetPickerSharedState.Kind.ASSET).size)
        // Newest first
        assertEquals("a19.png", AssetPickerSharedState.recent(AssetPickerSharedState.Kind.ASSET).first())
    }

    @Test
    fun `favorites toggle on and off`() {
        val k = AssetPickerSharedState.Kind.ITEM
        assertFalse(AssetPickerSharedState.isFavorite(k, "Sword"))
        AssetPickerSharedState.toggleFavorite(k, "Sword")
        assertTrue(AssetPickerSharedState.isFavorite(k, "Sword"))
        AssetPickerSharedState.toggleFavorite(k, "Sword")
        assertFalse(AssetPickerSharedState.isFavorite(k, "Sword"))
    }

    @Test
    fun `kinds are isolated`() {
        AssetPickerSharedState.pushRecent(AssetPickerSharedState.Kind.TEXTURE, "T")
        AssetPickerSharedState.pushRecent(AssetPickerSharedState.Kind.ITEM, "I")
        assertEquals(listOf("T"), AssetPickerSharedState.recent(AssetPickerSharedState.Kind.TEXTURE))
        assertEquals(listOf("I"), AssetPickerSharedState.recent(AssetPickerSharedState.Kind.ITEM))
        assertEquals(emptyList<String>(), AssetPickerSharedState.recent(AssetPickerSharedState.Kind.ASSET))
    }
}
