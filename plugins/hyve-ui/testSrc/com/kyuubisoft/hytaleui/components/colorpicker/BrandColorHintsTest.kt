// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.colorpicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BrandColorHintsTest {

    @Test
    fun `exact match returns the brand`() {
        val match = BrandColorHints.suggest("#FFB400")
        assertNotNull(match)
        assertEquals("@AccentColor", match!!.name)
    }

    @Test
    fun `near match within threshold returns the closest brand`() {
        // #FFB000 vs #FFB400 → channel-deltas (0,4,0), distance = 4
        val match = BrandColorHints.suggest("#FFB000")
        assertNotNull(match)
        assertEquals("@AccentColor", match!!.name)
    }

    @Test
    fun `far colour returns null`() {
        // pure cyan is far from every brand entry
        assertNull(BrandColorHints.suggest("#00FFFF"))
    }

    @Test
    fun `alpha suffix is ignored when matching`() {
        // accent colour with 50% alpha — still matches the RGB
        val match = BrandColorHints.suggest("#FFB40080")
        assertNotNull(match)
        assertEquals("@AccentColor", match!!.name)
    }

    @Test
    fun `legacy float-form alpha is also ignored`() {
        val match = BrandColorHints.suggest("#FFB400(0.5)")
        assertNotNull(match)
        assertEquals("@AccentColor", match!!.name)
    }

    @Test
    fun `short hex form is expanded before matching`() {
        // #FFF expands to #FFFFFF, well outside any brand threshold
        assertNull(BrandColorHints.suggest("#FFF"))
    }

    @Test
    fun `garbage input returns null instead of throwing`() {
        assertNull(BrandColorHints.suggest("not a colour"))
        assertNull(BrandColorHints.suggest("#GGG"))
        assertNull(BrandColorHints.suggest(""))
    }
}
