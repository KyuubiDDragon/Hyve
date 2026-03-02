# NPC Visual Editor — Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Build a Compose/Jewel NPC behavior editor in Hyve with full Electron app parity plus a hybrid state flow canvas.

**Architecture:** New `plugins/hyve-npc/` source tree compiled via the centralized `hyve-plugin/build.gradle.kts` sourceSets. Pure Kotlin domain model with immutable data classes, `kotlinx.serialization.json` for JSON parsing/serialization, sealed class hierarchies for type-safe dispatch. Compose UI with three-panel layout, instruction tree editor, and canvas-based state graph.

**Tech Stack:** Kotlin, Compose Desktop, Jewel, IntelliJ Platform SDK, kotlinx.serialization.json, JUnit 4

**Design doc:** `docs/plans/2026-03-02-npc-editor-design.md`

**Test fixtures source:** `C:\Users\logan\Downloads\Assets_extracted\Server\NPC\Roles\` (897 real Hytale NPC files)

---

## Milestone Overview

| # | Milestone | Description | Depends on |
|---|-----------|-------------|------------|
| 1 | **Foundation** | Module scaffold, domain model, JSON parser, JSON serializer, round-trip tests | — |
| 2 | **Compute & Descriptors** | Compute expression tokenizer/parser/validator/autocomplete, npc_descriptors.json loader, TypeRegistry | 1 |
| 3 | **Editor State & Undo** | NpcEditorState, UndoRedoManager, Clipboard, state discovery engine | 1 |
| 4 | **IntelliJ Shell** | NpcSettings, NpcEditorProvider, TextEditorWithPreview, text/visual sync | 1, 3 |
| 5 | **Instruction Tree UI** | InstructionTree, InstructionNode, PropertyEditor, SensorEditor, ActionListEditor, MotionEditor, drag-drop, keyboard shortcuts, breadcrumbs | 1, 2, 3, 4 |
| 6 | **File-Type Editors & Sidebars** | VariantEditor, TemplateEditor, ComponentEditor, FileTree sidebar, PalettePanel | 2, 5 |
| 7 | **Right Panels & Validation** | PropertiesPanel, StatesPanel, IssuesPanel, validation engine | 2, 3, 5 |
| 8 | **State Flow Canvas** | StateGraphState, StateGraphLayout, StateGraphPainter, StateFlowCanvas, canvas interactions | 3, 7 |
| 9 | **File Management** | ZIP extraction, new file dialog, setup flow, auto-detect | 4, 6 |

Each milestone gets its own detailed plan doc when implementation reaches it. Below is the full plan for **Milestone 1: Foundation**.

---

## Milestone 1: Foundation

### Task 1: Module Scaffolding

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/.gitkeep`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/.gitkeep`
- Create: `plugins/hyve-npc/resources/META-INF/plugin.xml`
- Modify: `hyve-plugin/build.gradle.kts`

**Step 1: Create directory structure**

```bash
mkdir -p plugins/hyve-npc/src/com/hyve/npc/model
mkdir -p plugins/hyve-npc/src/com/hyve/npc/parser
mkdir -p plugins/hyve-npc/testSrc/com/hyve/npc/model
mkdir -p plugins/hyve-npc/testSrc/com/hyve/npc/parser
mkdir -p plugins/hyve-npc/testSrc/resources/fixtures
mkdir -p plugins/hyve-npc/resources/META-INF
```

**Step 2: Create plugin.xml**

```xml
<idea-plugin package="com.hyve.npc">
  <id>com.hyve.npc</id>
  <name>Hyve NPC Editor</name>
  <vendor url="https://hyve.dev">Hyve</vendor>
  <category>Hyve</category>

  <description><![CDATA[
    <p>Visual editor for Hytale NPC behavior templates.</p>
  ]]></description>

  <dependencies>
    <plugin id="com.intellij.modules.platform"/>
    <module name="intellij.platform.compose"/>
    <plugin id="com.hyve.common"/>
  </dependencies>

  <extensions defaultExtensionNs="com.intellij">
    <notificationGroup
        id="Hyve NPC Editor"
        displayType="BALLOON"
        isLogByDefault="true"/>
  </extensions>
</idea-plugin>
```

**Step 3: Add to build.gradle.kts sourceSets**

In `hyve-plugin/build.gradle.kts`, add to the existing `sourceSets` block:

```kotlin
// In main kotlin.srcDirs(...), add:
root.resolve("plugins/hyve-npc/src"),

// In main resources.srcDirs(...), add:
root.resolve("plugins/hyve-npc/resources"),

// In test kotlin.srcDirs(...), add:
root.resolve("plugins/hyve-npc/testSrc"),
```

**Step 4: Copy test fixtures**

Copy these real NPC files from `C:\Users\logan\Downloads\Assets_extracted\Server\NPC\Roles\` into `plugins/hyve-npc/testSrc/resources/fixtures/`:

- `variant-simple.json` ← copy from `Creature/Critter/Squirrel.json`
- `variant-complex.json` ← copy from `Intelligent/Aggressive/Trork/Trork_Hunter.json`
- `template-abstract.json` ← copy from `Intelligent/Aggressive/Trork/Templates/Template_Trork_Melee.json`
- `component-sensor.json` ← copy from `_Core/Components/Sensors/Component_Sensor_Night.json`
- `component-instruction.json` ← copy from `_Core/Components/Steps/Component_Instruction_State_Timeout.json`

**Step 5: Verify it compiles**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL (no compilation errors from empty module)

**Step 6: Commit**

```bash
git add plugins/hyve-npc/ hyve-plugin/build.gradle.kts
git commit -m "feat(npc): scaffold hyve-npc module with test fixtures"
```

---

### Task 2: ComputeValue Sealed Class

The fundamental polymorphic value type — any field that supports compute expressions wraps its value in this.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/ComputeValue.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/model/ComputeValueTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.model

import org.junit.Assert.*
import org.junit.Test

class ComputeValueTest {

    @Test
    fun `literal wraps a concrete value`() {
        val lit = ComputeValue.Literal(42)
        assertEquals(42, lit.value)
        assertFalse(lit.isCompute)
    }

    @Test
    fun `compute wraps an expression string`() {
        val comp = ComputeValue.Compute<Int>("Health * 2")
        assertEquals("Health * 2", comp.expression)
        assertTrue(comp.isCompute)
    }

    @Test
    fun `literal equality by value`() {
        assertEquals(ComputeValue.Literal("hello"), ComputeValue.Literal("hello"))
        assertNotEquals(ComputeValue.Literal("hello"), ComputeValue.Literal("world"))
    }

    @Test
    fun `compute equality by expression`() {
        assertEquals(
            ComputeValue.Compute<Int>("a + b"),
            ComputeValue.Compute<Int>("a + b")
        )
    }

    @Test
    fun `literalOrNull returns value for literal`() {
        val lit = ComputeValue.Literal(3.14)
        assertEquals(3.14, lit.literalOrNull, 0.001)
    }

    @Test
    fun `literalOrNull returns null for compute`() {
        val comp = ComputeValue.Compute<Double>("PI")
        assertNull(comp.literalOrNull)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.model.ComputeValueTest"`
Expected: FAIL — `ComputeValue` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.model

/**
 * A value that is either a concrete literal or a Compute expression string.
 * Any NPC field that supports {"Compute": "expr"} polymorphism uses this type.
 */
sealed class ComputeValue<out T> {

    abstract val isCompute: Boolean

    /** The literal value if this is a Literal, null if Compute. */
    abstract val literalOrNull: T?

    data class Literal<T>(val value: T) : ComputeValue<T>() {
        override val isCompute: Boolean get() = false
        override val literalOrNull: T get() = value
    }

    data class Compute<T>(val expression: String) : ComputeValue<T>() {
        override val isCompute: Boolean get() = true
        override val literalOrNull: T? get() = null
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.model.ComputeValueTest"`
Expected: PASS (6 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/model/ComputeValue.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/model/ComputeValueTest.kt
git commit -m "feat(npc): ComputeValue sealed class for literal/expression polymorphism"
```

---

### Task 3: Parameter and Metadata Models

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/Parameter.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/EditorMetadata.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/model/ParameterTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ParameterTest {

    @Test
    fun `parameter with string value`() {
        val param = Parameter(
            value = JsonPrimitive("server.npcRoles.Squirrel.name"),
            description = "Translation key for NPC name display"
        )
        assertEquals("server.npcRoles.Squirrel.name", param.value?.jsonPrimitive?.content)
        assertEquals("Translation key for NPC name display", param.description)
        assertNull(param.typeHint)
        assertFalse(param.private)
    }

    @Test
    fun `parameter with array value`() {
        val param = Parameter(
            value = buildJsonArray {
                add(18)
                add(6)
            },
            description = "The time period"
        )
        assertTrue(param.value is JsonArray)
        assertEquals(2, param.value?.jsonArray?.size)
    }

    @Test
    fun `parameter with all optional fields`() {
        val param = Parameter(
            value = JsonPrimitive(10),
            description = "View range",
            typeHint = "Number",
            private = true,
            validate = JsonPrimitive("range(1, 100)"),
            confine = JsonPrimitive(true)
        )
        assertEquals("Number", param.typeHint)
        assertTrue(param.private)
        assertNotNull(param.validate)
        assertNotNull(param.confine)
    }

    @Test
    fun `import states parameter`() {
        val states = ImportStates(listOf("Main", "Combat"))
        assertEquals(2, states.states.size)
        assertEquals("Main", states.states[0])
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.model.ParameterTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/**
 * An NPC parameter declaration with default value and metadata.
 *
 * Parameters are an open key-value map on NPC roles. Each parameter has a default
 * value and description, with optional type hints and validation constraints.
 */
data class Parameter(
    val value: JsonElement? = null,
    val description: String? = null,
    val typeHint: String? = null,
    val private: Boolean = false,
    val validate: JsonElement? = null,
    val confine: JsonElement? = null,
    /** Catch-all for unknown fields. */
    val extra: Map<String, JsonElement> = emptyMap()
)

/**
 * The _ImportStates convention — declares which parent states a component can read.
 */
data class ImportStates(val states: List<String>)

/**
 * The _ExportStates convention — declares which parent states a component can transition to.
 */
data class ExportStates(val states: List<String>)
```

```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/**
 * Editor-only metadata stored in $-prefixed fields. Preserved in the file
 * but ignored by the Hytale engine.
 */
data class EditorMetadata(
    val comment: String? = null,
    val todo: String? = null,
    val title: String? = null,
    val author: String? = null,
    val nodeId: String? = null,
    val nodeEditorMetadata: JsonElement? = null,
    /** Any other $-prefixed fields not explicitly modeled. */
    val extra: Map<String, JsonElement> = emptyMap()
)
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.model.ParameterTest"`
Expected: PASS (4 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/model/Parameter.kt \
        plugins/hyve-npc/src/com/hyve/npc/model/EditorMetadata.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/model/ParameterTest.kt
git commit -m "feat(npc): Parameter and EditorMetadata model types"
```

---

### Task 4: Sensor Sealed Hierarchy

The sensor type system uses a sealed hierarchy with specific subclasses for structurally significant types (State, compound And/Or/Not) and a generic catch-all for the 20+ other sensor types whose properties are driven dynamically by the TypeRegistry.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/Sensor.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/model/SensorTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class SensorTest {

    @Test
    fun `state sensor has state name`() {
        val sensor = Sensor.State(
            state = "Combat",
            properties = emptyMap()
        )
        assertEquals("State", sensor.type)
        assertEquals("Combat", sensor.state)
    }

    @Test
    fun `compound and sensor wraps child sensors`() {
        val child1 = Sensor.State(state = "Idle")
        val child2 = Sensor.Generic(type = "Mob", properties = mapOf(
            "Range" to JsonPrimitive(10)
        ))
        val and = Sensor.And(sensors = listOf(child1, child2))
        assertEquals("And", and.type)
        assertEquals(2, and.sensors.size)
    }

    @Test
    fun `compound not sensor wraps single sensor`() {
        val inner = Sensor.State(state = "Combat")
        val not = Sensor.Not(sensor = inner)
        assertEquals("Not", not.type)
        assertEquals("Combat", (not.sensor as Sensor.State).state)
    }

    @Test
    fun `generic sensor preserves type and properties`() {
        val sensor = Sensor.Generic(
            type = "Beacon",
            properties = mapOf(
                "BeaconName" to JsonPrimitive("alert"),
                "Range" to JsonPrimitive(20)
            )
        )
        assertEquals("Beacon", sensor.type)
        assertEquals(2, sensor.properties.size)
    }

    @Test
    fun `sensor with filters`() {
        val filter = SensorFilter(
            type = "LineOfSight",
            properties = mapOf("Enabled" to JsonPrimitive(true))
        )
        val sensor = Sensor.Generic(
            type = "Mob",
            properties = mapOf("Range" to JsonPrimitive(10)),
            filters = listOf(filter)
        )
        assertEquals(1, sensor.filters.size)
        assertEquals("LineOfSight", sensor.filters[0].type)
    }

    @Test
    fun `sensor with reference`() {
        val sensor = Sensor.Reference(
            reference = "Component_Sensor_Night",
            modify = mapOf("Period" to buildJsonArray { add(20); add(4) })
        )
        assertEquals("Component_Sensor_Night", sensor.reference)
    }

    @Test
    fun `sensor with compute-based enabled flag`() {
        val sensor = Sensor.Generic(
            type = "Mob",
            properties = mapOf("Range" to JsonPrimitive(10)),
            enabled = ComputeValue.Compute("!StayAtPost")
        )
        assertTrue(sensor.enabled.isCompute)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.model.SensorTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/**
 * A sensor filter attached to a sensor node (e.g., LineOfSight).
 */
data class SensorFilter(
    val type: String,
    val properties: Map<String, JsonElement> = emptyMap()
)

/**
 * A sensor node — the condition part of an instruction.
 *
 * The sealed hierarchy has specific subclasses for structurally significant types:
 * - State: gates behavior by NPC state name
 * - And/Or/Not: compound boolean logic
 * - Reference: delegates to a component
 * - Generic: all other sensor types, driven dynamically by the TypeRegistry
 */
sealed class Sensor {

    abstract val type: String
    open val filters: List<SensorFilter> get() = emptyList()
    open val enabled: ComputeValue<Boolean> get() = ComputeValue.Literal(true)
    open val extra: Map<String, JsonElement> get() = emptyMap()

    data class State(
        val state: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "State"
    }

    data class And(
        val sensors: List<Sensor>,
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "And"
    }

    data class Or(
        val sensors: List<Sensor>,
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "Or"
    }

    data class Not(
        val sensor: Sensor,
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "Not"
    }

    data class Reference(
        val reference: String,
        val modify: Map<String, JsonElement> = emptyMap(),
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor() {
        override val type: String get() = "Reference"
    }

    /**
     * Catch-all for all other sensor types (Mob, Beacon, Damage, Player, Block,
     * Leash, Time, Eval, etc.). Properties are driven by the TypeRegistry.
     */
    data class Generic(
        override val type: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val filters: List<SensorFilter> = emptyList(),
        override val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Sensor()
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.model.SensorTest"`
Expected: PASS (7 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/model/Sensor.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/model/SensorTest.kt
git commit -m "feat(npc): Sensor sealed hierarchy with State, compound, and generic types"
```

---

### Task 5: Action, Motion, and Reference Models

Same sealed pattern as Sensor. State-changing actions get specific subclasses; everything else is Generic.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/Action.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/Motion.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/Reference.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/model/ActionMotionTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ActionMotionTest {

    // --- Actions ---

    @Test
    fun `state action transitions to named state`() {
        val action = Action.State(state = "Combat.Chase")
        assertEquals("State", action.type)
        assertEquals("Combat.Chase", action.state)
    }

    @Test
    fun `parent state action transitions relative to parent`() {
        val action = Action.ParentState(state = "Main")
        assertEquals("ParentState", action.type)
    }

    @Test
    fun `generic action preserves type and properties`() {
        val action = Action.Generic(
            type = "PlayAnimation",
            properties = mapOf("Animation" to JsonPrimitive("Yawn"))
        )
        assertEquals("PlayAnimation", action.type)
    }

    // --- Body Motion ---

    @Test
    fun `generic body motion`() {
        val motion = BodyMotion.Generic(
            type = "Seek",
            properties = mapOf("Speed" to JsonPrimitive(3.0))
        )
        assertEquals("Seek", motion.type)
    }

    @Test
    fun `nothing body motion`() {
        val motion = BodyMotion.Nothing
        assertEquals("Nothing", motion.type)
    }

    // --- Head Motion ---

    @Test
    fun `generic head motion`() {
        val motion = HeadMotion.Generic(
            type = "LookAtTarget",
            properties = mapOf("Speed" to JsonPrimitive(2.0))
        )
        assertEquals("LookAtTarget", motion.type)
    }

    // --- Instruction Reference ---

    @Test
    fun `instruction reference with modify`() {
        val ref = InstructionReference(
            reference = ComputeValue.Literal("Component_Trork_Instruction_Idle"),
            modify = mapOf("ViewRange" to JsonPrimitive(30))
        )
        assertEquals("Component_Trork_Instruction_Idle", ref.reference.literalOrNull)
    }

    @Test
    fun `instruction reference with computed name`() {
        val ref = InstructionReference(
            reference = ComputeValue.Compute("ExtraIdleComponent")
        )
        assertTrue(ref.reference.isCompute)
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.model.ActionMotionTest"`
Expected: FAIL

**Step 3: Write the implementation**

`Action.kt`:
```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/** An action node — the effect part of an instruction. */
sealed class Action {
    abstract val type: String
    open val extra: Map<String, JsonElement> get() = emptyMap()

    data class State(
        val state: String,
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Action() {
        override val type: String get() = "State"
    }

    data class ParentState(
        val state: String,
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Action() {
        override val type: String get() = "ParentState"
    }

    data class Generic(
        override val type: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : Action()
}
```

`Motion.kt`:
```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/** A body motion node — physical movement behavior. */
sealed class BodyMotion {
    abstract val type: String
    open val extra: Map<String, JsonElement> get() = emptyMap()

    data object Nothing : BodyMotion() {
        override val type: String get() = "Nothing"
    }

    data class Generic(
        override val type: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : BodyMotion()
}

/** A head motion node — head orientation behavior. */
sealed class HeadMotion {
    abstract val type: String
    open val extra: Map<String, JsonElement> get() = emptyMap()

    data object Nothing : HeadMotion() {
        override val type: String get() = "Nothing"
    }

    data class Generic(
        override val type: String,
        val properties: Map<String, JsonElement> = emptyMap(),
        override val extra: Map<String, JsonElement> = emptyMap()
    ) : HeadMotion()
}
```

`Reference.kt`:
```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/**
 * A reference to a reusable NPC component, with optional parameter overrides.
 * The reference name can be a literal string or a Compute expression.
 */
data class InstructionReference(
    val reference: ComputeValue<String>,
    val modify: Map<String, JsonElement> = emptyMap()
)
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.model.ActionMotionTest"`
Expected: PASS (8 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/model/Action.kt \
        plugins/hyve-npc/src/com/hyve/npc/model/Motion.kt \
        plugins/hyve-npc/src/com/hyve/npc/model/Reference.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/model/ActionMotionTest.kt
git commit -m "feat(npc): Action, BodyMotion, HeadMotion, InstructionReference models"
```

---

### Task 6: Instruction Data Class

The core node of the behavior tree. Each instruction combines an optional sensor, actions, motions, reference, nested children, and behavioral flags.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/Instruction.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/model/InstructionTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class InstructionTest {

    @Test
    fun `minimal instruction with sensor and action`() {
        val inst = Instruction(
            sensor = Sensor.State(state = "Idle"),
            actions = listOf(Action.State(state = "Combat"))
        )
        assertNotNull(inst.sensor)
        assertEquals(1, inst.actions.size)
        assertEquals("Combat", (inst.actions[0] as Action.State).state)
    }

    @Test
    fun `instruction with nested children`() {
        val child = Instruction(
            sensor = Sensor.Generic(type = "Mob", properties = mapOf("Range" to JsonPrimitive(10))),
            actions = listOf(Action.Generic(type = "PlayAnimation", properties = mapOf("Animation" to JsonPrimitive("Attack"))))
        )
        val parent = Instruction(
            sensor = Sensor.State(state = "Combat"),
            instructions = listOf(child)
        )
        assertEquals(1, parent.instructions.size)
    }

    @Test
    fun `instruction with all flags`() {
        val inst = Instruction(
            continueEval = true,
            treeMode = true,
            invertTreeModeResult = true,
            actionsBlocking = true,
            actionsAtomic = true,
            weight = 2.0,
            name = "IdleGuard",
            tag = "guard"
        )
        assertTrue(inst.continueEval)
        assertTrue(inst.treeMode)
        assertTrue(inst.invertTreeModeResult)
        assertTrue(inst.actionsBlocking)
        assertTrue(inst.actionsAtomic)
        assertEquals(2.0, inst.weight!!, 0.001)
        assertEquals("IdleGuard", inst.name)
    }

    @Test
    fun `instruction with body and head motion`() {
        val inst = Instruction(
            bodyMotion = BodyMotion.Generic(type = "Seek", properties = mapOf("Speed" to JsonPrimitive(3.0))),
            headMotion = HeadMotion.Generic(type = "LookAtTarget")
        )
        assertNotNull(inst.bodyMotion)
        assertNotNull(inst.headMotion)
    }

    @Test
    fun `instruction with component reference`() {
        val inst = Instruction(
            reference = InstructionReference(
                reference = ComputeValue.Literal("Component_Trork_Instruction_Idle"),
                modify = mapOf("ViewRange" to JsonPrimitive(30))
            )
        )
        assertNotNull(inst.reference)
        assertEquals("Component_Trork_Instruction_Idle", inst.reference?.reference?.literalOrNull)
    }

    @Test
    fun `instruction with editor metadata`() {
        val inst = Instruction(
            metadata = EditorMetadata(comment = "Main idle loop", todo = "Add weather check")
        )
        assertEquals("Main idle loop", inst.metadata.comment)
        assertEquals("Add weather check", inst.metadata.todo)
    }

    @Test
    fun `instruction with enabled compute`() {
        val inst = Instruction(
            enabled = ComputeValue.Compute("!StayAtPost"),
            sensor = Sensor.State(state = "Idle")
        )
        assertTrue(inst.enabled.isCompute)
    }

    @Test
    fun `instruction with executeFor range`() {
        val inst = Instruction(
            executeFor = listOf(3, 5)
        )
        assertEquals(2, inst.executeFor?.size)
        assertEquals(3, inst.executeFor!![0])
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.model.InstructionTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement

/**
 * A single instruction node in the NPC behavior tree.
 *
 * Instructions are evaluated top-to-bottom in a priority-ordered list.
 * The first instruction whose Sensor matches executes its Actions.
 * Omitting the Sensor means the instruction always matches.
 */
data class Instruction(
    val sensor: Sensor? = null,
    val actions: List<Action> = emptyList(),
    val bodyMotion: BodyMotion? = null,
    val headMotion: HeadMotion? = null,
    val reference: InstructionReference? = null,
    val instructions: List<Instruction> = emptyList(),

    // Behavioral flags
    val enabled: ComputeValue<Boolean> = ComputeValue.Literal(true),
    val continueEval: Boolean = false,
    val treeMode: Boolean = false,
    val invertTreeModeResult: Boolean = false,
    val actionsBlocking: Boolean = false,
    val actionsAtomic: Boolean = false,
    val resetOnStateChange: Boolean = false,
    val weight: Double? = null,
    val executeFor: List<Int>? = null,
    val name: String? = null,
    val tag: String? = null,

    // Editor metadata ($-prefixed fields)
    val metadata: EditorMetadata = EditorMetadata(),

    // Catch-all for unknown fields
    val extra: Map<String, JsonElement> = emptyMap()
)
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.model.InstructionTest"`
Expected: PASS (8 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/model/Instruction.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/model/InstructionTest.kt
git commit -m "feat(npc): Instruction data class with sensors, actions, motions, flags"
```

---

### Task 7: NpcRole Top-Level Model

The top-level file representation. Dispatches by Type: Variant, Abstract, Component, Generic.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/model/NpcRole.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/model/NpcRoleTest.kt`

**Step 1: Write the failing test**

```kotlin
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
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.model.NpcRoleTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.model

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The four NPC role file types. */
enum class RoleType(val jsonName: String) {
    VARIANT("Variant"),
    ABSTRACT("Abstract"),
    COMPONENT("Component"),
    GENERIC("Generic");

    companion object {
        fun fromJson(name: String): RoleType? =
            entries.firstOrNull { it.jsonName.equals(name, ignoreCase = true) }
    }
}

/** A motion controller entry in the MotionControllerList. */
data class MotionController(
    val type: String,
    val properties: Map<String, JsonElement> = emptyMap()
)

/** A single from/to state pair in a StateTransition. */
data class StateTransitionEntry(
    val from: String,
    val to: String
)

/** A state transition definition with triggering states and associated actions. */
data class StateTransition(
    val states: List<StateTransitionEntry> = emptyList(),
    val actions: List<Action> = emptyList(),
    val extra: Map<String, JsonElement> = emptyMap()
)

/**
 * Top-level NPC role file. Encompasses all four file types:
 * Variant, Abstract, Component, and Generic.
 *
 * Fields are nullable/optional because different types use different subsets.
 * Variant uses reference+modify. Abstract/Generic use instructions+states.
 * Component uses componentClass+content.
 */
data class NpcRole(
    val type: RoleType,

    // Variant fields
    val reference: String? = null,
    val modify: Map<String, JsonElement> = emptyMap(),

    // Component fields
    val componentClass: String? = null,
    val interfaceName: String? = null,
    val content: JsonObject? = null,

    // Template fields (Abstract/Generic)
    val startState: ComputeValue<String>? = null,
    val busyStates: List<String> = emptyList(),
    val appearance: ComputeValue<String>? = null,
    val maxHealth: ComputeValue<Number>? = null,
    val nameTranslationKey: ComputeValue<String>? = null,
    val debug: String? = null,

    // Behavior
    val instructions: List<Instruction> = emptyList(),
    val interactionInstruction: Instruction? = null,
    val deathInstruction: Instruction? = null,
    val stateTransitions: List<StateTransition> = emptyList(),
    val motionControllerList: List<MotionController> = emptyList(),

    // Parameters
    val parameters: Map<String, Parameter> = emptyMap(),
    val importStates: ImportStates? = null,
    val exportStates: ExportStates? = null,

    // Editor metadata ($-prefixed fields)
    val metadata: EditorMetadata = EditorMetadata(),

    // Catch-all for unknown fields
    val extra: Map<String, JsonElement> = emptyMap()
)
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.model.NpcRoleTest"`
Expected: PASS (8 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/model/NpcRole.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/model/NpcRoleTest.kt
git commit -m "feat(npc): NpcRole top-level model with all file type variants"
```

---

### Task 8: JSON Parser — Variant and Component Files

Parse the simpler file types first. Builds the `NpcJsonParser` incrementally.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/parser/NpcJsonParser.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/parser/NpcJsonParserTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.parser

import com.hyve.npc.model.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class NpcJsonParserTest {

    private val parser = NpcJsonParser()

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
        // Modify values are raw JsonElement — Compute detection happens at field level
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
        assertEquals(1, role.parameters.size) // _ImportStates extracted separately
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
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.parser.NpcJsonParserTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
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

    private val json = Json { ignoreUnknownKeys = false; isLenient = true }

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

        // Known top-level fields
        val knownKeys = mutableSetOf(
            "Type", "Reference", "Modify", "Class", "Interface", "Content",
            "StartState", "BusyStates", "Appearance", "MaxHealth",
            "NameTranslationKey", "Debug", "Instructions",
            "InteractionInstruction", "DeathInstruction",
            "StateTransitions", "MotionControllerList", "Parameters"
        )
        // Also exclude $-prefixed (already in metadata)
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
            element is JsonPrimitive && element.isString.not() -> {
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
            // Simple value parameter (legacy format)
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
                // Check for reference-based sensor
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
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.parser.NpcJsonParserTest"`
Expected: PASS (7 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/parser/NpcJsonParser.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/parser/NpcJsonParserTest.kt
git commit -m "feat(npc): NpcJsonParser for variant, component, and basic template parsing"
```

---

### Task 9: JSON Parser — Instructions and Templates

Extend the parser tests to cover full template files with nested instruction trees.

**Files:**
- Modify: `plugins/hyve-npc/testSrc/com/hyve/npc/parser/NpcJsonParserTest.kt`

**Step 1: Add instruction parsing tests**

Add these tests to the existing `NpcJsonParserTest`:

```kotlin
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
```

**Step 2: Run tests to verify they pass** (parser already handles these)

Run: `./gradlew test --tests "com.hyve.npc.parser.NpcJsonParserTest"`
Expected: PASS (15 tests total)

**Step 3: Commit**

```bash
git add plugins/hyve-npc/testSrc/com/hyve/npc/parser/NpcJsonParserTest.kt
git commit -m "test(npc): instruction parsing tests — nested trees, compounds, flags, motions"
```

---

### Task 10: JSON Parser — Real File Fixtures

Test against the real Hytale NPC files copied as fixtures. This validates the parser handles production data.

**Files:**
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/parser/NpcJsonFixtureTest.kt`

**Step 1: Write the fixture tests**

```kotlin
package com.hyve.npc.parser

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests against real Hytale NPC role files to validate parser handles production data.
 */
class NpcJsonFixtureTest {

    private val parser = NpcJsonParser()

    private fun loadFixture(name: String): String {
        return javaClass.classLoader.getResource("fixtures/$name")?.readText()
            ?: throw IllegalStateException("Fixture not found: $name")
    }

    @Test
    fun `parse real variant - Squirrel`() {
        val role = parser.parse(loadFixture("variant-simple.json"))
        assertEquals(RoleType.VARIANT, role.type)
        assertNotNull(role.reference)
        assertTrue(role.modify.isNotEmpty())
        assertTrue(role.parameters.isNotEmpty())
    }

    @Test
    fun `parse real variant - Trork Hunter`() {
        val role = parser.parse(loadFixture("variant-complex.json"))
        assertEquals(RoleType.VARIANT, role.type)
        assertNotNull(role.reference)
        assertTrue(role.modify.containsKey("Weapons"))
        assertTrue(role.modify.containsKey("_InteractionVars"))
    }

    @Test
    fun `parse real abstract template - Trork Melee`() {
        val role = parser.parse(loadFixture("template-abstract.json"))
        assertEquals(RoleType.ABSTRACT, role.type)
        assertTrue(role.instructions.isNotEmpty())
        assertTrue(role.parameters.isNotEmpty())
        assertTrue(role.motionControllerList.isNotEmpty())
        // Template should have state-based instructions
        val hasSensor = role.instructions.any { it.sensor != null }
        assertTrue("Template should have instructions with sensors", hasSensor)
    }

    @Test
    fun `parse real sensor component`() {
        val role = parser.parse(loadFixture("component-sensor.json"))
        assertEquals(RoleType.COMPONENT, role.type)
        assertEquals("Sensor", role.componentClass)
        assertNotNull(role.content)
    }

    @Test
    fun `parse real instruction component`() {
        val role = parser.parse(loadFixture("component-instruction.json"))
        assertEquals(RoleType.COMPONENT, role.type)
        assertEquals("Instruction", role.componentClass)
        assertNotNull(role.importStates)
    }

    @Test
    fun `all fixture files parse without exception`() {
        val fixtures = listOf(
            "variant-simple.json",
            "variant-complex.json",
            "template-abstract.json",
            "component-sensor.json",
            "component-instruction.json"
        )
        for (fixture in fixtures) {
            try {
                parser.parse(loadFixture(fixture))
            } catch (e: Exception) {
                fail("Failed to parse fixture $fixture: ${e.message}")
            }
        }
    }
}
```

**Step 2: Run tests**

Run: `./gradlew test --tests "com.hyve.npc.parser.NpcJsonFixtureTest"`
Expected: PASS (6 tests). If any fail, fix the parser to handle the real-world edge cases.

**Step 3: Commit**

```bash
git add plugins/hyve-npc/testSrc/com/hyve/npc/parser/NpcJsonFixtureTest.kt
git commit -m "test(npc): fixture tests against real Hytale NPC role files"
```

---

### Task 11: JSON Serializer

Custom serializer producing Hytale-compatible JSON with key ordering, compact arrays, and $-metadata preservation.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/parser/NpcJsonSerializer.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/parser/NpcJsonSerializerTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.parser

import com.hyve.npc.model.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class NpcJsonSerializerTest {

    private val serializer = NpcJsonSerializer()

    @Test
    fun `serialize simple variant`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Test",
            modify = mapOf("Appearance" to JsonPrimitive("Squirrel")),
            parameters = mapOf(
                "Name" to Parameter(
                    value = JsonPrimitive("test"),
                    description = "The name"
                )
            )
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"Type\": \"Variant\""))
        assertTrue(json.contains("\"Reference\": \"Template_Test\""))
        assertTrue(json.contains("\"Appearance\": \"Squirrel\""))
        assertTrue(json.contains("\"Parameters\""))
    }

    @Test
    fun `Type appears before Reference in output`() {
        val role = NpcRole(type = RoleType.VARIANT, reference = "Template_Test")
        val json = serializer.serialize(role)
        val typeIdx = json.indexOf("\"Type\"")
        val refIdx = json.indexOf("\"Reference\"")
        assertTrue("Type should appear before Reference", typeIdx < refIdx)
    }

    @Test
    fun `serialize preserves editor metadata with dollar prefix`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Test",
            metadata = EditorMetadata(comment = "Main variant", author = "dev")
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"\$Comment\": \"Main variant\""))
        assertTrue(json.contains("\"\$Author\": \"dev\""))
    }

    @Test
    fun `serialize preserves unknown extra fields`() {
        val role = NpcRole(
            type = RoleType.VARIANT,
            reference = "Template_Test",
            extra = mapOf("CustomField" to JsonPrimitive("preserved"))
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"CustomField\": \"preserved\""))
    }

    @Test
    fun `serialize instruction with sensor and actions`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State(state = "Idle"),
                    actions = listOf(Action.State(state = "Combat")),
                    continueEval = true
                )
            )
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"Sensor\""))
        assertTrue(json.contains("\"State\": \"Idle\""))
        assertTrue(json.contains("\"Actions\""))
        assertTrue(json.contains("\"Continue\": true"))
    }

    @Test
    fun `serialize compact arrays for simple values`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            busyStates = listOf("Combat", "Flee")
        )
        val json = serializer.serialize(role)
        // Simple string arrays should be compact (single line)
        assertTrue(json.contains("[\"Combat\", \"Flee\"]"))
    }

    @Test
    fun `serialize omits false boolean flags`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State(state = "Idle"),
                    // continueEval defaults to false — should be omitted
                )
            )
        )
        val json = serializer.serialize(role)
        assertFalse(json.contains("\"Continue\""))
        assertFalse(json.contains("\"TreeMode\""))
    }

    @Test
    fun `serialize component with class and content`() {
        val role = NpcRole(
            type = RoleType.COMPONENT,
            componentClass = "Sensor",
            interfaceName = "Hytale.Component.Sensor.Time",
            content = buildJsonObject {
                put("Type", "Time")
                put("CheckDay", true)
            }
        )
        val json = serializer.serialize(role)
        assertTrue(json.contains("\"Class\": \"Sensor\""))
        assertTrue(json.contains("\"Interface\": \"Hytale.Component.Sensor.Time\""))
        assertTrue(json.contains("\"Content\""))
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.parser.NpcJsonSerializerTest"`
Expected: FAIL

**Step 3: Write the implementation**

```kotlin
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
                // Compact if all elements are primitives and total length is short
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
```

**Step 4: Run test to verify it passes**

Run: `./gradlew test --tests "com.hyve.npc.parser.NpcJsonSerializerTest"`
Expected: PASS (8 tests)

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/parser/NpcJsonSerializer.kt \
        plugins/hyve-npc/testSrc/com/hyve/npc/parser/NpcJsonSerializerTest.kt
git commit -m "feat(npc): NpcJsonSerializer with Hytale-compatible formatting"
```

---

### Task 12: Round-Trip Fidelity Tests

The critical validation: parse a real file, serialize it back, parse again, and verify the domain models match.

**Files:**
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/parser/RoundTripTest.kt`

**Step 1: Write the round-trip tests**

```kotlin
package com.hyve.npc.parser

import com.hyve.npc.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Verifies parse -> serialize -> parse produces equivalent domain models.
 * This is the core invariant: no data loss through the round-trip.
 */
class RoundTripTest {

    private val parser = NpcJsonParser()
    private val serializer = NpcJsonSerializer()

    private fun loadFixture(name: String): String {
        return javaClass.classLoader.getResource("fixtures/$name")?.readText()
            ?: throw IllegalStateException("Fixture not found: $name")
    }

    private fun assertRoundTrip(fixtureName: String) {
        val original = loadFixture(fixtureName)
        val parsed1 = parser.parse(original)
        val serialized = serializer.serialize(parsed1)
        val parsed2 = parser.parse(serialized)

        // Compare domain models — they should be equal
        assertEquals("Round-trip failed for $fixtureName: type", parsed1.type, parsed2.type)
        assertEquals("Round-trip failed for $fixtureName: reference", parsed1.reference, parsed2.reference)
        assertEquals("Round-trip failed for $fixtureName: parameters count",
            parsed1.parameters.size, parsed2.parameters.size)
        assertEquals("Round-trip failed for $fixtureName: instructions count",
            parsed1.instructions.size, parsed2.instructions.size)
        assertEquals("Round-trip failed for $fixtureName: componentClass",
            parsed1.componentClass, parsed2.componentClass)
        assertEquals("Round-trip failed for $fixtureName: motionControllers count",
            parsed1.motionControllerList.size, parsed2.motionControllerList.size)

        // Deep equality
        assertEquals("Round-trip domain model mismatch for $fixtureName", parsed1, parsed2)
    }

    @Test
    fun `round-trip simple variant`() = assertRoundTrip("variant-simple.json")

    @Test
    fun `round-trip complex variant`() = assertRoundTrip("variant-complex.json")

    @Test
    fun `round-trip abstract template`() = assertRoundTrip("template-abstract.json")

    @Test
    fun `round-trip sensor component`() = assertRoundTrip("component-sensor.json")

    @Test
    fun `round-trip instruction component`() = assertRoundTrip("component-instruction.json")

    @Test
    fun `serialize then parse produces valid JSON`() {
        val role = NpcRole(
            type = RoleType.ABSTRACT,
            startState = ComputeValue.Literal("Idle"),
            busyStates = listOf("Combat"),
            instructions = listOf(
                Instruction(
                    sensor = Sensor.State(state = "Idle"),
                    actions = listOf(Action.State(state = "Combat")),
                    instructions = listOf(
                        Instruction(
                            sensor = Sensor.Generic(type = "Mob", properties = mapOf(
                                "Range" to kotlinx.serialization.json.JsonPrimitive(10)
                            )),
                            bodyMotion = BodyMotion.Generic(type = "Seek")
                        )
                    )
                )
            ),
            parameters = mapOf(
                "ViewRange" to Parameter(
                    value = kotlinx.serialization.json.JsonPrimitive(20),
                    description = "How far the NPC can see"
                )
            ),
            metadata = EditorMetadata(comment = "Test template")
        )

        val json = serializer.serialize(role)
        val parsed = parser.parse(json)

        assertEquals(role.type, parsed.type)
        assertEquals(role.instructions.size, parsed.instructions.size)
        assertEquals(role.parameters.size, parsed.parameters.size)
        assertEquals(role, parsed)
    }
}
```

**Step 2: Run tests**

Run: `./gradlew test --tests "com.hyve.npc.parser.RoundTripTest"`
Expected: PASS (6 tests). If any fixture round-trips fail, fix the parser/serializer to handle the edge case (likely field ordering or compute value representation).

**Step 3: Commit**

```bash
git add plugins/hyve-npc/testSrc/com/hyve/npc/parser/RoundTripTest.kt
git commit -m "test(npc): round-trip fidelity tests — parse/serialize/parse equality"
```

---

## Milestone 1 Complete

At this point we have:
- Module scaffolded and compiling in the monorepo build
- Complete domain model: NpcRole, Instruction, Sensor (sealed), Action (sealed), BodyMotion, HeadMotion, ComputeValue, Parameter, EditorMetadata, InstructionReference, MotionController, StateTransition
- JSON parser handling all four file types with compute values, compound sensors, nested instructions, metadata, and unknown field preservation
- JSON serializer with Hytale-compatible formatting, key ordering, compact arrays, and flag omission
- Round-trip fidelity validated against real Hytale NPC files
- ~50 tests covering the entire data layer

**Next milestone:** Milestone 2 (Compute & Descriptors) — builds the compute expression tokenizer/parser/validator/autocomplete and the npc_descriptors.json type registry loader. Plan doc will be written when Milestone 1 is complete.
