package com.hyve.npc.ui.tree

import com.hyve.npc.model.*
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot
import org.junit.Assert.*
import org.junit.Test

class InstructionTreeStateTest {

    private val role = NpcRole(
        type = RoleType.ABSTRACT,
        instructions = listOf(
            Instruction(name = "parent", instructions = listOf(
                Instruction(name = "child0"),
                Instruction(name = "child1")
            )),
            Instruction(name = "sibling")
        )
    )

    @Test
    fun `flatten with all collapsed returns only top-level`() {
        val state = InstructionTreeState()
        val nodes = state.flatten(role)
        assertEquals(2, nodes.size)
        assertEquals("parent", nodes[0].instruction.name)
        assertEquals(0, nodes[0].depth)
        assertTrue(nodes[0].hasChildren)
        assertFalse(nodes[0].isExpanded)
        assertEquals("sibling", nodes[1].instruction.name)
    }

    @Test
    fun `expand reveals children`() {
        val state = InstructionTreeState()
        val parentPath = InstructionPath(InstructionRoot.MAIN, listOf(0))
        state.toggleExpanded(parentPath)

        val nodes = state.flatten(role)
        assertEquals(4, nodes.size)
        assertEquals("parent", nodes[0].instruction.name)
        assertTrue(nodes[0].isExpanded)
        assertEquals("child0", nodes[1].instruction.name)
        assertEquals(1, nodes[1].depth)
        assertEquals("child1", nodes[2].instruction.name)
        assertEquals(1, nodes[2].depth)
        assertEquals("sibling", nodes[3].instruction.name)
        assertEquals(0, nodes[3].depth)
    }

    @Test
    fun `collapse hides children`() {
        val state = InstructionTreeState()
        val parentPath = InstructionPath(InstructionRoot.MAIN, listOf(0))
        state.toggleExpanded(parentPath)
        state.toggleExpanded(parentPath)

        val nodes = state.flatten(role)
        assertEquals(2, nodes.size)
    }

    @Test
    fun `flatten includes interaction root when present`() {
        val roleWithInteraction = role.copy(
            interactionInstruction = Instruction(name = "interact")
        )
        val state = InstructionTreeState()
        val nodes = state.flatten(roleWithInteraction)

        // 2 main + 1 interaction
        val interactionNodes = nodes.filter { it.root == InstructionRoot.INTERACTION }
        assertEquals(1, interactionNodes.size)
        assertEquals("interact", interactionNodes[0].instruction.name)
    }

    @Test
    fun `flatten includes death root when present`() {
        val roleWithDeath = role.copy(
            deathInstruction = Instruction(name = "death")
        )
        val state = InstructionTreeState()
        val nodes = state.flatten(roleWithDeath)

        val deathNodes = nodes.filter { it.root == InstructionRoot.DEATH }
        assertEquals(1, deathNodes.size)
    }

    @Test
    fun `isExpanded returns false for unknown paths`() {
        val state = InstructionTreeState()
        assertFalse(state.isExpanded(InstructionPath(InstructionRoot.MAIN, listOf(99))))
    }

    @Test
    fun `expandTo expands all ancestors`() {
        val state = InstructionTreeState()
        val deepPath = InstructionPath(InstructionRoot.MAIN, listOf(0, 1))
        state.expandTo(deepPath)

        assertTrue(state.isExpanded(InstructionPath(InstructionRoot.MAIN, listOf(0))))
    }

    @Test
    fun `clearStalePaths removes entries not in role`() {
        val state = InstructionTreeState()
        val stalePath = InstructionPath(InstructionRoot.MAIN, listOf(99))
        state.toggleExpanded(stalePath)
        assertTrue(state.isExpanded(stalePath))

        state.clearStalePaths(role)
        assertFalse(state.isExpanded(stalePath))
    }

    @Test
    fun `flatten deep nesting with mixed expansion`() {
        val deep = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(name = "L0", instructions = listOf(
                    Instruction(name = "L1", instructions = listOf(
                        Instruction(name = "L2")
                    ))
                ))
            )
        )
        val state = InstructionTreeState()
        // Expand L0 only
        state.toggleExpanded(InstructionPath(InstructionRoot.MAIN, listOf(0)))

        val nodes = state.flatten(deep)
        assertEquals(2, nodes.size) // L0 (expanded) + L1 (collapsed)
        assertEquals(0, nodes[0].depth)
        assertEquals(1, nodes[1].depth)
        assertTrue(nodes[1].hasChildren)
        assertFalse(nodes[1].isExpanded)

        // Now expand L1
        state.toggleExpanded(InstructionPath(InstructionRoot.MAIN, listOf(0, 0)))
        val nodes2 = state.flatten(deep)
        assertEquals(3, nodes2.size) // L0 + L1 + L2
        assertEquals(2, nodes2[2].depth)
        assertFalse(nodes2[2].hasChildren)
    }

    @Test
    fun `flatten empty role produces empty list`() {
        val emptyRole = NpcRole(type = RoleType.ABSTRACT)
        val state = InstructionTreeState()
        assertTrue(state.flatten(emptyRole).isEmpty())
    }
}
