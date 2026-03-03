package com.hyve.npc.state

import com.hyve.npc.model.*

/** The type categories that can be stored in the clipboard. */
enum class ClipboardContentType {
    INSTRUCTION, SENSOR, ACTION, BODY_MOTION, HEAD_MOTION
}

/** Type-safe clipboard content. Each variant holds a deep copy of the copied element. */
sealed class ClipboardContent {
    abstract val type: ClipboardContentType

    data class InstructionContent(val instruction: Instruction) : ClipboardContent() {
        override val type = ClipboardContentType.INSTRUCTION
    }

    data class SensorContent(val sensor: Sensor) : ClipboardContent() {
        override val type = ClipboardContentType.SENSOR
    }

    data class ActionContent(val action: Action) : ClipboardContent() {
        override val type = ClipboardContentType.ACTION
    }

    data class BodyMotionContent(val bodyMotion: BodyMotion) : ClipboardContent() {
        override val type = ClipboardContentType.BODY_MOTION
    }

    data class HeadMotionContent(val headMotion: HeadMotion) : ClipboardContent() {
        override val type = ClipboardContentType.HEAD_MOTION
    }
}

/**
 * Type-safe clipboard for NPC editor elements. Holds one item at a time.
 * All model types are immutable data classes, so copies are inherently deep.
 */
class NpcClipboard {

    private var content: ClipboardContent? = null

    /** Store content in the clipboard. */
    fun copy(item: ClipboardContent) {
        content = item
    }

    /** Check if the clipboard holds content compatible with the requested type. */
    fun canPaste(type: ClipboardContentType): Boolean = content?.type == type

    /** Retrieve the clipboard content, or null if empty. */
    fun paste(): ClipboardContent? = content

    /** Clear the clipboard. */
    fun clear() {
        content = null
    }
}
