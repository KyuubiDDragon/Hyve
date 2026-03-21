# Canvas Layout Parity: Content Sizing, Flow Anchors, and Game Font Loading

**Date**: 2026-03-21
**Status**: Draft
**Branch**: `feat/decompiled-sources-syntax-highlighting` (will move to dedicated branch)

## Problem

The .ui canvas preview diverges from in-game rendering in two major ways:

1. **Content-based sizing**: Elements without explicit Width/Height in a flow layout receive implicit `flexWeight = 1`, expanding to fill remaining space. In-game, they size to fit their content (text width for labels, children bounding box for groups).
2. **Flow anchor semantics**: Anchor fields (Left/Right/Top/Bottom) on children in flow layouts are interpreted as absolute positioning within the slot. In-game, flow-direction anchors act as margins (spacing around the element), while cross-axis anchors retain positional behavior.

Additionally, text measurement uses system font proxies (SansSerif, Serif, Monospace) instead of the actual game fonts (Nunito Sans, Lexend Bold, Noto Mono), reducing measurement accuracy.

## Evidence

### Official Hytale Docs (layout.mdx)

> "Each child's `Anchor.Bottom` adds spacing between elements" (Top layout)
> "Use `Anchor.Right` for spacing between elements" (Left layout)

Flow-direction anchors are margins. Cross-axis anchors are positional.

### StorageDrive.ui Examples

- `Label #ItemLabel { Anchor: (Right: 8) }` in CenterMiddle flow — 8px right margin, not absolute positioning from parent right edge.
- `Group #TopDisks { Anchor: (Width: 144, Right: 4) }` in Center flow — fixed width, 4px right margin.
- `Group #ItemCapacity { Anchor: (Top: 8) }` in Top flow — 8px top margin before element.
- `Label #TopLabel` (no Width/Height) in Center flow — sizes to text content "Top", not flex-fill.

### Game Font Assets

Font files live at `Client/Data/Shared/Fonts/` inside Assets.zip in three formats per font:
- `.ttf` — TrueType (usable by Compose's TextMeasurer)
- `.json` — MSDF glyph metrics (advance widths, atlas bounds)
- `.png` — MSDF atlas textures

Available fonts: NunitoSans (Regular, Bold, SemiBold, Medium, ExtraBold), Lexend-Bold, NotoSans (Regular, Bold), NotoMono-Regular.

## Design

Three layered changes, each building on the previous but independently testable.

### Layer 1: Game Font Loading

**Install gate**: The .ui editor shows a blocking overlay when `HytaleInstallPath.isValid()` is false, displaying "Configure your Hytale installation path in Settings to use the UI editor" with a link to the settings page. The canvas and dependent services do not initialize until a valid path is configured. No fallback behavior.

**GameFontLoader** (new class in `services/assets/`):
- Extracts .ttf bytes from Assets.zip at `Client/Data/Shared/Fonts/{name}.ttf` using existing `AssetLoader.readBytes()`.
- Caches `FontFamily` objects in memory (one per .ttf file).
- Exposes `getFontFamily(fontName: String, bold: Boolean, italic: Boolean): FontFamily`.

**Font name resolution**:

| Game Reference | .ttf File |
|---|---|
| `"Default"` / `"Primary"` / `""` | `NunitoSans-Regular.ttf` |
| `"Default"` + `RenderBold: true` | `NunitoSans-Bold.ttf` |
| `"Secondary"` | `Lexend-Bold.ttf` |
| `"Monospace"` | `NotoMono-Regular.ttf` |

Additional weight variants (SemiBold, Medium, ExtraBold) are loaded as needed.

**Font resolution helper**: Extract the font name → FontFamily lookup (currently duplicated 5+ times across `drawLabel`, `drawButton`, `drawTab`, `drawDropdown`, `drawNumberField`, etc.) into a single private `resolveFontFamily(fontName: String, bold: Boolean): FontFamily` method backed by `GameFontLoader`. All text rendering paths in `CanvasPainter` call this helper.

**Integration**: Replaces all hardcoded `FontFamily.SansSerif`/`Serif`/`Monospace` usage across `CanvasPainter` with the `resolveFontFamily()` helper. The existing `measureTextCached()` and `TextMeasurer` require no changes — they use whatever `FontFamily` is in the `TextStyle`.

### Layer 2: Content-Based Sizing

**ContentMeasurer interface** (injected into LayoutEngine):

```kotlin
interface ContentMeasurer {
    fun measureIntrinsicSize(element: UIElement, axis: Axis, crossAxisSize: Float): Float
}

enum class Axis { HORIZONTAL, VERTICAL }
```

`LayoutEngine` receives `ContentMeasurer` as an optional constructor parameter. When null, the engine preserves current behavior (implicit flex = 1).

**Leaf element measurement**:
- **Labels**: Measure text using `TextMeasurer` with the game `FontFamily`, `FontSize`, `RenderBold`, `LetterSpacing`, etc. Returns the measured text width (horizontal axis) or height (vertical axis).
- **ItemGrid**: Compute from `SlotsPerRow × SlotSize + (SlotsPerRow - 1) × SlotSpacing` for width; row count × SlotSize + spacing for height.
- **ProgressBar, Button, TextField, etc.**: Return 0 (use explicit anchor size or flex). These elements always have explicit dimensions in practice.

**Container element measurement**:
- **Groups with LayoutMode**: Recursively lay out children within an unconstrained space in the flow direction (use `Float.MAX_VALUE` for unconstrained axis), then return the total used space as the intrinsic size. The `crossAxisSize` parameter from the parent provides the constraint for the cross axis during recursive measurement.
- **Groups without LayoutMode**: Return 0 (absolute-positioned children; no meaningful intrinsic size).

**Zoom independence**: `ContentMeasurerImpl` constructs `TextStyle` with `fontSize.sp` (not `fontSize * zoom`), since layout operates in game pixel space. The zoom factor is applied by `CanvasPainter` during rendering only.

**Flow algorithm change** (LayoutEngine.layoutFlowChildren, Pass 1):

```
Current:  if fixedSize == 0 && flexWeight == 0 → flexWeight = 1f (implicit flex)
Proposed: if fixedSize == 0 && flexWeight == 0 → fixedSize = contentMeasurer.measureIntrinsicSize(child, flowAxis, crossAxisSpace)
          if fixedSize still == 0 → flexWeight = 1f (preserve backward compat for unmeasurable elements)
```

If `ContentMeasurer` returns 0 (unmeasurable element, no text, no children), fall back to implicit flex = 1 — preserves backward compatibility for edge cases.

**Cross-axis sizing**: Unchanged. Children without explicit size on the cross axis fill the available cross-axis space (current behavior, correct per docs).

**Wiring**: `rememberCanvasState()` (a `@Composable` factory at `CanvasState.kt:1993`) is the single construction point for `CanvasState` in production. It already creates `LayoutEngine` inside Composable scope, so it can call `rememberTextMeasurer()` and construct `ContentMeasurerImpl(textMeasurer, gameFontLoader)`. It passes the `ContentMeasurer` to `LayoutEngine`'s constructor. `PreviewPanel.kt:110` also constructs `CanvasState` directly (also in a Composable) and must be updated the same way. `CanvasState` accepts `ContentMeasurer?` as a constructor parameter (default null) and forwards it to `LayoutEngine`.

**Implementation location**: `ContentMeasurerImpl` lives in the canvas/rendering layer alongside `CanvasPainter`, since it needs `TextMeasurer` and `GameFontLoader`. `LayoutEngine` depends only on the interface.

### Layer 3: Flow Anchor Margins

**Anchor field semantics in flow layouts**:

| Flow Direction | Before margin | After margin | Cross-axis: positional |
|---|---|---|---|
| Horizontal (Left, Center, Right, CenterMiddle, LeftScrolling, RightScrolling) | `Left` | `Right` | `Top`, `Bottom`, `Height` |
| Vertical (Top, Middle, Bottom, MiddleCenter, TopScrolling, BottomScrolling) | `Top` | `Bottom` | `Left`, `Right`, `Width` |

For `Bottom` and `Right` modes, flow order is document order (top-to-bottom / left-to-right traversal), same as Top/Left. `Top`/`Left` anchors remain before-margins in flow traversal order. The END alignment shifts the entire block visually without reversing margin semantics.

**Margin resolution**: Flow-direction anchor values resolve as deltas, not absolute positions:
- `AnchorDimension.Absolute` → `dimension.pixels` (e.g., `Left: 8` → 8px margin)
- `AnchorDimension.Relative` → `dimension.ratio * contentArea.flowAxisSize` (e.g., `Left: 0.1` in a 200px-wide content area → 20px margin)

This differs from `AnchorCalculator.resolvePosition()` which adds `parentStart` to produce an absolute coordinate. Margin extraction produces a delta only.

**Algorithm change** (LayoutEngine.layoutFlowChildren, Pass 2):

For each child:
1. Read the child's anchor fields.
2. Extract flow-direction margins as deltas: `beforeMargin` from the before-anchor, `afterMargin` from the after-anchor (using the margin resolution above).
3. Advance `currentOffset` by `beforeMargin`.
4. Place child at `currentOffset` with its computed size (fixed, content-measured, or flex).
5. Build a **cross-axis-only AnchorValue** by nulling the flow-axis fields: for horizontal flows, null out `left`, `right`, and `width`; for vertical flows, null out `top`, `bottom`, and `height`. Preserve all cross-axis fields as-is.
6. Build a **slot rect**: flow-axis start is `contentArea.flowAxisStart + currentOffset` (currentOffset is relative to the content area's flow-axis origin), flow-axis size is from step 4. Cross-axis position and size come from the content area.
7. Call `AnchorCalculator.calculateBounds(crossAxisOnlyAnchor, slotRect)` to resolve cross-axis position and size. Compose the final child Rect from the flow-axis result (step 4) and the cross-axis result (step 7).
8. Call `calculateElementBounds` for the child's own children using the composed Rect as the parent bounds.
9. Advance `currentOffset` by child size + `afterMargin`.
10. If this is not the last child, advance `currentOffset` by `spacing` (the container's `Spacing` property). Spacing and margins accumulate — they are independent concepts.

**AnchorCalculator changes**: None. The calculator's logic is correct — the change is in how `LayoutEngine` constructs the AnchorValue before calling it.

## Testing Strategy

Each layer has independent test coverage:

**Layer 1 (Font Loading)**:
- Unit test: `GameFontLoader` loads known .ttf files from a test Assets.zip fixture, returns valid `FontFamily` objects.
- Unit test: Font name resolution maps all game references correctly.
- Integration: Install gate blocks editor when path is invalid.

**Layer 2 (Content Sizing)**:
- Unit test: `ContentMeasurerImpl` returns correct text dimensions for known strings at known font sizes (zoom-independent).
- Unit test: `LayoutEngine` with `ContentMeasurer` — a label in a Top flow gets intrinsic height instead of flex-fill.
- Unit test: A group with LayoutMode containing sized children returns correct intrinsic bounding box.
- Regression: Elements with explicit Width/Height are unaffected. FlexWeight elements are unaffected.

**Layer 3 (Flow Anchor Margins)**:
- Unit test: Child with `Anchor: (Right: 8)` in Center flow — child width is intrinsic, 8px gap follows.
- Unit test: Child with `Anchor: (Width: 144, Left: 4, Right: 4)` in Center flow — 4px before, 144px wide, 4px after.
- Unit test: Cross-axis anchor `Anchor: (Height: 1.0, Bottom: 8)` in horizontal flow — AnchorCalculator resolves height minus 8px from bottom within the slot.
- Unit test: Margin extraction at non-zero content area offset (e.g., contentArea.x = 400) produces correct delta, not absolute position.
- Regression: Non-flow layouts (no LayoutMode, Full) are completely unaffected.

**Visual validation**: Open StorageDrive.ui in the canvas after all three layers and compare against the in-game screenshot.

## Files Modified

| File | Change |
|---|---|
| `plugins/hyve-ui/src/com/hyve/ui/services/assets/GameFontLoader.kt` | New — .ttf extraction and FontFamily caching |
| `plugins/hyve-ui/src/com/hyve/ui/editor/HyveUIEditorContent.kt` | Add install path validation gate |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt` | Extract `resolveFontFamily()` helper, replace all system font proxies |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurer.kt` | New — interface + Axis enum |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/ContentMeasurerImpl.kt` | New — text/container measurement (zoom-independent) |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/layout/LayoutEngine.kt` | Accept ContentMeasurer, content sizing in Pass 1, margin extraction + cross-axis-only anchor in Pass 2 |
| `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt` | Accept ContentMeasurer? constructor param, forward to LayoutEngine |
| `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt` | Initialize GameFontLoader, pass to CanvasPainter |
| `plugins/hyve-ui/src/com/hyve/ui/composer/preview/PreviewPanel.kt` | Wire ContentMeasurer into preview CanvasState |
| `plugins/hyve-ui/testSrc/.../GameFontLoaderTest.kt` | New — font loading tests |
| `plugins/hyve-ui/testSrc/.../LayoutEngineTest.kt` | Add content sizing and margin tests |

## Out of Scope

- Loading .json glyph metrics for MSDF-exact advance values (future refinement if .ttf kerning diverges)
- Spacing property interaction with margins (Spacing is global; margins are per-child — they add)
- LeftCenterWrap content sizing (wrap layout already works differently)
- Visibility: hidden elements excluded from layout (documented behavior, separate task)
- FlexWeight + content-size interaction: elements with explicit FlexWeight use flex distribution in the flow axis regardless of intrinsic content size (FlexWeight takes precedence per the algorithm)
