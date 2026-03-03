package com.hyve.npc.compute

/**
 * Built-in functions and constants available in compute expressions.
 *
 * These match the Hytale engine's runtime compute environment.
 */
object ComputeBuiltins {

    data class BuiltinFunction(
        val name: String,
        val description: String,
        val params: List<String>,
        val returnType: String
    )

    data class BuiltinConstant(
        val name: String,
        val type: String
    )

    val functions: List<BuiltinFunction> = listOf(
        BuiltinFunction("max", "Returns the larger of two numbers", listOf("a: number", "b: number"), "number"),
        BuiltinFunction("min", "Returns the smaller of two numbers", listOf("a: number", "b: number"), "number"),
        BuiltinFunction("isEmpty", "Returns true if the string is null or empty", listOf("str: string"), "boolean"),
        BuiltinFunction("isEmptyStringArray", "Returns true if the string array is empty", listOf("arr: string[]"), "boolean"),
        BuiltinFunction("isEmptyNumberArray", "Returns true if the number array is empty", listOf("arr: number[]"), "boolean"),
        BuiltinFunction("random", "Returns a random number between 0 and 1", emptyList(), "number"),
        BuiltinFunction("randomInRange", "Returns a random number in the given range", listOf("min: number", "max: number"), "number"),
        BuiltinFunction("makeRange", "Creates a [value, value] array from a single number", listOf("value: number"), "number[]"),
        BuiltinFunction("abs", "Returns the absolute value", listOf("x: number"), "number")
    )

    val constants: List<BuiltinConstant> = listOf(
        BuiltinConstant("true", "boolean"),
        BuiltinConstant("false", "boolean"),
        BuiltinConstant("PI", "number")
    )

    val functionNames: Set<String> = functions.map { it.name }.toSet()
    val constantNames: Set<String> = constants.map { it.name }.toSet()

    fun getFunction(name: String): BuiltinFunction? = functions.find { it.name == name }
}
