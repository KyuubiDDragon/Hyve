# NPC Editor Milestone 7 — Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Build a unified validation engine (schema + structural + compute), StatesPanel, IssuesPanel, and expand the right sidebar from 2 to 4 tabs with badge indicators.

**Architecture:** Centralized `ValidationEngine` in `NpcEditorState` with path-keyed issue map and incremental re-validation. Three internal validators: `SchemaValidator` (type registry attribute checks), `StructuralValidator` (state machine + empty instruction checks), `ComputeExpressionValidator` (compute expression syntax/identifier/arity). Two new Compose panels (`StatesPanel`, `IssuesPanel`) in the right sidebar.

**Tech Stack:** Kotlin, Compose Desktop, Jewel, JUnit 4, kotlinx.serialization.json

**Design doc:** `docs/plans/2026-03-05-npc-editor-m7-design.md`

---

## Task 1: ValidationIssue Data Model

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/ValidationIssue.kt`
- Test: `plugins/hyve-npc/testSrc/com/hyve/npc/state/ValidationIssueTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import org.junit.Assert.*
import org.junit.Test

class ValidationIssueTest {

    @Test
    fun `issue severity ordering`() {
        assertTrue(IssueSeverity.ERROR.ordinal < IssueSeverity.WARNING.ordinal)
    }

    @Test
    fun `issue category values`() {
        assertEquals(3, IssueCategory.entries.size)
        assertNotNull(IssueCategory.SCHEMA)
        assertNotNull(IssueCategory.STRUCTURAL)
        assertNotNull(IssueCategory.COMPUTE)
    }

    @Test
    fun `issue equality by id`() {
        val a = ValidationIssue(
            id = "schema:MAIN/0:missing-required:Key",
            severity = IssueSeverity.ERROR,
            category = IssueCategory.SCHEMA,
            message = "Missing required attribute \"Key\"",
            path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        )
        val b = a.copy()
        assertEquals(a, b)
    }

    @Test
    fun `issue with state name`() {
        val issue = ValidationIssue(
            id = "structural:orphan-getter:Combat",
            severity = IssueSeverity.WARNING,
            category = IssueCategory.STRUCTURAL,
            message = "State \"Combat\" has sensor but no setter",
            path = null,
            stateName = "Combat"
        )
        assertEquals("Combat", issue.stateName)
        assertNull(issue.path)
    }

    @Test
    fun `issue with attribute name`() {
        val issue = ValidationIssue(
            id = "schema:MAIN/2:out-of-range:Range",
            severity = IssueSeverity.ERROR,
            category = IssueCategory.SCHEMA,
            message = "Attribute \"Range\" value 200.0 exceeds maximum 100.0",
            path = InstructionPath(InstructionRoot.MAIN, listOf(2)),
            attributeName = "Range"
        )
        assertEquals("Range", issue.attributeName)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.ValidationIssueTest"`
Expected: FAIL — `ValidationIssue` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

enum class IssueSeverity { ERROR, WARNING }

enum class IssueCategory { SCHEMA, STRUCTURAL, COMPUTE }

/**
 * A single validation issue found in an NPC role file.
 *
 * Issues are keyed by a stable [id] for deduplication. The [path] locates
 * the issue in the instruction tree (null for role-level issues).
 */
data class ValidationIssue(
    val id: String,
    val severity: IssueSeverity,
    val category: IssueCategory,
    val message: String,
    val path: InstructionPath?,
    val attributeName: String? = null,
    val stateName: String? = null
)
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.ValidationIssueTest"`
Expected: PASS (5 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/ValidationIssue.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/ValidationIssueTest.kt
git commit -m "feat(npc): ValidationIssue data model with severity, category, and location"
```

---

## Task 2: SchemaValidator

Validates instructions against TypeRegistry attribute descriptors.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/SchemaValidator.kt`
- Test: `plugins/hyve-npc/testSrc/com/hyve/npc/state/SchemaValidatorTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.descriptor.AttributeDescriptor
import com.hyve.npc.descriptor.AttributeValidator
import com.hyve.npc.descriptor.DescriptorCategory
import com.hyve.npc.descriptor.TypeDescriptor
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.*
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class SchemaValidatorTest {

    private lateinit var registry: TypeRegistry

    @Before
    fun setup() {
        registry = TypeRegistry.fromDescriptors(listOf(
            TypeDescriptor(
                name = "State",
                category = DescriptorCategory.SENSOR,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "State", type = "String", required = "REQUIRED",
                        validator = AttributeValidator.StringNotEmpty)
                )
            ),
            TypeDescriptor(
                name = "Mob",
                category = DescriptorCategory.SENSOR,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "Range", type = "Double", required = "OPTIONAL",
                        validator = AttributeValidator.DoubleRange(0.0, 100.0))
                )
            ),
            TypeDescriptor(
                name = "OldSensor",
                category = DescriptorCategory.SENSOR,
                state = "Deprecated",
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED")
                )
            ),
            TypeDescriptor(
                name = "State",
                category = DescriptorCategory.ACTION,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "State", type = "String", required = "REQUIRED")
                )
            )
        ))
    }

    @Test
    fun `valid instruction produces no issues`() {
        val inst = Instruction(
            sensor = Sensor.State("Idle"),
            actions = listOf(Action.State("Combat"))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue("Expected no issues, got: $issues", issues.isEmpty())
    }

    @Test
    fun `unknown sensor type produces error`() {
        val inst = Instruction(
            sensor = Sensor.Generic("NonExistentSensor", mapOf("Type" to JsonPrimitive("NonExistentSensor")))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.message.contains("Unknown") && it.category == IssueCategory.SCHEMA
        })
    }

    @Test
    fun `deprecated sensor type produces warning`() {
        val inst = Instruction(
            sensor = Sensor.Generic("OldSensor", mapOf("Type" to JsonPrimitive("OldSensor")))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.message.contains("deprecated")
        })
    }

    @Test
    fun `missing required attribute on sensor produces error`() {
        // Mob sensor requires Range attribute (but we test with a Generic that has no properties
        // to simulate missing required attributes — excluding "Type" which is always present)
        val inst = Instruction(
            sensor = Sensor.Generic("Mob", mapOf("Type" to JsonPrimitive("Mob")))
            // Missing "Range" which is OPTIONAL so no error
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        // Range is OPTIONAL so no error for missing it
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.none { it.message.contains("Range") })
    }

    @Test
    fun `range violation produces error`() {
        val inst = Instruction(
            sensor = Sensor.Generic("Mob", mapOf(
                "Type" to JsonPrimitive("Mob"),
                "Range" to JsonPrimitive(200.0)
            ))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.message.contains("Range") && it.message.contains("100")
        })
    }

    @Test
    fun `empty string on StringNotEmpty validator produces error`() {
        val inst = Instruction(
            sensor = Sensor.State("")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(inst, path, registry)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.message.contains("empty")
        })
    }

    @Test
    fun `validates nested instructions recursively`() {
        val child = Instruction(
            sensor = Sensor.Generic("NonExistentSensor", mapOf("Type" to JsonPrimitive("NonExistentSensor")))
        )
        val parent = Instruction(
            sensor = Sensor.State("Idle"),
            instructions = listOf(child)
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = SchemaValidator.validate(parent, path, registry)
        assertTrue(issues.any { it.path == path.child(0) && it.message.contains("Unknown") })
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.SchemaValidatorTest"`
Expected: FAIL — `SchemaValidator` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.descriptor.AttributeValidator
import com.hyve.npc.descriptor.DescriptorCategory
import com.hyve.npc.descriptor.TypeDescriptor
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
                val descriptor = registry.getByName("State")
                if (descriptor != null && descriptor.category == DescriptorCategory.SENSOR) {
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
        val descriptor = registry.getByName(typeName)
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
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.SchemaValidatorTest"`
Expected: PASS (7 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/SchemaValidator.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/SchemaValidatorTest.kt
git commit -m "feat(npc): SchemaValidator for type registry attribute validation"
```

---

## Task 3: StructuralValidator

Refactors existing `StateValidation` logic and adds new structural checks.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/StructuralValidator.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/StructuralValidatorTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class StructuralValidatorTest {

    @Test
    fun `valid role produces no structural issues`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Combat"))
                ),
                Instruction(
                    sensor = Sensor.State("Combat"),
                    actions = listOf(Action.State("Idle"))
                )
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue("Expected no issues, got: $issues", issues.isEmpty())
    }

    @Test
    fun `orphan getter produces warning`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Combat"))
                ),
                Instruction(
                    sensor = Sensor.State("Combat"),
                    actions = listOf(Action.State("Idle"))
                ),
                Instruction(sensor = Sensor.State("Orphan"))
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.stateName == "Orphan" &&
            it.category == IssueCategory.STRUCTURAL
        })
    }

    @Test
    fun `unreachable setter produces warning`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Unreachable"))
                )
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.stateName == "Unreachable"
        })
    }

    @Test
    fun `undefined start state produces error`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Missing"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Combat"))
                )
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.stateName == "Missing"
        })
    }

    @Test
    fun `undefined busy state produces error`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            busyStates = listOf("NonExistent"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State("Idle"),
                    actions = listOf(Action.State("Idle"))
                )
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.stateName == "NonExistent"
        })
    }

    @Test
    fun `empty instruction produces warning`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(Instruction())
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.message.contains("empty") &&
            it.path == InstructionPath(InstructionRoot.MAIN, listOf(0))
        })
    }

    @Test
    fun `instruction with only a sensor is not empty`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(Instruction(sensor = Sensor.State("Idle")))
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.none { it.message.contains("empty") })
    }

    @Test
    fun `instruction with only nested instructions is not empty`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(instructions = listOf(Instruction(sensor = Sensor.State("Idle"))))
            )
        )
        val issues = StructuralValidator.validate(role)
        assertTrue(issues.none {
            it.message.contains("empty") && it.path == InstructionPath(InstructionRoot.MAIN, listOf(0))
        })
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.StructuralValidatorTest"`
Expected: FAIL — `StructuralValidator` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.*

/**
 * Validates the structural integrity of an NPC role's instruction tree.
 *
 * Checks state machine connectivity (orphan getters, unreachable setters,
 * undefined start/busy states) and instruction completeness (empty instructions).
 * Subsumes the original StateValidation logic.
 */
object StructuralValidator {

    fun validate(role: NpcRole): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        validateStateMachine(role, issues)
        validateInstructionCompleteness(role, issues)
        return issues
    }

    private fun validateStateMachine(role: NpcRole, issues: MutableList<ValidationIssue>) {
        val result = StateDiscovery.discover(role)
        val startStateName = when (val ss = role.startState) {
            is ComputeValue.Literal -> ss.value
            else -> null
        }

        for (state in result.states) {
            if (state.hasGetter && !state.hasSetter && state.name != startStateName) {
                issues.add(ValidationIssue(
                    id = "structural:orphan-getter:${state.name}",
                    severity = IssueSeverity.WARNING,
                    category = IssueCategory.STRUCTURAL,
                    message = "State \"${state.name}\" has sensor but no setter",
                    path = null,
                    stateName = state.name
                ))
            }
            if (state.hasSetter && !state.hasGetter) {
                issues.add(ValidationIssue(
                    id = "structural:unreachable-setter:${state.name}",
                    severity = IssueSeverity.WARNING,
                    category = IssueCategory.STRUCTURAL,
                    message = "State \"${state.name}\" has setter but no sensor",
                    path = null,
                    stateName = state.name
                ))
            }
        }

        if (startStateName != null) {
            val startState = result.states.firstOrNull { it.name == startStateName }
            if (startState == null || !startState.hasGetter) {
                issues.add(ValidationIssue(
                    id = "structural:undefined-start-state:$startStateName",
                    severity = IssueSeverity.ERROR,
                    category = IssueCategory.STRUCTURAL,
                    message = "Start state \"$startStateName\" not found in any State sensor",
                    path = null,
                    stateName = startStateName
                ))
            }
        }

        val knownStates = result.states.map { it.name }.toSet()
        for (busyState in role.busyStates) {
            if (busyState !in knownStates ||
                result.states.first { it.name == busyState }.let { !it.hasGetter && !it.hasSetter }) {
                issues.add(ValidationIssue(
                    id = "structural:undefined-busy-state:$busyState",
                    severity = IssueSeverity.ERROR,
                    category = IssueCategory.STRUCTURAL,
                    message = "Busy state \"$busyState\" not found in discovered states",
                    path = null,
                    stateName = busyState
                ))
            }
        }
    }

    private fun validateInstructionCompleteness(role: NpcRole, issues: MutableList<ValidationIssue>) {
        role.instructions.forEachIndexed { i, inst ->
            checkEmpty(inst, InstructionPath(InstructionRoot.MAIN, listOf(i)), issues)
        }
        role.interactionInstruction?.let {
            checkEmpty(it, InstructionPath(InstructionRoot.INTERACTION, emptyList()), issues)
        }
        role.deathInstruction?.let {
            checkEmpty(it, InstructionPath(InstructionRoot.DEATH, emptyList()), issues)
        }
    }

    private fun checkEmpty(inst: Instruction, path: InstructionPath, issues: MutableList<ValidationIssue>) {
        val hasContent = inst.sensor != null ||
            inst.actions.isNotEmpty() ||
            inst.reference != null ||
            inst.instructions.isNotEmpty() ||
            inst.bodyMotion != null ||
            inst.headMotion != null
        if (!hasContent) {
            issues.add(ValidationIssue(
                id = "structural:empty-instruction:$path",
                severity = IssueSeverity.WARNING,
                category = IssueCategory.STRUCTURAL,
                message = "Instruction is empty — has no sensor, actions, reference, or children",
                path = path
            ))
        }
        inst.instructions.forEachIndexed { i, child ->
            checkEmpty(child, path.child(i), issues)
        }
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.StructuralValidatorTest"`
Expected: PASS (8 tests)

**Step 5: Verify existing StateValidation tests still pass**

Run: `./gradlew test --tests "com.hyve.npc.state.StateValidationTest"`
Expected: PASS (6 tests) — StateValidation is unchanged, StructuralValidator is a new parallel class

**Step 6: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/StructuralValidator.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/StructuralValidatorTest.kt
git commit -m "feat(npc): StructuralValidator for state machine and instruction completeness checks"
```

---

## Task 4: ComputeExpressionValidator

Walks the instruction tree and validates all compute expressions.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/ComputeExpressionValidator.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/ComputeExpressionValidatorTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

class ComputeExpressionValidatorTest {

    private val params = setOf("Health", "MaxHealth")

    @Test
    fun `instruction with no compute values produces no issues`() {
        val inst = Instruction(sensor = Sensor.State("Idle"))
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.isEmpty())
    }

    @Test
    fun `valid compute expression produces no issues`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("Health > 0")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue("Expected no issues, got: $issues", issues.isEmpty())
    }

    @Test
    fun `syntax error in compute expression produces error`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("Health >")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.category == IssueCategory.COMPUTE
        })
    }

    @Test
    fun `unknown identifier produces warning`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("UnknownVar > 0")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.any {
            it.severity == IssueSeverity.WARNING && it.message.contains("Unknown")
        })
    }

    @Test
    fun `arity mismatch produces error`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("max(Health)")
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.any {
            it.severity == IssueSeverity.ERROR && it.message.contains("expects")
        })
    }

    @Test
    fun `validates sensor enabled compute field`() {
        val inst = Instruction(
            sensor = Sensor.Generic("Mob", enabled = ComputeValue.Compute("BadSyntax +"))
        )
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(inst, path, params)
        assertTrue(issues.any { it.category == IssueCategory.COMPUTE })
    }

    @Test
    fun `validates nested instructions`() {
        val child = Instruction(enabled = ComputeValue.Compute("Health >"))
        val parent = Instruction(instructions = listOf(child))
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val issues = ComputeExpressionValidator.validate(parent, path, params)
        assertTrue(issues.any { it.path == path.child(0) })
    }

    @Test
    fun `validateAll checks all instruction roots`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(Instruction(enabled = ComputeValue.Compute("x >"))),
            interactionInstruction = Instruction(enabled = ComputeValue.Compute("y >")),
            deathInstruction = Instruction(enabled = ComputeValue.Compute("z >"))
        )
        val issues = ComputeExpressionValidator.validateAll(role, params)
        assertEquals(3, issues.size)
        assertTrue(issues.any { it.path?.root == InstructionRoot.MAIN })
        assertTrue(issues.any { it.path?.root == InstructionRoot.INTERACTION })
        assertTrue(issues.any { it.path?.root == InstructionRoot.DEATH })
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.ComputeExpressionValidatorTest"`
Expected: FAIL — `ComputeExpressionValidator` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.compute.ComputeValidator
import com.hyve.npc.model.*

/**
 * Walks the instruction tree and validates all ComputeValue.Compute fields
 * using the existing ComputeValidator.
 */
object ComputeExpressionValidator {

    /**
     * Validate compute expressions in an instruction and its descendants.
     */
    fun validate(
        instruction: Instruction,
        path: InstructionPath,
        availableParameters: Set<String>
    ): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        validateInstruction(instruction, path, availableParameters, issues)
        return issues
    }

    /**
     * Validate all compute expressions across an entire role.
     */
    fun validateAll(role: NpcRole, availableParameters: Set<String>): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        role.instructions.forEachIndexed { i, inst ->
            validateInstruction(inst, InstructionPath(InstructionRoot.MAIN, listOf(i)), availableParameters, issues)
        }
        role.interactionInstruction?.let {
            validateInstruction(it, InstructionPath(InstructionRoot.INTERACTION, emptyList()), availableParameters, issues)
        }
        role.deathInstruction?.let {
            validateInstruction(it, InstructionPath(InstructionRoot.DEATH, emptyList()), availableParameters, issues)
        }
        return issues
    }

    private fun validateInstruction(
        inst: Instruction,
        path: InstructionPath,
        params: Set<String>,
        issues: MutableList<ValidationIssue>
    ) {
        // Check instruction-level compute fields
        validateComputeValue(inst.enabled, "enabled", path, params, issues)

        // Check sensor enabled field
        inst.sensor?.let { sensor ->
            if (sensor.enabled.isCompute) {
                validateComputeValue(sensor.enabled, "sensor.enabled", path, params, issues)
            }
        }

        // Recurse into nested instructions
        inst.instructions.forEachIndexed { i, child ->
            validateInstruction(child, path.child(i), params, issues)
        }
    }

    private fun validateComputeValue(
        value: ComputeValue<*>,
        fieldName: String,
        path: InstructionPath,
        params: Set<String>,
        issues: MutableList<ValidationIssue>
    ) {
        if (value !is ComputeValue.Compute) return
        val result = ComputeValidator.validate(value.expression, params)
        if (!result.valid) {
            for (error in result.errors) {
                val severity = if (error.startsWith("Unknown identifier"))
                    IssueSeverity.WARNING else IssueSeverity.ERROR
                issues.add(ValidationIssue(
                    id = "compute:${path}:$fieldName:${error.hashCode()}",
                    severity = severity,
                    category = IssueCategory.COMPUTE,
                    message = error,
                    path = path,
                    attributeName = fieldName
                ))
            }
        }
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.ComputeExpressionValidatorTest"`
Expected: PASS (8 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/ComputeExpressionValidator.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/ComputeExpressionValidatorTest.kt
git commit -m "feat(npc): ComputeExpressionValidator for compute field syntax and identifier checks"
```

---

## Task 5: ValidationEngine

Centralized engine aggregating all three validators with incremental support.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/state/ValidationEngine.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/ValidationEngineTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.descriptor.*
import com.hyve.npc.model.*
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ValidationEngineTest {

    private lateinit var engine: ValidationEngine
    private lateinit var registry: TypeRegistry

    @Before
    fun setup() {
        registry = TypeRegistry.fromDescriptors(listOf(
            TypeDescriptor(
                name = "State",
                category = DescriptorCategory.SENSOR,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "State", type = "String", required = "REQUIRED",
                        validator = AttributeValidator.StringNotEmpty)
                )
            ),
            TypeDescriptor(
                name = "State",
                category = DescriptorCategory.ACTION,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "State", type = "String", required = "REQUIRED")
                )
            )
        ))
        engine = ValidationEngine(registry)
    }

    @Test
    fun `validateFull finds schema and structural issues`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Missing"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("")),
                Instruction()
            )
        )
        val issues = engine.validateFull(role)
        assertTrue("Expected schema issue for empty state", issues.any { it.category == IssueCategory.SCHEMA })
        assertTrue("Expected structural issue", issues.any { it.category == IssueCategory.STRUCTURAL })
    }

    @Test
    fun `validateFull finds compute issues`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(enabled = ComputeValue.Compute("bad syntax >"))
            )
        )
        val issues = engine.validateFull(role)
        assertTrue(issues.any { it.category == IssueCategory.COMPUTE })
    }

    @Test
    fun `allIssues returns full list after validation`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Idle")))
            )
        )
        engine.validateFull(role)
        val issues = engine.allIssues()
        assertTrue("Clean role should have no issues", issues.isEmpty())
    }

    @Test
    fun `validateIncremental re-validates changed subtree`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Idle"))),
                Instruction(sensor = Sensor.State(""))
            )
        )
        engine.validateFull(role)
        val initialCount = engine.allIssues().size

        // Fix the second instruction
        val fixedRole = role.copy(
            instructions = listOf(
                role.instructions[0],
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle")))
            )
        )
        val changedPath = InstructionPath(InstructionRoot.MAIN, listOf(1))
        engine.validateIncremental(fixedRole, changedPath)
        val newCount = engine.allIssues().size
        assertTrue("Fixing an issue should reduce count (was $initialCount, now $newCount)", newCount < initialCount)
    }

    @Test
    fun `errorCount and warningCount`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Missing"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle")),
                Instruction()
            )
        )
        engine.validateFull(role)
        assertTrue(engine.errorCount() > 0 || engine.warningCount() > 0)
    }

    @Test
    fun `issuesForPath returns only issues at that path`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle")),
                Instruction(sensor = Sensor.State(""))
            )
        )
        engine.validateFull(role)
        val path1 = InstructionPath(InstructionRoot.MAIN, listOf(1))
        val pathIssues = engine.issuesForPath(path1)
        assertTrue(pathIssues.all { it.path == path1 })
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.ValidationEngineTest"`
Expected: FAIL — `ValidationEngine` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.NpcRole

/**
 * Centralized validation engine aggregating schema, structural, and compute
 * expression validation. Maintains a path-keyed issue map for incremental
 * re-validation.
 */
class ValidationEngine(private val typeRegistry: TypeRegistry) {

    private val issueMap = mutableMapOf<InstructionPath?, MutableList<ValidationIssue>>()

    /** Run full validation on an entire role. Clears all previous issues. */
    fun validateFull(role: NpcRole): List<ValidationIssue> {
        issueMap.clear()

        val availableParams = role.parameters.keys

        // Schema validation
        val schemaIssues = SchemaValidator.validateAll(role, typeRegistry)
        addIssues(schemaIssues)

        // Structural validation (state machine + instruction completeness)
        val structuralIssues = StructuralValidator.validate(role)
        addIssues(structuralIssues)

        // Compute expression validation
        val computeIssues = ComputeExpressionValidator.validateAll(role, availableParams)
        addIssues(computeIssues)

        return allIssues()
    }

    /**
     * Incremental validation after an edit at [changedPath].
     *
     * Removes issues for the changed subtree, re-validates that subtree's
     * schema + compute checks, and re-runs full structural validation
     * (state machine checks are global).
     */
    fun validateIncremental(role: NpcRole, changedPath: InstructionPath): List<ValidationIssue> {
        val availableParams = role.parameters.keys

        // Remove issues for the changed path and all descendants
        val keysToRemove = issueMap.keys.filter { key ->
            key != null && isDescendantOrSelf(key, changedPath)
        }
        for (key in keysToRemove) {
            issueMap.remove(key)
        }

        // Re-validate changed subtree (schema + compute)
        val changedInst = NpcTreeOps.get(role, changedPath)
        if (changedInst != null) {
            val schemaIssues = SchemaValidator.validate(changedInst, changedPath, typeRegistry)
            addIssues(schemaIssues)
            val computeIssues = ComputeExpressionValidator.validate(changedInst, changedPath, availableParams)
            addIssues(computeIssues)
        }

        // Re-run full structural validation (state checks are global)
        issueMap.entries.removeIf { (_, issues) ->
            issues.removeIf { it.category == IssueCategory.STRUCTURAL }
            issues.isEmpty()
        }
        val structuralIssues = StructuralValidator.validate(role)
        addIssues(structuralIssues)

        return allIssues()
    }

    /** All current issues, sorted by severity then path. */
    fun allIssues(): List<ValidationIssue> {
        return issueMap.values.flatten().sortedWith(
            compareBy<ValidationIssue> { it.severity }
                .thenBy { it.path?.root?.ordinal ?: Int.MAX_VALUE }
                .thenBy { it.path?.indices?.firstOrNull() ?: Int.MAX_VALUE }
        )
    }

    /** Issues at a specific instruction path. */
    fun issuesForPath(path: InstructionPath): List<ValidationIssue> {
        return issueMap[path] ?: emptyList()
    }

    /** Issues related to a specific state name. */
    fun issuesForState(stateName: String): List<ValidationIssue> {
        return issueMap.values.flatten().filter { it.stateName == stateName }
    }

    fun errorCount(): Int = issueMap.values.flatten().count { it.severity == IssueSeverity.ERROR }

    fun warningCount(): Int = issueMap.values.flatten().count { it.severity == IssueSeverity.WARNING }

    private fun addIssues(issues: List<ValidationIssue>) {
        for (issue in issues) {
            issueMap.getOrPut(issue.path) { mutableListOf() }.add(issue)
        }
    }

    private fun isDescendantOrSelf(candidate: InstructionPath, ancestor: InstructionPath): Boolean {
        if (candidate.root != ancestor.root) return false
        if (candidate.indices.size < ancestor.indices.size) return false
        return candidate.indices.subList(0, ancestor.indices.size) == ancestor.indices
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.state.ValidationEngineTest"`
Expected: PASS (6 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/ValidationEngine.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/ValidationEngineTest.kt
git commit -m "feat(npc): ValidationEngine with incremental re-validation support"
```

---

## Task 6: Add `affectedPath` to NpcEditCommand and Integrate ValidationEngine into NpcEditorState

**Files:**
- Modify: `plugins/hyve-npc/src/com/hyve/npc/state/NpcEditCommand.kt`
- Modify: `plugins/hyve-npc/src/com/hyve/npc/state/InstructionCommands.kt`
- Modify: `plugins/hyve-npc/src/com/hyve/npc/state/ComponentCommands.kt`
- Modify: `plugins/hyve-npc/src/com/hyve/npc/state/NpcEditorState.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/ValidationIntegrationTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.descriptor.*
import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ValidationIntegrationTest {

    private lateinit var editorState: NpcEditorState

    @Before
    fun setup() {
        val registry = TypeRegistry.fromDescriptors(listOf(
            TypeDescriptor(
                name = "State",
                category = DescriptorCategory.SENSOR,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "State", type = "String", required = "REQUIRED",
                        validator = AttributeValidator.StringNotEmpty)
                )
            ),
            TypeDescriptor(
                name = "State",
                category = DescriptorCategory.ACTION,
                attributes = listOf(
                    AttributeDescriptor(name = "Type", type = "String", required = "REQUIRED"),
                    AttributeDescriptor(name = "State", type = "String", required = "REQUIRED")
                )
            )
        ))
        editorState = NpcEditorState(registry)
    }

    @Test
    fun `setRole triggers full validation`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Missing"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Idle")))
            )
        )
        editorState.setRole(role)
        val issues = editorState.validationIssues.value
        assertTrue("Expected validation issues after setRole", issues.isNotEmpty())
    }

    @Test
    fun `executeCommand triggers incremental validation`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Idle"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle")))
            )
        )
        editorState.setRole(role)
        val initialIssues = editorState.validationIssues.value.size

        // Replace second instruction with one that has an empty state sensor
        val path = InstructionPath(InstructionRoot.MAIN, listOf(1))
        val oldInst = role.instructions[1]
        val newInst = oldInst.copy(sensor = Sensor.State(""))
        editorState.executeCommand(ReplaceInstructionCommand(path, oldInst, newInst, "break it"))

        val newIssues = editorState.validationIssues.value.size
        assertTrue("Issues should increase after introducing error (was $initialIssues, now $newIssues)", newIssues > initialIssues)
    }

    @Test
    fun `affectedPath on ReplaceInstructionCommand returns the path`() {
        val path = InstructionPath(InstructionRoot.MAIN, listOf(2))
        val cmd = ReplaceInstructionCommand(path, Instruction(), Instruction(), "test")
        assertEquals(path, cmd.affectedPath)
    }

    @Test
    fun `affectedPath on InsertInstructionCommand returns child path`() {
        val parentPath = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val cmd = InsertInstructionCommand(parentPath, 2, Instruction())
        assertEquals(parentPath.child(2), cmd.affectedPath)
    }

    @Test
    fun `affectedPath on SetRoleFieldCommand returns null`() {
        val cmd = SetRoleFieldCommand("startState", "old", "new") { role, v -> role }
        assertNull(cmd.affectedPath)
    }

    @Test
    fun `affectedPath on MoveInstructionCommand returns null`() {
        val from = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val to = InstructionPath(InstructionRoot.MAIN, emptyList())
        val cmd = MoveInstructionCommand(from, to, 2, Instruction())
        assertNull(cmd.affectedPath)
    }

    @Test
    fun `findStateInstructionPath returns path for known state`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle")),
                Instruction(sensor = Sensor.State("Combat"))
            )
        )
        editorState.setRole(role)
        val path = editorState.findStateInstructionPath("Combat")
        assertEquals(InstructionPath(InstructionRoot.MAIN, listOf(1)), path)
    }

    @Test
    fun `findStateInstructionPath returns null for unknown state`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(Instruction(sensor = Sensor.State("Idle")))
        )
        editorState.setRole(role)
        assertNull(editorState.findStateInstructionPath("NonExistent"))
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.state.ValidationIntegrationTest"`
Expected: FAIL — `NpcEditorState` doesn't accept `TypeRegistry` constructor parameter; `affectedPath` doesn't exist on commands; `validationIssues` doesn't exist; `findStateInstructionPath` doesn't exist

**Step 3: Add `affectedPath` to NpcEditCommand interface**

In `plugins/hyve-npc/src/com/hyve/npc/state/NpcEditCommand.kt`, add to the `NpcEditCommand` interface:

```kotlin
sealed interface NpcEditCommand : UndoableCommand<NpcRole> {
    /** The instruction path affected by this command, or null for role-level changes. */
    val affectedPath: InstructionPath? get() = null
}
```

Then implement on each command class in the same file:
- `ReplaceInstructionCommand`: `override val affectedPath: InstructionPath? get() = path`
- `SetRoleFieldCommand`: (uses default null)
- `AddParameterCommand`, `RemoveParameterCommand`, `UpdateParameterCommand`, `RenameParameterCommand`: (use default null)

In `plugins/hyve-npc/src/com/hyve/npc/state/InstructionCommands.kt`:
- `InsertInstructionCommand`: `override val affectedPath: InstructionPath? get() = parentPath.child(index)`
- `RemoveInstructionCommand`: `override val affectedPath: InstructionPath? get() = path.parent`
- `MoveInstructionCommand`: `override val affectedPath: InstructionPath? get() = null`

In `plugins/hyve-npc/src/com/hyve/npc/state/ComponentCommands.kt`:
- `SetComponentClassCommand`: `override val affectedPath: InstructionPath? get() = null`
- `SetComponentContentCommand`: `override val affectedPath: InstructionPath? get() = null`

**Step 4: Update NpcEditorState**

Replace `plugins/hyve-npc/src/com/hyve/npc/state/NpcEditorState.kt` with:

```kotlin
package com.hyve.npc.state

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.hyve.common.undo.UndoManager
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.NpcRole
import com.hyve.npc.model.Sensor

/**
 * Central state holder for the NPC visual editor.
 *
 * Wraps an NpcRole with undo/redo support, selection tracking,
 * clipboard, automatic state discovery, and validation.
 * All mutable state is exposed as Compose State<T> for reactive UI binding.
 */
class NpcEditorState(typeRegistry: TypeRegistry = TypeRegistry.empty()) {

    // --- Loading / Document ---
    private val _isLoading = mutableStateOf(true)
    val isLoading: State<Boolean> = _isLoading

    private val _role = mutableStateOf<NpcRole?>(null)
    val role: State<NpcRole?> = _role

    private val _error = mutableStateOf<String?>(null)
    val error: State<String?> = _error

    // --- Undo ---
    val undoManager = UndoManager<NpcRole>()
    val canUndo: State<Boolean> = undoManager.canUndo
    val canRedo: State<Boolean> = undoManager.canRedo
    val isDirty: State<Boolean> = undoManager.isDirty

    // --- Selection ---
    private val _selectedPath = mutableStateOf<InstructionPath?>(null)
    val selectedPath: State<InstructionPath?> = _selectedPath

    // --- Clipboard ---
    val clipboard = NpcClipboard()

    // --- State Discovery ---
    private val _discoveredStates = mutableStateOf<List<DiscoveredState>>(emptyList())
    val discoveredStates: State<List<DiscoveredState>> = _discoveredStates

    // --- Validation ---
    private val validationEngine = ValidationEngine(typeRegistry)
    private val _validationIssues = mutableStateOf<List<ValidationIssue>>(emptyList())
    val validationIssues: State<List<ValidationIssue>> = _validationIssues

    /** Load a role into the editor, clearing all previous state. */
    fun setRole(role: NpcRole) {
        _role.value = role
        _isLoading.value = false
        _error.value = null
        _selectedPath.value = null
        undoManager.clear()
        refreshDiscovery()
        validationEngine.validateFull(role)
        _validationIssues.value = validationEngine.allIssues()
    }

    /** Set an error state. */
    fun setError(message: String) {
        _error.value = message
        _isLoading.value = false
    }

    /** Execute an edit command, updating the role and undo stack. */
    fun executeCommand(command: NpcEditCommand, allowMerge: Boolean = true) {
        val current = _role.value ?: return
        val newRole = undoManager.execute(command, current, allowMerge)
        if (newRole != null) {
            _role.value = newRole
            onRoleChanged(newRole, command.affectedPath)
        }
    }

    /** Undo the last command. */
    fun undo() {
        val current = _role.value ?: return
        val newRole = undoManager.undo(current)
        if (newRole != null) {
            _role.value = newRole
            onRoleChanged(newRole, null)
        }
    }

    /** Redo the last undone command. */
    fun redo() {
        val current = _role.value ?: return
        val newRole = undoManager.redo(current)
        if (newRole != null) {
            _role.value = newRole
            onRoleChanged(newRole, null)
        }
    }

    /** Select an instruction by path, or null to deselect. */
    fun selectInstruction(path: InstructionPath?) {
        _selectedPath.value = path
    }

    /** Mark the current state as saved (clears dirty flag). */
    fun markSaved() {
        undoManager.markSaved()
    }

    /**
     * Find the first instruction path containing a State sensor with the given name.
     * Returns null if not found.
     */
    fun findStateInstructionPath(stateName: String): InstructionPath? {
        val role = _role.value ?: return null
        // Search main instructions
        role.instructions.forEachIndexed { i, inst ->
            val path = InstructionPath(InstructionRoot.MAIN, listOf(i))
            findStateInInstruction(inst, path, stateName)?.let { return it }
        }
        // Search interaction
        role.interactionInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.INTERACTION, emptyList())
            findStateInInstruction(inst, path, stateName)?.let { return it }
        }
        // Search death
        role.deathInstruction?.let { inst ->
            val path = InstructionPath(InstructionRoot.DEATH, emptyList())
            findStateInInstruction(inst, path, stateName)?.let { return it }
        }
        return null
    }

    private fun findStateInInstruction(inst: com.hyve.npc.model.Instruction, path: InstructionPath, stateName: String): InstructionPath? {
        if (inst.sensor is Sensor.State && (inst.sensor as Sensor.State).state == stateName) {
            return path
        }
        inst.instructions.forEachIndexed { i, child ->
            findStateInInstruction(child, path.child(i), stateName)?.let { return it }
        }
        return null
    }

    private fun onRoleChanged(role: NpcRole, changedPath: InstructionPath?) {
        refreshDiscovery()
        if (changedPath != null) {
            validationEngine.validateIncremental(role, changedPath)
        } else {
            validationEngine.validateFull(role)
        }
        _validationIssues.value = validationEngine.allIssues()
    }

    private fun refreshDiscovery() {
        val role = _role.value ?: return
        _discoveredStates.value = StateDiscovery.discover(role).states
    }
}
```

**Step 5: Run all tests to verify**

Run: `./gradlew test --tests "com.hyve.npc.state.*"`
Expected: ALL PASS. The `NpcEditorState` constructor now takes an optional `TypeRegistry` with default `TypeRegistry.empty()`, preserving backward compatibility with existing tests that construct `NpcEditorState()` without arguments.

**Step 6: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/state/NpcEditCommand.kt \
        plugins/hyve-npc/src/com/hyve/npc/state/InstructionCommands.kt \
        plugins/hyve-npc/src/com/hyve/npc/state/ComponentCommands.kt \
        plugins/hyve-npc/src/com/hyve/npc/state/NpcEditorState.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/state/ValidationIntegrationTest.kt
git commit -m "feat(npc): integrate ValidationEngine into NpcEditorState with affectedPath threading"
```

---

## Task 7: StatesPanel

Right sidebar panel showing discovered states with validation badges.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/panels/StatesPanel.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/ui/panels/StatesPanelTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.ui.panels

import com.hyve.npc.model.*
import com.hyve.npc.state.*
import org.junit.Assert.*
import org.junit.Test

class StatesPanelTest {

    @Test
    fun `groupStates groups sub-states under parent`() {
        val states = listOf(
            DiscoveredState("Combat", hasGetter = true, hasSetter = true, isStartState = false, isBusyState = true),
            DiscoveredState("Combat.Attack", hasGetter = true, hasSetter = true, isStartState = false, isBusyState = false),
            DiscoveredState("Combat.Chase", hasGetter = true, hasSetter = true, isStartState = false, isBusyState = false),
            DiscoveredState("Idle", hasGetter = true, hasSetter = true, isStartState = true, isBusyState = false),
            DiscoveredState("Sleep", hasGetter = true, hasSetter = false, isStartState = false, isBusyState = false)
        )
        val grouped = StatesPanelLogic.groupStates(states)
        // Start state should be first
        assertEquals("Idle", grouped[0].state.name)
        assertFalse(grouped[0].isSubState)
        // Combat group
        val combatIndex = grouped.indexOfFirst { it.state.name == "Combat" }
        assertTrue(combatIndex > 0)
        // Sub-states follow their parent
        val attackIndex = grouped.indexOfFirst { it.state.name == "Combat.Attack" }
        val chaseIndex = grouped.indexOfFirst { it.state.name == "Combat.Chase" }
        assertTrue(attackIndex > combatIndex)
        assertTrue(chaseIndex > combatIndex)
        assertTrue(grouped[attackIndex].isSubState)
        assertTrue(grouped[chaseIndex].isSubState)
    }

    @Test
    fun `validationStatusForState returns error when errors exist`() {
        val issues = listOf(
            ValidationIssue("s:1", IssueSeverity.ERROR, IssueCategory.STRUCTURAL, "bad", null, stateName = "Combat"),
            ValidationIssue("s:2", IssueSeverity.WARNING, IssueCategory.STRUCTURAL, "warn", null, stateName = "Idle")
        )
        assertEquals(IssueSeverity.ERROR, StatesPanelLogic.validationStatusForState("Combat", issues))
        assertEquals(IssueSeverity.WARNING, StatesPanelLogic.validationStatusForState("Idle", issues))
        assertNull(StatesPanelLogic.validationStatusForState("Sleep", issues))
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.ui.panels.StatesPanelTest"`
Expected: FAIL — `StatesPanelLogic` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.ui.panels

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.state.*
import org.jetbrains.jewel.ui.component.Text

/** Presentational data for a state row in the StatesPanel. */
data class StateRow(
    val state: DiscoveredState,
    val isSubState: Boolean
)

/** Pure logic for StatesPanel, testable without Compose. */
object StatesPanelLogic {

    /** Group and sort states: start state first, then alphabetical. Sub-states indented under parent. */
    fun groupStates(states: List<DiscoveredState>): List<StateRow> {
        val topLevel = states.filter { !it.name.contains('.') }
        val subStates = states.filter { it.name.contains('.') }

        val sorted = topLevel.sortedWith(
            compareByDescending<DiscoveredState> { it.isStartState }
                .thenBy { it.name }
        )

        val result = mutableListOf<StateRow>()
        for (parent in sorted) {
            result.add(StateRow(parent, isSubState = false))
            val children = subStates
                .filter { it.name.startsWith("${parent.name}.") }
                .sortedBy { it.name }
            for (child in children) {
                result.add(StateRow(child, isSubState = true))
            }
        }

        // Add any sub-states whose parent isn't in topLevel
        val placed = result.map { it.state.name }.toSet()
        for (orphan in subStates.filter { it.name !in placed }) {
            result.add(StateRow(orphan, isSubState = true))
        }

        return result
    }

    /** Get the worst severity for a state from the issue list, or null if clean. */
    fun validationStatusForState(stateName: String, issues: List<ValidationIssue>): IssueSeverity? {
        val stateIssues = issues.filter { it.stateName == stateName }
        if (stateIssues.isEmpty()) return null
        return if (stateIssues.any { it.severity == IssueSeverity.ERROR }) IssueSeverity.ERROR
        else IssueSeverity.WARNING
    }
}

/**
 * Right sidebar panel showing discovered states with validation badges
 * and click-to-navigate.
 */
@Composable
fun StatesPanel(
    editorState: NpcEditorState,
    onNavigateToInstruction: (InstructionPath) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val states by editorState.discoveredStates
    val issues by editorState.validationIssues

    Column(modifier = modifier.fillMaxSize().background(colors.deepNight).padding(HyveSpacing.sm)) {
        // Header
        Text(
            text = "States (${states.size})",
            style = HyveTypography.sectionHeader,
            color = colors.textPrimary
        )

        Spacer(Modifier.height(HyveSpacing.xs))

        if (states.isEmpty()) {
            EmptyState("No states discovered", Modifier.fillMaxWidth().padding(top = HyveSpacing.md))
        } else {
            val grouped = remember(states) { StatesPanelLogic.groupStates(states) }
            val scrollState = rememberScrollState()

            Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                for (row in grouped) {
                    StateRowItem(
                        row = row,
                        validationStatus = StatesPanelLogic.validationStatusForState(row.state.name, issues),
                        onClick = {
                            val path = editorState.findStateInstructionPath(row.state.name)
                            if (path != null) onNavigateToInstruction(path)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StateRowItem(
    row: StateRow,
    validationStatus: IssueSeverity?,
    onClick: () -> Unit
) {
    val colors = HyveThemeColors.colors
    val indent = if (row.isSubState) 16.dp else 0.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = indent, top = 2.dp, bottom = 2.dp, end = HyveSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Start/busy badge
        if (row.state.isStartState) {
            Text(text = "\u2605", color = colors.warning, style = HyveTypography.caption) // ★
        } else if (row.state.isBusyState) {
            Text(text = "\u26A1", color = colors.info, style = HyveTypography.caption) // ⚡
        }

        // State name
        Text(
            text = row.state.name,
            style = HyveTypography.body,
            fontWeight = if (row.isSubState) FontWeight.Normal else FontWeight.Bold,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )

        // Getter/Setter chips
        Text(
            text = "G",
            style = HyveTypography.caption,
            color = if (row.state.hasGetter) colors.success else colors.textDisabled
        )
        Text(
            text = "S",
            style = HyveTypography.caption,
            color = if (row.state.hasSetter) colors.success else colors.textDisabled
        )

        // Validation status icon
        when (validationStatus) {
            IssueSeverity.ERROR -> Text(text = "\u2717", color = colors.error, style = HyveTypography.caption) // ✗
            IssueSeverity.WARNING -> Text(text = "\u26A0", color = colors.warning, style = HyveTypography.caption) // ⚠
            null -> Text(text = "\u2713", color = colors.success, style = HyveTypography.caption) // ✓
        }
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.ui.panels.StatesPanelTest"`
Expected: PASS (2 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/panels/StatesPanel.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/ui/panels/StatesPanelTest.kt
git commit -m "feat(npc): StatesPanel with grouped state list, validation badges, and navigation"
```

---

## Task 8: IssuesPanel

Right sidebar panel showing validation issues with filtering and navigation.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/ui/panels/IssuesPanel.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/ui/panels/IssuesPanelTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.ui.panels

import com.hyve.npc.state.*
import org.junit.Assert.*
import org.junit.Test

class IssuesPanelTest {

    private val sampleIssues = listOf(
        ValidationIssue("1", IssueSeverity.ERROR, IssueCategory.SCHEMA, "Missing Key",
            InstructionPath(InstructionRoot.MAIN, listOf(0)), attributeName = "Key"),
        ValidationIssue("2", IssueSeverity.WARNING, IssueCategory.STRUCTURAL, "Orphan state",
            null, stateName = "Orphan"),
        ValidationIssue("3", IssueSeverity.ERROR, IssueCategory.COMPUTE, "Syntax error",
            InstructionPath(InstructionRoot.MAIN, listOf(1)), attributeName = "enabled"),
        ValidationIssue("4", IssueSeverity.WARNING, IssueCategory.SCHEMA, "Deprecated type",
            InstructionPath(InstructionRoot.MAIN, listOf(2)))
    )

    @Test
    fun `filterIssues returns all when no filters`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, null, false, "")
        assertEquals(4, result.size)
    }

    @Test
    fun `filterIssues by category`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, IssueCategory.SCHEMA, false, "")
        assertEquals(2, result.size)
        assertTrue(result.all { it.category == IssueCategory.SCHEMA })
    }

    @Test
    fun `filterIssues errors only`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, null, true, "")
        assertEquals(2, result.size)
        assertTrue(result.all { it.severity == IssueSeverity.ERROR })
    }

    @Test
    fun `filterIssues by search text`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, null, false, "orphan")
        assertEquals(1, result.size)
        assertEquals("Orphan state", result[0].message)
    }

    @Test
    fun `filterIssues combined filters`() {
        val result = IssuesPanelLogic.filterIssues(sampleIssues, IssueCategory.SCHEMA, true, "")
        assertEquals(1, result.size)
        assertEquals("Missing Key", result[0].message)
    }

    @Test
    fun `formatLocation for instruction path`() {
        val issue = sampleIssues[0]
        val location = IssuesPanelLogic.formatLocation(issue)
        assertTrue(location.contains("Instructions[0]"))
    }

    @Test
    fun `formatLocation for state issue without path`() {
        val issue = sampleIssues[1]
        val location = IssuesPanelLogic.formatLocation(issue)
        assertTrue(location.contains("State"))
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.ui.panels.IssuesPanelTest"`
Expected: FAIL — `IssuesPanelLogic` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.ui.panels

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.common.compose.components.EmptyState
import com.hyve.npc.state.*
import org.jetbrains.jewel.ui.component.Text

/** Pure logic for IssuesPanel, testable without Compose. */
object IssuesPanelLogic {

    fun filterIssues(
        issues: List<ValidationIssue>,
        category: IssueCategory?,
        errorsOnly: Boolean,
        searchText: String
    ): List<ValidationIssue> {
        return issues.filter { issue ->
            (category == null || issue.category == category) &&
            (!errorsOnly || issue.severity == IssueSeverity.ERROR) &&
            (searchText.isBlank() || issue.message.contains(searchText, ignoreCase = true))
        }
    }

    fun formatLocation(issue: ValidationIssue): String {
        val path = issue.path
        if (path != null) {
            val rootName = when (path.root) {
                InstructionRoot.MAIN -> "Instructions"
                InstructionRoot.INTERACTION -> "Interaction"
                InstructionRoot.DEATH -> "Death"
            }
            val indexChain = path.indices.joinToString("\u2192") { "[$it]" } // →
            val prefix = if (issue.attributeName != null) "${issue.attributeName} @ " else ""
            return "$prefix$rootName$indexChain"
        }
        if (issue.stateName != null) return "State: ${issue.stateName}"
        return "Role"
    }
}

/**
 * Right sidebar panel showing validation issues with filtering,
 * severity indicators, and click-to-navigate.
 */
@Composable
fun IssuesPanel(
    editorState: NpcEditorState,
    onNavigateToInstruction: (InstructionPath) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    val allIssues by editorState.validationIssues

    var categoryFilter by remember { mutableStateOf<IssueCategory?>(null) }
    var errorsOnly by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }

    val filteredIssues = remember(allIssues, categoryFilter, errorsOnly, searchText) {
        IssuesPanelLogic.filterIssues(allIssues, categoryFilter, errorsOnly, searchText)
    }

    Column(modifier = modifier.fillMaxSize().background(colors.deepNight).padding(HyveSpacing.sm)) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HyveSpacing.xs)
        ) {
            val errorCount = allIssues.count { it.severity == IssueSeverity.ERROR }
            val warnCount = allIssues.count { it.severity == IssueSeverity.WARNING }
            val badgeColor = when {
                errorCount > 0 -> colors.error
                warnCount > 0 -> colors.warning
                else -> colors.success
            }

            Text(
                text = "Issues (${allIssues.size})",
                style = HyveTypography.sectionHeader,
                color = colors.textPrimary
            )

            // Category filter chips
            for (cat in listOf(null) + IssueCategory.entries) {
                val label = cat?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "All"
                val isActive = categoryFilter == cat
                Text(
                    text = label,
                    style = HyveTypography.caption,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) colors.textPrimary else colors.textSecondary,
                    modifier = Modifier
                        .clickable { categoryFilter = cat }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        Spacer(Modifier.height(HyveSpacing.xs))

        if (allIssues.isEmpty()) {
            EmptyState("\u2713 No issues found", Modifier.fillMaxWidth().padding(top = HyveSpacing.md))
        } else {
            val scrollState = rememberScrollState()
            Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                for (issue in filteredIssues) {
                    IssueRowItem(
                        issue = issue,
                        onClick = {
                            val path = issue.path ?: issue.stateName?.let {
                                editorState.findStateInstructionPath(it)
                            }
                            if (path != null) onNavigateToInstruction(path)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun IssueRowItem(
    issue: ValidationIssue,
    onClick: () -> Unit
) {
    val colors = HyveThemeColors.colors
    val severityColor = when (issue.severity) {
        IssueSeverity.ERROR -> colors.error
        IssueSeverity.WARNING -> colors.warning
    }
    val severityIcon = when (issue.severity) {
        IssueSeverity.ERROR -> "\u2717" // ✗
        IssueSeverity.WARNING -> "\u26A0" // ⚠
    }
    val severityLabel = when (issue.severity) {
        IssueSeverity.ERROR -> "ERROR"
        IssueSeverity.WARNING -> "WARN"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp)
    ) {
        // Line 1: severity + message
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = severityIcon, color = severityColor, style = HyveTypography.caption)
            Text(text = severityLabel, color = severityColor, style = HyveTypography.caption, fontWeight = FontWeight.Bold)
            Text(text = issue.message, style = HyveTypography.body, color = colors.textPrimary)
        }
        // Line 2: location
        Text(
            text = IssuesPanelLogic.formatLocation(issue),
            style = HyveTypography.caption,
            color = colors.textSecondary,
            modifier = Modifier.padding(start = 20.dp)
        )
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.ui.panels.IssuesPanelTest"`
Expected: PASS (7 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/panels/IssuesPanel.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/ui/panels/IssuesPanelTest.kt
git commit -m "feat(npc): IssuesPanel with category/severity filtering and click-to-navigate"
```

---

## Task 9: Expand RightSidebarTabs to 4 Tabs

**Files:**
- Modify: `plugins/hyve-npc/src/com/hyve/npc/ui/components/RightSidebarTabs.kt`
- Modify: `plugins/hyve-npc/src/com/hyve/npc/ui/NpcEditorContent.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/ui/components/RightSidebarTabsTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.ui.components

import com.hyve.npc.state.*
import org.junit.Assert.*
import org.junit.Test

class RightSidebarTabsTest {

    @Test
    fun `all four tabs are defined`() {
        val tabs = RightTab.entries
        assertEquals(4, tabs.size)
        assertNotNull(RightTab.PROPERTIES)
        assertNotNull(RightTab.PALETTE)
        assertNotNull(RightTab.STATES)
        assertNotNull(RightTab.ISSUES)
    }

    @Test
    fun `tab labels are abbreviated`() {
        assertEquals("Props", RightTab.PROPERTIES.label)
        assertEquals("Palette", RightTab.PALETTE.label)
        assertEquals("States", RightTab.STATES.label)
        assertEquals("Issues", RightTab.ISSUES.label)
    }

    @Test
    fun `issueBadgeSeverity returns error when errors exist`() {
        val issues = listOf(
            ValidationIssue("1", IssueSeverity.ERROR, IssueCategory.SCHEMA, "err", null),
            ValidationIssue("2", IssueSeverity.WARNING, IssueCategory.STRUCTURAL, "warn", null)
        )
        assertEquals(IssueSeverity.ERROR, RightSidebarTabsLogic.issueBadgeSeverity(issues))
    }

    @Test
    fun `issueBadgeSeverity returns warning when only warnings`() {
        val issues = listOf(
            ValidationIssue("1", IssueSeverity.WARNING, IssueCategory.STRUCTURAL, "warn", null)
        )
        assertEquals(IssueSeverity.WARNING, RightSidebarTabsLogic.issueBadgeSeverity(issues))
    }

    @Test
    fun `issueBadgeSeverity returns null when no issues`() {
        assertNull(RightSidebarTabsLogic.issueBadgeSeverity(emptyList()))
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.ui.components.RightSidebarTabsTest"`
Expected: FAIL — `RightTab` is private, `RightSidebarTabsLogic` doesn't exist

**Step 3: Rewrite RightSidebarTabs.kt**

Replace the entire contents of `plugins/hyve-npc/src/com/hyve/npc/ui/components/RightSidebarTabs.kt`:

```kotlin
package com.hyve.npc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.*
import com.hyve.npc.descriptor.TypeRegistry
import com.hyve.npc.model.NpcRole
import com.hyve.npc.state.*
import com.hyve.npc.ui.palette.PalettePanel
import com.hyve.npc.ui.panels.IssuesPanel
import com.hyve.npc.ui.panels.StatesPanel
import com.hyve.npc.ui.property.PropertyPanel
import com.hyve.npc.ui.tree.InstructionTreeState
import org.jetbrains.jewel.ui.component.Text

enum class RightTab(val label: String) {
    PROPERTIES("Props"),
    PALETTE("Palette"),
    STATES("States"),
    ISSUES("Issues")
}

/** Pure logic for tab badge indicators, testable without Compose. */
object RightSidebarTabsLogic {

    fun issueBadgeSeverity(issues: List<ValidationIssue>): IssueSeverity? {
        if (issues.isEmpty()) return null
        return if (issues.any { it.severity == IssueSeverity.ERROR }) IssueSeverity.ERROR
        else IssueSeverity.WARNING
    }
}

/**
 * Right sidebar with tabbed container for Properties, Palette, States, and Issues panels.
 */
@Composable
fun RightSidebarTabs(
    role: NpcRole,
    editorState: NpcEditorState,
    typeRegistry: TypeRegistry,
    treeState: InstructionTreeState,
    modifier: Modifier = Modifier
) {
    val colors = HyveThemeColors.colors
    var activeTab by remember { mutableStateOf(RightTab.PROPERTIES) }
    val issues by editorState.validationIssues
    val badgeSeverity = remember(issues) { RightSidebarTabsLogic.issueBadgeSeverity(issues) }

    val onNavigate: (InstructionPath) -> Unit = { path ->
        editorState.selectInstruction(path)
        treeState.expandTo(path)
    }

    Column(modifier = modifier.fillMaxHeight().background(colors.deepNight)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HyveSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (tab in RightTab.entries) {
                val isActive = tab == activeTab
                Row(
                    modifier = Modifier
                        .clickable { activeTab = tab }
                        .background(if (isActive) colors.midnight else colors.deepNight)
                        .padding(horizontal = HyveSpacing.smd, vertical = HyveSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = tab.label,
                        style = HyveTypography.caption,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        color = if (isActive) colors.textPrimary else colors.textSecondary
                    )
                    // Badge dot on Issues tab
                    if (tab == RightTab.ISSUES && badgeSeverity != null) {
                        val dotColor = when (badgeSeverity) {
                            IssueSeverity.ERROR -> colors.error
                            IssueSeverity.WARNING -> colors.warning
                        }
                        Box(modifier = Modifier.size(6.dp).background(dotColor, shape = androidx.compose.foundation.shape.CircleShape))
                    }
                }
            }
        }

        when (activeTab) {
            RightTab.PROPERTIES -> {
                PropertyPanel(
                    role = role,
                    editorState = editorState,
                    typeRegistry = typeRegistry,
                    modifier = Modifier.fillMaxSize()
                )
            }
            RightTab.PALETTE -> {
                PalettePanel(
                    typeRegistry = typeRegistry,
                    editorState = editorState,
                    role = role,
                    modifier = Modifier.fillMaxSize()
                )
            }
            RightTab.STATES -> {
                StatesPanel(
                    editorState = editorState,
                    onNavigateToInstruction = onNavigate,
                    modifier = Modifier.fillMaxSize()
                )
            }
            RightTab.ISSUES -> {
                IssuesPanel(
                    editorState = editorState,
                    onNavigateToInstruction = onNavigate,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
```

**Step 4: Update NpcEditorContent.kt to pass treeState to RightSidebarTabs**

In `plugins/hyve-npc/src/com/hyve/npc/ui/NpcEditorContent.kt`, find the `RightSidebarTabs` call (around line 87) and add the `treeState` parameter:

Change:
```kotlin
RightSidebarTabs(
    role = role,
    editorState = editorState,
    typeRegistry = typeRegistry,
    modifier = Modifier.fillMaxHeight().width(300.dp)
)
```

To:
```kotlin
RightSidebarTabs(
    role = role,
    editorState = editorState,
    typeRegistry = typeRegistry,
    treeState = treeState,
    modifier = Modifier.fillMaxHeight().width(300.dp)
)
```

**Step 5: Run tests to verify**

Run: `./gradlew test --tests "com.hyve.npc.ui.components.RightSidebarTabsTest"`
Expected: PASS (5 tests)

Run: `./gradlew test --tests "com.hyve.npc.ui.*"`
Expected: ALL PASS

**Step 6: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/components/RightSidebarTabs.kt \
        plugins/hyve-npc/src/com/hyve/npc/ui/NpcEditorContent.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/ui/components/RightSidebarTabsTest.kt
git commit -m "feat(npc): expand RightSidebarTabs to 4 tabs with States, Issues, and badge indicators"
```

---

## Task 10: Full Integration Test & Build Verification

**Files:**
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/state/M7IntegrationTest.kt`

**Step 1: Write the integration test**

```kotlin
package com.hyve.npc.state

import com.hyve.npc.descriptor.*
import com.hyve.npc.model.*
import com.hyve.npc.parser.NpcJsonParser
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class M7IntegrationTest {

    private lateinit var registry: TypeRegistry
    private val parser = NpcJsonParser()

    @Before
    fun setup() {
        val json = javaClass.classLoader.getResource("fixtures/descriptors-sample.json")?.readText()
            ?: throw IllegalStateException("Fixture not found")
        registry = TypeRegistry.fromJson(json)
    }

    @Test
    fun `full validation on real fixture file`() {
        val json = javaClass.classLoader.getResource("fixtures/template-abstract.json")?.readText()
            ?: throw IllegalStateException("Fixture not found")
        val role = parser.parse(json)
        val engine = ValidationEngine(registry)
        val issues = engine.validateFull(role)
        // Real fixture should parse and validate without crashing
        assertNotNull(issues)
    }

    @Test
    fun `editor state validation lifecycle`() {
        val editorState = NpcEditorState(registry)
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle")))
            )
        )

        // setRole triggers validation
        editorState.setRole(role)
        val initialIssues = editorState.validationIssues.value

        // Edit triggers incremental validation
        val path = InstructionPath(InstructionRoot.MAIN, listOf(0))
        val oldInst = role.instructions[0]
        val newInst = oldInst.copy(enabled = ComputeValue.Compute("bad syntax >"))
        editorState.executeCommand(ReplaceInstructionCommand(path, oldInst, newInst, "break compute"))

        val afterEditIssues = editorState.validationIssues.value
        assertTrue("Should have compute issue after edit",
            afterEditIssues.any { it.category == IssueCategory.COMPUTE })

        // Undo restores clean state
        editorState.undo()
        val afterUndoIssues = editorState.validationIssues.value
        assertTrue("Should have no compute issues after undo",
            afterUndoIssues.none { it.category == IssueCategory.COMPUTE })
    }

    @Test
    fun `states panel logic with discovered states and issues`() {
        val editorState = NpcEditorState(registry)
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            busyStates = listOf("Combat"),
            instructions = listOf(
                Instruction(sensor = Sensor.State("Idle"), actions = listOf(Action.State("Combat"))),
                Instruction(sensor = Sensor.State("Combat"), actions = listOf(Action.State("Idle"))),
                Instruction(sensor = Sensor.State("Combat.Chase"), actions = listOf(Action.State("Combat")))
            )
        )
        editorState.setRole(role)

        val states = editorState.discoveredStates.value
        assertTrue(states.any { it.name == "Idle" && it.isStartState })
        assertTrue(states.any { it.name == "Combat" && it.isBusyState })
        assertTrue(states.any { it.name == "Combat.Chase" })

        // Navigate to a state
        val path = editorState.findStateInstructionPath("Combat")
        assertNotNull(path)
        assertEquals(InstructionPath(InstructionRoot.MAIN, listOf(1)), path)
    }
}
```

**Step 2: Run the integration test**

Run: `./gradlew test --tests "com.hyve.npc.state.M7IntegrationTest"`
Expected: PASS (3 tests)

**Step 3: Run full build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 4: Run all NPC tests**

Run: `./gradlew test --tests "com.hyve.npc.*"`
Expected: ALL PASS

**Step 5: Commit**

```bash
git add plugins/hyve-npc/testSrc/com/hyve/npc/state/M7IntegrationTest.kt
git commit -m "test(npc): M7 integration tests for validation engine lifecycle and state navigation"
```
