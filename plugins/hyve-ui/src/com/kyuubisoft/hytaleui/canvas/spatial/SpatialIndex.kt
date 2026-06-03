// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.spatial

import com.kyuubisoft.hytaleui.rendering.layout.Rect

/**
 * Coarse spatial index for canvas element hit-testing. Uses a fixed-grid
 * bucket per [bucketSize]-canvas-pixels — for the typical 1920×1080 viewport
 * with a few hundred elements this collapses hit-test from O(n) tree walk
 * to O(k) bucket lookup where k is usually 1-2.
 *
 * Pure data structure; no Compose / IntelliJ deps. Lifecycle:
 *  1. CanvasState rebuilds the index whenever the layout changes (tree
 *     version bump or layout invalidation).
 *  2. Hit-test queries call [query] with screen-converted coordinates.
 *  3. Callers re-confirm with `findElementAt` for the final precise hit.
 *
 * Not a true quadtree — the constant-time grid lookup wins for the small
 * cell counts we deal with (≤256 buckets at the default 256-px grid).
 */
class SpatialIndex<T>(
    private val bucketSize: Float = 256f,
) {
    private val buckets: MutableMap<BucketKey, MutableList<Entry<T>>> = HashMap()
    private var size: Int = 0

    private data class BucketKey(val gx: Int, val gy: Int)
    private data class Entry<T>(val item: T, val rect: Rect)

    fun clear() {
        buckets.clear()
        size = 0
    }

    fun isEmpty(): Boolean = size == 0
    fun size(): Int = size

    /** Insert [item] indexed by [rect]; degrades to listing every bucket the rect overlaps. */
    fun insert(item: T, rect: Rect) {
        val (gx0, gy0) = bucketOf(rect.x, rect.y)
        val (gx1, gy1) = bucketOf(rect.right, rect.bottom)
        for (gx in gx0..gx1) {
            for (gy in gy0..gy1) {
                buckets.getOrPut(BucketKey(gx, gy)) { mutableListOf() }.add(Entry(item, rect))
            }
        }
        size++
    }

    /** Returns every indexed item whose rect contains the point ([x],[y]) — order undefined. */
    fun query(x: Float, y: Float): List<T> {
        val (gx, gy) = bucketOf(x, y)
        val bucket = buckets[BucketKey(gx, gy)] ?: return emptyList()
        return bucket.asSequence()
            .filter { it.rect.contains(x, y) }
            .map { it.item }
            .toList()
    }

    private fun bucketOf(x: Float, y: Float): Pair<Int, Int> = Pair(
        kotlin.math.floor(x / bucketSize).toInt(),
        kotlin.math.floor(y / bucketSize).toInt(),
    )

    private fun Rect.contains(x: Float, y: Float): Boolean =
        x >= this.x && x <= this.right && y >= this.y && y <= this.bottom
}
