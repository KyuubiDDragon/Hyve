package com.hyve.npc.ui.components

import com.hyve.npc.model.*
import com.hyve.npc.state.InstructionPath
import com.hyve.npc.state.InstructionRoot
import org.junit.Assert.*
import org.junit.Test

class BreadcrumbBarSegmentsTest {

    private val role = NpcRole(
        type = RoleType.ABSTRACT,
        instructions = listOf(
            Instruction(name = "named", instructions = listOf(
                Instruction(sensor = Sensor.State(state = "Idle"))
            )),
            Instruction(sensor = Sensor.Generic(type = "TargetEntity"))
        )
    )

    @Test
    fun `no segments when nothing selected`() {
        val segments = buildBreadcrumbSegments(role, null)
        assertTrue(segments.isEmpty())
    }

    @Test
    fun `top-level selection shows root and instruction`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val segments = buildBreadcrumbSegments(role, path)
        assertEquals(2, segments.size)
        assertEquals("Instructions", segments[0].label)
        assertNull(segments[0].path) // root has no path
        assertEquals("[0] named", segments[1].label)
        assertEquals(path, segments[1].path)
    }

    @Test
    fun `nested selection shows full path`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0, 0))
        val segments = buildBreadcrumbSegments(role, path)
        assertEquals(3, segments.size)
        assertEquals("Instructions", segments[0].label)
        assertEquals("[0] named", segments[1].label)
        assertEquals("[0] State \"Idle\"", segments[2].label)
    }

    @Test
    fun `interaction root label`() {
        val roleWithInteraction = role.copy(
            interactionInstruction = Instruction(name = "interact")
        )
        val path = InstructionPath(InstructionRoot.INTERACTION, emptyList())
        val segments = buildBreadcrumbSegments(roleWithInteraction, path)
        assertEquals("Interaction", segments[0].label)
    }

    @Test
    fun `death root label`() {
        val roleWithDeath = role.copy(
            deathInstruction = Instruction(name = "die")
        )
        val path = InstructionPath(InstructionRoot.DEATH, emptyList())
        val segments = buildBreadcrumbSegments(roleWithDeath, path)
        assertEquals("Death", segments[0].label)
    }
}
