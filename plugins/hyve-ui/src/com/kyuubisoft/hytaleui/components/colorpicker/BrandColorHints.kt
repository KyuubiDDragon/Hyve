// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.colorpicker

import kotlin.math.sqrt

/**
 * Known macro colours from `Common.ui` and the KyuubiSoftHytaleUI design
 * system. When a user dials in a hex close to one of these, the picker
 * surfaces a "Did you mean `@AccentColor`?" hint so palette discipline is
 * preserved instead of slowly drifting into near-duplicates.
 *
 * Distance is plain RGB Euclidean — good enough to flag "obviously similar"
 * picks (≤ ~25/255 per channel) without flagging deliberately different
 * shades. CIE76/2000 would be more perceptually correct but the dependency
 * isn't worth it for a hint.
 */
object BrandColorHints {
    data class BrandColor(val name: String, val hex: String)

    /** Hand-curated subset; extend as the project grows. */
    val DEFAULT_BRAND_COLORS: List<BrandColor> = listOf(
        BrandColor("@AccentColor", "#FFB400"),
        BrandColor("@PrimaryColor", "#3C8DCB"),
        BrandColor("@DangerColor", "#D14545"),
        BrandColor("@SuccessColor", "#5BAA4D"),
        BrandColor("@WarningColor", "#E0A33F"),
        BrandColor("@TextPrimary", "#F4F1E8"),
        BrandColor("@TextSecondary", "#A8A8A8"),
        BrandColor("@TextMuted", "#6D6D6D"),
        BrandColor("@PanelBg", "#1A1A1A"),
        BrandColor("@PanelBgLight", "#2A2A2A"),
        BrandColor("@HoneyAccent", "#F2A93B"),
    )

    /** Default similarity threshold — distance in 0..255 RGB Euclidean space. */
    const val DEFAULT_THRESHOLD: Float = 24f

    /**
     * Closest known brand colour to [hex] within [threshold] RGB-distance, or
     * `null` if nothing matches. Input may be `#RGB` / `#RRGGBB` / `#RRGGBBAA`
     * / legacy float form — alpha is ignored.
     */
    fun suggest(
        hex: String,
        palette: List<BrandColor> = DEFAULT_BRAND_COLORS,
        threshold: Float = DEFAULT_THRESHOLD
    ): BrandColor? {
        val (rgb, _) = splitColorOpacity(hex.trim())
        val target = rgbTriple(rgb) ?: return null
        var best: BrandColor? = null
        var bestDist = Float.MAX_VALUE
        for (brand in palette) {
            val candidate = rgbTriple(brand.hex) ?: continue
            // Skip exact matches — there's no value in suggesting a name for a
            // colour the user is literally already typing as that hex.
            if (candidate == target) return brand
            val d = distance(target, candidate)
            if (d < bestDist) {
                bestDist = d
                best = brand
            }
        }
        return if (bestDist <= threshold) best else null
    }

    private fun rgbTriple(hex: String): Triple<Int, Int, Int>? {
        val clean = hex.removePrefix("#")
        val normalized = when (clean.length) {
            3 -> clean.map { "$it$it" }.joinToString("")
            6, 8 -> clean.substring(0, 6)
            else -> return null
        }
        return try {
            Triple(
                normalized.substring(0, 2).toInt(16),
                normalized.substring(2, 4).toInt(16),
                normalized.substring(4, 6).toInt(16),
            )
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun distance(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Float {
        val dr = (a.first - b.first).toFloat()
        val dg = (a.second - b.second).toFloat()
        val db = (a.third - b.third).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }
}
