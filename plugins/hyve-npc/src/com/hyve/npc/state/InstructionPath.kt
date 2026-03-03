package com.hyve.npc.state

/**
 * Identifies which top-level instruction list a path addresses.
 *
 * MAIN: role.instructions (a list — indices[0] selects from the list)
 * INTERACTION: role.interactionInstruction (a single instruction — empty indices = the root itself)
 * DEATH: role.deathInstruction (a single instruction — empty indices = the root itself)
 */
enum class InstructionRoot { MAIN, INTERACTION, DEATH }

/**
 * Addresses a specific Instruction node in the NPC role's instruction tree.
 *
 * For MAIN root, indices chain into role.instructions:
 *   [2] = role.instructions[2]
 *   [2, 0] = role.instructions[2].instructions[0]
 *
 * For INTERACTION/DEATH root, empty indices = the root instruction itself:
 *   [] = role.interactionInstruction
 *   [0] = role.interactionInstruction.instructions[0]
 */
data class InstructionPath(
    val root: InstructionRoot,
    val indices: List<Int>
) {
    /** Nesting depth (number of index steps). */
    val depth: Int get() = indices.size

    /** The last index in the chain, or -1 if empty. */
    val lastIndex: Int get() = if (indices.isEmpty()) -1 else indices.last()

    /** Parent path (one level up), or null if already at root. */
    val parent: InstructionPath?
        get() = if (indices.isEmpty()) null else copy(indices = indices.dropLast(1))

    /** Extend this path by one index level. */
    fun child(index: Int): InstructionPath = copy(indices = indices + index)
}
