# UI Rendering Parity Implementation Plan

> **For agentic workers:** REQUIRED: Use superpowers:subagent-driven-development (if subagents available) or superpowers:executing-plans to implement this plan. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix layout rendering of template-based .ui files by parsing Hytale's `Horizontal`/`Vertical` anchor fill directives and ensuring export round-trip fidelity.

**Architecture:** `Horizontal: N` and `Vertical: N` in anchor tuples are fill-parent directives (N is a ratio, 1 = 100%). They are parsed as `AnchorDimension.Relative` and stored in the existing `width`/`height` fields. The exporter uses `fieldOrder` to emit them back as `Horizontal`/`Vertical` with raw ratio formatting. No new data model types needed.

**Tech Stack:** Kotlin, JUnit 4, AssertJ, Gradle

**Spec:** `docs/superpowers/specs/2026-03-20-ui-rendering-parity-design.md`

---

## Chunk 1: Anchor Parsing

### Task 1: UIParser — Gate + Fill Dimension Parsing

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/parser/UIParser.kt` (lines 1234-1288)
- Test: `plugins/hyve-ui/testSrc/com/hyve/ui/parser/UIParserAnchorFillTest.kt` (create)

- [ ] **Step 1: Write failing tests for Horizontal/Vertical anchor parsing**

Create `UIParserAnchorFillTest.kt`:

```kotlin
package com.hyve.ui.parser

import com.hyve.ui.core.domain.anchor.AnchorDimension
import com.hyve.ui.core.domain.properties.PropertyValue
import com.hyve.ui.core.result.Result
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
        // Mirrors StorageDrive.ui: Anchor: (Width: 358, Vertical: 1, Right: 16, Bottom: 8)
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
        // Height overrides Vertical
        assertThat(anchor.anchor.height).isEqualTo(AnchorDimension.Absolute(376f))
        assertThat(anchor.anchor.width).isEqualTo(AnchorDimension.Relative(1.0f))
    }

    @Test
    fun `fractional fill ratio produces correct Relative dimension`() {
        val anchor = parseFirstElementAnchor("Group { Anchor: (Horizontal: 0.5); }")
        assertThat(anchor).isNotNull
        assertThat(anchor!!.anchor.width).isEqualTo(AnchorDimension.Relative(0.5f))
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd hyve-plugin && bash gradlew test --tests "com.hyve.ui.parser.UIParserAnchorFillTest" -x :mcp-server:test --no-daemon`
Expected: FAIL — tuples with only Horizontal/Vertical are not recognized as anchors.

- [ ] **Step 3: Implement gate fix and fill dimension parsing**

In `UIParser.kt`, modify `isAnchorTuple` (line 1235) — expand anchorKeys to include fill directives:

```kotlin
private fun isAnchorTuple(entries: Map<String, PropertyValue>): Boolean {
    val anchorKeys = setOf("Left", "Top", "Right", "Bottom", "Width", "Height", "Horizontal", "Vertical")

    // Must have at least one anchor key
    if (!entries.keys.any { it in anchorKeys }) {
        return false
    }

    // All anchor values must be concrete (Number or Percent)
    for ((key, value) in entries) {
        if (key in anchorKeys) {
            when (value) {
                is PropertyValue.Number,
                is PropertyValue.Percent -> {}
                else -> return false
            }
        }
    }

    return true
}
```

In `UIParser.kt`, modify `parseAnchorFromTuple` (lines 1260-1288) — add fill dimension helper and priority logic:

```kotlin
private fun parseAnchorFromTuple(entries: Map<String, PropertyValue>): AnchorValue {
    fun getDimension(key: String): AnchorDimension? {
        return when (val value = entries[key]) {
            is PropertyValue.Percent -> AnchorDimension.Relative(value.ratio.toFloat())
            is PropertyValue.Number -> AnchorDimension.Absolute(value.value.toFloat())
            else -> null
        }
    }

    // Horizontal/Vertical are fill-parent directives: the value is a ratio (1 = 100%).
    // Unlike standard dimensions where bare numbers mean pixels, these are always relative.
    // Clamp to 0..1 since AnchorDimension.Relative requires it.
    fun getFillDimension(key: String): AnchorDimension? {
        return when (val value = entries[key]) {
            is PropertyValue.Number -> AnchorDimension.Relative(value.value.toFloat().coerceIn(0f, 1f))
            is PropertyValue.Percent -> AnchorDimension.Relative(value.ratio.toFloat().coerceIn(0f, 1f))
            else -> null
        }
    }

    val fieldOrder = entries.keys.toList()

    return AnchorValue(
        left = getDimension("Left"),
        top = getDimension("Top"),
        right = getDimension("Right"),
        bottom = getDimension("Bottom"),
        width = getDimension("Width") ?: getFillDimension("Horizontal"),
        height = getDimension("Height") ?: getFillDimension("Vertical"),
        fieldOrder = fieldOrder
    )
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd hyve-plugin && bash gradlew test --tests "com.hyve.ui.parser.UIParserAnchorFillTest" -x :mcp-server:test --no-daemon`
Expected: PASS

- [ ] **Step 5: Run full parser test suite for regressions**

Run: `cd hyve-plugin && bash gradlew test --tests "com.hyve.ui.parser.*" -x :mcp-server:test --no-daemon`
Expected: PASS (all existing tests still green)

- [ ] **Step 6: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/parser/UIParser.kt \
       plugins/hyve-ui/testSrc/com/hyve/ui/parser/UIParserAnchorFillTest.kt
git commit -m "feat: parse Horizontal/Vertical anchor fill directives in UIParser"
```

---

### Task 2: VariableAwareParser — Gate + Fill Dimension Parsing

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/parser/VariableAwareParser.kt` (lines 256-285)
- Modify: `plugins/hyve-ui/testSrc/com/hyve/ui/parser/VariableAwareParserTest.kt`

- [ ] **Step 1: Write failing test for deferred anchor conversion**

Append to `VariableAwareParserTest.kt`:

```kotlin
@Test
fun `tryConvertToAnchor handles Horizontal and Vertical fill directives`() {
    // Horizontal/Vertical in anchor tuples that were deferred during first pass
    // (e.g., because they contained expressions) should convert correctly.
    val source = """
        @H = 1;
        Group {
            Anchor: (Horizontal: @H, Top: 4);
        }
    """.trimIndent()
    val parser = VariableAwareParser.forSource(source)
    val result = parser.parse()
    assertThat(result).isInstanceOf(Result.Success::class.java)
    val doc = (result as Result.Success).value.document
    val anchor = doc.root.getProperty("Anchor") as? PropertyValue.Anchor
    assertThat(anchor).isNotNull
    assertThat(anchor!!.anchor.width).isEqualTo(AnchorDimension.Relative(1.0f))
    assertThat(anchor.anchor.top).isEqualTo(AnchorDimension.Absolute(4f))
}

@Test
fun `tryConvertToAnchor recognizes pure Vertical tuple`() {
    val source = """
        @V = 1;
        Group {
            Anchor: (Vertical: @V);
        }
    """.trimIndent()
    val parser = VariableAwareParser.forSource(source)
    val result = parser.parse()
    assertThat(result).isInstanceOf(Result.Success::class.java)
    val doc = (result as Result.Success).value.document
    val anchor = doc.root.getProperty("Anchor") as? PropertyValue.Anchor
    assertThat(anchor).isNotNull
    assertThat(anchor!!.anchor.height).isEqualTo(AnchorDimension.Relative(1.0f))
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd hyve-plugin && bash gradlew test --tests "com.hyve.ui.parser.VariableAwareParserTest" -x :mcp-server:test --no-daemon`
Expected: FAIL — tryConvertToAnchor gate rejects Horizontal/Vertical-only tuples.

- [ ] **Step 3: Implement gate fix and fill dimension parsing**

In `VariableAwareParser.kt`, modify `tryConvertToAnchor` (lines 256-285):

```kotlin
private fun tryConvertToAnchor(tuple: PropertyValue.Tuple): AnchorValue? {
    val anchorKeys = setOf("Left", "Top", "Right", "Bottom", "Width", "Height", "Horizontal", "Vertical")
    if (!tuple.values.keys.any { it in anchorKeys }) {
        return null
    }

    fun getDimension(key: String): AnchorDimension? {
        return when (val value = tuple.values[key]) {
            is PropertyValue.Number -> AnchorDimension.Absolute(value.value.toFloat())
            is PropertyValue.Percent -> AnchorDimension.Relative(value.ratio.toFloat())
            else -> null
        }
    }

    // Horizontal/Vertical are fill-parent directives: the value is a ratio (1 = 100%).
    fun getFillDimension(key: String): AnchorDimension? {
        return when (val value = tuple.values[key]) {
            is PropertyValue.Number -> AnchorDimension.Relative(value.value.toFloat())
            is PropertyValue.Percent -> AnchorDimension.Relative(value.ratio.toFloat())
            else -> null
        }
    }

    return AnchorValue(
        left = getDimension("Left"),
        top = getDimension("Top"),
        right = getDimension("Right"),
        bottom = getDimension("Bottom"),
        width = getDimension("Width") ?: getFillDimension("Horizontal"),
        height = getDimension("Height") ?: getFillDimension("Vertical"),
        fieldOrder = tuple.values.keys.toList()
    )
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd hyve-plugin && bash gradlew test --tests "com.hyve.ui.parser.VariableAwareParserTest" -x :mcp-server:test --no-daemon`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/parser/VariableAwareParser.kt \
       plugins/hyve-ui/testSrc/com/hyve/ui/parser/VariableAwareParserTest.kt
git commit -m "feat: parse Horizontal/Vertical anchor fill directives in VariableAwareParser"
```

---

## Chunk 2: Export Round-Trip + Verification

### Task 3: AnchorValue + UIExporter — Round-Trip Fidelity

`Horizontal: 1` parses to `width = Relative(1.0)` with `fieldOrder = ["Horizontal"]`. But `Relative(1.0).toString()` outputs `"100%"`, so exporting naively produces `Horizontal: 100%` instead of `Horizontal: 1`. Two fixes:

1. `AnchorValue.dimensionFor` must map "Horizontal" → width and "Vertical" → height
2. `UIExporter.formatAnchor` must do the same mapping and format fill ratios as plain numbers

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/core/domain/anchor/AnchorValue.kt` (line 24-32)
- Modify: `plugins/hyve-ui/src/com/hyve/ui/exporter/UIExporter.kt` (lines 654-675)
- Test: `plugins/hyve-ui/testSrc/com/hyve/ui/parser/UIParserAnchorFillTest.kt` (append)

- [ ] **Step 1: Write failing round-trip test**

Append to `UIParserAnchorFillTest.kt`:

```kotlin
@Test
fun `round-trip preserves Horizontal and Vertical field names`() {
    val source = "Group {\n  Anchor: (Vertical: 1, Horizontal: 1, Height: 376);\n}"
    val parser = UIParser(source)
    val parseResult = parser.parse()
    assertThat(parseResult).isInstanceOf(Result.Success::class.java)
    val doc = (parseResult as Result.Success).value

    val exporter = com.hyve.ui.exporter.UIExporter()
    val exportResult = exporter.export(doc)
    assertThat(exportResult).isInstanceOf(Result.Success::class.java)
    val exported = (exportResult as Result.Success).value

    // Verify the exported text contains Vertical and Horizontal, not Width/Height replacements
    assertThat(exported).contains("Vertical: 1")
    assertThat(exported).contains("Horizontal: 1")
    assertThat(exported).contains("Height: 376")
    // Should NOT contain percentage form
    assertThat(exported).doesNotContain("100%")
}

@Test
fun `round-trip preserves simple Vertical 1 anchor`() {
    val source = "Group {\n  Anchor: (Vertical: 1);\n}"
    val parser = UIParser(source)
    val parseResult = parser.parse()
    assertThat(parseResult).isInstanceOf(Result.Success::class.java)
    val doc = (parseResult as Result.Success).value

    val exporter = com.hyve.ui.exporter.UIExporter()
    val exportResult = exporter.export(doc)
    assertThat(exportResult).isInstanceOf(Result.Success::class.java)
    val exported = (exportResult as Result.Success).value

    assertThat(exported).contains("Vertical: 1")
    assertThat(exported).doesNotContain("Height")
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd hyve-plugin && bash gradlew test --tests "com.hyve.ui.parser.UIParserAnchorFillTest" -x :mcp-server:test --no-daemon`
Expected: FAIL — exporter outputs "100%" or drops Horizontal/Vertical fields.

- [ ] **Step 3: Update AnchorValue.dimensionFor**

In `AnchorValue.kt`, modify `dimensionFor` (line 24-32):

```kotlin
/** Resolve a field name to its dimension value.
 *  NOTE: toString() uses this for debug output. For Horizontal/Vertical fields,
 *  Relative.toString() emits "100%" not "1" — use UIExporter for file serialization. */
private fun dimensionFor(field: String): AnchorDimension? = when (field) {
    "Left" -> left
    "Top" -> top
    "Right" -> right
    "Bottom" -> bottom
    "Width" -> width
    "Height" -> height
    "Horizontal" -> width
    "Vertical" -> height
    else -> null
}
```

- [ ] **Step 4: Update UIExporter.formatAnchor**

In `UIExporter.kt`, modify `formatAnchor` (lines 654-675):

```kotlin
private fun formatAnchor(anchor: PropertyValue.Anchor): String {
    val anchorValue = anchor.anchor

    val order = if (anchorValue.fieldOrder.isNotEmpty()) anchorValue.fieldOrder
                else listOf("Left", "Top", "Right", "Bottom", "Width", "Height")

    val fillFields = setOf("Horizontal", "Vertical")

    val entries = order.mapNotNull { field ->
        val dim = when (field) {
            "Left" -> anchorValue.left
            "Top" -> anchorValue.top
            "Right" -> anchorValue.right
            "Bottom" -> anchorValue.bottom
            "Width" -> anchorValue.width
            "Height" -> anchorValue.height
            "Horizontal" -> anchorValue.width
            "Vertical" -> anchorValue.height
            else -> null
        }
        dim?.let { d ->
            // Horizontal/Vertical are fill ratios written as plain numbers (e.g., "1"),
            // not as percentages (e.g., "100%"). Format them using the raw ratio value.
            val formatted = if (field in fillFields && d is AnchorDimension.Relative) {
                val ratio = d.ratio
                if (ratio % 1.0f == 0.0f) ratio.toInt().toString() else ratio.toString()
            } else {
                d.toString()
            }
            "$field: $formatted"
        }
    }

    return "(${entries.joinToString(", ")})"
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `cd hyve-plugin && bash gradlew test --tests "com.hyve.ui.parser.UIParserAnchorFillTest" -x :mcp-server:test --no-daemon`
Expected: PASS

- [ ] **Step 6: Run full test suite for regressions**

Run: `cd hyve-plugin && bash gradlew test -x :mcp-server:test --no-daemon`
Expected: PASS (all tests green)

- [ ] **Step 7: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/core/domain/anchor/AnchorValue.kt \
       plugins/hyve-ui/src/com/hyve/ui/exporter/UIExporter.kt \
       plugins/hyve-ui/testSrc/com/hyve/ui/parser/UIParserAnchorFillTest.kt
git commit -m "feat: export round-trip fidelity for Horizontal/Vertical anchor fields"
```

---

### Task 4: Asset Loading Verification

Template backgrounds like `Common/ContainerPatch.png` need to resolve from the vanilla assets. The AssetLoader already includes `Client/Data/Game/Interface/` as a search prefix. This task verifies it works at runtime.

**Files:**
- No code changes expected (verify only)

- [ ] **Step 1: Open a vanilla .ui file that uses @DecoratedContainer in the Hyve editor**

Open any vanilla dialog file (e.g., `FeedbackDialog.ui` from the game's Interface directory) in the Hyve editor. Check:
- Does the container background texture (ContainerPatch.png) load and display?
- Does the header background (ContainerHeader.png) load?

- [ ] **Step 2: If textures load — no changes needed, skip to commit**

- [ ] **Step 3: If textures do NOT load — investigate AssetLoader path resolution**

Check `AssetLoader.kt` lines 126-127 and 156 for the Interface directory search prefixes. The texture path `Common/ContainerPatch.png` should resolve to `Client/Data/Game/Interface/Common/ContainerPatch.png` in the assets ZIP. If the path construction is wrong, fix and add a test.

- [ ] **Step 4: Commit verification result**

```bash
git commit --allow-empty -m "chore: verify asset loading for template textures (no code changes needed)"
```
