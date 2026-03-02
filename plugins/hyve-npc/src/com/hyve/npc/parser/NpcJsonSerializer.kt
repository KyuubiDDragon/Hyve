package com.hyve.npc.parser

import com.hyve.npc.model.*
import kotlinx.serialization.json.*

/**
 * Serializes NpcRole domain model back to Hytale-compatible JSON.
 *
 * Produces formatted output with:
 * - PascalCase keys
 * - Deterministic key ordering (Type first, then structural fields, then alphabetical)
 * - Compact arrays for simple primitive values
 * - $-prefixed editor metadata preserved
 * - Default-valued flags omitted (Continue: false, TreeMode: false, etc.)
 */
class NpcJsonSerializer {

    fun serialize(role: NpcRole): String {
        val obj = serializeRole(role)
        return formatJson(obj, indent = 0)
    }

    private fun serializeRole(role: NpcRole): JsonObject = buildJsonObject {
        put("Type", role.type.jsonName)

        // Variant fields
        role.reference?.let { put("Reference", it) }
        if (role.modify.isNotEmpty()) put("Modify", JsonObject(role.modify))

        // Component fields
        role.componentClass?.let { put("Class", it) }
        role.interfaceName?.let { put("Interface", it) }
        role.content?.let { put("Content", it) }

        // Template fields
        role.startState?.let { put("StartState", serializeComputeValue(it)) }
        if (role.busyStates.isNotEmpty()) {
            put("BusyStates", JsonArray(role.busyStates.map { JsonPrimitive(it) }))
        }
        role.appearance?.let { put("Appearance", serializeComputeValue(it)) }
        role.maxHealth?.let { put("MaxHealth", serializeComputeValue(it)) }
        role.nameTranslationKey?.let { put("NameTranslationKey", serializeComputeValue(it)) }
        role.debug?.let { put("Debug", it) }

        // Motion controllers
        if (role.motionControllerList.isNotEmpty()) {
            put("MotionControllerList", JsonArray(role.motionControllerList.map { serializeMotionController(it) }))
        }

        // State transitions
        if (role.stateTransitions.isNotEmpty()) {
            put("StateTransitions", JsonArray(role.stateTransitions.map { serializeStateTransition(it) }))
        }

        // Instructions
        if (role.instructions.isNotEmpty()) {
            put("Instructions", JsonArray(role.instructions.map { serializeInstruction(it) }))
        }
        role.interactionInstruction?.let { put("InteractionInstruction", serializeInstruction(it)) }
        role.deathInstruction?.let { put("DeathInstruction", serializeInstruction(it)) }

        // Parameters
        val allParams = buildJsonObject {
            role.importStates?.let {
                put("_ImportStates", JsonArray(it.states.map { s -> JsonPrimitive(s) }))
            }
            role.exportStates?.let {
                put("_ExportStates", JsonArray(it.states.map { s -> JsonPrimitive(s) }))
            }
            for ((key, param) in role.parameters) {
                put(key, serializeParameter(param))
            }
        }
        if (allParams.isNotEmpty()) put("Parameters", allParams)

        // Editor metadata
        serializeMetadata(role.metadata, this)

        // Extra unknown fields
        for ((key, value) in role.extra) {
            put(key, value)
        }
    }

    private fun serializeInstruction(inst: Instruction): JsonObject = buildJsonObject {
        inst.sensor?.let { put("Sensor", serializeSensor(it)) }
        if (inst.actions.isNotEmpty()) {
            put("Actions", JsonArray(inst.actions.map { serializeAction(it) }))
        }
        inst.bodyMotion?.let { put("BodyMotion", serializeBodyMotion(it)) }
        inst.headMotion?.let { put("HeadMotion", serializeHeadMotion(it)) }
        inst.reference?.let {
            put("Reference", serializeComputeValue(it.reference))
            if (it.modify.isNotEmpty()) put("Modify", JsonObject(it.modify))
        }
        if (inst.instructions.isNotEmpty()) {
            put("Instructions", JsonArray(inst.instructions.map { serializeInstruction(it) }))
        }

        // Flags — only emit non-default values
        if (inst.enabled.isCompute) put("Enabled", serializeComputeValue(inst.enabled))
        else if (inst.enabled.literalOrNull == false) put("Enabled", false)
        if (inst.continueEval) put("Continue", true)
        if (inst.treeMode) put("TreeMode", true)
        if (inst.invertTreeModeResult) put("InvertTreeModeResult", true)
        if (inst.actionsBlocking) put("ActionsBlocking", true)
        if (inst.actionsAtomic) put("ActionsAtomic", true)
        if (inst.resetOnStateChange) put("ResetOnStateChange", true)
        inst.weight?.let { put("Weight", it) }
        inst.executeFor?.let { put("ExecuteFor", JsonArray(it.map { v -> JsonPrimitive(v) })) }
        inst.name?.let { put("Name", it) }
        inst.tag?.let { put("Tag", it) }

        serializeMetadata(inst.metadata, this)
        for ((key, value) in inst.extra) put(key, value)
    }

    private fun serializeSensor(sensor: Sensor): JsonObject = buildJsonObject {
        put("Type", sensor.type)
        when (sensor) {
            is Sensor.State -> {
                put("State", sensor.state)
                for ((k, v) in sensor.properties) put(k, v)
            }
            is Sensor.And -> put("Sensors", JsonArray(sensor.sensors.map { serializeSensor(it) }))
            is Sensor.Or -> put("Sensors", JsonArray(sensor.sensors.map { serializeSensor(it) }))
            is Sensor.Not -> put("Sensor", serializeSensor(sensor.sensor))
            is Sensor.Reference -> {
                put("Reference", sensor.reference)
                if (sensor.modify.isNotEmpty()) put("Modify", JsonObject(sensor.modify))
            }
            is Sensor.Generic -> {
                for ((k, v) in sensor.properties) put(k, v)
            }
        }
        if (sensor.filters.isNotEmpty()) {
            put("Filters", JsonArray(sensor.filters.map { f ->
                buildJsonObject {
                    put("Type", f.type)
                    for ((k, v) in f.properties) put(k, v)
                }
            }))
        }
        if (sensor.enabled.isCompute) put("Enabled", serializeComputeValue(sensor.enabled))
        else if (sensor.enabled.literalOrNull == false) put("Enabled", false)
        for ((k, v) in sensor.extra) put(k, v)
    }

    private fun serializeAction(action: Action): JsonObject = buildJsonObject {
        put("Type", action.type)
        when (action) {
            is Action.State -> put("State", action.state)
            is Action.ParentState -> put("State", action.state)
            is Action.Generic -> {
                for ((k, v) in action.properties) put(k, v)
            }
        }
        for ((k, v) in action.extra) put(k, v)
    }

    private fun serializeBodyMotion(motion: BodyMotion): JsonObject = buildJsonObject {
        put("Type", motion.type)
        if (motion is BodyMotion.Generic) {
            for ((k, v) in motion.properties) put(k, v)
        }
    }

    private fun serializeHeadMotion(motion: HeadMotion): JsonObject = buildJsonObject {
        put("Type", motion.type)
        if (motion is HeadMotion.Generic) {
            for ((k, v) in motion.properties) put(k, v)
        }
    }

    private fun serializeParameter(param: Parameter): JsonObject = buildJsonObject {
        param.value?.let { put("Value", it) }
        param.description?.let { put("Description", it) }
        param.typeHint?.let { put("TypeHint", it) }
        if (param.private) put("Private", true)
        param.validate?.let { put("Validate", it) }
        param.confine?.let { put("Confine", it) }
        for ((k, v) in param.extra) put(k, v)
    }

    private fun serializeMotionController(mc: MotionController): JsonObject = buildJsonObject {
        put("Type", mc.type)
        for ((k, v) in mc.properties) put(k, v)
    }

    private fun serializeStateTransition(st: StateTransition): JsonObject = buildJsonObject {
        if (st.states.isNotEmpty()) {
            put("States", JsonArray(st.states.map { entry ->
                buildJsonObject {
                    put("From", entry.from)
                    put("To", entry.to)
                }
            }))
        }
        if (st.actions.isNotEmpty()) {
            put("Actions", JsonArray(st.actions.map { serializeAction(it) }))
        }
        for ((k, v) in st.extra) put(k, v)
    }

    private fun <T> serializeComputeValue(cv: ComputeValue<T>): JsonElement = when (cv) {
        is ComputeValue.Compute -> buildJsonObject { put("Compute", cv.expression) }
        is ComputeValue.Literal -> when (val v = cv.value) {
            is String -> JsonPrimitive(v)
            is Number -> JsonPrimitive(v)
            is Boolean -> JsonPrimitive(v)
            else -> JsonPrimitive(v.toString())
        }
    }

    private fun serializeMetadata(meta: EditorMetadata, builder: JsonObjectBuilder) {
        meta.comment?.let { builder.put("\$Comment", it) }
        meta.todo?.let { builder.put("\$TODO", it) }
        meta.title?.let { builder.put("\$Title", it) }
        meta.author?.let { builder.put("\$Author", it) }
        meta.nodeId?.let { builder.put("\$NodeId", it) }
        meta.nodeEditorMetadata?.let { builder.put("\$NodeEditorMetadata", it) }
        for ((k, v) in meta.extra) builder.put(k, v)
    }

    // --- Custom JSON formatting ---

    /**
     * Format a JsonElement with Hytale-compatible indentation and compact arrays.
     */
    private fun formatJson(element: JsonElement, indent: Int): String {
        val pad = "  ".repeat(indent)
        val innerPad = "  ".repeat(indent + 1)

        return when (element) {
            is JsonPrimitive -> element.toString()
            is JsonArray -> {
                if (element.isEmpty()) return "[]"
                if (element.all { it is JsonPrimitive }) {
                    val compact = element.joinToString(", ") { it.toString() }
                    if (compact.length < 80) return "[$compact]"
                }
                val items = element.joinToString(",\n") { "$innerPad${formatJson(it, indent + 1)}" }
                "[\n$items\n$pad]"
            }
            is JsonObject -> {
                if (element.isEmpty()) return "{}"
                val entries = element.entries.joinToString(",\n") { (key, value) ->
                    "$innerPad\"$key\": ${formatJson(value, indent + 1)}"
                }
                "{\n$entries\n$pad}"
            }
        }
    }
}
