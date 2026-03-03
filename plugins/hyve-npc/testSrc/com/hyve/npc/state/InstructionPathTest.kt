package com.hyve.npc.state

import org.junit.Assert.*
import org.junit.Test

class InstructionPathTest {

    @Test
    fun `main path with single index`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(2))
        assertEquals(InstructionRoot.MAIN, path.root)
        assertEquals(listOf(2), path.indices)
        assertEquals(1, path.depth)
    }

    @Test
    fun `nested path depth and parent`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(2, 0, 1))
        assertEquals(3, path.depth)
        val parent = path.parent
        assertNotNull(parent)
        assertEquals(listOf(2, 0), parent!!.indices)
        assertEquals(InstructionRoot.MAIN, parent.root)
    }

    @Test
    fun `child extends path`() {
        val parent = InstructionPath(InstructionRoot.MAIN, listOf(2))
        val child = parent.child(3)
        assertEquals(listOf(2, 3), child.indices)
    }

    @Test
    fun `interaction root with empty indices`() {
        val path = InstructionPath(InstructionRoot.INTERACTION, emptyList())
        assertEquals(0, path.depth)
        assertNull(path.parent)
    }

    @Test
    fun `lastIndex returns terminal index`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(5, 2))
        assertEquals(2, path.lastIndex)
    }
}
