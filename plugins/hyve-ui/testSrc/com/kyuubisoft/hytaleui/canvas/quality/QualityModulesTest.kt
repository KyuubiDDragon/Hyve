// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.quality

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityModulesTest {

    @Test
    fun `contrast pure white on pure black returns 21`() {
        val r = ContrastCheck.ratio(0xFFFFFF, 0x000000)
        // WCAG canonical: white vs black = 21
        assertEquals(21.0, r, 0.01)
    }

    @Test
    fun `contrast identical colours returns 1`() {
        assertEquals(1.0, ContrastCheck.ratio(0x808080, 0x808080), 0.001)
    }

    @Test
    fun `rate maps to AA at 4_5 ratio`() {
        // #767676 on white is ~4.54 — exactly on the AA threshold
        val rating = ContrastCheck.rate(0x767676, 0xFFFFFF)
        assertTrue("expected AA or AAA, got $rating", rating != ContrastCheck.Rating.FAIL)
    }

    @Test
    fun `parseHex accepts 3 6 and 8-digit forms`() {
        assertEquals(0xFFFFFF, ContrastCheck.parseHex("#FFF"))
        assertEquals(0xAABBCC, ContrastCheck.parseHex("#aabbcc"))
        assertEquals(0xAABBCC, ContrastCheck.parseHex("#aabbcc80"))  // alpha stripped
    }

    @Test
    fun `parseHex returns null on garbage`() {
        assertEquals(null, ContrastCheck.parseHex(""))
        assertEquals(null, ContrastCheck.parseHex("not a color"))
        assertEquals(null, ContrastCheck.parseHex("#GG"))
    }

    @Test
    fun `pseudo locale OFF returns text unchanged`() {
        assertEquals("Hello", PseudoLocale.apply("Hello", PseudoLocale.Mode.OFF))
    }

    @Test
    fun `pseudo locale EXPAND pads about 40 percent longer`() {
        val out = PseudoLocale.apply("Submit", PseudoLocale.Mode.EXPAND)
        assertTrue(out.length > "Submit".length)
        assertTrue(out.contains("Submit"))
    }

    @Test
    fun `pseudo locale ACCENT swaps base letters with diacritics`() {
        val out = PseudoLocale.apply("Cancel", PseudoLocale.Mode.ACCENT)
        assertTrue(out.contains('é') || out.contains('á'))
    }

    @Test
    fun `pitfall registry parses a simple ruleset`() {
        val json = """
            {"rules": [
              {"id":"x","pattern":"foo","message":"bar"}
            ]}
        """.trimIndent()
        val rules = PitfallRegistry.parse(json)
        assertEquals(1, rules.size)
        assertEquals("x", rules.first().id)
    }

    @Test
    fun `pitfall registry check fires on every match`() {
        val rules = listOf(
            com.kyuubisoft.hytaleui.parser.PitfallRegistry.Rule(
                id = "demo", pattern = "BAD", message = "no"
            )
        )
        val issues = PitfallRegistry.check("xxx BAD yyy BAD zzz", rules)
        assertEquals(2, issues.size)
        assertEquals(4, issues[0].startOffset)
    }
}

// Aliases so the test can import the canvas-quality package and still call into
// parser/PitfallRegistry without the longer fully-qualified prefix.
private object PitfallRegistry {
    val parse = com.kyuubisoft.hytaleui.parser.PitfallRegistry::parse
    fun check(src: String, rules: List<com.kyuubisoft.hytaleui.parser.PitfallRegistry.Rule>) =
        com.kyuubisoft.hytaleui.parser.PitfallRegistry.check(src, rules)
}
