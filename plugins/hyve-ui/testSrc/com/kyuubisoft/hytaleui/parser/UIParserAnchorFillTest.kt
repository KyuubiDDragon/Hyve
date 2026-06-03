package com.kyuubisoft.hytaleui.parser

import com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue
import com.kyuubisoft.hytaleui.core.result.Result
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class UIParserAnchorFillTest {

    private fun parseFirstElementAnchor(source: String): PropertyValue.Anchor? {
        val parser = UIParser(source)
        val result = parser.parse()
        assertThat(result).isInstanceOf(Result.Success::class.java)
        val doc = (result as Result.Success).value
        return doc.root.getProperty("Anchor") as? PropertyValue.Anchor
    }

    @Test
    fun `Vertical 1 is recognized as anchor and produces Relative height`() {
        val anchor = parseFirstElementAnchor("Group { Anchor: (Vertical: 1); }")
        assertThat(anchor).isNotNull
        assertThat(anchor!!.anchor.height).isEqualTo(AnchorDimension.Relative(1.0f))
        assertThat(anchor.anchor.width).isNull()
    }

    @Test
    fun `Horizontal 1 is recognized as anchor and produces Relative width`() {
        val anchor = parseFirstElementAnchor("Group { Anchor: (Horizontal: 1); }")
        assertThat(anchor).isNotNull
        assertThat(anchor!!.anchor.width).isEqualTo(AnchorDimension.Relative(1.0f))
        assertThat(anchor.anchor.height).isNull()
    }

    @Test
    fun `Horizontal and Vertical together produce both Relative dimensions`() {
        val anchor = parseFirstElementAnchor("Group { Anchor: (Horizontal: 1, Vertical: 1); }")
        assertThat(anchor).isNotNull
        assertThat(anchor!!.anchor.width).isEqualTo(AnchorDimension.Relative(1.0f))
        assertThat(anchor.anchor.height).isEqualTo(AnchorDimension.Relative(1.0f))
    }

    @Test
    fun `explicit Width takes priority over Horizontal`() {
        val anchor = parseFirstElementAnchor("Group { Anchor: (Width: 358, Horizontal: 1); }")
        assertThat(anchor).isNotNull
        assertThat(anchor!!.anchor.width).isEqualTo(AnchorDimension.Absolute(358f))
    }

    @Test
    fun `explicit Height takes priority over Vertical`() {
        val anchor = parseFirstElementAnchor("Group { Anchor: (Height: 376, Vertical: 1); }")
        assertThat(anchor).isNotNull
        assertThat(anchor!!.anchor.height).isEqualTo(AnchorDimension.Absolute(376f))
    }

    @Test
    fun `Vertical with standard keys preserves all dimensions`() {
        val anchor = parseFirstElementAnchor(
            "Group { Anchor: (Width: 358, Vertical: 1, Right: 16, Bottom: 8); }"
        )
        assertThat(anchor).isNotNull
        assertThat(anchor!!.anchor.width).isEqualTo(AnchorDimension.Absolute(358f))
        assertThat(anchor.anchor.height).isEqualTo(AnchorDimension.Relative(1.0f))
        assertThat(anchor.anchor.right).isEqualTo(AnchorDimension.Absolute(16f))
        assertThat(anchor.anchor.bottom).isEqualTo(AnchorDimension.Absolute(8f))
    }

    @Test
    fun `fieldOrder preserves Horizontal and Vertical names`() {
        val anchor = parseFirstElementAnchor(
            "Group { Anchor: (Vertical: 1, Horizontal: 1, Height: 376); }"
        )
        assertThat(anchor).isNotNull
        assertThat(anchor!!.anchor.fieldOrder).containsExactly("Vertical", "Horizontal", "Height")
        assertThat(anchor.anchor.height).isEqualTo(AnchorDimension.Absolute(376f))
        assertThat(anchor.anchor.width).isEqualTo(AnchorDimension.Relative(1.0f))
    }

    @Test
    fun `fractional fill ratio produces correct Relative dimension`() {
        val anchor = parseFirstElementAnchor("Group { Anchor: (Horizontal: 0.5); }")
        assertThat(anchor).isNotNull
        assertThat(anchor!!.anchor.width).isEqualTo(AnchorDimension.Relative(0.5f))
    }

    @Test
    fun `round-trip preserves Horizontal and Vertical field names`() {
        val source = "Group {\n  Anchor: (Vertical: 1, Horizontal: 1, Height: 376);\n}"
        val parser = UIParser(source)
        val parseResult = parser.parse()
        assertThat(parseResult).isInstanceOf(Result.Success::class.java)
        val doc = (parseResult as Result.Success).value

        val exporter = com.kyuubisoft.hytaleui.exporter.UIExporter()
        val exportResult = exporter.export(doc)
        assertThat(exportResult).isInstanceOf(Result.Success::class.java)
        val exported = (exportResult as Result.Success).value

        assertThat(exported).contains("Vertical: 1")
        assertThat(exported).contains("Horizontal: 1")
        assertThat(exported).contains("Height: 376")
        assertThat(exported).doesNotContain("100%")
    }

    @Test
    fun `round-trip preserves simple Vertical 1 anchor`() {
        val source = "Group {\n  Anchor: (Vertical: 1);\n}"
        val parser = UIParser(source)
        val parseResult = parser.parse()
        assertThat(parseResult).isInstanceOf(Result.Success::class.java)
        val doc = (parseResult as Result.Success).value

        val exporter = com.kyuubisoft.hytaleui.exporter.UIExporter()
        val exportResult = exporter.export(doc)
        assertThat(exportResult).isInstanceOf(Result.Success::class.java)
        val exported = (exportResult as Result.Success).value

        assertThat(exported).contains("Vertical: 1")
        assertThat(exported).doesNotContain("Height")
    }
}
