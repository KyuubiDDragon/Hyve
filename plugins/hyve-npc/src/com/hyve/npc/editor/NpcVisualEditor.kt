package com.hyve.npc.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hyve.common.compose.HyveComposeFileEditorWithContext
import com.hyve.npc.state.NpcEditorState
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import org.jetbrains.jewel.ui.component.Text
import java.beans.PropertyChangeListener
import java.beans.PropertyChangeSupport

/**
 * Compose-based visual editor for NPC role files.
 *
 * Bridges IntelliJ's file system with NpcEditorState:
 * - Loads JSON from VirtualFile on open
 * - Listens for external Document changes
 * - Serializes NpcRole back to JSON on save
 * - Tracks dirty state via UndoManager
 */
class NpcVisualEditor(
    project: Project,
    file: VirtualFile
) : HyveComposeFileEditorWithContext(project, file) {

    val editorState = NpcEditorState()
    private val documentSync = NpcDocumentSync()
    private val propertyChangeSupport = PropertyChangeSupport(this)
    private var suppressDocumentSync = false

    init {
        loadDocument()
        listenForDocumentChanges()
    }

    override fun getName(): String = "NPC Visual Editor"

    @Composable
    override fun EditorContent() {
        val isLoading by editorState.isLoading
        val error by editorState.error
        val role by editorState.role

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoading -> Text("Loading NPC role...")
                error != null -> Text("Error: $error")
                role != null -> Text("NPC Role: ${role!!.type.jsonName} (visual editor placeholder)")
            }
        }
    }

    /**
     * Load file content from the VirtualFile and parse into domain model.
     */
    private fun loadDocument() {
        ApplicationManager.getApplication().executeOnPooledThread {
            try {
                val content = String(virtualFile.contentsToByteArray(), Charsets.UTF_8)
                val result = documentSync.parseContent(content)
                ApplicationManager.getApplication().invokeLater {
                    result.fold(
                        onSuccess = { role -> editorState.setRole(role) },
                        onFailure = { e -> editorState.setError(e.message ?: "Failed to parse NPC file") }
                    )
                }
            } catch (e: Exception) {
                ApplicationManager.getApplication().invokeLater {
                    editorState.setError(e.message ?: "Failed to read file")
                }
            }
        }
    }

    /**
     * Listen for Document changes from the text editor or external sources.
     * Re-parses the content when the Document changes.
     */
    private fun listenForDocumentChanges() {
        ApplicationManager.getApplication().invokeLater {
            val document = FileDocumentManager.getInstance().getDocument(virtualFile) ?: return@invokeLater
            document.addDocumentListener(object : DocumentListener {
                override fun documentChanged(event: DocumentEvent) {
                    if (suppressDocumentSync) return
                    val newContent = event.document.text
                    val result = documentSync.parseContent(newContent)
                    result.fold(
                        onSuccess = { role -> editorState.setRole(role) },
                        onFailure = { e -> editorState.setError(e.message ?: "Parse error") }
                    )
                }
            }, this@NpcVisualEditor)
        }
    }

    /**
     * Sync the visual editor's domain model to the text Document.
     * Called before save and when switching from visual to text mode.
     */
    fun syncToDocument() {
        val role = editorState.role.value ?: return
        val json = documentSync.serializeRole(role)

        ApplicationManager.getApplication().invokeLater {
            val document = FileDocumentManager.getInstance().getDocument(virtualFile) ?: return@invokeLater
            if (document.text == json) return@invokeLater

            suppressDocumentSync = true
            try {
                ApplicationManager.getApplication().runWriteAction {
                    document.setText(json)
                }
            } finally {
                suppressDocumentSync = false
            }
        }
    }

    /**
     * Mark the current state as saved (clears dirty flag).
     */
    fun markSaved() {
        val wasDirty = editorState.isDirty.value
        editorState.markSaved()
        if (wasDirty) {
            propertyChangeSupport.firePropertyChange(PROP_MODIFIED, true, false)
        }
    }

    override fun isModified(): Boolean = editorState.isDirty.value

    override fun isValid(): Boolean = virtualFile.isValid

    override fun addPropertyChangeListener(listener: PropertyChangeListener) {
        propertyChangeSupport.addPropertyChangeListener(listener)
    }

    override fun removePropertyChangeListener(listener: PropertyChangeListener) {
        propertyChangeSupport.removePropertyChangeListener(listener)
    }

    companion object {
        private const val PROP_MODIFIED = "modified"
        private val LOG = Logger.getInstance(NpcVisualEditor::class.java)
    }
}
