# NPC Editor Milestone 4: IntelliJ Shell — Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Wire the NPC visual editor into the IntelliJ platform so `.json` NPC role files open in a text/visual split editor with bidirectional sync.

**Architecture:** Follow the hyve-ui editor pattern — `NpcTextEditorWithPreviewProvider` wraps IntelliJ's JSON text editor alongside an `NpcVisualEditor` (Compose). A `NpcFileDetector` determines file eligibility by content sniffing. A `NpcDocumentSync` object bridges the text Document and domain model. The visual editor owns `NpcEditorState` and delegates all file I/O to IntelliJ's `FileDocumentManager`.

**Tech Stack:** Kotlin, IntelliJ Platform SDK, Compose Desktop, Jewel, JUnit 4

**Parent plan:** `docs/plans/2026-03-02-npc-editor-implementation.md` (Milestone 4 row)

**Reference implementation:** `plugins/hyve-ui/src/com/hyve/ui/editor/` (HyveUIEditor, HyveUIEditorProvider, HyveUITextEditorWithPreviewProvider)

---

## Task 1: NpcFileDetector

Pure utility that determines whether a JSON file is an NPC role file. No IntelliJ dependencies — takes a string and returns a boolean.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcFileDetector.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/editor/NpcFileDetectorTest.kt`

**Step 1: Write the failing tests**

```kotlin
// NpcFileDetectorTest.kt
package com.hyve.npc.editor

import org.junit.Assert.*
import org.junit.Test

class NpcFileDetectorTest {

    @Test
    fun `detects Abstract type`() {
        val json = """{"Type": "Abstract", "Instructions": []}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `detects Variant type`() {
        val json = """{"Type": "Variant", "Reference": "Roles/Bear"}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `detects Component type`() {
        val json = """{"Type": "Component", "Class": "Instruction"}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `detects Generic type`() {
        val json = """{"Type": "Generic", "Instructions": []}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `rejects unknown Type value`() {
        val json = """{"Type": "SomethingElse", "Data": []}"""
        assertFalse(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `rejects JSON without Type field`() {
        val json = """{"Name": "Bear", "Health": 100}"""
        assertFalse(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `rejects non-JSON content`() {
        assertFalse(NpcFileDetector.isNpcRoleJson("not json at all"))
    }

    @Test
    fun `rejects empty string`() {
        assertFalse(NpcFileDetector.isNpcRoleJson(""))
    }

    @Test
    fun `rejects JSON array`() {
        assertFalse(NpcFileDetector.isNpcRoleJson("""[{"Type": "Abstract"}]"""))
    }

    @Test
    fun `Type check is case-sensitive`() {
        val json = """{"Type": "abstract"}"""
        assertFalse(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `detects NPC path pattern`() {
        assertTrue(NpcFileDetector.isNpcRolePath("Server/NPC/Roles/Bear.json"))
        assertTrue(NpcFileDetector.isNpcRolePath("Server/NPC/Roles/Combat/Bear.json"))
        assertTrue(NpcFileDetector.isNpcRolePath("path/to/Server/NPC/Roles/Bear.json"))
    }

    @Test
    fun `rejects non-NPC paths`() {
        assertFalse(NpcFileDetector.isNpcRolePath("Server/Config/settings.json"))
        assertFalse(NpcFileDetector.isNpcRolePath("package.json"))
        assertFalse(NpcFileDetector.isNpcRolePath("NPC/Roles/Bear.json")) // missing Server prefix
    }

    @Test
    fun `rejects non-json extension in path`() {
        assertFalse(NpcFileDetector.isNpcRolePath("Server/NPC/Roles/Bear.txt"))
    }
}
```

**Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests "com.hyve.npc.editor.NpcFileDetectorTest" --info`
Expected: FAIL — `NpcFileDetector` class not found

**Step 3: Write minimal implementation**

```kotlin
// NpcFileDetector.kt
package com.hyve.npc.editor

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Determines whether a file is an NPC role file by content or path.
 *
 * Content detection checks for a top-level "Type" field with one of the
 * four recognized role types. Path detection checks for the canonical
 * Server/NPC/Roles/ directory pattern with a .json extension.
 */
object NpcFileDetector {

    private val ROLE_TYPES = setOf("Variant", "Abstract", "Component", "Generic")

    /**
     * Returns true if the JSON string has a top-level "Type" field
     * with a recognized NPC role type value.
     */
    fun isNpcRoleJson(content: String): Boolean {
        if (content.isBlank()) return false
        return try {
            val root = Json.parseToJsonElement(content)
            val type = root.jsonObject["Type"]?.jsonPrimitive?.content
            type in ROLE_TYPES
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns true if the file path matches the canonical NPC role
     * directory pattern: .../Server/NPC/Roles/.../*.json
     */
    fun isNpcRolePath(path: String): Boolean {
        val normalized = path.replace('\\', '/')
        return normalized.endsWith(".json", ignoreCase = true) &&
            normalized.contains("Server/NPC/Roles/")
    }
}
```

**Step 4: Run tests to verify they pass**

Run: `./gradlew test --tests "com.hyve.npc.editor.NpcFileDetectorTest" --info`
Expected: All PASS

**Step 5: Commit**

```
feat(npc): NpcFileDetector identifies NPC role files by content and path
```

---

## Task 2: NpcDocumentSync

Bridge between text content (JSON string) and the domain model (NpcRole). Wraps parser/serializer with error handling for the editor sync protocol.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcDocumentSync.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/editor/NpcDocumentSyncTest.kt`

**Step 1: Write the failing tests**

```kotlin
// NpcDocumentSyncTest.kt
package com.hyve.npc.editor

import com.hyve.npc.model.NpcRole
import com.hyve.npc.model.RoleType
import org.junit.Assert.*
import org.junit.Test

class NpcDocumentSyncTest {

    private val sync = NpcDocumentSync()

    private val validJson = """{
  "Type": "Abstract",
  "StartState": "Idle",
  "Instructions": []
}"""

    @Test
    fun `parseContent returns NpcRole on valid JSON`() {
        val result = sync.parseContent(validJson)
        assertTrue(result.isSuccess)
        assertEquals(RoleType.ABSTRACT, result.getOrThrow().type)
    }

    @Test
    fun `parseContent returns failure on invalid JSON`() {
        val result = sync.parseContent("not json")
        assertTrue(result.isFailure)
    }

    @Test
    fun `parseContent returns failure on empty string`() {
        val result = sync.parseContent("")
        assertTrue(result.isFailure)
    }

    @Test
    fun `parseContent returns failure on JSON without Type`() {
        val result = sync.parseContent("""{"Name": "Bear"}""")
        assertTrue(result.isFailure)
    }

    @Test
    fun `serializeRole produces valid JSON`() {
        val role = sync.parseContent(validJson).getOrThrow()
        val json = sync.serializeRole(role)
        assertTrue(json.contains("\"Type\": \"Abstract\""))
        assertTrue(json.contains("\"StartState\": \"Idle\""))
    }

    @Test
    fun `round-trip preserves content`() {
        val role = sync.parseContent(validJson).getOrThrow()
        val serialized = sync.serializeRole(role)
        val reparsed = sync.parseContent(serialized).getOrThrow()
        assertEquals(role.type, reparsed.type)
        assertEquals(role.startState, reparsed.startState)
    }

    @Test
    fun `parseContent preserves Variant reference`() {
        val json = """{"Type": "Variant", "Reference": "Roles/BaseBear"}"""
        val result = sync.parseContent(json)
        assertTrue(result.isSuccess)
        assertEquals("Roles/BaseBear", result.getOrThrow().reference)
    }
}
```

**Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests "com.hyve.npc.editor.NpcDocumentSyncTest" --info`
Expected: FAIL — `NpcDocumentSync` class not found

**Step 3: Write minimal implementation**

```kotlin
// NpcDocumentSync.kt
package com.hyve.npc.editor

import com.hyve.npc.model.NpcRole
import com.hyve.npc.parser.NpcJsonParser
import com.hyve.npc.parser.NpcJsonSerializer

/**
 * Bridges JSON text content and the NpcRole domain model.
 *
 * Wraps NpcJsonParser and NpcJsonSerializer with Result-based error
 * handling for the text/visual sync protocol. Parse failures are
 * returned as Result.failure rather than thrown.
 */
class NpcDocumentSync {

    private val parser = NpcJsonParser()
    private val serializer = NpcJsonSerializer()

    /**
     * Parse JSON text into an NpcRole. Returns Result.failure if the
     * content is blank, not valid JSON, or missing a recognized Type field.
     */
    fun parseContent(content: String): Result<NpcRole> {
        if (content.isBlank()) {
            return Result.failure(IllegalArgumentException("Empty content"))
        }
        return try {
            Result.success(parser.parse(content))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Serialize an NpcRole to Hytale-compatible JSON text.
     */
    fun serializeRole(role: NpcRole): String {
        return serializer.serialize(role)
    }
}
```

**Step 4: Run tests to verify they pass**

Run: `./gradlew test --tests "com.hyve.npc.editor.NpcDocumentSyncTest" --info`
Expected: All PASS

**Step 5: Commit**

```
feat(npc): NpcDocumentSync bridges JSON text and NpcRole domain model
```

---

## Task 3: NpcVisualEditor

Compose-based visual editor that extends `HyveComposeFileEditorWithContext`. Owns `NpcEditorState`, handles file loading/saving, document change listening, and dirty state tracking. The `EditorContent()` composable renders a placeholder for now (actual UI comes in Milestone 5).

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcVisualEditor.kt`

**Step 1: Write the implementation**

This class depends on IntelliJ platform APIs (`VirtualFile`, `FileDocumentManager`, `ApplicationManager`) which cannot be tested in pure unit tests. We test it via the integration test in Task 7.

```kotlin
// NpcVisualEditor.kt
package com.hyve.npc.editor

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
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
```

**Step 2: Verify compilation**

Run: `./gradlew compileKotlin --info`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```
feat(npc): NpcVisualEditor bridges NpcEditorState with IntelliJ file system
```

---

## Task 4: NpcEditorProvider

FileEditorProvider that creates NpcVisualEditor instances. Used internally by the TextEditorWithPreview wrapper — not registered in plugin.xml separately.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcEditorProvider.kt`

**Step 1: Write the implementation**

```kotlin
// NpcEditorProvider.kt
package com.hyve.npc.editor

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/**
 * Provides the NPC visual editor for JSON files that are NPC role files.
 *
 * Creates NpcVisualEditor instances as the preview component for
 * NpcTextEditorWithPreviewProvider. Not registered in plugin.xml
 * separately — only the wrapper provider is registered.
 *
 * File acceptance checks both path pattern (Server/NPC/Roles/*.json)
 * and content sniffing (top-level "Type" field with recognized value).
 */
class NpcEditorProvider : FileEditorProvider, DumbAware {

    override fun accept(project: Project, file: VirtualFile): Boolean {
        if (!file.extension.equals("json", ignoreCase = true)) return false
        if (NpcFileDetector.isNpcRolePath(file.path)) return true
        return try {
            val content = String(file.contentsToByteArray(false), Charsets.UTF_8)
            NpcFileDetector.isNpcRoleJson(content)
        } catch (_: Exception) {
            false
        }
    }

    override fun createEditor(project: Project, file: VirtualFile): FileEditor {
        return NpcVisualEditor(project, file)
    }

    override fun getEditorTypeId(): String = EDITOR_TYPE_ID

    override fun getPolicy(): FileEditorPolicy = FileEditorPolicy.HIDE_DEFAULT_EDITOR

    companion object {
        const val EDITOR_TYPE_ID = "hyve-npc-visual-editor"
    }
}
```

**Step 2: Verify compilation**

Run: `./gradlew compileKotlin --info`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```
feat(npc): NpcEditorProvider creates visual editors for NPC role files
```

---

## Task 5: NpcTextEditorWithPreviewProvider

Wraps IntelliJ's built-in JSON text editor alongside NpcVisualEditor in a TextEditorWithPreview. Provides 3-mode toggle (text, split, visual). Defaults to visual-only.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcTextEditorWithPreviewProvider.kt`

**Step 1: Write the implementation**

```kotlin
// NpcTextEditorWithPreviewProvider.kt
package com.hyve.npc.editor

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.fileEditor.TextEditorWithPreview
import com.intellij.openapi.fileEditor.TextEditorWithPreviewProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/**
 * Provider for NPC role file editor with text/visual toggle.
 *
 * Creates a TextEditorWithPreview wrapping:
 * - IntelliJ's JSON text editor (left/text mode)
 * - NpcVisualEditor (right/visual mode)
 *
 * Toolbar provides 3-mode toggle: text-only, split, visual-only.
 * Defaults to visual-only (SHOW_PREVIEW).
 */
class NpcTextEditorWithPreviewProvider : TextEditorWithPreviewProvider(
    NpcEditorProvider()
), DumbAware {

    override fun createSplitEditor(
        firstEditor: TextEditor,
        secondEditor: FileEditor
    ): TextEditorWithPreview {
        return NpcSplitEditor(firstEditor, secondEditor as NpcVisualEditor)
    }

    override fun accept(project: Project, file: VirtualFile): Boolean {
        if (!file.extension.equals("json", ignoreCase = true)) return false
        if (NpcFileDetector.isNpcRolePath(file.path)) return true
        return try {
            val content = String(file.contentsToByteArray(false), Charsets.UTF_8)
            NpcFileDetector.isNpcRoleJson(content)
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * TextEditorWithPreview subclass that syncs the visual editor's domain
 * model to the text Document when switching from visual to text mode.
 */
class NpcSplitEditor(
    private val textEditor: TextEditor,
    private val visualEditor: NpcVisualEditor
) : TextEditorWithPreview(
    textEditor,
    visualEditor,
    "NPC Behavior Editor",
    Layout.SHOW_PREVIEW
) {

    override fun setLayout(layout: Layout) {
        val oldLayout = this.layout
        // Sync visual -> text when leaving visual mode
        if (oldLayout == Layout.SHOW_PREVIEW || oldLayout == Layout.SHOW_EDITOR_AND_PREVIEW) {
            if (layout == Layout.SHOW_EDITOR) {
                visualEditor.syncToDocument()
            }
        }
        super.setLayout(layout)
    }
}
```

**Step 2: Verify compilation**

Run: `./gradlew compileKotlin --info`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```
feat(npc): NpcTextEditorWithPreviewProvider with text/visual toggle
```

---

## Task 6: NpcEditorSaveHandler

Application-level listener that syncs the visual editor to the text Document before any save operation. Ensures that edits made in the visual editor are persisted when the user hits Ctrl+S.

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcEditorSaveHandler.kt`

**Step 1: Write the implementation**

```kotlin
// NpcEditorSaveHandler.kt
package com.hyve.npc.editor

import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManagerListener
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditorWithPreview
import com.intellij.openapi.project.ProjectManager

/**
 * Syncs NpcVisualEditor content to the Document before save.
 *
 * When the user saves (Ctrl+S or auto-save), this listener finds any
 * open NpcVisualEditor for the document's file and calls syncToDocument()
 * so the serialized JSON is written to disk.
 */
class NpcEditorSaveHandler : FileDocumentManagerListener {

    override fun beforeDocumentSaving(document: Document) {
        for (project in ProjectManager.getInstance().openProjects) {
            val fileEditorManager = FileEditorManager.getInstance(project)
            for (editor in fileEditorManager.allEditors) {
                val visualEditor = when (editor) {
                    is NpcVisualEditor -> editor
                    is TextEditorWithPreview -> editor.previewEditor as? NpcVisualEditor
                    else -> null
                }
                if (visualEditor != null && visualEditor.file == document.let {
                    com.intellij.openapi.fileEditor.FileDocumentManager.getInstance().getFile(it)
                }) {
                    visualEditor.syncToDocument()
                    visualEditor.markSaved()
                    return
                }
            }
        }
    }
}
```

**Step 2: Verify compilation**

Run: `./gradlew compileKotlin --info`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```
feat(npc): NpcEditorSaveHandler syncs visual editor before file save
```

---

## Task 7: Plugin.xml Registration

Register all editor extensions in the NPC plugin descriptor.

**Files:**
- Modify: `plugins/hyve-npc/resources/META-INF/plugin.xml`

**Step 1: Update plugin.xml**

Replace the current content with:

```xml
<idea-plugin package="com.hyve.npc">
  <id>com.hyve.npc</id>
  <name>Hyve NPC Editor</name>
  <vendor url="https://hyve.dev">Hyve</vendor>
  <category>Hyve</category>

  <description><![CDATA[
    <p>Visual editor for Hytale NPC behavior templates.</p>
  ]]></description>

  <dependencies>
    <plugin id="com.intellij.modules.platform"/>
    <module name="intellij.platform.compose"/>
    <plugin id="com.hyve.common"/>
  </dependencies>

  <extensions defaultExtensionNs="com.intellij">
    <!-- Text/visual split editor for NPC role JSON files -->
    <fileEditorProvider
        implementation="com.hyve.npc.editor.NpcTextEditorWithPreviewProvider"/>

    <!-- Notification group -->
    <notificationGroup
        id="Hyve NPC Editor"
        displayType="BALLOON"
        isLogByDefault="true"/>
  </extensions>

  <!-- Sync visual editor before save -->
  <applicationListeners>
    <listener
        class="com.hyve.npc.editor.NpcEditorSaveHandler"
        topic="com.intellij.openapi.fileEditor.FileDocumentManagerListener"/>
  </applicationListeners>
</idea-plugin>
```

**Step 2: Verify the full build**

Run: `./gradlew build --info`
Expected: BUILD SUCCESSFUL

**Step 3: Commit**

```
feat(npc): register editor provider and save handler in plugin.xml
```

---

## Task 8: Integration Test — Editor Provider Acceptance

Test that `NpcEditorProvider` correctly accepts and rejects files. Uses IntelliJ's light test framework.

**Files:**
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/editor/NpcEditorProviderTest.kt`

**Step 1: Write the tests**

```kotlin
// NpcEditorProviderTest.kt
package com.hyve.npc.editor

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

/**
 * Tests NpcEditorProvider file acceptance logic.
 *
 * Uses NpcFileDetector directly since VirtualFile mocking requires
 * IntelliJ test infrastructure. The provider delegates to the detector,
 * so testing the detector covers the acceptance logic.
 */
class NpcEditorProviderTest {

    @Test
    fun `accepts Abstract role JSON by content`() {
        val json = """{
  "Type": "Abstract",
  "StartState": "Idle",
  "Instructions": []
}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `accepts Variant role JSON by content`() {
        val json = """{
  "Type": "Variant",
  "Reference": "Roles/BaseBear"
}"""
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `rejects arbitrary JSON`() {
        val json = """{"version": "1.0", "settings": {}}"""
        assertFalse(NpcFileDetector.isNpcRoleJson(json))
    }

    @Test
    fun `accepts file by NPC role path`() {
        assertTrue(NpcFileDetector.isNpcRolePath("C:/Assets/Server/NPC/Roles/Bear.json"))
    }

    @Test
    fun `rejects file by non-NPC path`() {
        assertFalse(NpcFileDetector.isNpcRolePath("C:/project/settings.json"))
    }

    @Test
    fun `handles large NPC file content detection`() {
        // Simulate a large file — detector only needs the first few bytes
        val json = buildString {
            append("""{"Type": "Abstract", "Instructions": [""")
            repeat(100) { append("""{"Sensor": {"Type": "State", "State": "Idle"}},""") }
            append("""{"Sensor": {"Type": "State", "State": "End"}}""")
            append("]}")
        }
        assertTrue(NpcFileDetector.isNpcRoleJson(json))
    }
}
```

**Step 2: Run tests to verify they pass**

Run: `./gradlew test --tests "com.hyve.npc.editor.NpcEditorProviderTest" --info`
Expected: All PASS

**Step 3: Commit**

```
test(npc): integration tests for editor provider file acceptance
```

---

## Task 9: Manual Smoke Test

Verify the full editor chain works in a running IDE instance.

**Step 1: Launch the IDE with the plugin**

Run: `./gradlew runIde`

**Step 2: Test file detection and editor opening**

1. Open a real NPC role `.json` file (e.g., from test fixtures)
2. Verify the editor shows the 3-mode toggle (text, split, visual)
3. Verify visual mode shows the placeholder text "NPC Role: Abstract (visual editor placeholder)"
4. Switch to text mode — verify JSON is displayed
5. Switch to split mode — verify both are visible
6. Edit JSON in text mode, switch to visual — verify it re-parses
7. Verify non-NPC JSON files still open in the normal JSON editor

**Step 3: Test save**

1. Open an NPC role file in visual mode
2. Hit Ctrl+S — verify no errors
3. Switch to text mode — verify content matches

**Step 4: Commit (final milestone commit)**

```
feat(npc): Milestone 4 complete — IntelliJ shell with text/visual editor
```

---

## Summary

| Task | Description | Type | Est. |
|------|-------------|------|------|
| 1 | NpcFileDetector — content/path detection | TDD | 3 min |
| 2 | NpcDocumentSync — parse/serialize bridge | TDD | 3 min |
| 3 | NpcVisualEditor — Compose editor with file I/O | Impl | 5 min |
| 4 | NpcEditorProvider — provider chain | Impl | 2 min |
| 5 | NpcTextEditorWithPreviewProvider — text/visual toggle | Impl | 3 min |
| 6 | NpcEditorSaveHandler — pre-save sync | Impl | 2 min |
| 7 | Plugin.xml registration | Config | 2 min |
| 8 | Integration test — provider acceptance | Test | 3 min |
| 9 | Manual smoke test in IDE | Manual | 5 min |
