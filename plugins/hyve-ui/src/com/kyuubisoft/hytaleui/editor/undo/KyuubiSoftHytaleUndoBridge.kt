// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.editor.undo

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.undo.DocumentReference
import com.intellij.openapi.command.undo.DocumentReferenceManager
import com.intellij.openapi.command.undo.UndoableAction
import com.intellij.openapi.command.undo.UndoManager as PlatformUndoManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/**
 * Bridges the canvas's custom undo stack into IntelliJ's platform undo system.
 *
 * The editor keeps its source-of-truth undo stack inside `CanvasState.undoManager`
 * because that is the stack that knows how to roll structural element edits
 * (drag, resize, reparent, BSON delta tracking) back. The platform stack only
 * holds opaque [UndoableAction]s that delegate back into the canvas.
 *
 * Wiring: after every successful `CanvasState.executeCommand(...)` the editor
 * calls [notifyCommandExecuted], which registers a fresh [UndoableAction] with
 * the platform. When the user picks `Edit › Undo` from the IDE menu (or hits
 * Ctrl+Z while the IDE's focused component routes through the platform undo
 * dispatcher) the platform invokes our action, which then calls back into
 * [onUndo] — typically `canvasState.undo()`.
 *
 * Known limitation: the canvas Hotkey Ctrl+Z bypasses the platform stack and
 * pops `CanvasState.undoManager` directly. The platform stack therefore retains
 * a now-stale action; invoking it later is a no-op because the canvas stack
 * has nothing left to undo. No data is lost — the worst case is that
 * `Edit › Undo` appears clickable but does nothing for one extra click.
 */
class KyuubiSoftHytaleUndoBridge(
    private val project: Project,
    private val file: VirtualFile,
    private val onUndo: () -> Unit,
    private val onRedo: () -> Unit
) {
    /**
     * Register a no-op-but-routable [UndoableAction] with the platform so that
     * the IDE's Edit menu sees an undoable change. Call this after each
     * successful `CanvasState.executeCommand`.
     */
    fun notifyCommandExecuted() {
        val action = HyveUndoableAction(file = file, onUndo = onUndo, onRedo = onRedo)
        PlatformUndoManager.getInstance(project).undoableActionPerformed(action)
    }
}

/**
 * UndoableAction that delegates undo/redo back into the canvas state on the EDT.
 * The action carries no payload of its own — the canvas's UndoManager owns the
 * inverse operation. We just need the platform to know that *an* undoable thing
 * happened against this file.
 */
private class HyveUndoableAction(
    private val file: VirtualFile,
    private val onUndo: () -> Unit,
    private val onRedo: () -> Unit
) : UndoableAction {

    override fun undo() {
        runOnEdt(onUndo)
    }

    override fun redo() {
        runOnEdt(onRedo)
    }

    override fun getAffectedDocuments(): Array<DocumentReference> =
        arrayOf(DocumentReferenceManager.getInstance().create(file))

    override fun isGlobal(): Boolean = false

    private fun runOnEdt(block: () -> Unit) {
        val app = ApplicationManager.getApplication()
        if (app.isDispatchThread) block() else app.invokeAndWait(block)
    }
}
