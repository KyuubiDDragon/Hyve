package com.hyve.npc.model

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class InstructionTest {

    @Test
    fun `minimal instruction with sensor and action`() {
        val inst = Instruction(
            sensor = Sensor.State(state = "Idle"),
            actions = listOf(Action.State(state = "Combat"))
        )
        assertNotNull(inst.sensor)
        assertEquals(1, inst.actions.size)
        assertEquals("Combat", (inst.actions[0] as Action.State).state)
    }

    @Test
    fun `instruction with nested children`() {
        val child = Instruction(
            sensor = Sensor.Generic(type = "Mob", properties = mapOf("Range" to JsonPrimitive(10))),
            actions = listOf(Action.Generic(type = "PlayAnimation", properties = mapOf("Animation" to JsonPrimitive("Attack"))))
        )
        val parent = Instruction(
            sensor = Sensor.State(state = "Combat"),
            instructions = listOf(child)
        )
        assertEquals(1, parent.instructions.size)
    }

    @Test
    fun `instruction with all flags`() {
        val inst = Instruction(
            continueEval = true,
            treeMode = true,
            invertTreeModeResult = true,
            actionsBlocking = true,
            actionsAtomic = true,
            weight = 2.0,
            name = "IdleGuard",
            tag = "guard"
        )
        assertTrue(inst.continueEval)
        assertTrue(inst.treeMode)
        assertTrue(inst.invertTreeModeResult)
        assertTrue(inst.actionsBlocking)
        assertTrue(inst.actionsAtomic)
        assertEquals(2.0, inst.weight!!, 0.001)
        assertEquals("IdleGuard", inst.name)
    }

    @Test
    fun `instruction with body and head motion`() {
        val inst = Instruction(
            bodyMotion = BodyMotion.Generic(type = "Seek", properties = mapOf("Speed" to JsonPrimitive(3.0))),
            headMotion = HeadMotion.Generic(type = "LookAtTarget")
        )
        assertNotNull(inst.bodyMotion)
        assertNotNull(inst.headMotion)
    }

    @Test
    fun `instruction with component reference`() {
        val inst = Instruction(
            reference = InstructionReference(
                reference = ComputeValue.Literal("Component_Trork_Instruction_Idle"),
                modify = mapOf("ViewRange" to JsonPrimitive(30))
            )
        )
        assertNotNull(inst.reference)
        assertEquals("Component_Trork_Instruction_Idle", inst.reference?.reference?.literalOrNull)
    }

    @Test
    fun `instruction with editor metadata`() {
        val inst = Instruction(
            metadata = EditorMetadata(comment = "Main idle loop", todo = "Add weather check")
        )
        assertEquals("Main idle loop", inst.metadata.comment)
        assertEquals("Add weather check", inst.metadata.todo)
    }

    @Test
    fun `instruction with enabled compute`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("!StayAtPost"),
            sensor = Sensor.State(state = "Idle")
        )
        assertTrue(inst.enabled.isCompute)
    }

    @Test
    fun `instruction with executeFor range`() {
        val inst = Instruction(
            executeFor = listOf(3, 5)
        )
        assertEquals(2, inst.executeFor?.size)
        assertEquals(3, inst.executeFor!![0])
    }
}
