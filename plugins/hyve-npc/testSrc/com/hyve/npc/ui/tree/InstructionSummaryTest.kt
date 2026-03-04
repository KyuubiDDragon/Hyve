package com.hyve.npc.ui.tree

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class InstructionSummaryTest {

    @Test
    fun `sensorSummary for State sensor shows state name`() {
        val inst = Instruction(sensor = Sensor.State(state = "Idle"))
        assertEquals("State \"Idle\"", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for And sensor shows count`() {
        val inst = Instruction(sensor = Sensor.And(sensors = listOf(
            Sensor.State(state = "a"), Sensor.State(state = "b")
        )))
        assertEquals("And (2 sensors)", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for Or sensor shows count`() {
        val inst = Instruction(sensor = Sensor.Or(sensors = listOf(
            Sensor.State(state = "a"), Sensor.State(state = "b"), Sensor.State(state = "c")
        )))
        assertEquals("Or (3 sensors)", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for Not sensor shows inner type`() {
        val inst = Instruction(sensor = Sensor.Not(sensor = Sensor.State(state = "Combat")))
        assertEquals("Not (State)", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for Reference shows reference name`() {
        val inst = Instruction(sensor = Sensor.Reference(reference = "MyComponent"))
        assertEquals("Ref \"MyComponent\"", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for Generic shows type`() {
        val inst = Instruction(sensor = Sensor.Generic(type = "TargetEntity"))
        assertEquals("TargetEntity", InstructionSummary.sensorSummary(inst))
    }

    @Test
    fun `sensorSummary for null sensor returns null`() {
        assertNull(InstructionSummary.sensorSummary(Instruction()))
    }

    @Test
    fun `actionsSummary joins action types`() {
        val inst = Instruction(actions = listOf(
            Action.State(state = "busy"),
            Action.Generic(type = "PlayAnimation")
        ))
        assertEquals("setState, PlayAnimation", InstructionSummary.actionsSummary(inst))
    }

    @Test
    fun `actionsSummary for State action shows setState`() {
        val inst = Instruction(actions = listOf(Action.State(state = "x")))
        assertEquals("setState", InstructionSummary.actionsSummary(inst))
    }

    @Test
    fun `actionsSummary for ParentState action shows setParentState`() {
        val inst = Instruction(actions = listOf(Action.ParentState(state = "x")))
        assertEquals("setParentState", InstructionSummary.actionsSummary(inst))
    }

    @Test
    fun `actionsSummary for empty actions returns null`() {
        assertNull(InstructionSummary.actionsSummary(Instruction()))
    }

    @Test
    fun `outcomeState extracts state from State action`() {
        val inst = Instruction(actions = listOf(Action.State(state = "Combat")))
        assertEquals("Combat", InstructionSummary.outcomeState(inst))
    }

    @Test
    fun `outcomeState returns null when no State action`() {
        val inst = Instruction(actions = listOf(Action.Generic(type = "PlayAnimation")))
        assertNull(InstructionSummary.outcomeState(inst))
    }

    @Test
    fun `categoryColor returns sensor when sensor present`() {
        val inst = Instruction(sensor = Sensor.State(state = "x"))
        assertEquals(InstructionCategory.SENSOR, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns action when no sensor but actions`() {
        val inst = Instruction(actions = listOf(Action.State(state = "x")))
        assertEquals(InstructionCategory.ACTION, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns body_motion for motion-only`() {
        val inst = Instruction(bodyMotion = BodyMotion.Generic(type = "Walk"))
        assertEquals(InstructionCategory.BODY_MOTION, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns head_motion when only head motion`() {
        val inst = Instruction(headMotion = HeadMotion.Generic(type = "LookAt"))
        assertEquals(InstructionCategory.HEAD_MOTION, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns reference for reference instruction`() {
        val inst = Instruction(reference = InstructionReference(reference = ComputeValue.Literal("comp")))
        assertEquals(InstructionCategory.REFERENCE, InstructionSummary.category(inst))
    }

    @Test
    fun `categoryColor returns default for empty instruction`() {
        assertEquals(InstructionCategory.DEFAULT, InstructionSummary.category(Instruction()))
    }

    @Test
    fun `title uses name when present`() {
        val inst = Instruction(name = "MyInst", sensor = Sensor.State(state = "x"))
        assertEquals("MyInst", InstructionSummary.title(inst))
    }

    @Test
    fun `title falls back to sensor summary`() {
        val inst = Instruction(sensor = Sensor.State(state = "Idle"))
        assertEquals("State \"Idle\"", InstructionSummary.title(inst))
    }

    @Test
    fun `title falls back to reference`() {
        val inst = Instruction(reference = InstructionReference(reference = ComputeValue.Literal("Comp")))
        assertEquals("Ref \"Comp\"", InstructionSummary.title(inst))
    }

    @Test
    fun `title falls back to Instruction for empty`() {
        assertEquals("Instruction", InstructionSummary.title(Instruction()))
    }

    @Test
    fun `flagLabels returns active flags`() {
        val inst = Instruction(continueEval = true, treeMode = true)
        val flags = InstructionSummary.flagLabels(inst)
        assertTrue("continue" in flags)
        assertTrue("tree-mode" in flags)
        assertEquals(2, flags.size)
    }

    @Test
    fun `flagLabels returns empty for no flags`() {
        assertTrue(InstructionSummary.flagLabels(Instruction()).isEmpty())
    }
}
