package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class CanvasCommandsTest {

    // --- SetNodePositionCommand ---

    @Test
    fun `set node position writes to metadata`() {
        val role = NpcRole(type = RoleType.ABSTRACT)
        val cmd = SetNodePositionCommand("Idle", SerializableOffset(100f, 200f))
        val result = cmd.execute(role)!!

        val metadata = NodeEditorMetadataParser.parse(result.metadata.nodeEditorMetadata)
        assertEquals(100f, metadata.statePositions["Idle"]!!.x, 0.01f)
        assertEquals(200f, metadata.statePositions["Idle"]!!.y, 0.01f)
    }

    @Test
    fun `set node position undo restores previous`() {
        // Start with Idle at (50, 75)
        val initial = NodeEditorMetadata(
            statePositions = mapOf("Idle" to SerializableOffset(50f, 75f))
        )
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            metadata = EditorMetadata(nodeEditorMetadata = NodeEditorMetadataParser.serialize(initial))
        )
        val cmd = SetNodePositionCommand("Idle", SerializableOffset(100f, 200f))

        val after = cmd.execute(role)!!
        val restored = cmd.undo(after)!!

        val metadata = NodeEditorMetadataParser.parse(restored.metadata.nodeEditorMetadata)
        assertEquals(50f, metadata.statePositions["Idle"]!!.x, 0.01f)
        assertEquals(75f, metadata.statePositions["Idle"]!!.y, 0.01f)
    }

    @Test
    fun `set node position preserves other positions`() {
        val initial = NodeEditorMetadata(
            statePositions = mapOf("Combat" to SerializableOffset(300f, 400f))
        )
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            metadata = EditorMetadata(nodeEditorMetadata = NodeEditorMetadataParser.serialize(initial))
        )
        val cmd = SetNodePositionCommand("Idle", SerializableOffset(100f, 200f))
        val result = cmd.execute(role)!!

        val metadata = NodeEditorMetadataParser.parse(result.metadata.nodeEditorMetadata)
        assertEquals(2, metadata.statePositions.size)
        assertEquals(300f, metadata.statePositions["Combat"]!!.x, 0.01f)
    }

    @Test
    fun `set node position merge key includes state name`() {
        val cmd = SetNodePositionCommand("Idle", SerializableOffset(100f, 200f))
        assertEquals("node-position:Idle", cmd.mergeKey)
    }

    // --- RenameStateCommand ---

    @Test
    fun `rename state in State sensor`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("OldName"), actions = listOf(Action.State("Other")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)!!

        val sensor = result.instructions[0].sensor as Sensor.State
        assertEquals("NewName", sensor.state)
    }

    @Test
    fun `rename state in State action`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("Other"), actions = listOf(Action.State("OldName")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)!!

        val action = result.instructions[0].actions[0] as Action.State
        assertEquals("NewName", action.state)
    }

    @Test
    fun `rename state in ParentState action`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(actions = listOf(Action.ParentState("OldName")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)!!

        val action = result.instructions[0].actions[0] as Action.ParentState
        assertEquals("NewName", action.state)
    }

    @Test
    fun `rename state in startState`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("OldName")
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)!!

        assertEquals("NewName", (result.startState as ComputeValue.Literal).value)
    }

    @Test
    fun `rename state in busyStates`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            busyStates = listOf("OldName", "Other")
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)!!

        assertEquals(listOf("NewName", "Other"), result.busyStates)
    }

    @Test
    fun `rename state in state transitions`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            stateTransitions = listOf(
                StateTransition(states = listOf(StateTransitionEntry("OldName", "Other")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)!!

        assertEquals("NewName", result.stateTransitions[0].states[0].from)
    }

    @Test
    fun `rename state in compound And sensor`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.And(listOf(
                    Sensor.State("OldName"),
                    Sensor.Generic("Mob", emptyMap())
                )))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val result = cmd.execute(role)!!

        val and = result.instructions[0].sensor as Sensor.And
        val state = and.sensors[0] as Sensor.State
        assertEquals("NewName", state.state)
    }

    @Test
    fun `rename state undo restores original name`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("OldName"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("OldName"), actions = listOf(Action.State("OldName")))
            )
        )
        val cmd = RenameStateCommand("OldName", "NewName")
        val after = cmd.execute(role)!!
        val restored = cmd.undo(after)!!

        assertEquals("OldName", (restored.startState as ComputeValue.Literal).value)
        assertEquals("OldName", (restored.instructions[0].sensor as Sensor.State).state)
    }
}
