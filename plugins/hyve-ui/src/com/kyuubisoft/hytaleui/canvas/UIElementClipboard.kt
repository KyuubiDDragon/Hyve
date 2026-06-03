// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import com.kyuubisoft.hytaleui.core.domain.elements.UIElement

/**
 * In-process editor clipboard for `Ctrl+C` / `Ctrl+X` / `Ctrl+V`.
 *
 * Holds copies of selected [UIElement] subtrees so they can be re-inserted
 * elsewhere — typically into the root of the same `.ui` file. Not an OS-level
 * clipboard: this is read and written only by Hyve, so paste into other apps
 * is intentionally not supported (.ui markup would need an exporter pass
 * around it anyway). Lives as a process-global singleton because copy in one
 * editor tab + paste in another is a common workflow.
 */
object UIElementClipboard {

    @Volatile
    private var items: List<UIElement> = emptyList()

    /** Replace clipboard contents. Elements are stored as-is (immutable). */
    fun replace(elements: List<UIElement>) {
        items = elements.toList()
    }

    /** Returns a snapshot of the current clipboard, never null. */
    fun peek(): List<UIElement> = items

    /** Whether anything is currently on the clipboard. Useful for menu enablement. */
    fun isEmpty(): Boolean = items.isEmpty()

    fun clear() {
        items = emptyList()
    }
}
