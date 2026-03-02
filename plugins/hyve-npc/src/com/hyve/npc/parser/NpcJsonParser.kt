package com.hyve.npc.parser

import com.hyve.npc.model.*
import kotlinx.serialization.json.*

/**
 * Parses NPC role JSON strings into the domain model.
 *
 * Lenient by design:
 * - Unknown fields are preserved in catch-all maps for lossless round-trip
 * - $-prefixed fields are extracted into EditorMetadata
 * - _ImportStates/_ExportStates are extracted from the Parameters block
 */
class NpcJsonParser {

    fun parse(jsonString: String): NpcRole {
        val root = Json.parseToJsonElement(jsonString).jsonObject
        return parseRole(root)
    }

    private fun parseRole(obj: JsonObject): NpcRole {
        val typeName = obj["Type"]?.jsonPrimitive?.content
            ?: throw IllegalArgumentException("Missing 'Type' field")
        val type = RoleType.fromJson(typeName)
            ?: throw IllegalArgumentException("Unknown Type: $typeName")

        val metadata = extractMetadata(obj)
        val (parameters, importStates, exportStates) = parseParameters(obj["Parameters"])

        val knownKeys = mutableSetOf(
            "Type", "Reference", "Modify", "Class", "Interface", "Content",
            "StartState", "BusyStates", "Appearance", "MaxHealth",
            "NameTranslationKey", "Debug", "Instructions",
            "InteractionInstruction", "DeathInstruction",
            "StateTransitions", "MotionControllerList", "Parameters"
        )
        val extra = obj.filterKeys { key ->
            key !in knownKeys && !key.startsWith("$")
        }

        return NpcRole(
            type = type,
            reference = obj["Reference"]?.jsonPrimitive?.content,
            modify = obj["Modify"]?.jsonObject?.toMap() ?: emptyMap(),
            componentClass = obj["Class"]?.jsonPrimitive?.content,
            interfaceName = obj["Interface"]?.jsonPrimitive?.content,
            content = obj["Content"]?.jsonObject,
            startState = obj["StartState"]?.let { parseComputeString(it) },
            busyStates = obj["BusyStates"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
            appearance = obj["Appearance"]?.let { parseComputeString(it) },
            maxHealth = obj["MaxHealth"]?.let { parseComputeNumber(it) },
            nameTranslationKey = obj["NameTranslationKey"]?.let { parseComputeString(it) },
            debug = obj["Debug"]?.jsonPrimitive?.contentOrNull,
            instructions = obj["Instructions"]?.jsonArray?.map { parseInstruction(it.jsonObject) } ?: emptyList(),
            interactionInstruction = obj["InteractionInstruction"]?.jsonObject?.let { parseInstruction(it) },
            deathInstruction = obj["DeathInstruction"]?.jsonObject?.let { parseInstruction(it) },
            stateTransitions = obj["StateTransitions"]?.jsonArray?.map { parseStateTransition(it.jsonObject) } ?: emptyList(),
            motionControllerList = obj["MotionControllerList"]?.jsonArray?.map { parseMotionController(it.jsonObject) } ?: emptyList(),
            parameters = parameters,
            importStates = importStates,
            exportStates = exportStates,
            metadata = metadata,
            extra = extra
        )
    }

    // --- Compute value parsing ---

    private fun parseComputeString(element: JsonElement): ComputeValue<String> {
        return when {
            element is JsonObject && element.containsKey("Compute") ->
                ComputeValue.Compute(element["Compute"]!!.jsonPrimitive.content)
            element is JsonPrimitive -> ComputeValue.Literal(element.content)
            else -> ComputeValue.Literal(element.toString())
        }
    }

    private fun parseComputeNumber(element: JsonElement): ComputeValue<Number> {
        return when {
            element is JsonObject && element.containsKey("Compute") ->
                ComputeValue.Compute(element["Compute"]!!.jsonPrimitive.content)
            element is JsonPrimitive && !element.isString -> {
                val num: Number = if (element.content.contains('.'))
                    element.double else element.int
                ComputeValue.Literal(num)
            }
            else -> ComputeValue.Literal(0)
        }
    }

    private fun parseComputeBoolean(element: JsonElement): ComputeValue<Boolean> {
        return when {
            element is JsonObject && element.containsKey("Compute") ->
                ComputeValue.Compute(element["Compute"]!!.jsonPrimitive.content)
            element is JsonPrimitive -> ComputeValue.Literal(element.boolean)
            else -> ComputeValue.Literal(true)
        }
    }

    // --- Parameters ---

    private data class ParsedParameters(
        val parameters: Map<String, Parameter>,
        val importStates: ImportStates?,
        val exportStates: ExportStates?
    )

    private fun parseParameters(element: JsonElement?): ParsedParameters {
        if (element == null || element !is JsonObject) {
            return ParsedParameters(emptyMap(), null, null)
        }

        val params = mutableMapOf<String, Parameter>()
        var importStates: ImportStates? = null
        var exportStates: ExportStates? = null

        for ((key, value) in element) {
            when (key) {
                "_ImportStates" -> {
                    importStates = ImportStates(
                        value.jsonArray.map { it.jsonPrimitive.content }
                    )
                }
                "_ExportStates" -> {
                    exportStates = ExportStates(
                        value.jsonArray.map { it.jsonPrimitive.content }
                    )
                }
                else -> {
                    params[key] = parseParameter(value)
                }
            }
        }

        return ParsedParameters(params, importStates, exportStates)
    }

    private fun parseParameter(element: JsonElement): Parameter {
        if (element !is JsonObject) {
            return Parameter(value = element)
        }
        val knownKeys = setOf("Value", "Description", "TypeHint", "Private", "Validate", "Confine")
        return Parameter(
            value = element["Value"],
            description = element["Description"]?.jsonPrimitive?.contentOrNull,
            typeHint = element["TypeHint"]?.jsonPrimitive?.contentOrNull,
            private = element["Private"]?.jsonPrimitive?.booleanOrNull ?: false,
            validate = element["Validate"],
            confine = element["Confine"],
            extra = element.filterKeys { it !in knownKeys }
        )
    }

    // --- Instructions ---

    internal fun parseInstruction(obj: JsonObject): Instruction {
        val knownKeys = setOf(
            "Sensor", "Actions", "BodyMotion", "HeadMotion", "Reference", "Modify",
            "Instructions", "Enabled", "Continue", "TreeMode", "InvertTreeModeResult",
            "ActionsBlocking", "ActionsAtomic", "ResetOnStateChange",
            "Weight", "ExecuteFor", "Name", "Tag"
        )

        return Instruction(
            sensor = obj["Sensor"]?.jsonObject?.let { parseSensor(it) },
            actions = obj["Actions"]?.jsonArray?.map { parseAction(it.jsonObject) } ?: emptyList(),
            bodyMotion = obj["BodyMotion"]?.jsonObject?.let { parseBodyMotion(it) },
            headMotion = obj["HeadMotion"]?.jsonObject?.let { parseHeadMotion(it) },
            reference = parseInstructionReference(obj),
            instructions = obj["Instructions"]?.jsonArray?.map { parseInstruction(it.jsonObject) } ?: emptyList(),
            enabled = obj["Enabled"]?.let { parseComputeBoolean(it) } ?: ComputeValue.Literal(true),
            continueEval = obj["Continue"]?.jsonPrimitive?.booleanOrNull ?: false,
            treeMode = obj["TreeMode"]?.jsonPrimitive?.booleanOrNull ?: false,
            invertTreeModeResult = obj["InvertTreeModeResult"]?.jsonPrimitive?.booleanOrNull ?: false,
            actionsBlocking = obj["ActionsBlocking"]?.jsonPrimitive?.booleanOrNull ?: false,
            actionsAtomic = obj["ActionsAtomic"]?.jsonPrimitive?.booleanOrNull ?: false,
            resetOnStateChange = obj["ResetOnStateChange"]?.jsonPrimitive?.booleanOrNull ?: false,
            weight = obj["Weight"]?.jsonPrimitive?.doubleOrNull,
            executeFor = obj["ExecuteFor"]?.jsonArray?.map { it.jsonPrimitive.int },
            name = obj["Name"]?.jsonPrimitive?.contentOrNull,
            tag = obj["Tag"]?.jsonPrimitive?.contentOrNull,
            metadata = extractMetadata(obj),
            extra = obj.filterKeys { key -> key !in knownKeys && !key.startsWith("$") }
        )
    }

    private fun parseInstructionReference(obj: JsonObject): InstructionReference? {
        val ref = obj["Reference"] ?: return null
        val modify = obj["Modify"]?.jsonObject?.toMap() ?: emptyMap()
        return InstructionReference(
            reference = parseComputeString(ref),
            modify = modify
        )
    }

    // --- Sensors ---

    internal fun parseSensor(obj: JsonObject): Sensor {
        val type = obj["Type"]?.jsonPrimitive?.content ?: "Any"
        val filters = obj["Filters"]?.jsonArray?.map { parseSensorFilter(it.jsonObject) } ?: emptyList()
        val enabled = obj["Enabled"]?.let { parseComputeBoolean(it) } ?: ComputeValue.Literal(true)

        val sensorKnownKeys = setOf("Type", "Filters", "Enabled", "Reference", "Modify")

        return when (type) {
            "State" -> Sensor.State(
                state = obj["State"]?.jsonPrimitive?.content ?: "",
                properties = obj.filterKeys { it !in sensorKnownKeys && it != "State" },
                filters = filters,
                enabled = enabled
            )
            "And" -> Sensor.And(
                sensors = obj["Sensors"]?.jsonArray?.map { parseSensor(it.jsonObject) } ?: emptyList(),
                filters = filters,
                enabled = enabled
            )
            "Or" -> Sensor.Or(
                sensors = obj["Sensors"]?.jsonArray?.map { parseSensor(it.jsonObject) } ?: emptyList(),
                filters = filters,
                enabled = enabled
            )
            "Not" -> Sensor.Not(
                sensor = obj["Sensor"]?.jsonObject?.let { parseSensor(it) }
                    ?: Sensor.Generic(type = "Any"),
                filters = filters,
                enabled = enabled
            )
            else -> {
                val ref = obj["Reference"]?.jsonPrimitive?.content
                if (ref != null) {
                    Sensor.Reference(
                        reference = ref,
                        modify = obj["Modify"]?.jsonObject?.toMap() ?: emptyMap(),
                        filters = filters,
                        enabled = enabled
                    )
                } else {
                    Sensor.Generic(
                        type = type,
                        properties = obj.filterKeys { it !in sensorKnownKeys },
                        filters = filters,
                        enabled = enabled
                    )
                }
            }
        }
    }

    private fun parseSensorFilter(obj: JsonObject): SensorFilter {
        val type = obj["Type"]?.jsonPrimitive?.content ?: "Unknown"
        return SensorFilter(
            type = type,
            properties = obj.filterKeys { it != "Type" }
        )
    }

    // --- Actions ---

    internal fun parseAction(obj: JsonObject): Action {
        val type = obj["Type"]?.jsonPrimitive?.content ?: "Nothing"
        val actionKnownKeys = setOf("Type", "State")

        return when (type) {
            "State" -> Action.State(
                state = obj["State"]?.jsonPrimitive?.content ?: "",
                extra = obj.filterKeys { it !in actionKnownKeys }
            )
            "ParentState" -> Action.ParentState(
                state = obj["State"]?.jsonPrimitive?.content ?: "",
                extra = obj.filterKeys { it !in actionKnownKeys }
            )
            else -> Action.Generic(
                type = type,
                properties = obj.filterKeys { it != "Type" }
            )
        }
    }

    // --- Motions ---

    internal fun parseBodyMotion(obj: JsonObject): BodyMotion {
        val type = obj["Type"]?.jsonPrimitive?.content ?: "Nothing"
        if (type == "Nothing") return BodyMotion.Nothing
        return BodyMotion.Generic(
            type = type,
            properties = obj.filterKeys { it != "Type" }
        )
    }

    internal fun parseHeadMotion(obj: JsonObject): HeadMotion {
        val type = obj["Type"]?.jsonPrimitive?.content ?: "Nothing"
        if (type == "Nothing") return HeadMotion.Nothing
        return HeadMotion.Generic(
            type = type,
            properties = obj.filterKeys { it != "Type" }
        )
    }

    // --- Metadata ---

    private fun extractMetadata(obj: JsonObject): EditorMetadata {
        val knownMeta = setOf("\$Comment", "\$TODO", "\$Title", "\$Author", "\$NodeId", "\$NodeEditorMetadata")
        return EditorMetadata(
            comment = obj["\$Comment"]?.jsonPrimitive?.contentOrNull,
            todo = obj["\$TODO"]?.jsonPrimitive?.contentOrNull,
            title = obj["\$Title"]?.jsonPrimitive?.contentOrNull,
            author = obj["\$Author"]?.jsonPrimitive?.contentOrNull,
            nodeId = obj["\$NodeId"]?.jsonPrimitive?.contentOrNull,
            nodeEditorMetadata = obj["\$NodeEditorMetadata"],
            extra = obj.filterKeys { it.startsWith("$") && it !in knownMeta }
        )
    }

    // --- State transitions ---

    private fun parseStateTransition(obj: JsonObject): StateTransition {
        val states = obj["States"]?.jsonArray?.map { entry ->
            val e = entry.jsonObject
            StateTransitionEntry(
                from = e["From"]?.jsonPrimitive?.content ?: "",
                to = e["To"]?.jsonPrimitive?.content ?: ""
            )
        } ?: emptyList()
        val actions = obj["Actions"]?.jsonArray?.map { parseAction(it.jsonObject) } ?: emptyList()
        val knownKeys = setOf("States", "Actions")
        return StateTransition(
            states = states,
            actions = actions,
            extra = obj.filterKeys { it !in knownKeys }
        )
    }

    // --- Motion controllers ---

    private fun parseMotionController(obj: JsonObject): MotionController {
        val type = obj["Type"]?.jsonPrimitive?.content ?: "Unknown"
        return MotionController(
            type = type,
            properties = obj.filterKeys { it != "Type" }
        )
    }
}
