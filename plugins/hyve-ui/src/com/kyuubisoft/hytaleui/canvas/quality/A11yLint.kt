// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas.quality

import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue

/**
 * Game-UI accessibility lints. Returns advisory findings only — never
 * fails parse, never blocks save. Surfaces in the Problems panel +
 * Inspector inline warnings; the user decides whether the trade-off is
 * worth it (a tiny 8-pt timer overlay can be valid in some HUDs).
 *
 * Pure-Kotlin: no Compose / IntelliJ deps so the unit tests don't need
 * a UI runtime.
 */
object A11yLint {
    data class Finding(
        val elementId: String?,
        val elementType: String,
        val message: String,
    )

    /** WCAG-aligned minimum touch target: 44×44 dp at 1.0 zoom. */
    const val MIN_TOUCH_TARGET = 44f

    /** Minimum legible body font on 1080p without scaling. */
    const val MIN_BODY_FONT_SIZE = 12f

    /** Interactive widget types — anything the user can click/press. */
    private val INTERACTIVE_TYPES = setOf(
        "Button", "TextButton", "IconButton", "Toggle", "CheckBox",
        "RadioButton", "Tab", "Slider", "DropdownBox", "TextField",
        "NumberField", "MultilineTextField",
    )

    fun lint(root: UIElement?): List<Finding> {
        if (root == null) return emptyList()
        val out = mutableListOf<Finding>()
        root.visitDescendants { el ->
            if (!el.metadata.visible) return@visitDescendants
            checkFontSize(el)?.let { out.add(it) }
            checkTouchTarget(el)?.let { out.add(it) }
        }
        return out
    }

    private fun checkFontSize(el: UIElement): Finding? {
        val fontSize = (el.getProperty("FontSize") as? PropertyValue.Number)?.value ?: return null
        if (fontSize >= MIN_BODY_FONT_SIZE) return null
        return Finding(
            elementId = el.id?.value,
            elementType = el.type.value,
            message = "FontSize $fontSize is below the recommended $MIN_BODY_FONT_SIZE — readability suffers on 1080p without scaling.",
        )
    }

    private fun checkTouchTarget(el: UIElement): Finding? {
        if (el.type.value !in INTERACTIVE_TYPES) return null
        val anchor = el.getProperty("Anchor") as? PropertyValue.Anchor ?: return null
        // Anchor surface doesn't always expose concrete width — only flag when
        // we can read an explicit Width/Height to avoid false positives on
        // Anchor: (Full: 1) / parent-resolved sizing.
        val w = (anchor.anchor.width as? com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension.Absolute)?.pixels
        val h = (anchor.anchor.height as? com.kyuubisoft.hytaleui.core.domain.anchor.AnchorDimension.Absolute)?.pixels
        if (w == null || h == null) return null
        if (w >= MIN_TOUCH_TARGET && h >= MIN_TOUCH_TARGET) return null
        return Finding(
            elementId = el.id?.value,
            elementType = el.type.value,
            message = "Interactive element ${el.type.value} is ${w.toInt()}×${h.toInt()}; recommended minimum ${MIN_TOUCH_TARGET.toInt()}×${MIN_TOUCH_TARGET.toInt()} for comfortable clicking.",
        )
    }
}
