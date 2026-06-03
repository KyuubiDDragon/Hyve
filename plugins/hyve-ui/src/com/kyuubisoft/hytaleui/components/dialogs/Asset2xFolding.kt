// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.dialogs

/**
 * Hytale auto-resolves the iOS/Web `@2x` suffix convention: an asset saved
 * as `Path/Tex@2x.png` is referenced in markup as `Path/Tex.png`, and the
 * engine picks the HiDPI variant on capable displays. See the
 * `hytale-asset-2x-convention` pitfall entry.
 *
 * In the picker we want users to see *one* entry per logical asset — the
 * base name — with the `@2x` variant collapsed as a per-entry "+ HiDPI"
 * badge so the list isn't twice as long as it should be.
 */
object Asset2xFolding {
    data class Folded(
        /** Base path as written in markup (no `@2x` suffix). */
        val basePath: String,
        /** True if a `@2x` companion exists on disk. */
        val hasHiDpi: Boolean,
    )

    /**
     * Fold a flat list of asset paths so that `Foo.png` and `Foo@2x.png`
     * collapse into a single [Folded] with `hasHiDpi = true`. Inputs
     * appear in their original order; the first occurrence of a base
     * name wins for ordering. A standalone `Foo@2x.png` (no base
     * companion) is emitted as base `Foo.png` with `hasHiDpi = true`.
     */
    fun fold(paths: List<String>): List<Folded> {
        val baseToHiDpi = LinkedHashMap<String, Boolean>()
        for (raw in paths) {
            val base = stripHiDpiSuffix(raw)
            val isHi = base != raw
            val existing = baseToHiDpi[base]
            baseToHiDpi[base] = (existing ?: false) || isHi
        }
        return baseToHiDpi.map { (path, hi) -> Folded(path, hi) }
    }

    /**
     * If [path] ends with `@2x` immediately before its extension, strip it.
     * Returns the input unchanged for paths without the suffix.
     *
     * Examples:
     *  - `Tex@2x.png` → `Tex.png`
     *  - `dir/Sub@2x.png` → `dir/Sub.png`
     *  - `Tex.png` → `Tex.png`
     *  - `Tex@2xish.png` → `Tex@2xish.png` (suffix must be exact)
     */
    fun stripHiDpiSuffix(path: String): String {
        val dot = path.lastIndexOf('.')
        if (dot < 0) return path
        val stem = path.substring(0, dot)
        val ext = path.substring(dot)
        return if (stem.endsWith("@2x")) stem.removeSuffix("@2x") + ext else path
    }
}
