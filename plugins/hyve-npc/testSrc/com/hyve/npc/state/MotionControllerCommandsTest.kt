package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class MotionControllerCommandsTest {

    private fun baseRole() = NpcRole(
        type = RoleType.ABSTRACT,
        motionControllerList = listOf(
            MotionController(type = "Walk", properties = mapOf())
        )
    )

    @Test
    fun `add motion controller appends`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val mc = MotionController(type = "Walk")
        val cmd = AddMotionControllerCommand(mc)
        val result = cmd.execute(role)!!
        assertEquals(1, result.motionControllerList.size)
        assertEquals("Walk", result.motionControllerList[0].type)
    }

    @Test
    fun `add motion controller undo removes`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val mc = MotionController(type = "Walk")
        val cmd = AddMotionControllerCommand(mc)
        val added = cmd.execute(role)!!
        val undone = cmd.undo(added)!!
        assertTrue(undone.motionControllerList.isEmpty())
    }

    @Test
    fun `remove motion controller by index`() {
        val role = baseRole()
        val cmd = RemoveMotionControllerCommand(0, role.motionControllerList[0])
        val result = cmd.execute(role)!!
        assertTrue(result.motionControllerList.isEmpty())
    }

    @Test
    fun `remove motion controller undo restores`() {
        val role = baseRole()
        val removed = role.motionControllerList[0]
        val cmd = RemoveMotionControllerCommand(0, removed)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals(1, undone.motionControllerList.size)
        assertEquals("Walk", undone.motionControllerList[0].type)
    }

    @Test
    fun `update motion controller replaces`() {
        val role = baseRole()
        val old = role.motionControllerList[0]
        val new = MotionController(type = "Run")
        val cmd = UpdateMotionControllerCommand(0, old, new)
        val result = cmd.execute(role)!!
        assertEquals("Run", result.motionControllerList[0].type)
    }

    @Test
    fun `update motion controller undo restores`() {
        val role = baseRole()
        val old = role.motionControllerList[0]
        val new = MotionController(type = "Run")
        val cmd = UpdateMotionControllerCommand(0, old, new)
        val result = cmd.execute(role)!!
        val undone = cmd.undo(result)!!
        assertEquals("Walk", undone.motionControllerList[0].type)
    }
}
