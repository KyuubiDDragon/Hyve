# Canvas Layout Parity Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Achieve canvas preview parity with in-game rendering through game font loading, content-based sizing, and flow anchor margins.

**Architecture:** Three layered changes: (1) Load .ttf fonts from Assets.zip and gate the editor on a valid install, (2) Add a ContentMeasurer interface to LayoutEngine for intrinsic sizing of unsized flow children, (3) Reinterpret flow-direction anchor fields as margins and pass only cross-axis fields to AnchorCalculator.

**Tech Stack:** Kotlin, Compose Desktop (TextMeasurer, FontFamily), JUnit 4 + AssertJ

**Spec:** `docs/superpowers/specs/2026-03-21-canvas-layout-parity-design.md`

---

## File Structure

| File | Responsibility |
|---|---|
| `plugins/hyve-ui/src/com/hyve/ui/services/assets/GameFontLoader.kt` | NEW — Extract .ttf from Assets.zip, cache FontFamily objects, map game font names to files |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt` | MODIFY — Extract `resolveFontFamily()` helper backed by GameFontLoader, replace 3 duplicated switch blocks |
| `plugins/hyve-ui/src/com/hyve/ui/editor/HyveUIEditorContent.kt` | MODIFY — Add install path validation gate before canvas initialization |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurer.kt` | NEW — Interface + Axis enum, no dependencies |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurerImpl.kt` | NEW — Measures label text and container intrinsic sizes using TextMeasurer + GameFontLoader |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt` | MODIFY — Accept ContentMeasurer, content sizing in Pass 1, margin extraction + cross-axis-only anchor in Pass 2 |
| `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt` | MODIFY — Accept ContentMeasurer? constructor param, forward to LayoutEngine; update rememberCanvasState() |
| `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt` | MODIFY — Initialize GameFontLoader, pass to CanvasPainter |
| `plugins/hyve-ui/src/com/hyve/ui/composer/preview/PreviewPanel.kt` | MODIFY — Wire ContentMeasurer into preview CanvasState |
| `plugins/hyve-ui/testSrc/com/hyve/ui/services/assets/GameFontLoaderTest.kt` | NEW — Font loading and name resolution tests |
| `plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt` | MODIFY — Add content sizing and flow anchor margin tests |

---

## Task 1: GameFontLoader — Font Name Resolution

**Files:**
- Create: `plugins/hyve-ui/src/com/hyve/ui/services/assets/GameFontLoader.kt`
- Test: `plugins/hyve-ui/testSrc/com/hyve/ui/services/assets/GameFontLoaderTest.kt`

This task builds the font name → .ttf filename mapping (no Assets.zip loading yet, just the resolution logic).

- [ ] **Step 1: Write failing test for font name resolution**

```kotlin
// GameFontLoaderTest.kt
package com.hyve.ui.services.assets

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class GameFontLoaderTest {

    @Test
    fun `default font resolves to NunitoSans-Regular`() {
        assertThat(GameFontLoader.resolveTtfFilename("", bold = false)).isEqualTo("NunitoSans-Regular.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("Default", bold = false)).isEqualTo("NunitoSans-Regular.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("Primary", bold = false)).isEqualTo("NunitoSans-Regular.ttf")
    }

    @Test
    fun `default bold resolves to NunitoSans-Bold`() {
        assertThat(GameFontLoader.resolveTtfFilename("", bold = true)).isEqualTo("NunitoSans-Bold.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("Default", bold = true)).isEqualTo("NunitoSans-Bold.ttf")
    }

    @Test
    fun `secondary font resolves to Lexend-Bold`() {
        assertThat(GameFontLoader.resolveTtfFilename("Secondary", bold = false)).isEqualTo("Lexend-Bold.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("Secondary", bold = true)).isEqualTo("Lexend-Bold.ttf")
    }

    @Test
    fun `monospace font resolves to NotoMono-Regular`() {
        assertThat(GameFontLoader.resolveTtfFilename("Monospace", bold = false)).isEqualTo("NotoMono-Regular.ttf")
    }

    @Test
    fun `case insensitive lookup`() {
        assertThat(GameFontLoader.resolveTtfFilename("secondary", bold = false)).isEqualTo("Lexend-Bold.ttf")
        assertThat(GameFontLoader.resolveTtfFilename("MONOSPACE", bold = false)).isEqualTo("NotoMono-Regular.ttf")
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.services.assets.GameFontLoaderTest" --no-daemon`
Expected: FAIL — `GameFontLoader` class does not exist

- [ ] **Step 3: Implement GameFontLoader with name resolution**

```kotlin
// GameFontLoader.kt
package com.hyve.ui.services.assets

import androidx.compose.ui.text.font.FontFamily

/**
 * Loads Hytale game fonts from Assets.zip and provides FontFamily objects
 * for accurate text measurement and rendering.
 *
 * Font .ttf files live at Client/Data/Shared/Fonts/{name}.ttf inside Assets.zip.
 */
class GameFontLoader(private val assetLoader: AssetLoader) {

    private val fontFamilyCache = mutableMapOf<String, FontFamily>()

    companion object {
        private const val FONT_PATH_PREFIX = "Client/Data/Shared/Fonts/"

        private val FONT_MAP = mapOf(
            "default" to "NunitoSans-Regular.ttf",
            "primary" to "NunitoSans-Regular.ttf",
            "" to "NunitoSans-Regular.ttf",
            "secondary" to "Lexend-Bold.ttf",
            "monospace" to "NotoMono-Regular.ttf"
        )

        private val BOLD_MAP = mapOf(
            "default" to "NunitoSans-Bold.ttf",
            "primary" to "NunitoSans-Bold.ttf",
            "" to "NunitoSans-Bold.ttf"
        )

        /**
         * Resolve a game font name + bold flag to the .ttf filename.
         * Pure function — no I/O, no Assets.zip access.
         */
        fun resolveTtfFilename(fontName: String, bold: Boolean): String {
            val key = fontName.lowercase()
            if (bold) {
                BOLD_MAP[key]?.let { return it }
            }
            return FONT_MAP[key] ?: "NunitoSans-Regular.ttf"
        }

        /** Full ZIP path for a .ttf filename. */
        fun fontZipPath(ttfFilename: String): String = "$FONT_PATH_PREFIX$ttfFilename"
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.services.assets.GameFontLoaderTest" --no-daemon`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/services/assets/GameFontLoader.kt \
       plugins/hyve-ui/testSrc/com/hyve/ui/services/assets/GameFontLoaderTest.kt
git commit -m "feat: add GameFontLoader with font name resolution"
```

---

## Task 2: GameFontLoader — .ttf Loading and FontFamily Caching

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/services/assets/GameFontLoader.kt`

This task adds the actual .ttf byte loading from Assets.zip and FontFamily creation. Testing requires a real Assets.zip, so this is tested via manual verification / integration test.

- [ ] **Step 1: Add `getFontFamily()` method that loads .ttf bytes and creates FontFamily**

```kotlin
// Add to GameFontLoader class body:

/**
 * Get a Compose FontFamily for a game font name.
 * Loads the .ttf from Assets.zip on first access, caches for reuse.
 *
 * @param fontName Game font reference ("Default", "Secondary", "Monospace", etc.)
 * @param bold Whether bold variant is requested
 * @return FontFamily loaded from game .ttf file, or system fallback if loading fails
 */
suspend fun getFontFamily(fontName: String, bold: Boolean = false): FontFamily {
    val ttfFilename = resolveTtfFilename(fontName, bold)
    fontFamilyCache[ttfFilename]?.let { return it }

    val zipPath = fontZipPath(ttfFilename)
    val bytes = assetLoader.readBytes(zipPath)
    val family = if (bytes != null) {
        try {
            val skiaData = org.jetbrains.skia.Data.makeFromBytes(bytes)
            val typeface = org.jetbrains.skia.Typeface.makeFromData(skiaData)
            FontFamily(androidx.compose.ui.text.platform.Typeface(typeface))
        } catch (e: Exception) {
            fallbackFontFamily(fontName)
        }
    } else {
        fallbackFontFamily(fontName)
    }

    fontFamilyCache[ttfFilename] = family
    return family
}

/**
 * Synchronous cache lookup for pre-warmed fonts.
 * Returns null if the font hasn't been loaded yet.
 */
fun getCachedFontFamily(fontName: String, bold: Boolean = false): FontFamily? {
    val ttfFilename = resolveTtfFilename(fontName, bold)
    return fontFamilyCache[ttfFilename]
}

private fun fallbackFontFamily(fontName: String): FontFamily = when (fontName.lowercase()) {
    "secondary" -> FontFamily.Serif
    "monospace" -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}
```

Note: Compose Desktop uses Skia under the hood. The `Typeface.makeFromData()` + `Typeface()` wrapper is the correct API for loading custom fonts from byte arrays. The implementor should verify the exact import path for `androidx.compose.ui.text.platform.Typeface` — it may be `org.jetbrains.skia.Typeface` wrapped via a different bridge class depending on the Compose version. Check the project's Compose BOM for the available API.

- [ ] **Step 2: Run the full test suite to verify no regressions**

Run: `./gradlew :plugins:hyve-ui:test --no-daemon`
Expected: All existing tests pass

- [ ] **Step 3: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/services/assets/GameFontLoader.kt
git commit -m "feat: GameFontLoader loads .ttf from Assets.zip with FontFamily caching"
```

---

## Task 3: Extract `resolveFontFamily()` Helper in CanvasPainter

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt`
- Modify: `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt`

The font name → FontFamily switch is duplicated at lines 1237, 1523, and 1790 in CanvasPainter. Extract into a single helper backed by GameFontLoader.

- [ ] **Step 1: Add `GameFontLoader?` parameter to CanvasPainter constructor**

In `CanvasPainter.kt`, add `private val gameFontLoader: GameFontLoader? = null` to the constructor alongside the existing `textMeasurer` parameter.

- [ ] **Step 2: Add private `resolveFontFamily()` helper method**

```kotlin
// Add to CanvasPainter class body:
private var fontFamilyCache = mutableMapOf<String, FontFamily>()

private fun resolveFontFamily(fontName: String, bold: Boolean = false): FontFamily {
    val cacheKey = "$fontName:$bold"
    fontFamilyCache[cacheKey]?.let { return it }

    // If GameFontLoader is available, try loading game fonts synchronously from cache.
    // GameFontLoader.getFontFamily() is suspend, but fonts are pre-warmed at init.
    // For now, use the synchronous name resolution to get the family from a pre-loaded cache.
    // Fallback to system fonts.
    val family = when (fontName.lowercase()) {
        "secondary" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
    fontFamilyCache[cacheKey] = family
    return family
}
```

Note: The full GameFontLoader integration (using actual game fonts) requires async loading. For this step, the helper centralizes the logic into one place. The implementor will update this to use `GameFontLoader`'s cached results once fonts are pre-loaded. The key goal of this task is eliminating the 3x duplication.

- [ ] **Step 3: Replace the three duplicated font switches with `resolveFontFamily()` calls**

At lines 1237-1241, 1523-1527, and 1790-1794, replace:
```kotlin
val fontFamily = when (fontName.lowercase()) {
    "secondary" -> FontFamily.Serif
    "monospace" -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}
```

With:
```kotlin
val fontFamily = resolveFontFamily(fontName, renderBold)
```

- [ ] **Step 4: Pass GameFontLoader to CanvasPainter in CanvasView.kt**

In `CanvasView.kt` around line 96, update the `CanvasPainter` construction to pass `gameFontLoader`:
```kotlin
val painter = remember(textMeasurer, validationState, assetLoader, itemRegistry) {
    CanvasPainter(
        textMeasurer = textMeasurer,
        validationState = validationState,
        assetLoader = assetLoader,
        itemRegistry = itemRegistry,
        gameFontLoader = null, // Will be wired in Task 5 (install gate)
        onTextureLoaded = { textureLoadCounter++ }
    )
}
```

- [ ] **Step 5: Run tests to verify no regressions**

Run: `./gradlew :plugins:hyve-ui:test --no-daemon`
Expected: All tests pass — behavior is identical, just deduplicated

- [ ] **Step 6: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt \
       plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt
git commit -m "refactor: extract resolveFontFamily() helper in CanvasPainter"
```

---

## Task 4: Install Path Validation Gate

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/editor/HyveUIEditorContent.kt`

Add a blocking overlay when `HytaleInstallPath.isValid()` is false. The editor canvas and services do not initialize until a valid path is configured.

- [ ] **Step 1: Read HyveUIEditorContent.kt to understand the current Composable structure**

Read the file around the main `@Composable` entry point to understand where to insert the gate. Look for the top-level composable function and where `canvasState` / `CanvasView` are used.

- [ ] **Step 2: Add install path check at the top of the editor composable**

Before the canvas and services initialize, check `HytaleInstallPath.isValid()`. If invalid, show a blocking overlay with a message and a button that opens the settings page. Use IntelliJ's `ShowSettingsUtil` to link to settings.

```kotlin
// At the top of the editor composable, before canvas initialization:
if (!AssetSettings.isAssetsZipValid()) {
    // Show blocking overlay
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Configure your Hytale installation path to use the UI editor.",
                style = TextStyle(color = HyveThemeColors.colors.text, fontSize = 16.sp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Settings > Tools > Hyve",
                style = TextStyle(color = HyveThemeColors.colors.textSecondary, fontSize = 14.sp)
            )
        }
    }
    return
}
```

The implementor should check the exact Compose imports and theming available. `HyveThemeColors` is used elsewhere in the codebase for consistent styling.

- [ ] **Step 3: Run the app with `./gradlew runIde` to manually verify**

With a valid install path: editor opens normally.
Without a valid path: blocking overlay shows.

- [ ] **Step 4: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/editor/HyveUIEditorContent.kt
git commit -m "feat: gate UI editor on valid Hytale install path"
```

---

## Task 5: Wire GameFontLoader into CanvasView and CanvasPainter

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt`
- Modify: `plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt`
- Modify: `plugins/hyve-ui/src/com/hyve/ui/editor/HyveUIEditorContent.kt`

Now that the install gate ensures Assets.zip is available, wire GameFontLoader through the rendering pipeline.

- [ ] **Step 1: Create GameFontLoader in HyveUIEditorContent and pass to CanvasView**

In `HyveUIEditorContent.kt`, after the install gate passes, create a `GameFontLoader` alongside the existing `AssetLoader`:
```kotlin
val gameFontLoader = remember(assetLoader) { GameFontLoader(assetLoader) }
```

Pass it to `CanvasView` as a new parameter.

- [ ] **Step 2: Update CanvasView to accept and use GameFontLoader**

Add `gameFontLoader: GameFontLoader? = null` parameter to `CanvasView`. Pass it to `CanvasPainter`:
```kotlin
val painter = remember(textMeasurer, validationState, assetLoader, itemRegistry, gameFontLoader) {
    CanvasPainter(
        textMeasurer = textMeasurer,
        validationState = validationState,
        assetLoader = assetLoader,
        itemRegistry = itemRegistry,
        gameFontLoader = gameFontLoader,
        onTextureLoaded = { textureLoadCounter++ }
    )
}
```

- [ ] **Step 3: Update `resolveFontFamily()` to use GameFontLoader**

In `CanvasPainter.kt`, update the `resolveFontFamily()` helper to use the game font loader when available. Since `getFontFamily()` is a suspend function but painting is synchronous, pre-warm font loading at construction time and use a synchronous cache lookup:

Update `resolveFontFamily()` to use GameFontLoader's synchronous cache lookup:

```kotlin
private fun resolveFontFamily(fontName: String, bold: Boolean = false): FontFamily {
    // Try game font from pre-warmed cache
    gameFontLoader?.getCachedFontFamily(fontName, bold)?.let { return it }
    // Fallback to system fonts
    return when (fontName.lowercase()) {
        "secondary" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
}
```

Add font pre-warming in `CanvasView.kt` using a `LaunchedEffect` (proper lifecycle-scoped coroutine):

```kotlin
// In CanvasView, after gameFontLoader is available:
if (gameFontLoader != null) {
    LaunchedEffect(gameFontLoader) {
        for (name in listOf("", "Secondary", "Monospace")) {
            for (bold in listOf(false, true)) {
                gameFontLoader.getFontFamily(name, bold) // populates cache
            }
        }
    }
}
```

This uses Compose's `LaunchedEffect` which auto-cancels when the composable leaves composition. The `getCachedFontFamily()` method (added in Task 2) provides synchronous cache reads for the painter and content measurer.

- [ ] **Step 4: Run `./gradlew runIde`, open a .ui file, verify labels render with game fonts**

Compare label rendering before/after. Nunito Sans and Lexend should be visibly different from system SansSerif/Serif.

- [ ] **Step 5: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt \
       plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt \
       plugins/hyve-ui/src/com/hyve/ui/editor/HyveUIEditorContent.kt
git commit -m "feat: wire GameFontLoader into canvas rendering pipeline"
```

---

## Task 6: ContentMeasurer Interface

**Files:**
- Create: `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurer.kt`

Pure interface, no dependencies.

- [ ] **Step 1: Create the interface file**

```kotlin
// ContentMeasurer.kt
package com.hyve.ui.rendering.layout

import com.hyve.ui.core.domain.elements.UIElement

/**
 * Axis for intrinsic size measurement.
 */
enum class Axis { HORIZONTAL, VERTICAL }

/**
 * Measures intrinsic content size for UI elements.
 *
 * Used by LayoutEngine to determine the natural size of elements
 * that don't have explicit Width/Height in their Anchor. Labels
 * measure their text; containers measure their children's bounding box.
 */
interface ContentMeasurer {
    /**
     * Measure the intrinsic size of an element along the given axis.
     *
     * @param element The element to measure
     * @param axis Which axis to measure (HORIZONTAL for width, VERTICAL for height)
     * @param crossAxisSize Available space on the cross axis (for text wrapping, etc.)
     * @return Intrinsic size in pixels, or 0 if the element has no measurable content
     */
    fun measureIntrinsicSize(element: UIElement, axis: Axis, crossAxisSize: Float): Float
}
```

- [ ] **Step 2: Verify compilation**

Run: `./gradlew :plugins:hyve-ui:compileKotlin --no-daemon`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurer.kt
git commit -m "feat: add ContentMeasurer interface and Axis enum"
```

---

## Task 7: LayoutEngine — Accept ContentMeasurer and Use for Sizing

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt`
- Modify: `plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt`

Change the flow layout algorithm to use content measurement instead of implicit flex for unsized children.

- [ ] **Step 1: Write failing test — unsized child uses content measurement instead of flex fill**

```kotlin
// Add to LayoutEngineTest.kt:

private val mockMeasurer = object : ContentMeasurer {
    override fun measureIntrinsicSize(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
        // Simulate a label with text "Hello" — 50px wide, 20px tall
        val text = (element.getProperty("Text") as? PropertyValue.Text)?.value ?: return 0f
        return when (axis) {
            Axis.HORIZONTAL -> text.length * 10f  // 10px per char
            Axis.VERTICAL -> 20f
        }
    }
}

private val engineWithMeasurer = LayoutEngine(SchemaRegistry.default(), mockMeasurer)

private fun label(
    text: String,
    anchor: AnchorValue? = null
): UIElement {
    val props = mutableListOf<Pair<String, PropertyValue>>(
        "Text" to PropertyValue.Text(text, quoted = true)
    )
    if (anchor != null) props.add("Anchor" to PropertyValue.Anchor(anchor))
    return UIElement(
        type = ElementType("Label"),
        id = null,
        properties = PropertyMap.of(*props.toTypedArray())
    )
}

@Test
fun `unsized label in horizontal flow uses content width instead of flex fill`() {
    val parent = group(
        layoutMode = "Center",
        children = listOf(
            label("Hello"),  // No Width — should be 50px (5 chars * 10px)
            child(width = 100f)  // Explicit 100px
        )
    )

    val layout = engineWithMeasurer.calculateLayout(parent, parentBounds)

    val labelBounds = layout[parent.children[0]]!!
    val fixedBounds = layout[parent.children[1]]!!

    // Label should be 50px (content-measured), not flex-fill
    assertThat(labelBounds.width).isCloseTo(50f, delta)
    // Fixed child should be 100px
    assertThat(fixedBounds.width).isCloseTo(100f, delta)
}

@Test
fun `unsized label in vertical flow uses content height instead of flex fill`() {
    val parent = group(
        layoutMode = "Top",
        children = listOf(
            label("Hi"),  // No Height — should be 20px
            child(height = 100f)
        )
    )

    val layout = engineWithMeasurer.calculateLayout(parent, parentBounds)
    val labelBounds = layout[parent.children[0]]!!

    assertThat(labelBounds.height).isCloseTo(20f, delta)
}

@Test
fun `content measurer returning 0 falls back to implicit flex`() {
    val emptyLabel = UIElement(
        type = ElementType("Label"),
        id = null,
        properties = PropertyMap.of() // No Text property — measurer returns 0
    )
    val parent = group(
        layoutMode = "Center",
        children = listOf(emptyLabel, child(width = 100f))
    )

    val layout = engineWithMeasurer.calculateLayout(parent, parentBounds)
    val labelBounds = layout[emptyLabel]!!

    // Should fall back to flex — take remaining 300px
    assertThat(labelBounds.width).isCloseTo(300f, delta)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.rendering.layout.LayoutEngineTest" --no-daemon`
Expected: FAIL — `LayoutEngine` constructor doesn't accept `ContentMeasurer`

- [ ] **Step 3: Modify LayoutEngine to accept ContentMeasurer and use it in Pass 1**

In `LayoutEngine.kt`:

1. Change constructor signature:
```kotlin
class LayoutEngine(
    private val schema: SchemaRegistry,
    private val contentMeasurer: ContentMeasurer? = null
) {
```

2. In `layoutFlowChildren`, modify Pass 1 (around line 289-294). First, change `val fixedSize` to `var fixedSize` (the preceding `var flexWeight` already uses `var`). Then replace:
```kotlin
// Children without explicit size in the flow direction and without FlexWeight
// get implicit flex so they fill remaining space. Without content-based sizing,
// this prevents unsized children (labels, grids) from collapsing to 0.
if (fixedSize == 0f && flexWeight == 0f) {
    flexWeight = 1f
}
```

With:
```kotlin
// Children without explicit size: try content measurement first, fall back to flex
if (fixedSize == 0f && flexWeight == 0f) {
    val axis = if (isVertical) Axis.VERTICAL else Axis.HORIZONTAL
    val crossAxisSpace = if (isVertical) contentArea.width else contentArea.height
    val measured = contentMeasurer?.measureIntrinsicSize(child, axis, crossAxisSpace) ?: 0f
    if (measured > 0f) {
        fixedSize = measured
    } else {
        flexWeight = 1f
    }
}
```

Add import: `import com.hyve.ui.rendering.layout.Axis`

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.rendering.layout.LayoutEngineTest" --no-daemon`
Expected: All tests pass (new and existing)

- [ ] **Step 5: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt \
       plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt
git commit -m "feat: LayoutEngine uses ContentMeasurer for unsized flow children"
```

---

## Task 8: Flow Anchor Margins — Margin Extraction

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt`
- Modify: `plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt`

Change flow layout to interpret flow-direction anchors as margins and pass only cross-axis fields to AnchorCalculator.

- [ ] **Step 1: Write failing tests for flow anchor margins**

```kotlin
// Add to LayoutEngineTest.kt:

private fun childWithAnchor(anchor: AnchorValue, text: String? = null): UIElement {
    val props = mutableListOf<Pair<String, PropertyValue>>(
        "Anchor" to PropertyValue.Anchor(anchor)
    )
    if (text != null) props.add("Text" to PropertyValue.Text(text, quoted = true))
    return UIElement(
        type = ElementType("Label"),
        id = null,
        properties = PropertyMap.of(*props.toTypedArray())
    )
}

@Test
fun `Right anchor in horizontal flow acts as after-margin`() {
    // Label with Width:100, Right:8 in Center flow
    // Should be 100px wide with 8px gap after
    val child1 = childWithAnchor(AnchorValue(
        width = AnchorDimension.Absolute(100f),
        right = AnchorDimension.Absolute(8f)
    ))
    val child2 = childWithAnchor(AnchorValue(
        width = AnchorDimension.Absolute(100f)
    ))
    val parent = group(layoutMode = "Center", children = listOf(child1, child2))

    val layout = engine.calculateLayout(parent, parentBounds)
    val b1 = layout[child1]!!
    val b2 = layout[child2]!!

    assertThat(b1.width).isCloseTo(100f, delta)
    assertThat(b2.width).isCloseTo(100f, delta)
    // Gap between child1 end and child2 start should be 8px
    assertThat(b2.bounds.x - (b1.bounds.x + b1.width)).isCloseTo(8f, delta)
}

@Test
fun `Left anchor in horizontal flow acts as before-margin`() {
    // Label with Width:100, Left:4 in Center flow
    val child1 = childWithAnchor(AnchorValue(
        width = AnchorDimension.Absolute(100f)
    ))
    val child2 = childWithAnchor(AnchorValue(
        width = AnchorDimension.Absolute(100f),
        left = AnchorDimension.Absolute(4f)
    ))
    val parent = group(layoutMode = "Center", children = listOf(child1, child2))

    val layout = engine.calculateLayout(parent, parentBounds)
    val b1 = layout[child1]!!
    val b2 = layout[child2]!!

    // Gap between child1 end and child2 start should be 4px (before-margin)
    assertThat(b2.bounds.x - (b1.bounds.x + b1.width)).isCloseTo(4f, delta)
}

@Test
fun `Top anchor in vertical flow acts as before-margin`() {
    val child1 = childWithAnchor(AnchorValue(height = AnchorDimension.Absolute(50f)))
    val child2 = childWithAnchor(AnchorValue(
        height = AnchorDimension.Absolute(50f),
        top = AnchorDimension.Absolute(8f)
    ))
    val parent = group(layoutMode = "Top", children = listOf(child1, child2))

    val layout = engine.calculateLayout(parent, parentBounds)
    val b1 = layout[child1]!!
    val b2 = layout[child2]!!

    // Gap between child1 bottom and child2 top should be 8px
    assertThat(b2.bounds.y - (b1.bounds.y + b1.height)).isCloseTo(8f, delta)
}

@Test
fun `cross-axis anchor is still positional in flow layout`() {
    // In a Center (horizontal) flow, Bottom:8 is cross-axis — positional
    val child1 = childWithAnchor(AnchorValue(
        width = AnchorDimension.Absolute(100f),
        height = AnchorDimension.Absolute(50f),
        bottom = AnchorDimension.Absolute(8f)
    ))
    val parent = group(layoutMode = "Center", children = listOf(child1))

    val layout = engine.calculateLayout(parent, parentBounds)
    val b1 = layout[child1]!!

    // Cross-axis: Bottom:8 + Height:50 → y = parentHeight - 8 - 50 = 242
    assertThat(b1.bounds.y).isCloseTo(242f, delta)
    assertThat(b1.height).isCloseTo(50f, delta)
}

@Test
fun `margin at non-zero content area offset produces correct delta`() {
    // Parent at offset (100, 50), child with Left:8 margin
    val offsetParent = Rect(100f, 50f, 400f, 300f)
    val child1 = childWithAnchor(AnchorValue(
        width = AnchorDimension.Absolute(100f),
        left = AnchorDimension.Absolute(8f)
    ))
    val parent = group(layoutMode = "Left", children = listOf(child1))

    val layout = engine.calculateLayout(parent, offsetParent)
    val b1 = layout[child1]!!

    // Left:8 margin → child starts at 100 + 8 = 108, not at some absolute offset
    assertThat(b1.bounds.x).isCloseTo(108f, delta)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.rendering.layout.LayoutEngineTest" --no-daemon`
Expected: FAIL — current engine treats Left/Right as positioning, not margins

- [ ] **Step 3: Implement margin extraction and cross-axis-only anchor in `layoutFlowChildren`**

Rewrite Pass 2 in `layoutFlowChildren` (starting around line 304). The key changes:

1. Add a helper to extract margin deltas:

```kotlin
/**
 * Extract a margin delta from an anchor dimension.
 * Unlike AnchorCalculator.resolvePosition, this returns a delta (not absolute position).
 */
private fun resolveMargin(dimension: AnchorDimension?, totalSize: Float): Float {
    return when (dimension) {
        is AnchorDimension.Absolute -> dimension.pixels
        is AnchorDimension.Relative -> dimension.ratio * totalSize
        null -> 0f
    }
}

/**
 * Extract before and after margins for a child in a flow layout.
 */
private fun extractFlowMargins(
    anchor: AnchorValue?, isVertical: Boolean, contentArea: Rect
): Pair<Float, Float> {
    if (anchor == null) return 0f to 0f
    return if (isVertical) {
        resolveMargin(anchor.top, contentArea.height) to resolveMargin(anchor.bottom, contentArea.height)
    } else {
        resolveMargin(anchor.left, contentArea.width) to resolveMargin(anchor.right, contentArea.width)
    }
}
```

2. Update the `remainingSpace` calculation to account for margins. After Pass 1 computes `childInfos`, add:

```kotlin
// Compute total margins for all children to deduct from flex budget
val totalMargins = childInfos.sumOf { (child, _, _) ->
    val childAnchor = (child.getProperty("Anchor") as? PropertyValue.Anchor)?.anchor
    val (before, after) = extractFlowMargins(childAnchor, isVertical, contentArea)
    (before + after).toDouble()
}.toFloat()

val totalFixed = childInfos.sumOf { it.fixedSize.toDouble() }.toFloat()
val totalWeight = childInfos.sumOf { it.flexWeight.toDouble() }.toFloat()
val totalSpacing = if (childInfos.size > 1) spacing * (childInfos.size - 1) else 0f
val remainingSpace = (totalSpace - totalFixed - totalSpacing - totalMargins).coerceAtLeast(0f)
```

This replaces the existing `totalFixed`/`totalWeight`/`totalSpacing`/`remainingSpace` block.

3. Add a helper to build cross-axis-only anchor:

```kotlin
/**
 * Build an AnchorValue with flow-axis fields nulled out.
 * Cross-axis fields are preserved for AnchorCalculator positioning.
 */
private fun crossAxisOnlyAnchor(anchor: AnchorValue?, isVertical: Boolean): AnchorValue {
    if (anchor == null) return AnchorValue()
    return if (isVertical) {
        // Vertical flow: null out top, bottom, height (flow axis)
        anchor.copy(top = null, bottom = null, height = null)
    } else {
        // Horizontal flow: null out left, right, width (flow axis)
        anchor.copy(left = null, right = null, width = null)
    }
}
```

3. Rewrite Pass 2 loop:

```kotlin
// Pass 2: place children forward with margin extraction
var currentOffset = 0f

childInfos.forEach { (child, fixedSize, flexWeight) ->
    val childAnchor = (child.getProperty("Anchor") as? PropertyValue.Anchor)?.anchor

    // Extract flow-direction margins as deltas
    val beforeMargin: Float
    val afterMargin: Float
    if (isVertical) {
        beforeMargin = resolveMargin(childAnchor?.top, contentArea.height)
        afterMargin = resolveMargin(childAnchor?.bottom, contentArea.height)
    } else {
        beforeMargin = resolveMargin(childAnchor?.left, contentArea.width)
        afterMargin = resolveMargin(childAnchor?.right, contentArea.width)
    }

    // Advance by before-margin
    currentOffset += beforeMargin

    val childSize = if (flexWeight > 0f && totalWeight > 0f) {
        remainingSpace * (flexWeight / totalWeight)
    } else {
        fixedSize
    }

    // Build slot rect with flow-axis position determined by flow
    val slotRect = if (isVertical) {
        Rect(contentArea.x, contentArea.y + currentOffset, contentArea.width, childSize)
    } else {
        Rect(contentArea.x + currentOffset, contentArea.y, childSize, contentArea.height)
    }

    // Resolve cross-axis positioning via AnchorCalculator
    val crossAnchor = crossAxisOnlyAnchor(childAnchor, isVertical)
    val crossBounds = AnchorCalculator.calculateBounds(crossAnchor, slotRect)

    // Compose final rect: flow-axis from placement, cross-axis from AnchorCalculator
    val finalRect = if (isVertical) {
        Rect(crossBounds.x, slotRect.y, crossBounds.width, slotRect.height)
    } else {
        Rect(slotRect.x, crossBounds.y, slotRect.width, crossBounds.height)
    }

    // Apply MinWidth/MaxWidth constraints (same as calculateBounds does)
    val minWidth = (resolveProperty(child, "MinWidth") as? PropertyValue.Number)?.value?.toFloat()
    val maxWidth = (resolveProperty(child, "MaxWidth") as? PropertyValue.Number)?.value?.toFloat()
    val constrainedRect = if (minWidth != null || maxWidth != null) {
        val w = finalRect.width
            .let { w -> if (minWidth != null && w < minWidth) minWidth else w }
            .let { w -> if (maxWidth != null && w > maxWidth) maxWidth else w }
        if (w != finalRect.width) Rect(finalRect.x, finalRect.y, w, finalRect.height)
        else finalRect
    } else finalRect

    // Store bounds and recurse into children
    val elementBounds = ElementBounds(
        elementId = child.id,
        bounds = constrainedRect,
        visible = child.metadata.visible
    )
    results[child] = elementBounds

    // Recurse into this child's children using the constrained rect as parent bounds
    val childLayoutMode = (resolveProperty(child, "LayoutMode") as? PropertyValue.Text)?.value
    if (childLayoutMode != null && childLayoutMode in MANAGED_LAYOUT_MODES) {
        val childPadding = readPadding(child)
        val childContentArea = constrainedRect.inset(childPadding)
        if (childLayoutMode in FLOW_LAYOUT_MODES) {
            layoutFlowChildren(child, childLayoutMode, childContentArea, results)
        } else if (childLayoutMode == "LeftCenterWrap") {
            layoutWrapChildren(child, childContentArea, results)
        } else if (childLayoutMode == "Full") {
            child.children.forEach { grandchild ->
                calculateElementBounds(grandchild, childContentArea, results)
            }
        }
    } else {
        val childPadding = readPadding(child)
        val childContentArea = constrainedRect.inset(childPadding)
        child.children.forEach { grandchild ->
            calculateElementBounds(grandchild, childContentArea, results)
        }
    }

    // Advance offset past child + after-margin
    currentOffset += childSize + afterMargin

    if (spacing > 0f) currentOffset += spacing
}
```

Note: This replaces the old Pass 2 that called `calculateElementBounds(child, childRect, results)`. The new code handles child bounds directly to avoid re-entering the full `calculateBounds` path which would re-interpret flow-axis anchors as positioning.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.rendering.layout.LayoutEngineTest" --no-daemon`
Expected: All tests pass (new and existing)

- [ ] **Step 5: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt \
       plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt
git commit -m "feat: flow-direction anchors act as margins, cross-axis uses AnchorCalculator"
```

---

## Task 9: ContentMeasurerImpl — Text Measurement

**Files:**
- Create: `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurerImpl.kt`

Implements ContentMeasurer for labels using TextMeasurer and GameFontLoader.

- [ ] **Step 1: Create ContentMeasurerImpl**

```kotlin
// ContentMeasurerImpl.kt
package com.hyve.ui.rendering.layout

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.hyve.ui.core.domain.elements.UIElement
import com.hyve.ui.core.domain.properties.PropertyValue
import com.hyve.ui.rendering.painter.resolveStyleToTuple
import com.hyve.ui.services.assets.GameFontLoader

/**
 * Measures intrinsic content size for UI elements using Compose TextMeasurer
 * and game fonts loaded from Assets.zip.
 *
 * Layout operates in game pixel space (zoom = 1). CanvasPainter applies
 * zoom during rendering only.
 */
class ContentMeasurerImpl(
    private val textMeasurer: TextMeasurer,
    private val fontResolver: (fontName: String, bold: Boolean) -> FontFamily
) : ContentMeasurer {

    override fun measureIntrinsicSize(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
        val typeName = element.type.value.lowercase()
        return when {
            typeName == "label" || typeName == "hotkeylabel" -> measureLabel(element, axis, crossAxisSize)
            else -> 0f
        }
    }

    private fun measureLabel(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
        val text = (element.getProperty("Text") as? PropertyValue.Text)?.value
            ?: return 0f
        if (text.isEmpty()) return 0f

        val style = resolveStyleToTuple(element.getProperty("Style"))

        val fontSize = (style?.get("FontSize") as? PropertyValue.Number)?.value?.toFloat() ?: 14f
        val renderBold = (style?.get("RenderBold") as? PropertyValue.Boolean)?.value ?: false
        val renderItalic = (style?.get("RenderItalics") as? PropertyValue.Boolean)?.value ?: false
        val renderUppercase = (style?.get("RenderUppercase") as? PropertyValue.Boolean)?.value ?: false
        val fontName = (style?.get("FontName") as? PropertyValue.Text)?.value ?: ""
        val letterSpacing = (style?.get("LetterSpacing") as? PropertyValue.Number)?.value?.toFloat()

        val displayText = if (renderUppercase) text.uppercase() else text
        val fontFamily = fontResolver(fontName, renderBold)

        val textStyle = TextStyle(
            fontSize = fontSize.sp,
            fontFamily = fontFamily,
            fontWeight = if (renderBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (renderItalic) FontStyle.Italic else FontStyle.Normal,
            letterSpacing = if (letterSpacing != null) letterSpacing.sp else androidx.compose.ui.unit.TextUnit.Unspecified
        )

        val constraints = when (axis) {
            Axis.HORIZONTAL -> Constraints(maxWidth = Int.MAX_VALUE)
            Axis.VERTICAL -> Constraints(maxWidth = crossAxisSize.toInt().coerceAtLeast(1))
        }

        val result = textMeasurer.measure(displayText, textStyle, constraints = constraints)

        return when (axis) {
            Axis.HORIZONTAL -> result.size.width.toFloat()
            Axis.VERTICAL -> result.size.height.toFloat()
        }
    }
}
```

- [ ] **Step 2: Verify compilation**

Run: `./gradlew :plugins:hyve-ui:compileKotlin --no-daemon`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurerImpl.kt
git commit -m "feat: ContentMeasurerImpl measures label text with game fonts"
```

---

## Task 10: ContentMeasurerImpl — Container Intrinsic Measurement

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurerImpl.kt`
- Modify: `plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt`

Extend ContentMeasurerImpl to measure Groups with LayoutMode by recursively laying out children in unconstrained space.

- [ ] **Step 1: Write failing test for container intrinsic sizing**

```kotlin
// Add to LayoutEngineTest.kt:

@Test
fun `unsized group with LayoutMode in flow uses children bounding box as intrinsic size`() {
    // Inner group has Center layout with two 50px-wide children → intrinsic width = 100px
    val innerGroup = group(
        layoutMode = "Center",
        children = listOf(child(width = 50f), child(width = 50f))
    )
    val parent = group(
        layoutMode = "Center",
        children = listOf(
            innerGroup, // No explicit Width — should measure to 100px
            child(width = 80f)
        )
    )

    val layout = engineWithMeasurer.calculateLayout(parent, parentBounds)
    val innerBounds = layout[innerGroup]!!

    // Inner group should be 100px wide (two 50px children), not flex-fill
    assertThat(innerBounds.width).isCloseTo(100f, delta)
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.rendering.layout.LayoutEngineTest.unsized group with LayoutMode in flow uses children bounding box as intrinsic size" --no-daemon`
Expected: FAIL — inner group flex-fills instead of content-sizing

- [ ] **Step 3: Add container measurement to ContentMeasurerImpl**

Add a `measureContainer` method and update `measureIntrinsicSize`:

```kotlin
// In ContentMeasurerImpl:

override fun measureIntrinsicSize(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
    val typeName = element.type.value.lowercase()
    return when {
        typeName == "label" || typeName == "hotkeylabel" -> measureLabel(element, axis, crossAxisSize)
        element.children.isNotEmpty() -> measureContainer(element, axis, crossAxisSize)
        else -> 0f
    }
}

private fun measureContainer(element: UIElement, axis: Axis, crossAxisSize: Float): Float {
    val layoutMode = (resolveProperty(element, "LayoutMode") as? PropertyValue.Text)?.value
        ?: return 0f // No LayoutMode → absolute positioning, no meaningful intrinsic size

    // Lay out children in unconstrained flow-axis space to measure total used space
    val unconstrainedSize = 100000f // Large enough to avoid wrapping/clipping
    val measureBounds = when (axis) {
        Axis.HORIZONTAL -> Rect(0f, 0f, unconstrainedSize, crossAxisSize)
        Axis.VERTICAL -> Rect(0f, 0f, crossAxisSize, unconstrainedSize)
    }

    // Use a temporary LayoutEngine to compute child layout
    val tempEngine = LayoutEngine(SchemaRegistry.default(), this)
    val tempResults = tempEngine.calculateLayout(element, measureBounds)

    // The intrinsic size is the bounding box of all children on the measured axis
    val childBounds = element.children.mapNotNull { tempResults[it]?.bounds }
    if (childBounds.isEmpty()) return 0f

    return when (axis) {
        Axis.HORIZONTAL -> {
            val minX = childBounds.minOf { it.x }
            val maxX = childBounds.maxOf { it.x + it.width }
            maxX - minX
        }
        Axis.VERTICAL -> {
            val minY = childBounds.minOf { it.y }
            val maxY = childBounds.maxOf { it.y + it.height }
            maxY - minY
        }
    }
}
```

Note: `resolveProperty` is a private function in LayoutEngine. The implementor will need to either make it package-private or duplicate the style resolution logic. The simplest approach is to read `element.getProperty("LayoutMode")` directly and call `resolveStyleToTuple` for the style fallback — matching the pattern already used in `measureLabel`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :plugins:hyve-ui:test --tests "com.hyve.ui.rendering.layout.LayoutEngineTest" --no-daemon`
Expected: All tests pass

- [ ] **Step 5: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurerImpl.kt \
       plugins/hyve-ui/testSrc/com/hyve/ui/rendering/layout/LayoutEngineTest.kt
git commit -m "feat: ContentMeasurerImpl measures container intrinsic size via recursive layout"
```

---

## Task 11: Wire ContentMeasurer into CanvasState and rememberCanvasState

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt`
- Modify: `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt`
- Modify: `plugins/hyve-ui/src/com/hyve/ui/composer/preview/PreviewPanel.kt`

Thread ContentMeasurer through the state construction pipeline.

- [ ] **Step 1: Update CanvasState constructor to accept ContentMeasurer**

In `CanvasState.kt` line 43, add parameter:
```kotlin
class CanvasState(
    private val layoutEngine: LayoutEngine = LayoutEngine(SchemaRegistry.default()),
    initialZoom: Float = 1.0f,
    initialPan: Offset = Offset.Zero,
    val undoManager: UndoManager<UIElement> = UndoManager(),
    private val onStatusChange: ((String) -> Unit)? = null
) {
```

No new parameter needed on `CanvasState` itself — the `ContentMeasurer` is wired through `LayoutEngine`'s constructor. The change is in `rememberCanvasState()`.

- [ ] **Step 2: Update `rememberCanvasState()` to create ContentMeasurerImpl**

In `CanvasState.kt` around line 1993:
```kotlin
@Composable
fun rememberCanvasState(
    initialZoom: Float = 1.0f,
    initialPan: Offset = Offset.Zero,
    onStatusChange: ((String) -> Unit)? = null,
    contentMeasurer: ContentMeasurer? = null
): CanvasState {
    return remember(onStatusChange, contentMeasurer) {
        val layoutEngine = LayoutEngine(SchemaRegistry.default(), contentMeasurer)
        CanvasState(
            layoutEngine = layoutEngine,
            initialZoom = initialZoom,
            initialPan = initialPan,
            onStatusChange = onStatusChange
        )
    }
}
```

- [ ] **Step 3: Create ContentMeasurerImpl in CanvasView and pass to rememberCanvasState**

In `CanvasView.kt`, `CanvasView` currently receives `state` as a parameter with default `rememberCanvasState()`. The caller (`HyveUIEditorContent`) creates the state via `rememberCanvasState()`. Update `HyveUIEditorContent.kt` to create `ContentMeasurerImpl` and pass it:

```kotlin
// In HyveUIEditorContent.kt, after gameFontLoader creation:
val textMeasurer = rememberTextMeasurer()
val contentMeasurer = remember(textMeasurer, gameFontLoader) {
    ContentMeasurerImpl(
        textMeasurer = textMeasurer,
        fontResolver = { name, bold ->
            // Use synchronous cache lookup — fonts are pre-warmed in CanvasView's LaunchedEffect
            gameFontLoader.getCachedFontFamily(name, bold)
                ?: when (name.lowercase()) {
                    "secondary" -> FontFamily.Serif
                    "monospace" -> FontFamily.Monospace
                    else -> FontFamily.SansSerif
                }
        }
    )
}

val canvasState = rememberCanvasState(
    onStatusChange = { message -> statusMessage = message },
    contentMeasurer = contentMeasurer
)
```

- [ ] **Step 4: Update PreviewPanel.kt to wire ContentMeasurer**

In `PreviewPanel.kt` line 110, update the `CanvasState` construction to include a `ContentMeasurer` if available. If `PreviewPanel` doesn't have access to `TextMeasurer` (it's a Composable, so it should), create one:

```kotlin
val previewTextMeasurer = rememberTextMeasurer()
val previewMeasurer = remember(previewTextMeasurer) {
    ContentMeasurerImpl(previewTextMeasurer) { name, bold ->
        when (name.lowercase()) {
            "secondary" -> FontFamily.Serif
            "monospace" -> FontFamily.Monospace
            else -> FontFamily.SansSerif
        }
    }
}
val previewLayoutEngine = LayoutEngine(SchemaRegistry.default(), previewMeasurer)
val previewState = remember(previewLayoutEngine) { CanvasState(layoutEngine = previewLayoutEngine) }
```

- [ ] **Step 5: Run all tests and verify**

Run: `./gradlew :plugins:hyve-ui:test --no-daemon`
Expected: All tests pass

- [ ] **Step 6: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt \
       plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt \
       plugins/hyve-ui/src/com/hyve/ui/editor/HyveUIEditorContent.kt \
       plugins/hyve-ui/src/com/hyve/ui/composer/preview/PreviewPanel.kt
git commit -m "feat: wire ContentMeasurer through CanvasState to LayoutEngine"
```

---

## Task 12: Visual Validation

**Files:** None — manual testing only.

- [ ] **Step 1: Run the IDE with `./gradlew runIde`**

- [ ] **Step 2: Open StorageDrive.ui in the canvas**

Path: `src/main/resources/Common/UI/Custom/StorageDrive.ui` in hyve-demo2 project.

- [ ] **Step 3: Compare canvas rendering against the in-game screenshot**

Check for:
- Labels ("Top", "Bottom", "Stats", "Items:", "Fluids:", "Priority:", "Status:") size to text content, not flex-fill
- Gaps between flow children match the anchor margins (e.g., Right: 8 = 8px gap)
- DisksContainer and InfoContainer are side-by-side at correct widths (358px each)
- Cross-axis sizing (Vertical: 1) still fills height correctly
- Progress bars have correct fixed sizes (150x15)
- Game fonts (Nunito Sans, Lexend) are rendering instead of system fonts

- [ ] **Step 4: Test other .ui files to check for regressions**

Open several other .ui files from the demo project. Verify no layout breakage.

- [ ] **Step 5: If issues are found, create follow-up tasks**

Document any remaining discrepancies for future work.
