package com.hyve.npc.compute

/**
 * Validates compute expressions for syntax errors, unknown identifiers,
 * and function arity mismatches.
 */
object ComputeValidator {

    data class ValidationResult(
        val valid: Boolean,
        val errors: List<String>,
        val referencedVariables: Set<String>,
        val unresolvedVariables: Set<String>
    )

    fun validate(expression: String, availableParameters: Set<String>): ValidationResult {
        if (expression.isBlank()) {
            return ValidationResult(false, listOf("Expression is empty"), emptySet(), emptySet())
        }

        val parseResult = ComputeParser.tryParse(expression)
        if (parseResult is ComputeParseResult.Failure) {
            return ValidationResult(false, listOf(parseResult.error), emptySet(), emptySet())
        }

        val ast = (parseResult as ComputeParseResult.Success).ast
        val errors = mutableListOf<String>()
        val variables = mutableSetOf<String>()

        collectVariables(ast, variables)
        checkArity(ast, errors)

        val knownNames = availableParameters + ComputeBuiltins.functionNames + ComputeBuiltins.constantNames
        val unresolved = variables.filter { it !in knownNames }.toSet()
        if (unresolved.isNotEmpty()) {
            errors.addAll(unresolved.map { "Unknown identifier: $it" })
        }

        return ValidationResult(
            valid = errors.isEmpty(),
            errors = errors,
            referencedVariables = variables,
            unresolvedVariables = unresolved
        )
    }

    private fun collectVariables(node: ComputeNode, out: MutableSet<String>) {
        when (node) {
            is ComputeNode.Identifier -> {
                if (node.name !in ComputeBuiltins.constantNames) {
                    out.add(node.name)
                }
            }
            is ComputeNode.BinaryOp -> { collectVariables(node.left, out); collectVariables(node.right, out) }
            is ComputeNode.UnaryOp -> collectVariables(node.operand, out)
            is ComputeNode.FunctionCall -> node.args.forEach { collectVariables(it, out) }
            is ComputeNode.ArrayLiteral -> node.elements.forEach { collectVariables(it, out) }
            is ComputeNode.IndexAccess -> { collectVariables(node.target, out); collectVariables(node.index, out) }
            is ComputeNode.NumberLiteral, is ComputeNode.StringLiteral, is ComputeNode.BooleanLiteral -> {}
        }
    }

    private fun checkArity(node: ComputeNode, errors: MutableList<String>) {
        when (node) {
            is ComputeNode.FunctionCall -> {
                val fn = ComputeBuiltins.getFunction(node.name)
                if (fn != null && fn.params.size != node.args.size) {
                    errors.add("Function '${node.name}' expects ${fn.params.size} argument(s), got ${node.args.size}")
                }
                node.args.forEach { checkArity(it, errors) }
            }
            is ComputeNode.BinaryOp -> { checkArity(node.left, errors); checkArity(node.right, errors) }
            is ComputeNode.UnaryOp -> checkArity(node.operand, errors)
            is ComputeNode.ArrayLiteral -> node.elements.forEach { checkArity(it, errors) }
            is ComputeNode.IndexAccess -> { checkArity(node.target, errors); checkArity(node.index, errors) }
            else -> {}
        }
    }
}
