package com.hyve.npc.model

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ActionMotionTest {

    // --- Actions ---

    @Test
    fun `state action transitions to named state`() {
        val action = Action.State(state = "Combat.Chase")
        assertEquals("State", action.type)
        assertEquals("Combat.Chase", action.state)
    }

    @Test
    fun `parent state action transitions relative to parent`() {
        val action = Action.ParentState(state = "Main")
        assertEquals("ParentState", action.type)
    }

    @Test
    fun `generic action preserves type and properties`() {
        val action = Action.Generic(
            type = "PlayAnimation",
            properties = mapOf("Animation" to JsonPrimitive("Yawn"))
        )
        assertEquals("PlayAnimation", action.type)
    }

    // --- Body Motion ---

    @Test
    fun `generic body motion`() {
        val motion = BodyMotion.Generic(
            type = "Seek",
            properties = mapOf("Speed" to JsonPrimitive(3.0))
        )
        assertEquals("Seek", motion.type)
    }

    @Test
    fun `nothing body motion`() {
        val motion = BodyMotion.Nothing
        assertEquals("Nothing", motion.type)
    }

    // --- Head Motion ---

    @Test
    fun `generic head motion`() {
        val motion = HeadMotion.Generic(
            type = "LookAtTarget",
            properties = mapOf("Speed" to JsonPrimitive(2.0))
        )
        assertEquals("LookAtTarget", motion.type)
    }

    // --- Instruction Reference ---

    @Test
    fun `instruction reference with modify`() {
        val ref = InstructionReference(
            reference = ComputeValue.Literal("Component_Trork_Instruction_Idle"),
            modify = mapOf("ViewRange" to JsonPrimitive(30))
        )
        assertEquals("Component_Trork_Instruction_Idle", ref.reference.literalOrNull)
    }

    @Test
    fun `instruction reference with computed name`() {
        val ref = InstructionReference(
            reference = ComputeValue.Compute("ExtraIdleComponent")
        )
        assertTrue(ref.reference.isCompute)
    }
}
