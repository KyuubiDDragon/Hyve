package com.hyve.npc.state

import com.hyve.npc.model.Instruction
import com.hyve.npc.model.NpcRole

object NpcTreeOps {
    fun get(role: NpcRole, path: InstructionPath): Instruction? {
        return when (path.root) {
            InstructionRoot.MAIN -> getFromList(role.instructions, path.indices)
            InstructionRoot.INTERACTION -> {
                val root = role.interactionInstruction ?: return null
                if (path.indices.isEmpty()) root else getFromList(root.instructions, path.indices)
            }
            InstructionRoot.DEATH -> {
                val root = role.deathInstruction ?: return null
                if (path.indices.isEmpty()) root else getFromList(root.instructions, path.indices)
            }
        }
    }

    fun replace(role: NpcRole, path: InstructionPath, instruction: Instruction): NpcRole {
        return when (path.root) {
            InstructionRoot.MAIN -> role.copy(instructions = replaceInList(role.instructions, path.indices, instruction))
            InstructionRoot.INTERACTION -> {
                val root = role.interactionInstruction!!
                if (path.indices.isEmpty()) role.copy(interactionInstruction = instruction)
                else role.copy(interactionInstruction = root.copy(instructions = replaceInList(root.instructions, path.indices, instruction)))
            }
            InstructionRoot.DEATH -> {
                val root = role.deathInstruction!!
                if (path.indices.isEmpty()) role.copy(deathInstruction = instruction)
                else role.copy(deathInstruction = root.copy(instructions = replaceInList(root.instructions, path.indices, instruction)))
            }
        }
    }

    fun insertChild(role: NpcRole, parentPath: InstructionPath, index: Int, instruction: Instruction): NpcRole {
        return when (parentPath.root) {
            InstructionRoot.MAIN -> {
                if (parentPath.indices.isEmpty()) role.copy(instructions = role.instructions.toMutableList().apply { add(index, instruction) })
                else role.copy(instructions = insertInList(role.instructions, parentPath.indices, index, instruction))
            }
            InstructionRoot.INTERACTION -> {
                val root = role.interactionInstruction!!
                if (parentPath.indices.isEmpty()) role.copy(interactionInstruction = root.copy(instructions = root.instructions.toMutableList().apply { add(index, instruction) }))
                else role.copy(interactionInstruction = root.copy(instructions = insertInList(root.instructions, parentPath.indices, index, instruction)))
            }
            InstructionRoot.DEATH -> {
                val root = role.deathInstruction!!
                if (parentPath.indices.isEmpty()) role.copy(deathInstruction = root.copy(instructions = root.instructions.toMutableList().apply { add(index, instruction) }))
                else role.copy(deathInstruction = root.copy(instructions = insertInList(root.instructions, parentPath.indices, index, instruction)))
            }
        }
    }

    fun remove(role: NpcRole, path: InstructionPath): Pair<NpcRole, Instruction> {
        val removed = get(role, path)!!
        val newRole = when (path.root) {
            InstructionRoot.MAIN -> role.copy(instructions = removeFromList(role.instructions, path.indices))
            InstructionRoot.INTERACTION -> {
                val root = role.interactionInstruction!!
                if (path.indices.isEmpty()) role.copy(interactionInstruction = null)
                else role.copy(interactionInstruction = root.copy(instructions = removeFromList(root.instructions, path.indices)))
            }
            InstructionRoot.DEATH -> {
                val root = role.deathInstruction!!
                if (path.indices.isEmpty()) role.copy(deathInstruction = null)
                else role.copy(deathInstruction = root.copy(instructions = removeFromList(root.instructions, path.indices)))
            }
        }
        return newRole to removed
    }

    private fun getFromList(list: List<Instruction>, indices: List<Int>): Instruction? {
        if (indices.isEmpty()) return null
        val inst = list.getOrNull(indices[0]) ?: return null
        return if (indices.size == 1) inst else getFromList(inst.instructions, indices.drop(1))
    }

    private fun replaceInList(list: List<Instruction>, indices: List<Int>, replacement: Instruction): List<Instruction> {
        val head = indices[0]
        return if (indices.size == 1) list.toMutableList().apply { this[head] = replacement }
        else { val child = list[head]; list.toMutableList().apply { this[head] = child.copy(instructions = replaceInList(child.instructions, indices.drop(1), replacement)) } }
    }

    private fun insertInList(list: List<Instruction>, parentIndices: List<Int>, index: Int, instruction: Instruction): List<Instruction> {
        val head = parentIndices[0]; val child = list[head]
        return if (parentIndices.size == 1) list.toMutableList().apply { this[head] = child.copy(instructions = child.instructions.toMutableList().apply { add(index, instruction) }) }
        else list.toMutableList().apply { this[head] = child.copy(instructions = insertInList(child.instructions, parentIndices.drop(1), index, instruction)) }
    }

    private fun removeFromList(list: List<Instruction>, indices: List<Int>): List<Instruction> {
        val head = indices[0]
        return if (indices.size == 1) list.toMutableList().apply { removeAt(head) }
        else { val child = list[head]; list.toMutableList().apply { this[head] = child.copy(instructions = removeFromList(child.instructions, indices.drop(1))) } }
    }
}
