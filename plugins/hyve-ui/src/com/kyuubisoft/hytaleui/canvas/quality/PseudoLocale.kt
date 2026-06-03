// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.quality

/**
 * Pseudo-localisation transforms — render real text through one of these
 * to flush out hard-to-spot i18n bugs (overflow into adjacent panes,
 * missing diacritic support, hard-coded width assumptions). Pick any
 * mode in the canvas chrome; the Painter substitutes the result for
 * `PropertyValue.Text` content during render only — the underlying
 * model stays unchanged.
 */
object PseudoLocale {
    enum class Mode(val label: String) {
        OFF("Off"),
        EXPAND("Expand (1.4×)"),
        ACCENT("Diacritics"),
        BIDI("RTL marker"),
        CJK("CJK width sample"),
    }

    private val accentTable = mapOf(
        'a' to 'á', 'A' to 'Á', 'e' to 'é', 'E' to 'É',
        'i' to 'í', 'I' to 'Í', 'o' to 'ó', 'O' to 'Ó',
        'u' to 'ú', 'U' to 'Ú', 'n' to 'ñ', 'N' to 'Ñ',
        'c' to 'ç', 'C' to 'Ç', 's' to 'š', 'S' to 'Š',
    )

    fun apply(text: String, mode: Mode): String = when (mode) {
        Mode.OFF -> text
        Mode.EXPAND -> expand(text)
        Mode.ACCENT -> text.map { accentTable[it] ?: it }.joinToString("")
        Mode.BIDI -> "‮$text‬"  // wrap in RTL-override / pop-direction
        Mode.CJK -> text.map { c -> if (c.isLetterOrDigit()) cjkSample(c) else c }.joinToString("")
    }

    private fun expand(text: String): String {
        // Pad ~40 % longer with a stretch character so the user sees layout
        // overflow without losing legibility. Avoid pure whitespace — many
        // string-trim helpers would silently undo it.
        val extra = ((text.length * 0.4f).toInt()).coerceAtLeast(2)
        return "⟦$text${"·".repeat(extra)}⟧"
    }

    // Cheap "this would be wider" simulator — every alphanumeric becomes a
    // mid-width CJK glyph that doubles cell width in a typical font.
    private fun cjkSample(c: Char): Char = when (c.lowercaseChar()) {
        in 'a'..'m' -> '日'
        in 'n'..'z' -> '本'
        in '0'..'9' -> '〇'
        else -> c
    }
}
