# UI Rendering Parity: Anchor Fill Directives & Template Chrome

**Date**: 2026-03-20
**Status**: Approved
**Scope**: Fix layout and visual rendering gaps for template-based .ui files in the Hyve editor

## Problem

When a .ui file uses Hytale's template system (`$C.@DecoratedContainer`, etc.), the Hyve editor's layout doesn't match the in-game rendering. Two root causes:

1. **Anchor `Horizontal` and `Vertical` fill directives are silently dropped during parsing.** Hytale uses `Horizontal: 1` (fill parent width) and `Vertical: 1` (fill parent height) as anchor shorthands. The Hyve parser only extracts the 6 standard fields (Left, Top, Right, Bottom, Width, Height) and ignores these. This causes elements to collapse or misposition.

2. **Template background textures need verification.** After template expansion, `@DecoratedContainer` becomes a Group with nine-patch background textures (e.g., `Common/ContainerPatch.png`). The CanvasPainter supports nine-patch rendering. The AssetLoader already includes `Client/Data/Game/Interface/` as a search prefix, so these paths may already resolve — this needs runtime verification before any code changes.

## Evidence

- StorageDrive.ui uses `Horizontal: 1` / `Vertical: 1` in 5 anchor declarations
- 1,027 vanilla element IDs analyzed; all layout patterns use these directives
- CanvasPainter audit confirms all 20 RenderStrategies are implemented (ProgressBar, ItemGrid, NumberField, Button, nine-patch backgrounds all work)
- LayoutEngine audit confirms all layout modes work (Top, Center, CenterMiddle, Middle, FlexWeight)
- The ONLY layout gap is the missing Horizontal/Vertical anchor parsing

## Design

### 1. Anchor Horizontal/Vertical Parsing

**Semantics:**
- `Horizontal: 1` = fill 100% of parent width (equivalent to `Width: 100%`)
- `Vertical: 1` = fill 100% of parent height (equivalent to `Height: 100%`)
- Values other than 1 scale proportionally (e.g., `Horizontal: 0.5` = 50% width)
- Explicit `Width`/`Height` takes priority over `Horizontal`/`Vertical`

**Changes:**

#### UIParser.kt — `isAnchorTuple` gate + `parseAnchorFromTuple`

**Gate fix**: `isAnchorTuple` currently returns true only when the tuple contains at least one standard anchor key (`Left, Top, Right, Bottom, Width, Height`). A tuple like `Anchor: (Vertical: 1)` — which StorageDrive.ui uses on line 24 — contains no standard keys and is silently rejected. The `anchorKeys` set must be expanded to include `"Horizontal"` and `"Vertical"` so these tuples are recognized as anchors.

**Parsing fix**: In `parseAnchorFromTuple`, add a dedicated fill-dimension helper that always produces `AnchorDimension.Relative`:
```kotlin
fun getFillDimension(key: String): AnchorDimension? {
    return when (val value = tuple[key]) {
        is PropertyValue.Number -> AnchorDimension.Relative(value.value.toFloat())
        is PropertyValue.Percent -> AnchorDimension.Relative(value.ratio.toFloat())
        else -> null
    }
}
```

This is distinct from the standard `getDimension` which produces `Absolute` for bare numbers. `Horizontal: 1` semantically means "fill 100% of parent" (Relative), not "1 pixel" (Absolute).

Apply fill dimensions only when Width/Height are not explicitly set:
```
width  = getDimension("Width")  ?: getFillDimension("Horizontal")
height = getDimension("Height") ?: getFillDimension("Vertical")
```

Preserve the original field names in `fieldOrder` for export round-trip fidelity.

#### VariableAwareParser.kt — `tryConvertToAnchor`

Same two fixes needed here, since this path handles anchor tuples that were unresolved expressions during the first parsing pass:

1. **Gate fix**: Expand the `anchorKeys` check to include `"Horizontal"` and `"Vertical"` so pure fill-directive tuples are recognized.
2. **Parsing fix**: Add the same `getFillDimension` helper. Apply `width ?: getFillDimension("Horizontal")` and `height ?: getFillDimension("Vertical")`.

#### AnchorCalculator.kt — No changes needed
The calculator already handles `AnchorDimension.Relative` for Width/Height. Converting Horizontal/Vertical to relative Width/Height at parse time means no calculator changes are required.

### 2. Template Background Texture Resolution

After template expansion, `@DecoratedContainer` produces elements with backgrounds like:
```
Background: (TexturePath: "Common/ContainerPatch.png", Border: 23);
```

These paths are relative to the Interface directory root.

**Change:**

#### AssetLoader.kt — Verify at runtime, fix only if needed
The AssetLoader already includes `Client/Data/Game/Interface/` as a search prefix in both ZIP and disk lookup paths (lines 126-127, 156). This should handle Interface-relative texture references like `Common/ContainerPatch.png`.

**Action**: Before writing any code, verify at runtime by opening a vanilla .ui file that uses `@DecoratedContainer` in the editor and checking whether the container background texture loads. If it loads, no AssetLoader changes are needed (remove from Files Changed). If it fails, add a failing test that names the exact path and expected ZIP entry, then fix.

No new rendering code is needed regardless. The CanvasPainter already renders:
- Nine-patch backgrounds (with Border, HorizontalBorder, VerticalBorder)
- Solid color backgrounds
- Texture backgrounds with stretch modes

## Out of Scope

- **Missing mod-specific templates**: `@PageOverlay` and `@NumberField` are not defined in vanilla Common.ui. They are likely defined in the mod's own codebase. The renderer handles them correctly once they exist in the import chain.
- **Pixel-perfect in-game match**: The game uses NoesisGUI with full GPU rendering. The editor provides design-time preview fidelity, not runtime replication.
- **New render strategies**: All element types used by StorageDrive.ui (Group, Label, Button, ItemGrid, ProgressBar, NumberField) are already supported.

## Files Changed

| File | Change |
|------|--------|
| `UIParser.kt` | Add Horizontal/Vertical to anchor tuple parsing |
| `VariableAwareParser.kt` | Add Horizontal/Vertical to `tryConvertToAnchor` |
| `AssetLoader.kt` | Verify at runtime; change only if textures don't resolve |

## Testing

1. **Unit: Gate recognition** — Verify `isAnchorTuple` returns true for tuples containing only Horizontal/Vertical (no standard keys), e.g., `(Vertical: 1)`
2. **Unit: Anchor parsing** — Parse anchor tuples containing Horizontal/Vertical, verify they produce correct AnchorDimension.Relative values
3. **Unit: Priority** — Verify explicit Width/Height overrides Horizontal/Vertical
3. **Unit: AnchorCalculator** — Verify relative dimensions produce correct bounds (existing tests may cover this)
4. **Unit: Round-trip** — Parse and export a file with Horizontal/Vertical anchors, verify original field names preserved
5. **Integration: Asset resolution** — Verify vanilla Interface textures resolve via AssetLoader
6. **Manual: StorageDrive.ui** — Open in editor, compare layout structure against in-game screenshot
