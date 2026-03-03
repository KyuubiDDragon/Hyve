package com.hyve.npc.compute

/**
 * Provides autocomplete suggestions for compute expressions.
 *
 * Completions include parameters from the current NPC file, built-in
 * functions with signature hints, and built-in constants.
 */
object ComputeAutocomplete {

    fun complete(
        expression: String,
        cursorPos: Int,
        availableParameters: Set<String>
    ): List<CompletionItem> {
        val prefix = extractPrefix(expression, cursorPos)
        val items = mutableListOf<CompletionItem>()

        // Parameters
        for (param in availableParameters) {
            if (param.startsWith(prefix, ignoreCase = true)) {
                items.add(CompletionItem(param, CompletionKind.VARIABLE, "parameter"))
            }
        }

        // Built-in functions
        for (fn in ComputeBuiltins.functions) {
            if (fn.name.startsWith(prefix, ignoreCase = true)) {
                val sig = "${fn.name}(${fn.params.joinToString(", ")}): ${fn.returnType}"
                items.add(CompletionItem(fn.name, CompletionKind.FUNCTION, sig, "${fn.name}("))
            }
        }

        // Built-in constants
        for (c in ComputeBuiltins.constants) {
            if (c.name.startsWith(prefix, ignoreCase = true)) {
                items.add(CompletionItem(c.name, CompletionKind.CONSTANT, c.type))
            }
        }

        return items.sortedBy { it.label }
    }

    /**
     * Extracts the identifier prefix at the cursor position for filtering.
     * Scans backwards from cursor to find the start of the current identifier.
     */
    fun extractPrefix(expression: String, cursorPos: Int): String {
        var start = cursorPos
        while (start > 0 && (expression[start - 1].isLetterOrDigit() || expression[start - 1] == '_')) {
            start--
        }
        return expression.substring(start, cursorPos)
    }
}

data class CompletionItem(
    val label: String,
    val kind: CompletionKind,
    val detail: String? = null,
    val insertText: String? = null
)

enum class CompletionKind {
    FUNCTION,
    VARIABLE,
    CONSTANT
}
