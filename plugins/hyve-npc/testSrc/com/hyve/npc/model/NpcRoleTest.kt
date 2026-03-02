package com.hyve.npc.model

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class NpcRoleTest {

    @Test
    fun `variant role has reference and modify`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Beasts_Passive_Critter",
            modify = mapOf("Appearance" to JsonPrimitive("Squirrel"))
        )
        assertEquals(RoleType.VARIANT, role.type)
        assertEquals("Template_Beasts_Passive_Critter", role.reference)
        assertTrue(role.modify.containsKey("Appearance"))
    }

    @Test
    fun `abstract role has instructions and state config`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            busyStates = listOf("Combat", "Flee"),
            instructions = listOf(
                Instruction(sensor = Sensor.State(state = "Idle"))
            )
        )
        assertEquals(RoleType.ABSTRACT, role.type)
        assertEquals("Idle", role.startState?.literalOrNull)
        assertEquals(2, role.busyStates.size)
        assertEquals(1, role.instructions.size)
    }

    @Test
    fun `component role has class and content`() {
        val role = NpcRole(
            type = RoleType.COMPONENT,
            componentClass = "Sensor",
            interfaceName = "Hytale.Component.Sensor.Time",
            content = buildJsonObject {
                put("Type", "Time")
                put("CheckDay", true)
            }
        )
        assertEquals(RoleType.COMPONENT, role.type)
        assertEquals("Sensor", role.componentClass)
        assertEquals("Hytale.Component.Sensor.Time", role.interfaceName)
    }

    @Test
    fun `role with parameters`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Test",
            parameters = mapOf(
                "NameTranslationKey" to Parameter(
                    value = JsonPrimitive("server.npcRoles.Test.name"),
                    description = "Translation key"
                )
            )
        )
        assertEquals(1, role.parameters.size)
        assertNotNull(role.parameters["NameTranslationKey"])
    }

    @Test
    fun `role with motion controllers`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            motionControllerList = listOf(
                MotionController(type = "Walk", properties = mapOf(
                    "MaxWalkSpeed" to JsonPrimitive(3.0)
                ))
            )
        )
        assertEquals(1, role.motionControllerList.size)
        assertEquals("Walk", role.motionControllerList[0].type)
    }

    @Test
    fun `role with state transitions`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            stateTransitions = listOf(
                StateTransition(
                    states = listOf(StateTransitionEntry(from = "Idle", to = "Combat")),
                    actions = listOf(Action.Generic(type = "PlayAnimation", properties = mapOf(
                        "Animation" to JsonPrimitive("AlertStart")
                    )))
                )
            )
        )
        assertEquals(1, role.stateTransitions.size)
        assertEquals("Idle", role.stateTransitions[0].states[0].from)
    }

    @Test
    fun `role with editor metadata`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            metadata = EditorMetadata(comment = "Main template", author = "dev")
        )
        assertEquals("Main template", role.metadata.comment)
    }

    @Test
    fun `role type enum values`() {
        assertEquals("Variant", RoleType.VARIANT.jsonName)
        assertEquals("Abstract", RoleType.ABSTRACT.jsonName)
        assertEquals("Component", RoleType.COMPONENT.jsonName)
        assertEquals("Generic", RoleType.GENERIC.jsonName)
    }
}
