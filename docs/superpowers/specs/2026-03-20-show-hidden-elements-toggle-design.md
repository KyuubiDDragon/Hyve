# Show Hidden Elements Toggle

## Problem

UI files that set `Visible: false` on the root or key elements render a blank canvas in the editor. The `CanvasPainter` skips the entire subtree (WPF Collapsed behavior), making it impossible to see or work on the layout. Many community `.ui` files use `Visible: false` on containers that are shown programmatically at runtime.

## Goal

Add a toolbar toggle that controls whether game-authored `Visible: false` elements are rendered. When enabled, hidden elements render at reduced opacity so you can edit them while still seeing which elements will be hidden at runtime.

## Design

### New Toggle State: `CanvasState.kt`

Following the existing `_showGrid` / `_darkCanvas` pattern:

```kotlin
private val _showHiddenElements = mutableStateOf(true)
val showHiddenElements: State<Boolean> = _showHiddenElements

fun toggleShowHiddenElements() {
    _showHiddenElements.value = !_showHiddenElements.value
}
```

Default value is `true` — hidden elements are shown by default so new files never render a blank canvas.

### New Toolbar Button: `CanvasView.kt`

Placed in the existing top-right `Row` (alongside `?` and sun/moon buttons), following the same styling pattern: 14dp icon in a hoverable box with tooltip.

- **Icon when `true`** (showing hidden): `AllIconsKeys.Actions.Show` (eye open)
- **Icon when `false`** (hiding hidden): `AllIconsKeys.General.HideToolWindow` (eye closed)
- **Tooltip:** `"Show hidden elements"` when hidden elements are currently hidden (toggle is off), `"Hide hidden elements"` when they are currently shown (toggle is on)
- **Click handler:** `state.toggleShowHiddenElements()`
- Same hover background and color logic as the existing dark/light toggle button.

### Modified Painter: `CanvasPainter.kt`

Replace the hard `return` at line 938 with conditional rendering:

```kotlin
if (!element.booleanProperty("Visible", true)) {
    if (!state.showHiddenElements.value) return
    // Render at ~30% opacity to indicate hidden-at-runtime
}
```

When `showHiddenElements` is `true` and the element has `Visible: false`, the element and its children are drawn at reduced opacity (~0.3 alpha). This requires wrapping the element's draw calls in a `saveLayer` / `restore` pair with an alpha paint, so the opacity applies to the entire subtree composited together (not each child individually).

When `showHiddenElements` is `false`, behavior is unchanged — the element and children are skipped.

### Visibility Architecture (unchanged)

Three-layer system remains intact:

1. **Editor metadata visibility** (`element.metadata.visible`): Hierarchy tree eye icon. Editor-only, persisted in sidecar files. Controlled per-element.
2. **Game-authored visibility** (`element.booleanProperty("Visible")`): Content property from the `.ui` file. This is what the new toggle controls rendering of.
3. **Layout bounds visibility** (`bounds.visible`): Viewport culling. Automatic.

The new toggle only affects layer 2. Layers 1 and 3 are unaffected.

## Files Changed

| File | Change |
|------|--------|
| `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt` | Add `_showHiddenElements` toggle state |
| `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt` | Add eye icon toggle button to toolbar row |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt` | Replace hard return with conditional opacity rendering |

## Testing

- Unit test: `CanvasState.toggleShowHiddenElements()` flips the state, default is `true`.
- Manual: Open a `.ui` file with `Visible: false` on root. Verify elements render at reduced opacity by default. Toggle the button off, verify canvas goes blank. Toggle back on, verify elements reappear.
