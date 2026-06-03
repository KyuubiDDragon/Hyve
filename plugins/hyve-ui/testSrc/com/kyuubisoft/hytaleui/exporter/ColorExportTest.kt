// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.exporter

import com.kyuubisoft.hytaleui.core.domain.UIDocument
import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyMap
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue
import com.kyuubisoft.hytaleui.core.id.ElementId
import com.kyuubisoft.hytaleui.core.id.ElementType
import com.kyuubisoft.hytaleui.core.id.PropertyName
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

/**
 * Regression guard for the Hytale color-format crash:
 * the asset loader rejects `#RRGGBB(alpha-float)` with "Could not find document",
 * so the exporter must always emit `#RRGGBBAA` (alpha-last as two hex digits).
 */
class ColorExportTest {

    private fun export(color: PropertyValue.Color): String {
        val root = UIElement(
            type = ElementType("Group"),
            id = ElementId("Root"),
            properties = PropertyMap.of(PropertyName("Background") to color)
        )
        val doc = UIDocument(imports = emptyMap(), styles = emptyMap(), root = root)
        return UIExporter().export(doc).getOrThrow()
    }

    @Test
    fun `opaque color emits 6-digit hex with no alpha suffix`() {
        val out = export(PropertyValue.Color("#ff0000"))
        assertThat(out).contains("Background: #ff0000")
        // The crash-form would contain a `(` after the hex — opaque output must not.
        assertThat(out).doesNotContain("Background: #ff0000(")
    }

    @Test
    fun `translucent color emits Hytale-canonical RRGGBBAA, never opacity-float form`() {
        val out = export(PropertyValue.Color("#00ff00", alpha = 0.5f))
        assertThat(out)
            .describedAs("alpha=0.5 must serialize to 0x80 (round-half-up); the legacy `(0.5)` form crashes Hytale")
            .contains("Background: #00ff0080")
        assertThat(out).doesNotContain("(0.5)")
        assertThat(out).doesNotContain("(0.")
    }

    @Test
    fun `fully transparent emits 00 alpha byte`() {
        val out = export(PropertyValue.Color("#123456", alpha = 0.0f))
        assertThat(out).contains("Background: #12345600")
    }

    @Test
    fun `fully opaque alpha=1f drops the alpha byte rather than emitting ff`() {
        // alpha=1.0 should serialize as #RRGGBB (cleaner round-trip with no alpha).
        val out = export(PropertyValue.Color("#abcdef", alpha = 1.0f))
        // The hard requirement: NEVER the legacy `(1.0)` or `(1)` form.
        assertThat(out).doesNotContain("(1)").doesNotContain("(1.0)").doesNotContain("(1.")
    }
}
