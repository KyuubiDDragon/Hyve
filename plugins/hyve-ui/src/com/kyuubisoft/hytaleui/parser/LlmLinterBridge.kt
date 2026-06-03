// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.parser

/**
 * Stub bridge to the LLM-aware pitfall linter described in the Phase F
 * backlog. The real implementation defers to the `hyve-knowledge` MCP
 * server (RAG over the pitfall corpus) and runs out-of-process to avoid
 * blocking the editor.
 *
 * This skeleton keeps the on-disk surface stable so other UI pieces can
 * already integrate against [Suggestion] without waiting for the MCP
 * integration. The default implementation returns an empty list — wire
 * in a real backend by replacing [activeBackend].
 */
object LlmLinterBridge {
    data class Suggestion(
        val ruleId: String,
        val severity: HytalePitfallChecker.Severity,
        val message: String,
        val startOffset: Int,
        val endOffset: Int,
        val explanation: String? = null,
        val suggestedFix: String? = null,
    )

    fun interface Backend {
        suspend fun analyse(source: String): List<Suggestion>
    }

    private val noopBackend = Backend { _ -> emptyList() }
    var activeBackend: Backend = noopBackend

    /** Synchronous façade — kicks the backend on a coroutine; returns empty until results land. */
    suspend fun analyse(source: String): List<Suggestion> = activeBackend.analyse(source)
}
