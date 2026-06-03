package com.kyuubisoft.hytaleui.rendering.layout

import com.kyuubisoft.hytaleui.core.domain.elements.UIElement

enum class Axis { HORIZONTAL, VERTICAL }

/**
 * Measures intrinsic content size for UI elements.
 * Used by LayoutEngine to determine the natural size of elements
 * that don't have explicit Width/Height in their Anchor.
 */
interface ContentMeasurer {
    fun measureIntrinsicSize(element: UIElement, axis: Axis, crossAxisSize: Float): Float
}
