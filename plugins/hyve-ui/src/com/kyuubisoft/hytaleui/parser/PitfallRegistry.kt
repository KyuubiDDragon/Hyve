// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.parser

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Data-driven extension to [HytalePitfallChecker]. Lets the KS team add
 * regex-based lints without recompiling the plugin — drop a
 * `pitfalls.json` next to the .ui file (or anywhere on the classpath via
 * `resources/`) and the checker picks it up at parse time.
 *
 * The hand-rolled checks in [HytalePitfallChecker] stay where they are;
 * they encode the most subtle pitfalls (multi-step traversal, parser
 * state) that a regex couldn't express. The JSON catalogue is for the
 * "rule that flags one substring" tier.
 *
 * Example `pitfalls.json`:
 * ```
 * {
 *   "rules": [
 *     {
 *       "id": "ks-hover-color-typo",
 *       "severity": "WARNING",
 *       "pattern": "HoverdColor",
 *       "message": "Did you mean `HoverColor`?",
 *       "quickFix": "HoverColor",
 *       "quickFixLabel": "Rename to HoverColor"
 *     }
 *   ]
 * }
 * ```
 */
object PitfallRegistry {
    @Serializable
    data class Rule(
        val id: String,
        val severity: String = "WARNING",
        val pattern: String,
        val message: String,
        val quickFix: String? = null,
        val quickFixLabel: String? = null,
    )

    @Serializable
    data class RuleSet(val rules: List<Rule> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }

    /** Parse a JSON ruleset (raw string). Returns an empty list on parse failure. */
    fun parse(jsonText: String): List<Rule> = try {
        json.decodeFromString(RuleSet.serializer(), jsonText).rules
    } catch (_: Throwable) {
        emptyList()
    }

    /** Apply the given rules to [source] and return matching issues. */
    fun check(source: String, rules: List<Rule>): List<HytalePitfallChecker.PitfallIssue> {
        val out = mutableListOf<HytalePitfallChecker.PitfallIssue>()
        for (rule in rules) {
            val regex = try { Regex(rule.pattern) } catch (_: Throwable) { continue }
            val severity = parseSeverity(rule.severity)
            for (match in regex.findAll(source)) {
                out.add(
                    HytalePitfallChecker.PitfallIssue(
                        ruleId = rule.id,
                        severity = severity,
                        message = rule.message,
                        startOffset = match.range.first,
                        endOffset = match.range.last + 1,
                        quickFix = rule.quickFix,
                        quickFixLabel = rule.quickFixLabel,
                    )
                )
            }
        }
        return out
    }

    private fun parseSeverity(s: String): HytalePitfallChecker.Severity = when (s.uppercase()) {
        "ERROR" -> HytalePitfallChecker.Severity.ERROR
        "INFO" -> HytalePitfallChecker.Severity.INFO
        else -> HytalePitfallChecker.Severity.WARNING
    }
}
