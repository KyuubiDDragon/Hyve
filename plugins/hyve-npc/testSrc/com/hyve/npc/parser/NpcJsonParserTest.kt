package com.hyve.npc.parser

import com.hyve.npc.model.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class NpcJsonParserTest {

    private val parser = NpcJsonParser()

    // --- Task 8: Variant and Component ---

    @Test
    fun `parse simple variant`() {
        val json = """
        {
          "Type": "Variant",
          "Reference": "Template_Beasts_Passive_Critter",
          "Modify": {
            "Appearance": "Squirrel",
            "MaxHealth": 15
          },
          "Parameters": {
            "NameTranslationKey": {
              "Value": "server.npcRoles.Squirrel.name",
              "Description": "Translation key for NPC name display"
            }
          }
        }
        """.trimIndent()

        val role = parser.parse(json)
        assertEquals(RoleType.VARIANT, role.type)
        assertEquals("Template_Beasts_Passive_Critter", role.reference)
        assertEquals(2, role.modify.size)
        assertEquals("Squirrel", role.modify["Appearance"]?.jsonPrimitive?.content)
        assertEquals(1, role.parameters.size)
        assertEquals("server.npcRoles.Squirrel.name",
            role.parameters["NameTranslationKey"]?.value?.jsonPrimitive?.content)
    }

    @Test
    fun `parse variant with compute in modify`() {
        val json = """
        {
          "Type": "Variant",
          "Reference": "Template_Trork_Ranger",
          "Modify": {
            "Appearance": "Trork_Hunter",
            "NameTranslationKey": { "Compute": "NameTranslationKey" }
          }
        }
        """.trimIndent()

        val role = parser.parse(json)
        val nameKey = role.modify["NameTranslationKey"]
        assertNotNull(nameKey)
        assertTrue(nameKey is JsonObject)
        assertEquals("NameTranslationKey", (nameKey as JsonObject)["Compute"]?.jsonPrimitive?.content)
    }

    @Test
    fun `parse sensor component`() {
        val json = """
        {
          "Class": "Sensor",
          "Interface": "Hytale.Component.Sensor.Time",
          "Parameters": {
            "Period": {
              "Value": [18, 6],
              "Description": "The time period to trigger within"
            }
          },
          "Content": {
            "Type": "Time",
            "Period": { "Compute": "Period" },
            "CheckDay": true
          },
          "Type": "Component"
        }
        """.trimIndent()

        val role = parser.parse(json)
        assertEquals(RoleType.COMPONENT, role.type)
        assertEquals("Sensor", role.componentClass)
        assertEquals("Hytale.Component.Sensor.Time", role.interfaceName)
        assertNotNull(role.content)
        assertEquals("Time", role.content!!["Type"]?.jsonPrimitive?.content)
        assertEquals(1, role.parameters.size)
    }

    @Test
    fun `parse instruction component`() {
        val json = """
        {
          "Type": "Component",
          "Class": "Instruction",
          "Parameters": {
            "_ImportStates": ["Main"],
            "Delay": {
              "Value": [3, 5],
              "Description": "The amount of time to wait"
            }
          },
          "Content": {
            "Continue": true,
            "ActionsBlocking": true,
            "Actions": [
              { "Type": "Timeout", "Delay": { "Compute": "Delay" } },
              { "Type": "ParentState", "State": "Main" }
            ]
          }
        }
        """.trimIndent()

        val role = parser.parse(json)
        assertEquals(RoleType.COMPONENT, role.type)
        assertEquals("Instruction", role.componentClass)
        assertNotNull(role.importStates)
        assertEquals(listOf("Main"), role.importStates?.states)
        assertEquals(1, role.parameters.size)
    }

    @Test
    fun `parse preserves unknown fields`() {
        val json = """
        {
          "Type": "Variant",
          "Reference": "Template_Test",
          "SomeUnknownField": "preserved",
          "AnotherUnknown": [1, 2, 3]
        }
        """.trimIndent()

        val role = parser.parse(json)
        assertEquals(2, role.extra.size)
        assertEquals("preserved", role.extra["SomeUnknownField"]?.jsonPrimitive?.content)
    }

    @Test
    fun `parse extracts editor metadata`() {
        val json = """
        {
          "Type": "Variant",
          "Reference": "Template_Test",
          "${'$'}Comment": "Main variant",
          "${'$'}TODO": "Add more overrides",
          "${'$'}Author": "dev"
        }
        """.trimIndent()

        val role = parser.parse(json)
        assertEquals("Main variant", role.metadata.comment)
        assertEquals("Add more overrides", role.metadata.todo)
        assertEquals("dev", role.metadata.author)
    }

    @Test
    fun `parse handles missing optional fields gracefully`() {
        val json = """{"Type": "Variant", "Reference": "Template_Test"}"""
        val role = parser.parse(json)
        assertEquals(RoleType.VARIANT, role.type)
        assertTrue(role.modify.isEmpty())
        assertTrue(role.parameters.isEmpty())
    }

    // --- Task 9: Instructions and Templates ---

    @Test
    fun `parse instruction with sensor and actions`() {
        val json = """
        {
          "Type": "Abstract",
          "StartState": "Idle",
          "Instructions": [
            {
              "Sensor": { "Type": "State", "State": "Idle" },
              "Actions": [
                { "Type": "State", "State": "Combat" }
              ],
              "Continue": true
            }
          ]
        }
        """.trimIndent()

        val role = parser.parse(json)
        assertEquals(1, role.instructions.size)
        val inst = role.instructions[0]
        assertTrue(inst.sensor is Sensor.State)
        assertEquals("Idle", (inst.sensor as Sensor.State).state)
        assertEquals(1, inst.actions.size)
        assertEquals("Combat", (inst.actions[0] as Action.State).state)
        assertTrue(inst.continueEval)
    }

    @Test
    fun `parse nested instructions`() {
        val json = """
        {
          "Type": "Abstract",
          "Instructions": [
            {
              "Sensor": { "Type": "State", "State": "Combat" },
              "Instructions": [
                {
                  "Sensor": { "Type": "Mob", "Range": 10 },
                  "Actions": [{ "Type": "State", "State": "Combat.Chase" }]
                },
                {
                  "Sensor": { "Type": "Damage" },
                  "Actions": [{ "Type": "PlayAnimation", "Animation": "Flinch" }]
                }
              ]
            }
          ]
        }
        """.trimIndent()

        val role = parser.parse(json)
        val outer = role.instructions[0]
        assertEquals(2, outer.instructions.size)
        val inner = outer.instructions[0]
        assertTrue(inner.sensor is Sensor.Generic)
        assertEquals("Mob", inner.sensor!!.type)
    }

    @Test
    fun `parse compound and sensor`() {
        val json = """
        {
          "Type": "Abstract",
          "Instructions": [{
            "Sensor": {
              "Type": "And",
              "Sensors": [
                { "Type": "State", "State": "Idle" },
                { "Type": "Time", "Period": [18, 6] }
              ]
            }
          }]
        }
        """.trimIndent()

        val role = parser.parse(json)
        val sensor = role.instructions[0].sensor
        assertTrue(sensor is Sensor.And)
        assertEquals(2, (sensor as Sensor.And).sensors.size)
    }

    @Test
    fun `parse instruction with reference and modify`() {
        val json = """
        {
          "Type": "Abstract",
          "Instructions": [{
            "Reference": "Component_Trork_Instruction_Idle",
            "Modify": {
              "ViewRange": 30,
              "HearingRange": 20
            }
          }]
        }
        """.trimIndent()

        val role = parser.parse(json)
        val inst = role.instructions[0]
        assertNotNull(inst.reference)
        assertEquals("Component_Trork_Instruction_Idle", inst.reference?.reference?.literalOrNull)
        assertEquals(2, inst.reference?.modify?.size)
    }

    @Test
    fun `parse instruction with body and head motion`() {
        val json = """
        {
          "Type": "Abstract",
          "Instructions": [{
            "BodyMotion": { "Type": "Seek", "Speed": 3.0 },
            "HeadMotion": { "Type": "LookAtTarget" }
          }]
        }
        """.trimIndent()

        val role = parser.parse(json)
        val inst = role.instructions[0]
        assertTrue(inst.bodyMotion is BodyMotion.Generic)
        assertEquals("Seek", inst.bodyMotion?.type)
        assertTrue(inst.headMotion is HeadMotion.Generic)
    }

    @Test
    fun `parse instruction with all flags`() {
        val json = """
        {
          "Type": "Abstract",
          "Instructions": [{
            "TreeMode": true,
            "InvertTreeModeResult": true,
            "ActionsBlocking": true,
            "ActionsAtomic": true,
            "Weight": 2.5,
            "ExecuteFor": [3, 5],
            "Name": "IdleGuard",
            "Tag": "guard",
            "Enabled": { "Compute": "!StayAtPost" }
          }]
        }
        """.trimIndent()

        val role = parser.parse(json)
        val inst = role.instructions[0]
        assertTrue(inst.treeMode)
        assertTrue(inst.invertTreeModeResult)
        assertTrue(inst.actionsBlocking)
        assertTrue(inst.actionsAtomic)
        assertEquals(2.5, inst.weight!!, 0.001)
        assertEquals(listOf(3, 5), inst.executeFor)
        assertEquals("IdleGuard", inst.name)
        assertEquals("guard", inst.tag)
        assertTrue(inst.enabled.isCompute)
    }

    @Test
    fun `parse motion controller list`() {
        val json = """
        {
          "Type": "Abstract",
          "MotionControllerList": [
            { "Type": "Walk", "MaxWalkSpeed": 3.0, "Gravity": 30 }
          ]
        }
        """.trimIndent()

        val role = parser.parse(json)
        assertEquals(1, role.motionControllerList.size)
        assertEquals("Walk", role.motionControllerList[0].type)
        assertEquals(2, role.motionControllerList[0].properties.size)
    }

    @Test
    fun `parse state transitions`() {
        val json = """
        {
          "Type": "Abstract",
          "StateTransitions": [
            {
              "States": [{"From": "Idle", "To": "Combat"}],
              "Actions": [{"Type": "PlayAnimation", "Animation": "AlertStart"}]
            }
          ]
        }
        """.trimIndent()

        val role = parser.parse(json)
        assertEquals(1, role.stateTransitions.size)
        assertEquals("Idle", role.stateTransitions[0].states[0].from)
        assertEquals("Combat", role.stateTransitions[0].states[0].to)
        assertEquals(1, role.stateTransitions[0].actions.size)
    }
}
