# Unified Flow Layout Engine

## Problem

The LayoutEngine incorrectly implements several Hytale layout modes:

1. **Center/Middle/CenterMiddle** are treated as independent anchor positioning (each child positioned separately within parent), but per Hytale docs they are sequential flow layouts with alignment centering.
2. **Right/Bottom/BottomScrolling** reverse child order (R-to-L / B-to-T), but per Hytale docs they flow forward (L-to-R / T-to-B) with end-alignment.
3. **MiddleCenter** (vertical flow, centered both axes) is not implemented.
4. **RightScrolling** (horizontal flow, right-aligned, scrollable) is not implemented.
5. Center/Middle/CenterMiddle also have a **double anchor application** bug — the child's anchor is applied once to compute `childBounds`, then again inside `calculateBounds()`.

## Authoritative Reference

From official Hytale documentation (`enums/layoutmode.md`):

| Mode | Description |
|------|-------------|
| Left | L-to-R, aligned left |
| Center | L-to-R, aligned center |
| Right | L-to-R, aligned right |
| Top | T-to-B, aligned top |
| Middle | T-to-B, aligned middle |
| Bottom | T-to-B, aligned bottom |
| CenterMiddle | L-to-R, centered both axes |
| MiddleCenter | T-to-B, centered both axes |

## Design

### Data Model

```kotlin
private data class FlowConfig(
    val isVertical: Boolean,
    val primaryAlign: Alignment,
    val crossAlign: Alignment
)

private enum class Alignment { START, CENTER, END }
```

Every flow layout mode maps to a FlowConfig:

| Mode | isVertical | primaryAlign | crossAlign |
|------|-----------|-------------|------------|
| Left | false | START | START |
| Center | false | CENTER | START |
| Right | false | END | START |
| Top | true | START | START |
| Middle | true | CENTER | START |
| Bottom | true | END | START |
| CenterMiddle | false | CENTER | CENTER |
| MiddleCenter | true | CENTER | CENTER |
| LeftScrolling | false | START | START |
| RightScrolling | false | END | START |
| TopScrolling | true | START | START |
| BottomScrolling | true | END | START |

### Algorithm (3-pass)

**Pass 1 — Measure**: Collect fixedSize (from Width/Height anchor) and flexWeight per child. Calculate remainingSpace for flex distribution. Identical to current implementation.

**Pass 2 — Place forward**: Always place children in document order. Each child gets a slot. `calculateElementBounds(child, slot)` applies the child's anchor within the slot. Track `totalUsed` via visual end tracking (preserves negative offset pull-back behavior). Visual end tracking operates on pre-shift coordinates — since the alignment shift is a uniform translation, relative positions are preserved.

**Pass 3 — Align + shift**: Calculate alignment offsets:
- Primary: START=0, CENTER=(totalSpace-totalUsed)/2, END=totalSpace-totalUsed. If totalUsed exceeds totalSpace, offset is clamped to 0 (children overflow past the end edge).
- Cross: Only for CENTER cross-align (CenterMiddle/MiddleCenter). Calculate bounding box of all children in the cross axis, center it within content area. Individual cross-axis positioning within the bounding box is handled by each child's own anchor (AnchorCalculator Case 4 auto-centers width/height-only anchors).
- Recursively shift all descendant bounds by (dx, dy) by walking the element tree (not iterating the results map).

### Changes

1. `STACK_LAYOUT_MODES` expands to include Center, Middle, CenterMiddle, MiddleCenter, RightScrolling
2. `layoutStackChildren` becomes `layoutFlowChildren` — removes `isReversed`, adds alignment pass
3. Center/Middle/CenterMiddle branch in `calculateElementBounds` is deleted
4. `calculateBounds` — new modes route through same anchor path as other flow modes
5. `Rect` gets `offset(dx, dy)` helper
6. New recursive `shiftBoundsRecursive` helper shifts descendants after alignment

### Unchanged

- AnchorCalculator
- Pass 1 measure logic (fixedSize/flexWeight)
- Visual end tracking for negative offsets
- Padding, Spacing
- Full, LeftCenterWrap modes
- Non-layout containers

### Test Changes

Updated tests (behavior changes per Hytale docs):
- Right: forward + right-aligned (c1 leftmost, group right-aligned)
- Bottom: forward + bottom-aligned (c1 topmost, group bottom-aligned)
- BottomScrolling: forward + bottom-aligned
- Spacing in Right/Bottom: forward ordering

Preserved tests (single-child behavior unchanged):
- Center with single child
- CenterMiddle with single child
- Middle with single child

New tests:
- Center with multiple children (horizontal flow + centering)
- Middle with multiple children (vertical flow + centering)
- CenterMiddle with multiple children (both-axis centering)
- MiddleCenter with multiple children
- RightScrolling mode
- Center/Middle with FlexWeight
- Center/Middle with spacing
