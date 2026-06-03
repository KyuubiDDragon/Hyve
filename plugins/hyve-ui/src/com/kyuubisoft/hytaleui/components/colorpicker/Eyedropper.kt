// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.colorpicker

import androidx.compose.runtime.mutableStateOf

/**
 * Cross-component bridge for "click-to-pick colour from canvas".
 *
 * Flow:
 *  1. User clicks the eyedropper button in the [ColorPicker] popup.
 *     The picker calls [arm] with a callback that wants the picked hex.
 *  2. `CanvasView` watches [isArmed]; when armed it changes the cursor to a
 *     crosshair and intercepts the next left-click. On click it samples the
 *     pixel under the cursor against the cached `ImageBitmap` and invokes
 *     [report] with the resulting `#RRGGBB` hex.
 *  3. [report] forwards to the stored callback and disarms.
 *
 * Editor-wide singleton because there is only ever one eyedropper session at
 * a time — across all open editors. Cancelling unsets the callback so a
 * left-click after dismissing the picker won't fire it.
 */
object Eyedropper {
    private val _isArmed = mutableStateOf(false)
    val isArmed get() = _isArmed.value

    private var pendingCallback: ((String) -> Unit)? = null

    /** Returns true if [Eyedropper] became armed, false if it was already armed. */
    fun arm(onPicked: (String) -> Unit): Boolean {
        if (_isArmed.value) return false
        pendingCallback = onPicked
        _isArmed.value = true
        return true
    }

    fun cancel() {
        pendingCallback = null
        _isArmed.value = false
    }

    /**
     * Called by the canvas when the user clicks while armed. Disarms first so
     * the callback can re-arm if it wants. Hex must be `#RRGGBB` form.
     */
    fun report(hex: String) {
        val cb = pendingCallback
        pendingCallback = null
        _isArmed.value = false
        cb?.invoke(hex)
    }
}
