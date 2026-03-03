package com.hyve.npc.state

import com.hyve.npc.model.*
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class ParameterCommandTest {

    private val role = NpcRole(
        type = RoleType.ABSTRACT,
        parameters = mapOf(
            "Speed" to Parameter(value = JsonPrimitive(3.0), description = "Walk speed"),
            "Health" to Parameter(value = JsonPrimitive(100))
        )
    )

    @Test
    fun `add parameter`() {
        val param = Parameter(value = JsonPrimitive(10.0), description = "View range")
        val cmd = AddParameterCommand("ViewRange", param)

        val result = cmd.execute(role)!!
        assertEquals(3, result.parameters.size)
        assertEquals(param, result.parameters["ViewRange"])

        val undone = cmd.undo(result)!!
        assertEquals(2, undone.parameters.size)
        assertNull(undone.parameters["ViewRange"])
    }

    @Test
    fun `remove parameter captures for undo`() {
        val cmd = RemoveParameterCommand("Speed", role.parameters["Speed"]!!)

        val result = cmd.execute(role)!!
        assertEquals(1, result.parameters.size)
        assertNull(result.parameters["Speed"])

        val undone = cmd.undo(result)!!
        assertEquals(2, undone.parameters.size)
        assertEquals("Walk speed", undone.parameters["Speed"]!!.description)
    }

    @Test
    fun `update parameter value`() {
        val oldParam = role.parameters["Speed"]!!
        val newParam = oldParam.copy(value = JsonPrimitive(5.0))
        val cmd = UpdateParameterCommand("Speed", oldParam, newParam)

        val result = cmd.execute(role)!!
        assertEquals(JsonPrimitive(5.0), result.parameters["Speed"]!!.value)

        val undone = cmd.undo(result)!!
        assertEquals(JsonPrimitive(3.0), undone.parameters["Speed"]!!.value)
    }

    @Test
    fun `update parameter merges rapid edits`() {
        val old = role.parameters["Speed"]!!
        val mid = old.copy(value = JsonPrimitive(4.0))
        val final_ = old.copy(value = JsonPrimitive(5.0))

        val cmd1 = UpdateParameterCommand("Speed", old, mid)
        val cmd2 = UpdateParameterCommand("Speed", mid, final_)

        assertTrue(cmd1.canMergeWith(cmd2))
        val merged = cmd1.mergeWith(cmd2)!! as UpdateParameterCommand
        assertEquals(old, merged.oldParameter)
        assertEquals(final_, merged.newParameter)
    }

    @Test
    fun `rename parameter`() {
        val cmd = RenameParameterCommand("Speed", "WalkSpeed", role.parameters["Speed"]!!)

        val result = cmd.execute(role)!!
        assertNull(result.parameters["Speed"])
        assertNotNull(result.parameters["WalkSpeed"])
        assertEquals("Walk speed", result.parameters["WalkSpeed"]!!.description)

        val undone = cmd.undo(result)!!
        assertNotNull(undone.parameters["Speed"])
        assertNull(undone.parameters["WalkSpeed"])
    }
}
