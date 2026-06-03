// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.parser

import com.kyuubisoft.hytaleui.parser.HytalePitfallChecker.Severity
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

/**
 * Coverage for every Hytale crash-pattern in the catalogue. Each test
 * fixture is a minimal `.ui` snippet that triggers exactly one rule.
 */
class HytalePitfallCheckerTest {

    @Test
    fun `HorizontalAlignment Left is flagged with a Start quick-fix`() {
        val src = """Label { HorizontalAlignment: Left; }"""
        val issue = HytalePitfallChecker.check(src).single()
        assertThat(issue.ruleId).isEqualTo("horiz-align-invalid")
        assertThat(issue.severity).isEqualTo(Severity.ERROR)
        assertThat(issue.quickFix).isEqualTo("Start")
        // The flagged range covers exactly the token `Left`
        assertThat(src.substring(issue.startOffset, issue.endOffset)).isEqualTo("Left")
    }

    @Test
    fun `HorizontalAlignment Right is flagged with End quick-fix`() {
        val src = """Label { HorizontalAlignment: Right; }"""
        val issue = HytalePitfallChecker.check(src).single()
        assertThat(issue.quickFix).isEqualTo("End")
    }

    @Test
    fun `HorizontalAlignment Center is accepted`() {
        val src = """Label { HorizontalAlignment: Center; }"""
        assertThat(HytalePitfallChecker.check(src)).isEmpty()
    }

    @Test
    fun `VerticalAlignment Top crashes the parser - flagged with Start quick-fix`() {
        val src = """Label { VerticalAlignment: Top; }"""
        val issue = HytalePitfallChecker.check(src).single()
        assertThat(issue.ruleId).isEqualTo("vert-align-invalid")
        assertThat(issue.quickFix).isEqualTo("Start")
    }

    @Test
    fun `LayoutMode LeftCenter is flagged with LeftCenterWrap quick-fix`() {
        val src = """Group { LayoutMode: LeftCenter; }"""
        val issue = HytalePitfallChecker.check(src).single()
        assertThat(issue.ruleId).isEqualTo("layout-mode-unknown")
        assertThat(issue.quickFix).isEqualTo("LeftCenterWrap")
    }

    @Test
    fun `LayoutMode TopScrolling is in the whitelist`() {
        val src = """Group { LayoutMode: TopScrolling; }"""
        assertThat(HytalePitfallChecker.check(src)).isEmpty()
    }

    @Test
    fun `AssetImage widget is flagged as unsupported`() {
        val src = """AssetImage #Foo { Source: "x.png"; }"""
        val issue = HytalePitfallChecker.check(src).single()
        assertThat(issue.ruleId).isEqualTo("widget-blacklist-assetimage")
        assertThat(issue.severity).isEqualTo(Severity.ERROR)
    }

    @Test
    fun `TextInput is flagged with TextField replacement`() {
        val src = """TextInput { }"""
        val issue = HytalePitfallChecker.check(src).single()
        assertThat(issue.ruleId).isEqualTo("widget-blacklist-textinput")
        assertThat(issue.quickFix).isEqualTo("TextField")
    }

    @Test
    fun `PrimaryButtonStyle macro is flagged with Default replacement`() {
        val src = """Button { Style: @PrimaryButtonStyle; }"""
        val issue = HytalePitfallChecker.check(src).single()
        assertThat(issue.ruleId).isEqualTo("macro-blacklist-primarybuttonstyle")
        assertThat(issue.quickFix).isEqualTo("@DefaultButtonStyle")
    }

    @Test
    fun `Anchor CenterX is flagged`() {
        val src = """Group { Anchor: (CenterX: 50, Width: 100, Height: 50); }"""
        val issue = HytalePitfallChecker.check(src).single { it.ruleId == "anchor-key-unknown" }
        assertThat(issue.severity).isEqualTo(Severity.ERROR)
        assertThat(src.substring(issue.startOffset, issue.endOffset)).isEqualTo("CenterX")
    }

    @Test
    fun `legacy alpha-float color form is flagged with RRGGBBAA quick-fix`() {
        val src = """Group { Background: #ff0000(0.5); }"""
        val issue = HytalePitfallChecker.check(src).single()
        assertThat(issue.ruleId).isEqualTo("color-opacity-float-form")
        assertThat(issue.quickFix).isEqualTo("#ff00007f")
    }

    @Test
    fun `RRGGBBAA color form is accepted`() {
        val src = """Group { Background: #ff00007f; }"""
        assertThat(HytalePitfallChecker.check(src)).isEmpty()
    }

    @Test
    fun `pitfalls inside line comments are ignored`() {
        val src = """
            // Background: #ff0000(0.5);   <-- example only
            Group { Background: #00ff00ff; }
        """.trimIndent()
        assertThat(HytalePitfallChecker.check(src)).isEmpty()
    }

    @Test
    fun `pitfalls inside block comments are ignored`() {
        val src = """
            /* TODO once we can:
               HorizontalAlignment: Left;
            */
            Label { HorizontalAlignment: Start; }
        """.trimIndent()
        assertThat(HytalePitfallChecker.check(src)).isEmpty()
    }

    @Test
    fun `multiple pitfalls in one file are all reported`() {
        val src = """
            Group {
                LayoutMode: LeftCenter;
                HorizontalAlignment: Left;
            }
            Label { VerticalAlignment: Top; }
        """.trimIndent()
        val issues = HytalePitfallChecker.check(src)
        assertThat(issues.map { it.ruleId }).containsExactlyInAnyOrder(
            "layout-mode-unknown",
            "horiz-align-invalid",
            "vert-align-invalid"
        )
    }

    @Test
    fun `offsetToLineCol returns 1-based row and column`() {
        val src = "Group {\n  HorizontalAlignment: Left;\n}"
        val issue = HytalePitfallChecker.check(src).single()
        val (line, col) = HytalePitfallChecker.offsetToLineCol(src, issue.startOffset)
        assertThat(line).isEqualTo(2)
        assertThat(col).isGreaterThanOrEqualTo(1)
    }
}
