// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.exporter

import com.kyuubisoft.hytaleui.core.result.Result
import com.kyuubisoft.hytaleui.parser.UIParser
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round-trip regressions for the two bugs the user reported in the wild:
 *  1. `Button` element written by the user was rewritten to `TextButton`
 *     on save (the abstraction layer's reverse mapping fired unconditionally).
 *  2. `Style: ButtonStyle(Default: (...))` lost its `ButtonStyle` wrapper —
 *     `PropertyValue.Tuple` didn't carry the type-constructor name, so the
 *     exporter only saw the bare tuple and emitted `Style: (Default: (...))`,
 *     which Hytale rejects with "Could not find document".
 *
 * Both must round-trip byte-for-byte (modulo formatting whitespace).
 */
class ButtonAndStyleWrapperRoundtripTest {

    private val exporter = UIExporter()

    private fun roundtrip(source: String): String {
        val parsed = when (val r = UIParser(source).parse()) {
            is Result.Success -> r.value
            is Result.Failure -> error("Parse failed: ${r.error}")
        }
        return when (val r = exporter.export(parsed)) {
            is Result.Success -> r.value
            is Result.Failure -> error("Export failed: ${r.error}")
        }
    }

    @Test
    fun `literal Button element keeps its type on export`() {
        val source = """
            Button #SubmitBtn {
              Text: "Submit";
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue(
            "Button should not be rewritten to TextButton. Got:\n$out",
            out.contains("Button #SubmitBtn") && !out.contains("TextButton")
        )
    }

    @Test
    fun `literal TextButton round-trips back to TextButton`() {
        val source = """
            TextButton #FooterBtn {
              Text: "Footer";
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue(
            "TextButton must round-trip to TextButton. Got:\n$out",
            out.contains("TextButton #FooterBtn")
        )
    }

    @Test
    fun `ButtonStyle wrapper survives round-trip`() {
        val source = """
            Button #Submit {
              Style: ButtonStyle(Default: (TextColor: #ffffff), Hover: (TextColor: #aaaaaa));
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue(
            "ButtonStyle(...) wrapper must be preserved. Got:\n$out",
            out.contains("ButtonStyle(")
        )
        // Strip whitespace for the comparison so formatter line-wraps don't fail us
        assertTrue(out.replace("\\s".toRegex(), "").contains("ButtonStyle(Default:(TextColor:#ffffff)"))
    }

    @Test
    fun `PatchStyle wrapper survives round-trip`() {
        val source = """
            Group #Panel {
              Background: PatchStyle(TexturePath: "panel.png", Border: 8);
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue(
            "PatchStyle(...) wrapper must be preserved. Got:\n$out",
            out.contains("PatchStyle(")
        )
    }
}
