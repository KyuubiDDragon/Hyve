// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import androidx.compose.ui.geometry.Offset
import com.kyuubisoft.hytaleui.rendering.layout.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure snap calculation functions for element alignment guides.
 *
 * Follows the AnchorMath.kt pattern — top-level pure functions, zero dependencies,
 * trivially testable. Computes snap corrections and guide lines when dragging
 * elements near other elements on the canvas.
 */

enum class SnapAxis { HORIZONTAL, VERTICAL }

/**
 * A visual guide line shown when elements align.
 *
 * @param axis Whether this is a horizontal or vertical guide
 * @param position Canvas-space coordinate of the line (x for VERTICAL, y for HORIZONTAL)
 * @param spanStart Extent start (min of involved elements along the perpendicular axis)
 * @param spanEnd Extent end (max of involved elements along the perpendicular axis)
 */
data class SnapGuide(
    val axis: SnapAxis,
    val position: Float,
    val spanStart: Float,
    val spanEnd: Float,
    /**
     * Perpendicular distance from the moving rect's snapped edge to the
     * target rect's matched edge — what the inline "32px" badge renders.
     * `null` for guides where no single distance applies (centre-aligns,
     * spanning user-guides).
     */
    val distance: Float? = null,
)

/**
 * Result of a snap calculation.
 *
 * @param snapDelta Correction to apply to raw drag offset
 * @param guides Guide lines to render
 */
data class SnapResult(
    val snapDelta: Offset,
    val guides: List<SnapGuide>
) {
    companion object {
        val NONE = SnapResult(Offset.Zero, emptyList())
    }
}

/** Default snap threshold in canvas pixels. */
const val SNAP_THRESHOLD = 5f

/**
 * Calculate snap correction and guide lines for a moving element against targets.
 *
 * Algorithm per axis:
 * 1. Extract 3 reference positions from moving rect: left/center/right (or top/center/bottom)
 * 2. For each target, extract same 3 positions
 * 3. Compare all 9 pairs — find closest match within threshold
 * 4. The closest match wins; collect all guide lines at that distance
 * 5. Return snap delta (correction) + guide lines
 *
 * @param movingBounds Dragged element(s) bbox AFTER raw offset, BEFORE snap
 * @param targetBounds All non-selected visible elements' bounds
 * @param threshold Maximum distance in canvas pixels for snapping
 * @param customVertical X positions of user-placed vertical guides — snap target the moving rect aligns to
 * @param customHorizontal Y positions of user-placed horizontal guides — same idea
 * @param parentRect Optional containing rect; passing it snaps the moving edges to the parent's inner edges
 */
fun calculateSnap(
    movingBounds: Rect,
    targetBounds: List<Rect>,
    threshold: Float = SNAP_THRESHOLD,
    customVertical: List<Float> = emptyList(),
    customHorizontal: List<Float> = emptyList(),
    parentRect: Rect? = null,
): SnapResult {
    if (targetBounds.isEmpty() && customVertical.isEmpty() && customHorizontal.isEmpty() && parentRect == null) {
        return SnapResult.NONE
    }

    // Extract reference positions for the moving rect
    val movingH = floatArrayOf(movingBounds.x, movingBounds.centerX, movingBounds.right)
    val movingV = floatArrayOf(movingBounds.y, movingBounds.centerY, movingBounds.bottom)

    // Best horizontal snap (corrects X)
    var bestHDist = Float.MAX_VALUE
    var bestHDelta = 0f
    val hGuides = mutableListOf<SnapGuide>()

    // Best vertical snap (corrects Y)
    var bestVDist = Float.MAX_VALUE
    var bestVDelta = 0f
    val vGuides = mutableListOf<SnapGuide>()

    for (target in targetBounds) {
        val targetH = floatArrayOf(target.x, target.centerX, target.right)
        val targetV = floatArrayOf(target.y, target.centerY, target.bottom)

        // Check horizontal alignment (vertical guide lines — corrects X position)
        for (mPos in movingH) {
            for (tPos in targetH) {
                val dist = abs(mPos - tPos)
                if (dist > threshold) continue

                val delta = tPos - mPos
                if (dist < bestHDist) {
                    bestHDist = dist
                    bestHDelta = delta
                    hGuides.clear()
                    hGuides.add(makeVerticalGuide(tPos, movingBounds, target))
                } else if (dist == bestHDist && delta == bestHDelta) {
                    hGuides.add(makeVerticalGuide(tPos, movingBounds, target))
                }
            }
        }

        // Check vertical alignment (horizontal guide lines — corrects Y position)
        for (mPos in movingV) {
            for (tPos in targetV) {
                val dist = abs(mPos - tPos)
                if (dist > threshold) continue

                val delta = tPos - mPos
                if (dist < bestVDist) {
                    bestVDist = dist
                    bestVDelta = delta
                    vGuides.clear()
                    vGuides.add(makeHorizontalGuide(tPos, movingBounds, target))
                } else if (dist == bestVDist && delta == bestVDelta) {
                    vGuides.add(makeHorizontalGuide(tPos, movingBounds, target))
                }
            }
        }
    }

    // Parent-padding snap — moving rect's inner edges to parent's inner edges.
    // Only the L/T/R/B edges (not centers) — centring against a parent fights
    // the LayoutMode and confuses users.
    if (parentRect != null) {
        val pairs = listOf(
            movingBounds.x to parentRect.x,
            movingBounds.right to parentRect.right,
        )
        for ((mPos, tPos) in pairs) {
            val dist = abs(mPos - tPos)
            if (dist > threshold) continue
            val delta = tPos - mPos
            if (dist < bestHDist) {
                bestHDist = dist
                bestHDelta = delta
                hGuides.clear()
                hGuides.add(makeVerticalGuide(tPos, movingBounds, parentRect))
            }
        }
        val vPairs = listOf(
            movingBounds.y to parentRect.y,
            movingBounds.bottom to parentRect.bottom,
        )
        for ((mPos, tPos) in vPairs) {
            val dist = abs(mPos - tPos)
            if (dist > threshold) continue
            val delta = tPos - mPos
            if (dist < bestVDist) {
                bestVDist = dist
                bestVDelta = delta
                vGuides.clear()
                vGuides.add(makeHorizontalGuide(tPos, movingBounds, parentRect))
            }
        }
    }

    // Custom user guides — full-canvas span (no companion rect to bound the line).
    for (tPos in customVertical) {
        for (mPos in movingH) {
            val dist = abs(mPos - tPos)
            if (dist > threshold) continue
            val delta = tPos - mPos
            if (dist < bestHDist) {
                bestHDist = dist
                bestHDelta = delta
                hGuides.clear()
                hGuides.add(SnapGuide(SnapAxis.VERTICAL, tPos, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY))
            }
        }
    }
    for (tPos in customHorizontal) {
        for (mPos in movingV) {
            val dist = abs(mPos - tPos)
            if (dist > threshold) continue
            val delta = tPos - mPos
            if (dist < bestVDist) {
                bestVDist = dist
                bestVDelta = delta
                vGuides.clear()
                vGuides.add(SnapGuide(SnapAxis.HORIZONTAL, tPos, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY))
            }
        }
    }

    val snapDeltaX = if (bestHDist <= threshold) bestHDelta else 0f
    val snapDeltaY = if (bestVDist <= threshold) bestVDelta else 0f

    if (snapDeltaX == 0f && snapDeltaY == 0f && hGuides.isEmpty() && vGuides.isEmpty()) {
        return SnapResult.NONE
    }

    // Merge overlapping guides on the same axis+position into one with the widest span
    val mergedGuides = (hGuides + vGuides)
        .groupBy { it.axis to it.position }
        .map { (_, group) ->
            group.reduce { acc, g ->
                SnapGuide(acc.axis, acc.position, min(acc.spanStart, g.spanStart), max(acc.spanEnd, g.spanEnd))
            }
        }

    return SnapResult(
        snapDelta = Offset(snapDeltaX, snapDeltaY),
        guides = mergedGuides
    )
}

/**
 * Compute the union bounding box of a list of rects.
 * Returns null for an empty list.
 */
fun boundingBoxOf(rects: List<Rect>): Rect? {
    if (rects.isEmpty()) return null
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = Float.MIN_VALUE
    var maxY = Float.MIN_VALUE
    for (r in rects) {
        minX = min(minX, r.x)
        minY = min(minY, r.y)
        maxX = max(maxX, r.right)
        maxY = max(maxY, r.bottom)
    }
    return Rect.fromEdges(minX, minY, maxX, maxY)
}

/** Create a VERTICAL guide line at the given x position, spanning both rects vertically. */
private fun makeVerticalGuide(x: Float, a: Rect, b: Rect): SnapGuide {
    val spanStart = min(a.y, b.y)
    val spanEnd = max(a.bottom, b.bottom)
    // Horizontal pixel distance between the two rects' closest x-edges. Zero
    // when they overlap; rendered as a "32px" badge next to the guide line.
    val gap = when {
        a.right < b.x -> b.x - a.right
        b.right < a.x -> a.x - b.right
        else -> 0f
    }
    return SnapGuide(SnapAxis.VERTICAL, x, spanStart, spanEnd, distance = gap)
}

/** Create a HORIZONTAL guide line at the given y position, spanning both rects horizontally. */
private fun makeHorizontalGuide(y: Float, a: Rect, b: Rect): SnapGuide {
    val spanStart = min(a.x, b.x)
    val spanEnd = max(a.right, b.right)
    val gap = when {
        a.bottom < b.y -> b.y - a.bottom
        b.bottom < a.y -> a.y - b.bottom
        else -> 0f
    }
    return SnapGuide(SnapAxis.HORIZONTAL, y, spanStart, spanEnd, distance = gap)
}

/**
 * Equal-distribution snap: when the moving rect lands between two siblings
 * such that the gap-pair (left-of-moving, right-of-moving) is within
 * [threshold] of being equal, snap so they become exactly equal. Mirrors
 * Figma's "equal distribution" guides.
 *
 * Run per axis independently. Returns the X (or Y) delta to apply plus a
 * single guide marker at the snap position; caller composes it into the
 * larger [SnapResult] flow.
 */
fun equalDistributionSnapX(
    movingBounds: Rect,
    targetBounds: List<Rect>,
    threshold: Float = SNAP_THRESHOLD,
): SnapResult {
    if (targetBounds.size < 2) return SnapResult.NONE
    // Find one target whose right edge sits to the left of moving, and one
    // whose left edge sits to the right — i.e. moving is between them.
    val leftTargets = targetBounds.filter { it.right <= movingBounds.x }
    val rightTargets = targetBounds.filter { it.x >= movingBounds.right }
    if (leftTargets.isEmpty() || rightTargets.isEmpty()) return SnapResult.NONE

    val left = leftTargets.maxBy { it.right }
    val right = rightTargets.minBy { it.x }
    val gapL = movingBounds.x - left.right
    val gapR = right.x - movingBounds.right
    val deltaToEqual = (gapR - gapL) / 2f
    if (abs(deltaToEqual) > threshold) return SnapResult.NONE
    // Composite guide — two horizontal-bracket markers, one each side. We
    // model them as two SnapGuides on the same axis so the painter can
    // render both badges.
    val targetX = movingBounds.centerX + deltaToEqual
    val equalGap = (gapL + gapR) / 2f
    val span = min(left.y, right.y) to max(left.bottom, right.bottom)
    return SnapResult(
        snapDelta = Offset(deltaToEqual, 0f),
        guides = listOf(
            SnapGuide(SnapAxis.VERTICAL, left.right + equalGap / 2f, span.first, span.second, distance = equalGap),
            SnapGuide(SnapAxis.VERTICAL, right.x - equalGap / 2f, span.first, span.second, distance = equalGap),
            // Provide an explicit anchor at the moving rect's new centre so
            // the painter has a place to drop the centre marker.
            SnapGuide(SnapAxis.VERTICAL, targetX, span.first, span.second, distance = null),
        )
    )
}

/** Vertical-axis equivalent of [equalDistributionSnapX]. */
fun equalDistributionSnapY(
    movingBounds: Rect,
    targetBounds: List<Rect>,
    threshold: Float = SNAP_THRESHOLD,
): SnapResult {
    if (targetBounds.size < 2) return SnapResult.NONE
    val topTargets = targetBounds.filter { it.bottom <= movingBounds.y }
    val bottomTargets = targetBounds.filter { it.y >= movingBounds.bottom }
    if (topTargets.isEmpty() || bottomTargets.isEmpty()) return SnapResult.NONE

    val top = topTargets.maxBy { it.bottom }
    val bottom = bottomTargets.minBy { it.y }
    val gapT = movingBounds.y - top.bottom
    val gapB = bottom.y - movingBounds.bottom
    val deltaToEqual = (gapB - gapT) / 2f
    if (abs(deltaToEqual) > threshold) return SnapResult.NONE
    val targetY = movingBounds.centerY + deltaToEqual
    val equalGap = (gapT + gapB) / 2f
    val span = min(top.x, bottom.x) to max(top.right, bottom.right)
    return SnapResult(
        snapDelta = Offset(0f, deltaToEqual),
        guides = listOf(
            SnapGuide(SnapAxis.HORIZONTAL, top.bottom + equalGap / 2f, span.first, span.second, distance = equalGap),
            SnapGuide(SnapAxis.HORIZONTAL, bottom.y - equalGap / 2f, span.first, span.second, distance = equalGap),
            SnapGuide(SnapAxis.HORIZONTAL, targetY, span.first, span.second, distance = null),
        )
    )
}

/**
 * Round [value] to the nearest integer pixel when [enabled]. Used at the very
 * tail of the drag pipeline so layout maths stays floating-point but emitted
 * positions match what the user sees.
 */
fun pixelSnap(value: Float, enabled: Boolean): Float = if (enabled) kotlin.math.round(value) else value
