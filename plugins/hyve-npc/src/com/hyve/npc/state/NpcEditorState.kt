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

    private fun findStateInInstruction(
        inst: com.hyve.npc.model.Instruction,
        path: InstructionPath,
        stateName: String
    ): InstructionPath? {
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
