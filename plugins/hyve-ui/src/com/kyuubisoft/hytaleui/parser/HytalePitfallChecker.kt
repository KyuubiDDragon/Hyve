// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.parser

/**
 * Pure-Kotlin Hytale-specific `.ui` linter. Catches the silent crash patterns
 * documented in the KS-team pitfall corpus before the asset loader does.
 *
 * The Hytale renderer rejects many syntactically valid markup forms with the
 * unhelpful "Could not find document" error — sometimes against a *different*
 * file than the one that actually broke. This linter surfaces those traps as
 * editor diagnostics so authors get a real line/column and a fix hint.
 *
 * No IntelliJ dependency: the IDE bridge (e.g. `KyuubiSoftHytaleUIExternalAnnotator`)
 * adapts the [PitfallIssue] list to platform annotations.
 */
object HytalePitfallChecker {

    /** Severity ranking used by both editor annotations and the IDE Problems panel. */
    enum class Severity { ERROR, WARNING, INFO }

    /**
     * One reported issue. Offsets are absolute into the source text supplied
     * to [check] and are 0-based, half-open `[startOffset, endOffset)`.
     */
    data class PitfallIssue(
        val ruleId: String,
        val severity: Severity,
        val message: String,
        val startOffset: Int,
        val endOffset: Int,
        /** Optional drop-in replacement for the offending range. Null when no deterministic fix exists. */
        val quickFix: String? = null,
        /** Short label shown next to the quick-fix button (e.g. "Replace with `Start`"). */
        val quickFixLabel: String? = null
    )

    /**
     * Lint [source] against the full pitfall catalogue. Returns issues in
     * source order. Callers may filter by severity if the consuming UI cares.
     */
    fun check(source: String): List<PitfallIssue> {
        val raw = mutableListOf<PitfallIssue>()
        raw += alignmentValueChecks(source)
        raw += layoutModeWhitelistCheck(source)
        raw += widgetTypeBlacklistChecks(source)
        raw += commonUiMacroChecks(source)
        raw += anchorTupleKeyCheck(source)
        raw += colorFormatCheck(source)
        val commentRanges = commentRanges(source)
        return raw
            .filterNot { issue -> commentRanges.any { it.contains(issue.startOffset) } }
            .sortedBy { it.startOffset }
            .distinctBy { Triple(it.ruleId, it.startOffset, it.endOffset) }
    }

    // -------------------------------------------------------------------------
    //  Pitfall #1 / #2  —  HorizontalAlignment / VerticalAlignment crash values
    //
    //  Hytale accepts only `Start | Center | End`. Authors who reach for the
    //  CSS spelling (Left / Right / Top / Bottom) silently break the parser:
    //  the file loads but the *next* .ui in the queue reports
    //  "Could not find document".
    // -------------------------------------------------------------------------

    private val HORIZ_ALIGN_ASSIGN = Regex("""\bHorizontalAlignment\s*:\s*([A-Za-z]+)\b""")
    private val VERT_ALIGN_ASSIGN = Regex("""\bVerticalAlignment\s*:\s*([A-Za-z]+)\b""")
    private val VALID_ALIGN = setOf("Start", "Center", "End")

    private fun alignmentValueChecks(source: String): List<PitfallIssue> {
        val out = mutableListOf<PitfallIssue>()
        for (m in HORIZ_ALIGN_ASSIGN.findAll(source)) {
            val valueGroup = m.groups[1] ?: continue
            if (valueGroup.value !in VALID_ALIGN) {
                val replacement = when (valueGroup.value) {
                    "Left" -> "Start"
                    "Right" -> "End"
                    else -> null
                }
                out += PitfallIssue(
                    ruleId = "horiz-align-invalid",
                    severity = Severity.ERROR,
                    message = "HorizontalAlignment only accepts Start/Center/End — `${valueGroup.value}` crashes the Hytale parser silently",
                    startOffset = valueGroup.range.first,
                    endOffset = valueGroup.range.last + 1,
                    quickFix = replacement,
                    quickFixLabel = replacement?.let { "Replace with `$it`" }
                )
            }
        }
        for (m in VERT_ALIGN_ASSIGN.findAll(source)) {
            val valueGroup = m.groups[1] ?: continue
            if (valueGroup.value !in VALID_ALIGN) {
                val replacement = when (valueGroup.value) {
                    "Top" -> "Start"
                    "Bottom" -> "End"
                    else -> null
                }
                out += PitfallIssue(
                    ruleId = "vert-align-invalid",
                    severity = Severity.ERROR,
                    message = "VerticalAlignment only accepts Start/Center/End — `${valueGroup.value}` crashes the Hytale parser silently",
                    startOffset = valueGroup.range.first,
                    endOffset = valueGroup.range.last + 1,
                    quickFix = replacement,
                    quickFixLabel = replacement?.let { "Replace with `$it`" }
                )
            }
        }
        return out
    }

    // -------------------------------------------------------------------------
    //  Pitfall  —  LayoutMode whitelist
    //
    //  `LeftCenter` (without `Wrap`) is the classic gotcha — looks plausible,
    //  ships silently broken.
    // -------------------------------------------------------------------------

    private val LAYOUT_MODE_ASSIGN = Regex("""\bLayoutMode\s*:\s*([A-Za-z]+)\b""")
    private val VALID_LAYOUT_MODES = setOf(
        "Top", "Left", "Right", "Bottom", "Center", "Full",
        "TopScrolling", "BottomScrolling", "LeftScrolling",
        "CenterMiddle", "LeftCenterWrap"
    )

    private fun layoutModeWhitelistCheck(source: String): List<PitfallIssue> {
        val out = mutableListOf<PitfallIssue>()
        for (m in LAYOUT_MODE_ASSIGN.findAll(source)) {
            val valueGroup = m.groups[1] ?: continue
            if (valueGroup.value !in VALID_LAYOUT_MODES) {
                val replacement = if (valueGroup.value == "LeftCenter") "LeftCenterWrap" else null
                out += PitfallIssue(
                    ruleId = "layout-mode-unknown",
                    severity = Severity.ERROR,
                    message = "LayoutMode `${valueGroup.value}` is not in the Hytale whitelist; parser silently drops the layout. Valid: ${VALID_LAYOUT_MODES.joinToString()}",
                    startOffset = valueGroup.range.first,
                    endOffset = valueGroup.range.last + 1,
                    quickFix = replacement,
                    quickFixLabel = replacement?.let { "Replace with `$it`" }
                )
            }
        }
        return out
    }

    // -------------------------------------------------------------------------
    //  Pitfall  —  Element types that don't exist in current Hytale builds
    // -------------------------------------------------------------------------

    private data class BadWidget(val name: String, val replacement: String?, val explain: String)
    private val WIDGET_BLACKLIST = listOf(
        BadWidget("AssetImage", null,
            "AssetImage is not a Hytale widget; use Group with Background:(TexturePath:...) or ItemIcon"),
        BadWidget("TextInput", "TextField",
            "TextInput is not a widget — use the @TextField macro from Common.ui"),
        BadWidget("FileBrowserPage", null,
            "FileBrowserPage corrupts the asset registry in prerelease 2026.04.30+"),
        BadWidget("AssetPackSaveBrowserPage", null,
            "AssetPackSaveBrowserPage corrupts the asset registry in prerelease 2026.04.30+")
    )

    private fun widgetTypeBlacklistChecks(source: String): List<PitfallIssue> {
        val out = mutableListOf<PitfallIssue>()
        for (entry in WIDGET_BLACKLIST) {
            // Element declarations look like `WidgetName #Id {` or `WidgetName {`
            val regex = Regex("""\b(${Regex.escape(entry.name)})(?=\s*(#[A-Za-z_][A-Za-z0-9_]*\s*)?\{)""")
            for (m in regex.findAll(source)) {
                val g = m.groups[1] ?: continue
                out += PitfallIssue(
                    ruleId = "widget-blacklist-${entry.name.lowercase()}",
                    severity = Severity.ERROR,
                    message = entry.explain,
                    startOffset = g.range.first,
                    endOffset = g.range.last + 1,
                    quickFix = entry.replacement,
                    quickFixLabel = entry.replacement?.let { "Replace with `$it`" }
                )
            }
        }
        return out
    }

    // -------------------------------------------------------------------------
    //  Pitfall  —  Common.ui macros that don't exist
    //
    //  `@PrimaryButtonStyle` and `@TextInputStyle` are *common* mistakes;
    //  reaching for either silently breaks the build. The actual macros are
    //  `@DefaultButtonStyle / @SecondaryButtonStyle / @TertiaryButtonStyle /
    //  @CancelButtonStyle / @TextField / @NumberField`.
    // -------------------------------------------------------------------------

    private data class BadMacro(val token: String, val replacement: String?, val explain: String)
    private val MACRO_BLACKLIST = listOf(
        BadMacro("@PrimaryButtonStyle", "@DefaultButtonStyle",
            "@PrimaryButtonStyle does not exist in Common.ui — use @DefaultButtonStyle"),
        BadMacro("@TextInputStyle", null,
            "@TextInputStyle does not exist; use the @TextField macro as a widget, not a style")
    )

    private fun commonUiMacroChecks(source: String): List<PitfallIssue> {
        val out = mutableListOf<PitfallIssue>()
        for (entry in MACRO_BLACKLIST) {
            val regex = Regex("""(?<![A-Za-z0-9_])${Regex.escape(entry.token)}(?![A-Za-z0-9_])""")
            for (m in regex.findAll(source)) {
                out += PitfallIssue(
                    ruleId = "macro-blacklist-${entry.token.removePrefix("@").lowercase()}",
                    severity = Severity.ERROR,
                    message = entry.explain,
                    startOffset = m.range.first,
                    endOffset = m.range.last + 1,
                    quickFix = entry.replacement,
                    quickFixLabel = entry.replacement?.let { "Replace with `$it`" }
                )
            }
        }
        return out
    }

    // -------------------------------------------------------------------------
    //  Pitfall  —  Anchor tuple keys
    //
    //  Anchor accepts:
    //    Top, Left, Right, Bottom, Width, Height, Full,
    //    Horizontal, Vertical, MinWidth, MaxWidth
    //  Anything else (notably `CenterX`/`CenterY`) zerlegt den Parser.
    // -------------------------------------------------------------------------

    private val ANCHOR_TUPLE = Regex("""\bAnchor\s*:\s*\(([^)]*)\)""")
    private val ANCHOR_KEY = Regex("""\b([A-Z][A-Za-z]+)\s*:""")
    private val VALID_ANCHOR_KEYS = setOf(
        "Top", "Left", "Right", "Bottom",
        "Width", "Height", "Full",
        "Horizontal", "Vertical",
        "MinWidth", "MaxWidth"
    )

    private fun anchorTupleKeyCheck(source: String): List<PitfallIssue> {
        val out = mutableListOf<PitfallIssue>()
        for (anchorMatch in ANCHOR_TUPLE.findAll(source)) {
            val inner = anchorMatch.groups[1] ?: continue
            val innerStart = inner.range.first
            for (keyMatch in ANCHOR_KEY.findAll(inner.value)) {
                val keyGroup = keyMatch.groups[1] ?: continue
                if (keyGroup.value !in VALID_ANCHOR_KEYS) {
                    val absStart = innerStart + keyGroup.range.first
                    val absEnd = innerStart + keyGroup.range.last + 1
                    out += PitfallIssue(
                        ruleId = "anchor-key-unknown",
                        severity = Severity.ERROR,
                        message = "Unknown Anchor key `${keyGroup.value}` — valid: ${VALID_ANCHOR_KEYS.joinToString()}",
                        startOffset = absStart,
                        endOffset = absEnd
                    )
                }
            }
        }
        return out
    }

    // -------------------------------------------------------------------------
    //  Pitfall  —  Hytale-canonical color format
    //
    //  `#RRGGBB(alpha-float)` was the historical Hyve emit form; the Hytale
    //  asset loader rejects it with "Could not find document". The fix is
    //  always `#RRGGBBAA` — alpha as the LAST two hex digits.
    // -------------------------------------------------------------------------

    private val COLOR_OPACITY_FLOAT = Regex("""#([0-9a-fA-F]{6})\(([0-9]*\.?[0-9]+)\)""")

    private fun colorFormatCheck(source: String): List<PitfallIssue> {
        val out = mutableListOf<PitfallIssue>()
        for (m in COLOR_OPACITY_FLOAT.findAll(source)) {
            val hex = m.groups[1]!!.value
            val alpha = m.groups[2]!!.value.toFloatOrNull()
            val alphaHex = if (alpha != null) {
                val byte = (alpha.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
                byte.toString(16).padStart(2, '0')
            } else null
            val fix = alphaHex?.let { "#$hex$it" }
            out += PitfallIssue(
                ruleId = "color-opacity-float-form",
                severity = Severity.WARNING,
                message = "`#RRGGBB(alpha-float)` is the legacy Hyve form and crashes the Hytale asset loader. Use `#RRGGBBAA` (alpha LAST as two hex digits)",
                startOffset = m.range.first,
                endOffset = m.range.last + 1,
                quickFix = fix,
                quickFixLabel = fix?.let { "Replace with `$it`" }
            )
        }
        return out
    }

    // -------------------------------------------------------------------------
    //  Comment masking — strip issues that fall inside `// ...` or `/* ... */`.
    //  We run the regex passes against the raw source for speed; this returns
    //  the ranges so [check] can drop hits that landed inside example comments.
    // -------------------------------------------------------------------------

    private fun commentRanges(source: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        Regex("""//[^\n]*""").findAll(source).forEach { ranges += it.range }
        Regex("""/\*[\s\S]*?\*/""").findAll(source).forEach { ranges += it.range }
        return ranges
    }

    // -------------------------------------------------------------------------
    //  Convenience: collapse offsets into 1-based (line, column) pairs.
    //  Used by IDE-side annotators that want to log a human-readable position.
    // -------------------------------------------------------------------------

    data class LineCol(val line: Int, val column: Int)

    fun offsetToLineCol(source: String, offset: Int): LineCol {
        var line = 1
        var col = 1
        for (i in 0 until minOf(offset, source.length)) {
            if (source[i] == '\n') { line++; col = 1 } else col++
        }
        return LineCol(line, col)
    }
}
