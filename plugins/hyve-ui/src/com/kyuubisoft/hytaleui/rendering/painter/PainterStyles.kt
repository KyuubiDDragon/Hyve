// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.rendering.painter

import androidx.compose.ui.graphics.Color

/**
 * Mirror of the most-referenced styling constants from
 * [CanvasPainter.Companion]. Extracted so widget paints under
 * `rendering/painter/widgets/` can reach them without dragging the rest of
 * the painter class along. The constants live in two places during the
 * E1 migration; the legacy ones in `CanvasPainter` forward to these
 * (callers continue to compile unchanged).
 */
object PainterStyles {
    // Default colors — match Hytale engine rendering for unstyled elements
    // (Client/Data/Game/UI/DesignSystem/Colors.xaml).
    val DEFAULT_BACKGROUND = Color(0xFFEEEEEE)
    val DEFAULT_BORDER = Color(0xFF434E65.toInt())  // Blue800
    val DEFAULT_TEXT = Color(0xFFD1DAE6.toInt())    // Blue50
    val SELECTION_COLOR = Color(0xFF2196F3)
    const val SELECTION_STROKE_WIDTH = 2f

    // Canvas backgrounds
    val CANVAS_BACKGROUND = Color(0xFFF5F5F5)
    val CANVAS_BACKGROUND_DARK = Color(0xFF0A0A12)

    // Marquee (rubber-band select)
    val MARQUEE_FILL = Color(0x403388CC)
    val MARQUEE_STROKE = Color(0xCC3388CC)

    // Button
    const val BUTTON_CORNER_RADIUS = 4f
    val BUTTON_BACKGROUND = Color.Transparent
    val BUTTON_TEXT_COLOR = Color(0xFFD1DAE6.toInt())

    // TextField
    val TEXTFIELD_BACKGROUND = Color.Transparent
    val TEXTFIELD_BORDER = Color.Transparent
}
