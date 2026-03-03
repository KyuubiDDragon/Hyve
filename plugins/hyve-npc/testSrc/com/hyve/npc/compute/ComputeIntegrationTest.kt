package com.hyve.npc.compute

import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import com.hyve.npc.parser.NpcJsonParser
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class ComputeIntegrationTest {

    private val parser = NpcJsonParser()

    private fun loadFixture(name: String): String {
        return javaClass.classLoader.getResource("fixtures/$name")?.readText()
            ?: throw IllegalStateException("Fixture not found: $name")
    }

    @Test
    fun `validate compute expression against template parameters`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        val paramNames = role.parameters.keys
        // "ViewRange" is a real parameter in the Trork Melee template
        val result = ComputeValidator.validate("ViewRange + 1", paramNames)
        assertTrue("ViewRange + 1 should be valid against template params", result.valid)
    }

    @Test
    fun `unknown param flagged against template parameters`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        val paramNames = role.parameters.keys
        val result = ComputeValidator.validate("FakeParam * 2", paramNames)
        assertFalse(result.valid)
        assertTrue(result.unresolvedVariables.contains("FakeParam"))
    }

    @Test
    fun `autocomplete suggests template parameters`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        val paramNames = role.parameters.keys.toSet()
        val items = ComputeAutocomplete.complete("View", 4, paramNames)
        assertTrue(items.any { it.label == "ViewRange" })
    }

    @Test
    fun `extract all compute expressions from parsed role`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        val computes = mutableListOf<String>()
        collectComputeExpressions(role, computes)
        assertTrue("Template should have compute expressions", computes.isNotEmpty())
        assertTrue(computes.any { it == "ViewRange" })
        assertTrue(computes.any { it == "MaxHealth" })
    }

    @Test
    fun `validate all simple param ref compute expressions in template`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        val paramNames = role.parameters.keys
        val computes = mutableListOf<String>()
        collectComputeExpressions(role, computes)
        // Simple parameter references should all validate
        val simpleRefs = computes.filter { it.matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) }
        val simpleFailures = simpleRefs.mapNotNull { expr ->
            val result = ComputeValidator.validate(expr, paramNames)
            if (!result.valid) "$expr: ${result.errors}" else null
        }
        assertTrue("Simple param refs should validate: $simpleFailures", simpleFailures.isEmpty())
    }

    @Test
    fun `descriptor registry attribute computable flag matches compute usage`() {
        val json = loadFixture("descriptors-sample.json")
        val registry = TypeRegistry.fromJson(json)
        val rangeAttr = registry.getAttribute("Alarm", "Range")
        assertNotNull(rangeAttr)
        assertTrue("Range should be computable", rangeAttr!!.computable)
        // Non-computable attribute
        val typeAttr = registry.getAttribute("Alarm", "Type")
        assertNotNull(typeAttr)
        assertFalse("Type should not be computable", typeAttr!!.computable)
    }

    /** Recursively collect compute expression strings from a parsed NPC role. */
    private fun collectComputeExpressions(role: NpcRole, out: MutableList<String>) {
        collectFromComputeValue(role.startState, out)
        collectFromComputeValue(role.appearance, out)
        collectFromComputeValue(role.maxHealth, out)
        collectFromComputeValue(role.nameTranslationKey, out)
        for (inst in role.instructions) collectFromInstruction(inst, out)
        role.interactionInstruction?.let { collectFromInstruction(it, out) }
        role.deathInstruction?.let { collectFromInstruction(it, out) }
        for (mc in role.motionControllerList) collectFromJsonMap(mc.properties, out)
        for (st in role.stateTransitions) {
            for (action in st.actions) collectFromAction(action, out)
        }
        collectFromJsonMap(role.modify, out)
    }

    private fun collectFromInstruction(inst: Instruction, out: MutableList<String>) {
        if (inst.enabled.isCompute) out.add((inst.enabled as ComputeValue.Compute).expression)
        inst.sensor?.let { collectFromSensor(it, out) }
        inst.reference?.let { ref ->
            collectFromComputeValue(ref.reference, out)
            collectFromJsonMap(ref.modify, out)
        }
        for (action in inst.actions) collectFromAction(action, out)
        for (sub in inst.instructions) collectFromInstruction(sub, out)
    }

    private fun collectFromAction(action: Action, out: MutableList<String>) {
        when (action) {
            is Action.Generic -> collectFromJsonMap(action.properties, out)
            is Action.State -> collectFromJsonMap(action.extra, out)
            is Action.ParentState -> collectFromJsonMap(action.extra, out)
        }
    }

    private fun collectFromSensor(sensor: Sensor, out: MutableList<String>) {
        if (sensor.enabled.isCompute) out.add((sensor.enabled as ComputeValue.Compute).expression)
        when (sensor) {
            is Sensor.Generic -> collectFromJsonMap(sensor.properties, out)
            is Sensor.And -> sensor.sensors.forEach { collectFromSensor(it, out) }
            is Sensor.Or -> sensor.sensors.forEach { collectFromSensor(it, out) }
            is Sensor.Not -> collectFromSensor(sensor.sensor, out)
            is Sensor.State -> collectFromJsonMap(sensor.properties, out)
            is Sensor.Reference -> collectFromJsonMap(sensor.modify, out)
        }
    }

    private fun collectFromJsonMap(map: Map<String, JsonElement>, out: MutableList<String>) {
        for ((_, v) in map) {
            if (v is JsonObject && v.containsKey("Compute")) {
                v["Compute"]?.let { out.add(it.jsonPrimitive.content) }
            }
        }
    }

    private fun <T> collectFromComputeValue(cv: ComputeValue<T>?, out: MutableList<String>) {
        if (cv is ComputeValue.Compute) out.add(cv.expression)
    }
}
