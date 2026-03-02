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
