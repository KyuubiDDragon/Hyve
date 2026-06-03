// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.exporter

import com.kyuubisoft.hytaleui.core.result.Result
import com.kyuubisoft.hytaleui.parser.UIParser
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round-trip regressions for the additional bugs the parser/exporter audit
 * surfaced:
 *  - `$Common.@Theme.@DarkButton` was collapsed to `$Common.@DarkButton`
 *    (multi-segment VariableRef truncation).
 *  - `BottomScrolling` / `RightScrolling` round-tripped to `TopScrolling` /
 *    `LeftScrolling` (ScrollView abstraction asymmetry).
 *  - Top-level comments authored between two style definitions migrated to
 *    the top of the file on save (CommentPosition always `FileHeader`).
 */
class RoundtripExtrasTest {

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
    fun `multi-segment variable reference preserves every step`() {
        val source = """
            ${'$'}Common = "Common.ui";

            Group #Main {
                Style: ${'$'}Common.@Theme.@DarkButton;
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue(
            "Multi-segment ref must keep both @Theme and @DarkButton. Got:\n$out",
            out.contains("\$Common.@Theme.@DarkButton")
        )
    }

    @Test
    fun `single-segment variable reference still emits as import-style`() {
        val source = """
            ${'$'}Common = "Common.ui";

            Group #Main {
                Style: ${'$'}Common.@HeaderStyle;
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue(
            "Single-segment ref must round-trip unchanged. Got:\n$out",
            out.contains("\$Common.@HeaderStyle")
        )
    }

    @Test
    fun `BottomScrolling layout mode survives round-trip`() {
        val source = """
            Group #List {
                LayoutMode: BottomScrolling;
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue(
            "BottomScrolling must round-trip, not collapse to TopScrolling. Got:\n$out",
            out.contains("BottomScrolling") && !out.contains("TopScrolling")
        )
    }

    @Test
    fun `RightScrolling layout mode survives round-trip`() {
        val source = """
            Group #Row {
                LayoutMode: RightScrolling;
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue(
            "RightScrolling must round-trip, not collapse to LeftScrolling. Got:\n$out",
            out.contains("RightScrolling") && !out.contains("LeftScrolling")
        )
    }

    @Test
    fun `comment between two top-level styles stays between them`() {
        val source = """
            @First = (FontSize: 14);
            // Comment about Second
            @Second = (FontSize: 16);

            Group #Main {
            }
        """.trimIndent()
        val out = roundtrip(source)
        val firstIdx = out.indexOf("@First")
        val commentIdx = out.indexOf("// Comment about Second")
        val secondIdx = out.indexOf("@Second")
        assertTrue("Comment must survive round-trip. Got:\n$out", commentIdx >= 0)
        assertTrue(
            "Comment must land between @First and @Second, not at the top. Got:\n$out",
            firstIdx < commentIdx && commentIdx < secondIdx
        )
    }

    @Test
    fun `corrupted file from old plugin auto-heals to LayoutMode on next save`() {
        // Earlier KyuubiSoftHytaleUI / Hyve releases corrupted .ui files by
        // writing two phantasy properties in place of `LayoutMode`. The user
        // hand-fixed the file in-place; on next visual-editor save the
        // plugin must heal the corruption (re-emit `LayoutMode`) instead of
        // silently passing the rotten properties through.
        val source = """
            Group #RecipeList {
                Orientation: Vertical;
                _originalLayoutMode: TopScrolling;
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue("Healed LayoutMode missing. Got:\n$out", out.contains("LayoutMode: TopScrolling"))
        assertTrue("Bogus Orientation still present. Got:\n$out", !out.contains("Orientation:"))
        assertTrue("Bogus _originalLayoutMode still present. Got:\n$out", !out.contains("_originalLayoutMode"))
    }

    @Test
    fun `ScrollView round-trip never leaks editor-internal Orientation or _originalLayoutMode`() {
        // The exact bug a user reported in the wild: opening a .ui in the
        // visual editor and saving it produced `Orientation: Vertical;
        // _originalLayoutMode: TopScrolling;` in place of the original
        // `LayoutMode: TopScrolling;`. Hytale rejects unknown properties
        // → silent parse fail → next-in-queue "Could not find document".
        val source = """
            Group #RecipeList {
                LayoutMode: TopScrolling;
            }
        """.trimIndent()
        val out = roundtrip(source)
        assertTrue("LayoutMode must survive. Got:\n$out", out.contains("LayoutMode: TopScrolling"))
        assertTrue("Orientation must NOT leak into output. Got:\n$out", !out.contains("Orientation:"))
        assertTrue("_originalLayoutMode must NEVER hit disk. Got:\n$out", !out.contains("_originalLayoutMode"))
    }

    @Test
    fun `comment before an element with id is preserved at that element`() {
        val source = """
            Group #Container {
            }
            // Comment before SubGroup
            Group #SubGroup {
            }
        """.trimIndent()
        val out = roundtrip(source)
        val commentIdx = out.indexOf("// Comment before SubGroup")
        val subIdx = out.indexOf("#SubGroup")
        val containerIdx = out.indexOf("#Container")
        assertTrue("Comment must survive. Got:\n$out", commentIdx >= 0)
        assertTrue(
            "Comment must land between Container and SubGroup. Got:\n$out",
            containerIdx < commentIdx && commentIdx < subIdx
        )
    }
}
