// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.colorpicker

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EyedropperTest {

    @After
    fun reset() {
        Eyedropper.cancel()
    }

    @Test
    fun `arm sets isArmed`() {
        assertFalse(Eyedropper.isArmed)
        val armed = Eyedropper.arm {}
        assertTrue(armed)
        assertTrue(Eyedropper.isArmed)
    }

    @Test
    fun `second arm while armed returns false and leaves first callback`() {
        var picked: String? = null
        Eyedropper.arm { picked = it }
        val secondArm = Eyedropper.arm { picked = "wrong" }
        assertFalse(secondArm)
        Eyedropper.report("#aabbcc")
        assertEquals("#aabbcc", picked)
    }

    @Test
    fun `report forwards hex and disarms`() {
        var picked: String? = null
        Eyedropper.arm { picked = it }
        Eyedropper.report("#deadbe")
        assertEquals("#deadbe", picked)
        assertFalse(Eyedropper.isArmed)
    }

    @Test
    fun `cancel disarms without firing callback`() {
        var picked: String? = null
        Eyedropper.arm { picked = it }
        Eyedropper.cancel()
        assertFalse(Eyedropper.isArmed)
        assertNull(picked)
        // Subsequent report is no-op
        Eyedropper.report("#ffffff")
        assertNull(picked)
    }
}
