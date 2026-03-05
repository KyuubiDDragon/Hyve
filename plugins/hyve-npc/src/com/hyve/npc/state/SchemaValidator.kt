package com.hyve.npc.state

import com.hyve.npc.descriptor.AttributeValidator
import com.hyve.npc.descriptor.DescriptorCategory
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Validates instruction sensor/action/motion types and their attributes
 * against the TypeRegistry descriptors.
 */
object SchemaValidator {

    /**
     * Validate an instruction and all its descendants at the given path.
     * Returns issues found at this instruction and recursively in children.
     */
    fun validate(
        instruction: Instruction,
        path: InstructionPath,
        registry: TypeRegistry
    ): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        validateInstruction(instruction, path, registry, issues)
        return issues
    }

    /**
     * Validate all instructions in a role. Use for full validation passes.
     */
    fun validateAll(role: NpcRole, registry: TypeRegistry): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        role.instructions.forEachIndexed { i, inst ->
            val path = InstructionPath(InstructionRoot.MAIN, listOf(i))
            validateInstruction(inst, path, registry, issues)
        }
        role.interactionInstruction?.let {
            validateInstruction(it, InstructionPath(InstructionRoot.INTERACTION, emptyList()), registry, issues)
        }
        role.deathInstruction?.let {
            validateInstruction(it, InstructionPath(InstructionRoot.DEATH, emptyList()), registry, issues)
        }
        return issues
    }

    private fun validateInstruction(
        inst: Instruction,
        path: InstructionPath,
        registry: TypeRegistry,
        issues: MutableList<ValidationIssue>
    ) {
        // Validate sensor
        inst.sensor?.let { sensor ->
            validateSensor(sensor, path, registry, issues)
        }

        // Validate actions
        for (action in inst.actions) {
            validateAction(action, path, registry, issues)
        }

        // Validate body motion
        inst.bodyMotion?.let { motion ->
            if (motion is BodyMotion.Generic) {
                validateType(motion.type, DescriptorCategory.BODY_MOTION, motion.properties, path, "BodyMotion", registry, issues)
            }
        }

        // Validate head motion
        inst.headMotion?.let { motion ->
            if (motion is HeadMotion.Generic) {
                validateType(motion.type, DescriptorCategory.HEAD_MOTION, motion.properties, path, "HeadMotion", registry, issues)
            }
        }

        // Recurse into nested instructions
        inst.instructions.forEachIndexed { i, child ->
            validateInstruction(child, path.child(i), registry, issues)
        }
    }

    private fun validateSensor(
        sensor: Sensor,
        path: InstructionPath,
        registry: TypeRegistry,
        issues: MutableList<ValidationIssue>
    ) {
        when (sensor) {
            is Sensor.State -> {
                // Use category-aware lookup since "State" exists as both SENSOR and ACTION
                val descriptor = registry.getByCategory(DescriptorCategory.SENSOR)
                    .firstOrNull { it.name == "State" }
                if (descriptor != null) {
                    val stateAttr = descriptor.attributes.firstOrNull { it.name == "State" }
                    if (stateAttr?.validator is AttributeValidator.StringNotEmpty && sensor.state.isEmpty()) {
                        issues.add(ValidationIssue(
                            id = "schema:${path}:empty-string:State",
                            severity = IssueSeverity.ERROR,
                            category = IssueCategory.SCHEMA,
                            message = "Sensor State attribute \"State\" must not be empty",
                            path = path,
                            attributeName = "State"
                        ))
                    }
                }
            }
            is Sensor.And -> sensor.sensors.forEach { validateSensor(it, path, registry, issues) }
            is Sensor.Or -> sensor.sensors.forEach { validateSensor(it, path, registry, issues) }
            is Sensor.Not -> validateSensor(sensor.sensor, path, registry, issues)
            is Sensor.Generic -> {
                validateType(sensor.type, DescriptorCategory.SENSOR, sensor.properties, path, "Sensor", registry, issues)
            }
            is Sensor.Reference -> {} // References validated by structural validator
        }
    }

    private fun validateAction(
        action: Action,
        path: InstructionPath,
        registry: TypeRegistry,
        issues: MutableList<ValidationIssue>
    ) {
        when (action) {
            is Action.State -> {} // State actions have no extra attributes to validate
            is Action.ParentState -> {} // Same
            is Action.Generic -> {
                validateType(action.type, DescriptorCategory.ACTION, action.properties, path, "Action", registry, issues)
            }
        }
    }

    private fun validateType(
        typeName: String,
        expectedCategory: String,
        properties: Map<String, kotlinx.serialization.json.JsonElement>,
        path: InstructionPath,
        elementLabel: String,
        registry: TypeRegistry,
        issues: MutableList<ValidationIssue>
    ) {
        // Use category-aware lookup to handle name collisions (e.g., "State" as both Sensor and Action)
        val descriptor = registry.getByCategory(expectedCategory).firstOrNull { it.name == typeName }
            ?: registry.getByName(typeName) // Fallback to global lookup for unique names
        if (descriptor == null) {
            issues.add(ValidationIssue(
                id = "schema:${path}:unknown-type:$typeName",
                severity = IssueSeverity.ERROR,
                category = IssueCategory.SCHEMA,
                message = "Unknown $elementLabel type \"$typeName\"",
                path = path
            ))
            return
        }

        // Check deprecated
        if (descriptor.isDeprecated) {
            issues.add(ValidationIssue(
                id = "schema:${path}:deprecated:$typeName",
                severity = IssueSeverity.WARNING,
                category = IssueCategory.SCHEMA,
                message = "$elementLabel type \"$typeName\" is deprecated",
                path = path
            ))
        }

        // Check required attributes
        for (attr in descriptor.attributes) {
            if (!attr.isRequired) continue
            if (attr.name == "Type") continue // Type is always present implicitly
            val value = properties[attr.name]
            if (value == null) {
                issues.add(ValidationIssue(
                    id = "schema:${path}:missing-required:${attr.name}",
                    severity = IssueSeverity.ERROR,
                    category = IssueCategory.SCHEMA,
                    message = "Missing required attribute \"${attr.name}\" on $elementLabel $typeName",
                    path = path,
                    attributeName = attr.name
                ))
            }
        }

        // Check attribute validators
        for ((attrName, value) in properties) {
            if (attrName == "Type") continue
            val attr = descriptor.attributes.firstOrNull { it.name == attrName } ?: continue
            validateAttributeValue(attr, value, path, elementLabel, typeName, issues)
        }
    }

    private fun validateAttributeValue(
        attr: com.hyve.npc.descriptor.AttributeDescriptor,
        value: kotlinx.serialization.json.JsonElement,
        path: InstructionPath,
        elementLabel: String,
        typeName: String,
        issues: MutableList<ValidationIssue>
    ) {
        val validator = attr.validator ?: return
        when (validator) {
            is AttributeValidator.StringNotEmpty -> {
                if (value is JsonPrimitive && value.isString && value.content.isEmpty()) {
                    issues.add(ValidationIssue(
                        id = "schema:${path}:empty-string:${attr.name}",
                        severity = IssueSeverity.ERROR,
                        category = IssueCategory.SCHEMA,
                        message = "Attribute \"${attr.name}\" on $elementLabel $typeName must not be empty",
                        path = path,
                        attributeName = attr.name
                    ))
                }
            }
            is AttributeValidator.StringNullOrNotEmpty -> {
                if (value is JsonPrimitive && value.isString && value.content.isEmpty()) {
                    issues.add(ValidationIssue(
                        id = "schema:${path}:empty-string:${attr.name}",
                        severity = IssueSeverity.ERROR,
                        category = IssueCategory.SCHEMA,
                        message = "Attribute \"${attr.name}\" on $elementLabel $typeName must not be empty (or null)",
                        path = path,
                        attributeName = attr.name
                    ))
                }
            }
            is AttributeValidator.IntRange -> {
                val intVal = (value as? JsonPrimitive)?.intOrNull
                if (intVal != null && (intVal < validator.lower || intVal > validator.upper)) {
                    issues.add(ValidationIssue(
                        id = "schema:${path}:out-of-range:${attr.name}",
                        severity = IssueSeverity.ERROR,
                        category = IssueCategory.SCHEMA,
                        message = "Attribute \"${attr.name}\" value $intVal out of range [${validator.lower}, ${validator.upper}]",
                        path = path,
                        attributeName = attr.name
                    ))
                }
            }
            is AttributeValidator.DoubleRange -> {
                val dblVal = (value as? JsonPrimitive)?.doubleOrNull
                if (dblVal != null && (dblVal < validator.lower || dblVal > validator.upper)) {
                    issues.add(ValidationIssue(
                        id = "schema:${path}:out-of-range:${attr.name}",
                        severity = IssueSeverity.ERROR,
                        category = IssueCategory.SCHEMA,
                        message = "Attribute \"${attr.name}\" value $dblVal out of range [${validator.lower}, ${validator.upper}]",
                        path = path,
                        attributeName = attr.name
                    ))
                }
            }
            is AttributeValidator.EnumValues -> {
                val strVal = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                if (strVal != null && strVal !in validator.values) {
                    issues.add(ValidationIssue(
                        id = "schema:${path}:invalid-enum:${attr.name}",
                        severity = IssueSeverity.ERROR,
                        category = IssueCategory.SCHEMA,
                        message = "Attribute \"${attr.name}\" value \"$strVal\" not in allowed values: ${validator.values.joinToString()}",
                        path = path,
                        attributeName = attr.name
                    ))
                }
            }
            is AttributeValidator.ArrayNotEmpty -> {} // Array validation is on the JsonArray, skip for now
            is AttributeValidator.Other -> {} // Unknown validator types are ignored
        }
    }
}
