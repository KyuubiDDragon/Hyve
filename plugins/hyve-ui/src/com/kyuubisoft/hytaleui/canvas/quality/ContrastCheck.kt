// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.quality

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WCAG 2.0 relative-luminance contrast ratio. Used to flag text whose
 * Color/Background pair falls below AA / AAA thresholds. Pure arithmetic
 * — no Compose dependency so the unit tests don't need a UI runtime.
 */
object ContrastCheck {
    enum class Rating { AAA, AA, FAIL }

    /**
     * Returns the WCAG contrast ratio between two `0xRRGGBB`-style ints.
     * Range: 1.0 (identical) … 21.0 (black-on-white). Alpha is ignored —
     * compositing simulation would require knowing what's behind the
     * translucent layer, which the engine doesn't tell us at edit-time.
     */
    fun ratio(fg: Int, bg: Int): Double {
        val l1 = luminance(fg)
        val l2 = luminance(bg)
        val (light, dark) = if (l1 >= l2) l1 to l2 else l2 to l1
        return (light + 0.05) / (dark + 0.05)
    }

    fun rate(fg: Int, bg: Int, isLargeText: Boolean = false): Rating {
        val r = ratio(fg, bg)
        val aa = if (isLargeText) 3.0 else 4.5
        val aaa = if (isLargeText) 4.5 else 7.0
        return when {
            r >= aaa -> Rating.AAA
            r >= aa -> Rating.AA
            else -> Rating.FAIL
        }
    }

    private fun luminance(rgb: Int): Double {
        val r = channelLin((rgb shr 16) and 0xFF)
        val g = channelLin((rgb shr 8) and 0xFF)
        val b = channelLin(rgb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun channelLin(byte: Int): Double {
        val srgb = byte / 255.0
        return if (srgb <= 0.03928) srgb / 12.92 else ((srgb + 0.055) / 1.055).pow(2.4)
    }

    /**
     * Convenience: parse `#RRGGBB` (alpha tolerated and ignored) and return
     * the raw 0xRRGGBB int. Returns null on malformed input — caller picks
     * a sensible default (e.g., DEFAULT_TEXT) without throwing.
     */
    fun parseHex(hex: String): Int? {
        val clean = hex.trim().removePrefix("#")
        val rgb = when (clean.length) {
            6, 8 -> clean.substring(0, 6)
            3 -> clean.map { "$it$it" }.joinToString("")
            else -> return null
        }
        return try { rgb.toInt(16) } catch (_: NumberFormatException) { null }
    }
}
