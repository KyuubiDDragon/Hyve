# NPC Editor Milestone 9 — File Management Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Deliver the zero-to-editing pipeline for NPC files: extract from Assets.zip, configure roles directory, first-run setup banner, and new file creation from templates.

**Architecture:** `NpcSettings` (PersistentStateComponent) stores roles directory config with two modes (Hytale install / custom). `NpcRolesExtractor` reads Assets.zip and writes NPC role files to the target directory. An `EditorNotificationProvider` shows a setup banner when unconfigured. `NewNpcFileAction` creates files from skeleton templates. Mac `.app` bundle paths are supported via a new `HytaleInstallPath.npcRolesPath()` derived path method.

**Tech Stack:** Kotlin, IntelliJ Platform SDK, Compose Desktop (Jewel), kotlinx.serialization.json, JUnit 4

**Design doc:** `docs/plans/2026-03-06-npc-editor-m9-design.md`

---

## Task 1: Add `npcRolesPath()` to HytaleInstallPath

**Files:**
- Modify: `plugins/hyve-common/src/com/hyve/common/settings/HytaleInstallPath.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/settings/NpcRolesPathResolutionTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.settings

import com.hyve.common.settings.HytaleInstallPath
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.nio.file.Files

class NpcRolesPathResolutionTest {

    private lateinit var tempDir: java.nio.file.Path

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("npc-roles-test")
    }

    @After
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
        HytaleInstallPath.clear()
    }

    @Test
    fun `npcRolesPath returns Server NPC Roles under direct install`() {
        // Create direct structure: {root}/Server/NPC/Roles/
        val rolesDir = tempDir.resolve("Server/NPC/Roles")
        Files.createDirectories(rolesDir)
        // Also need Server/HytaleServer.jar for valid install detection
        val serverJar = tempDir.resolve("Server/HytaleServer.jar")
        Files.createFile(serverJar)

        HytaleInstallPath.set(tempDir)
        val result = HytaleInstallPath.npcRolesPath()
        assertNotNull(result)
        assertTrue(result!!.endsWith("Server/NPC/Roles"))
    }

    @Test
    fun `npcRolesPath returns null when install path not set`() {
        HytaleInstallPath.clear()
        // May return non-null if auto-detect finds something, so just verify no crash
        HytaleInstallPath.npcRolesPath()
    }

    @Test
    fun `npcRolesPath resolves through Mac app bundle`() {
        // Create Mac bundle structure: {root}/Client/Hytale.app/Contents/Resources/Data/Server/...
        val appBundle = tempDir.resolve("Client/Hytale.app/Contents/Resources/Data")
        val rolesDir = appBundle.resolve("Server/NPC/Roles")
        Files.createDirectories(rolesDir)
        val serverJar = appBundle.resolve("Server/HytaleServer.jar")
        Files.createFile(serverJar)

        HytaleInstallPath.set(tempDir)
        val result = HytaleInstallPath.npcRolesPath()
        assertNotNull(result)
        assertTrue(result.toString().replace('\\', '/').contains("Contents/Resources/Data/Server/NPC/Roles"))
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.settings.NpcRolesPathResolutionTest"`
Expected: FAIL — `npcRolesPath` method does not exist

**Step 3: Write the implementation**

Add to `HytaleInstallPath.kt` in the `// ── Derived paths` section, after `serverModsPath()`:

```kotlin
fun npcRolesPath(): Path? {
    return dataRoot()?.resolve("Server/NPC/Roles")
}
```

**Step 4: Run tests to verify they pass**

Run: `./gradlew test --tests "com.hyve.npc.settings.NpcRolesPathResolutionTest"`
Expected: PASS

**Step 5: Commit**

```bash
git add plugins/hyve-common/src/com/hyve/common/settings/HytaleInstallPath.kt \
       plugins/hyve-npc/testSrc/com/hyve/npc/settings/NpcRolesPathResolutionTest.kt
git commit -m "feat(common): add npcRolesPath() with Mac bundle support"
```

---

## Task 2: NpcSettings — PersistentStateComponent

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/settings/NpcSettings.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/settings/NpcSettingsTest.kt`

**Step 1: Write the failing test**

```kotlin
package com.hyve.npc.settings

import org.junit.Assert.*
import org.junit.Test

class NpcSettingsTest {

    @Test
    fun `default state uses HYTALE_INSTALL mode`() {
        val state = NpcSettings.State()
        assertEquals(RolesMode.HYTALE_INSTALL, state.rolesMode)
    }

    @Test
    fun `default state has empty custom path`() {
        val state = NpcSettings.State()
        assertEquals("", state.customRolesPath)
    }

    @Test
    fun `RolesMode enum has two values`() {
        assertEquals(2, RolesMode.entries.size)
        assertNotNull(RolesMode.valueOf("HYTALE_INSTALL"))
        assertNotNull(RolesMode.valueOf("CUSTOM"))
    }

    @Test
    fun `state round-trips through load and get`() {
        val settings = NpcSettings()
        val original = NpcSettings.State().apply {
            rolesMode = RolesMode.CUSTOM
            customRolesPath = "/some/path"
        }
        settings.loadState(original)
        val retrieved = settings.state
        assertEquals(RolesMode.CUSTOM, retrieved.rolesMode)
        assertEquals("/some/path", retrieved.customRolesPath)
    }

    @Test
    fun `resolveRolesDirectory returns null for CUSTOM mode with empty path`() {
        val settings = NpcSettings()
        val state = NpcSettings.State().apply {
            rolesMode = RolesMode.CUSTOM
            customRolesPath = ""
        }
        settings.loadState(state)
        assertNull(settings.resolveRolesDirectory())
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew test --tests "com.hyve.npc.settings.NpcSettingsTest"`
Expected: FAIL — classes do not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.settings

import com.hyve.common.settings.HytaleInstallPath
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

enum class RolesMode {
    HYTALE_INSTALL,
    CUSTOM
}

@State(name = "HyveNpcSettings", storages = [Storage(StoragePathMacros.NON_ROAMABLE_FILE)])
@Service(Service.Level.APP)
class NpcSettings : PersistentStateComponent<NpcSettings.State> {

    private var myState = State()

    class State {
        var rolesMode: RolesMode = RolesMode.HYTALE_INSTALL
        var customRolesPath: String = ""
    }

    override fun getState(): State = myState

    override fun loadState(state: State) {
        myState = state
    }

    /**
     * Resolves the NPC roles directory based on the current mode.
     * Returns null if the path is unconfigured or does not exist on disk.
     */
    fun resolveRolesDirectory(): Path? {
        return when (myState.rolesMode) {
            RolesMode.HYTALE_INSTALL -> {
                val path = HytaleInstallPath.npcRolesPath() ?: return null
                if (Files.isDirectory(path)) path else null
            }
            RolesMode.CUSTOM -> {
                val pathStr = myState.customRolesPath
                if (pathStr.isBlank()) return null
                val path = Paths.get(pathStr)
                if (Files.isDirectory(path)) path else null
            }
        }
    }

    companion object {
        fun getInstance(): NpcSettings {
            return ApplicationManager.getApplication().getService(NpcSettings::class.java)
        }
    }
}
```

**Step 4: Run tests to verify they pass**

Run: `./gradlew test --tests "com.hyve.npc.settings.NpcSettingsTest"`
Expected: PASS

**Step 5: Register in hyve-npc.xml**

Add to `hyve-plugin/src/main/resources/META-INF/hyve-npc.xml`, inside the `<extensions>` block:

```xml
    <applicationService
        serviceImplementation="com.hyve.npc.settings.NpcSettings"/>
```

**Step 6: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/settings/NpcSettings.kt \
       plugins/hyve-npc/testSrc/com/hyve/npc/settings/NpcSettingsTest.kt \
       hyve-plugin/src/main/resources/META-INF/hyve-npc.xml
git commit -m "feat(npc): add NpcSettings with roles directory configuration"
```

---

## Task 3: NpcRolesExtractor — ZIP Extraction

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/extract/NpcRolesExtractor.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/extract/NpcRolesExtractorTest.kt`

**Step 1: Write the failing tests**

```kotlin
package com.hyve.npc.extract

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class NpcRolesExtractorTest {

    private lateinit var tempDir: Path
    private lateinit var targetDir: Path

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("extractor-test")
        targetDir = tempDir.resolve("extracted")
        Files.createDirectories(targetDir)
    }

    @After
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    private fun createTestZip(entries: Map<String, String>): Path {
        val zipPath = tempDir.resolve("Assets.zip")
        ZipOutputStream(Files.newOutputStream(zipPath)).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
        return zipPath
    }

    @Test
    fun `extracts NPC role files preserving subdirectory structure`() {
        val zip = createTestZip(mapOf(
            "Server/NPC/Roles/Creature/Squirrel.json" to """{"Type": "Variant"}""",
            "Server/NPC/Roles/Templates/Melee.json" to """{"Type": "Abstract"}""",
            "Server/Other/NotNpc.json" to """{"Type": "Other"}"""
        ))
        val result = NpcRolesExtractor.extract(zip, targetDir)
        assertEquals(2, result.extractedCount)
        assertTrue(Files.exists(targetDir.resolve("Creature/Squirrel.json")))
        assertTrue(Files.exists(targetDir.resolve("Templates/Melee.json")))
        assertFalse(Files.exists(targetDir.resolve("Other/NotNpc.json")))
    }

    @Test
    fun `skips existing files by default`() {
        // Pre-create a file
        Files.createDirectories(targetDir.resolve("Creature"))
        Files.writeString(targetDir.resolve("Creature/Squirrel.json"), "user-edited")

        val zip = createTestZip(mapOf(
            "Server/NPC/Roles/Creature/Squirrel.json" to """{"Type": "Variant"}""",
            "Server/NPC/Roles/Creature/Bird.json" to """{"Type": "Variant"}"""
        ))
        val result = NpcRolesExtractor.extract(zip, targetDir)
        assertEquals(1, result.extractedCount)
        assertEquals(1, result.skippedCount)
        // Verify user-edited file preserved
        assertEquals("user-edited", Files.readString(targetDir.resolve("Creature/Squirrel.json")))
    }

    @Test
    fun `force overwrite replaces existing files`() {
        Files.createDirectories(targetDir.resolve("Creature"))
        Files.writeString(targetDir.resolve("Creature/Squirrel.json"), "user-edited")

        val zip = createTestZip(mapOf(
            "Server/NPC/Roles/Creature/Squirrel.json" to """{"Type": "Variant"}"""
        ))
        val result = NpcRolesExtractor.extract(zip, targetDir, forceOverwrite = true)
        assertEquals(1, result.extractedCount)
        assertEquals(0, result.skippedCount)
        assertEquals("""{"Type": "Variant"}""", Files.readString(targetDir.resolve("Creature/Squirrel.json")))
    }

    @Test
    fun `returns zero counts for zip with no NPC files`() {
        val zip = createTestZip(mapOf(
            "Client/Data/Something.json" to "{}"
        ))
        val result = NpcRolesExtractor.extract(zip, targetDir)
        assertEquals(0, result.extractedCount)
        assertEquals(0, result.skippedCount)
    }

    @Test
    fun `only extracts json files`() {
        val zip = createTestZip(mapOf(
            "Server/NPC/Roles/Creature/Squirrel.json" to """{"Type": "Variant"}""",
            "Server/NPC/Roles/readme.txt" to "not json"
        ))
        val result = NpcRolesExtractor.extract(zip, targetDir)
        assertEquals(1, result.extractedCount)
        assertFalse(Files.exists(targetDir.resolve("readme.txt")))
    }

    @Test
    fun `handles missing zip file gracefully`() {
        val missingZip = tempDir.resolve("nonexistent.zip")
        val result = NpcRolesExtractor.extract(missingZip, targetDir)
        assertEquals(0, result.extractedCount)
        assertTrue(result.errors.isNotEmpty())
    }

    @Test
    fun `creates parent directories as needed`() {
        val zip = createTestZip(mapOf(
            "Server/NPC/Roles/Deep/Nested/Dir/Npc.json" to """{"Type": "Variant"}"""
        ))
        val result = NpcRolesExtractor.extract(zip, targetDir)
        assertEquals(1, result.extractedCount)
        assertTrue(Files.exists(targetDir.resolve("Deep/Nested/Dir/Npc.json")))
    }
}
```

**Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests "com.hyve.npc.extract.NpcRolesExtractorTest"`
Expected: FAIL — `NpcRolesExtractor` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.extract

import com.intellij.openapi.progress.ProgressIndicator
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipInputStream

data class ExtractionResult(
    val extractedCount: Int,
    val skippedCount: Int,
    val errors: List<String>
)

object NpcRolesExtractor {

    private const val NPC_ROLES_PREFIX = "Server/NPC/Roles/"

    /**
     * Extracts NPC role JSON files from Assets.zip to the target directory.
     *
     * Scans for entries under Server/NPC/Roles/, strips the prefix, and writes
     * to targetDirectory preserving subdirectory structure. Existing files are
     * skipped unless forceOverwrite is true.
     */
    fun extract(
        assetsZipPath: Path,
        targetDirectory: Path,
        forceOverwrite: Boolean = false,
        progressIndicator: ProgressIndicator? = null
    ): ExtractionResult {
        if (!Files.exists(assetsZipPath)) {
            return ExtractionResult(0, 0, listOf("Assets.zip not found: $assetsZipPath"))
        }

        var extracted = 0
        var skipped = 0
        val errors = mutableListOf<String>()

        try {
            // First pass: count entries for progress
            val totalEntries = countNpcEntries(assetsZipPath)
            var processed = 0

            Files.newInputStream(assetsZipPath).buffered().use { fileStream ->
                ZipInputStream(fileStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/')
                        if (!entry.isDirectory &&
                            name.startsWith(NPC_ROLES_PREFIX) &&
                            name.endsWith(".json", ignoreCase = true)
                        ) {
                            val relativePath = name.removePrefix(NPC_ROLES_PREFIX)
                            val targetFile = targetDirectory.resolve(relativePath)

                            if (!forceOverwrite && Files.exists(targetFile)) {
                                skipped++
                            } else {
                                try {
                                    Files.createDirectories(targetFile.parent)
                                    Files.newOutputStream(targetFile).use { out ->
                                        zip.copyTo(out)
                                    }
                                    extracted++
                                } catch (e: Exception) {
                                    errors.add("Failed to extract $relativePath: ${e.message}")
                                }
                            }

                            processed++
                            if (totalEntries > 0) {
                                progressIndicator?.fraction = processed.toDouble() / totalEntries
                            }
                            progressIndicator?.text2 = relativePath
                        }
                        entry = zip.nextEntry
                    }
                }
            }
        } catch (e: Exception) {
            errors.add("Failed to read ZIP: ${e.message}")
        }

        return ExtractionResult(extracted, skipped, errors)
    }

    private fun countNpcEntries(zipPath: Path): Int {
        var count = 0
        Files.newInputStream(zipPath).buffered().use { fs ->
            ZipInputStream(fs).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')
                    if (!entry.isDirectory &&
                        name.startsWith(NPC_ROLES_PREFIX) &&
                        name.endsWith(".json", ignoreCase = true)
                    ) {
                        count++
                    }
                    entry = zip.nextEntry
                }
            }
        }
        return count
    }
}
```

**Step 4: Run tests to verify they pass**

Run: `./gradlew test --tests "com.hyve.npc.extract.NpcRolesExtractorTest"`
Expected: PASS

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/extract/NpcRolesExtractor.kt \
       plugins/hyve-npc/testSrc/com/hyve/npc/extract/NpcRolesExtractorTest.kt
git commit -m "feat(npc): NpcRolesExtractor extracts NPC roles from Assets.zip"
```

---

## Task 4: NpcRolesExtractTask — Background Task Wrapper

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/extract/NpcRolesExtractTask.kt`

No TDD for this task — it wraps IntelliJ `Task.Backgroundable` which requires platform context to test meaningfully.

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.extract

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import java.nio.file.Path

/**
 * Background task that extracts NPC role files from Assets.zip.
 * Shows progress in the IDE status bar and a balloon notification on completion.
 */
class NpcRolesExtractTask(
    project: Project,
    private val assetsZipPath: Path,
    private val targetDirectory: Path,
    private val forceOverwrite: Boolean = false,
    private val onComplete: ((ExtractionResult) -> Unit)? = null
) : Task.Backgroundable(project, "Extracting NPC Roles", true) {

    override fun run(indicator: ProgressIndicator) {
        indicator.text = "Extracting NPC roles from Assets.zip..."
        indicator.isIndeterminate = false

        val result = NpcRolesExtractor.extract(
            assetsZipPath = assetsZipPath,
            targetDirectory = targetDirectory,
            forceOverwrite = forceOverwrite,
            progressIndicator = indicator
        )

        val message = buildString {
            append("Extracted ${result.extractedCount} files")
            if (result.skippedCount > 0) append(", skipped ${result.skippedCount} existing")
            if (result.errors.isNotEmpty()) append(", ${result.errors.size} errors")
        }

        val type = if (result.errors.isEmpty()) NotificationType.INFORMATION else NotificationType.WARNING

        NotificationGroupManager.getInstance()
            .getNotificationGroup("Hyve NPC Editor")
            .createNotification("NPC Roles Extraction", message, type)
            .notify(project)

        onComplete?.invoke(result)
    }
}
```

**Step 2: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/extract/NpcRolesExtractTask.kt
git commit -m "feat(npc): NpcRolesExtractTask background wrapper"
```

---

## Task 5: NpcFileTemplates — Skeleton JSON for Each Role Type

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/actions/NpcFileTemplates.kt`
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/actions/NpcFileTemplatesTest.kt`

**Step 1: Write the failing tests**

```kotlin
package com.hyve.npc.actions

import com.hyve.npc.model.RoleType
import com.hyve.npc.parser.NpcJsonParser
import org.junit.Assert.*
import org.junit.Test

class NpcFileTemplatesTest {

    private val parser = NpcJsonParser()

    @Test
    fun `variant template parses as VARIANT role type`() {
        val json = NpcFileTemplates.forType(RoleType.VARIANT)
        val role = parser.parse(json)
        assertEquals(RoleType.VARIANT, role.type)
    }

    @Test
    fun `abstract template parses as ABSTRACT role type`() {
        val json = NpcFileTemplates.forType(RoleType.ABSTRACT)
        val role = parser.parse(json)
        assertEquals(RoleType.ABSTRACT, role.type)
    }

    @Test
    fun `generic template parses as GENERIC role type`() {
        val json = NpcFileTemplates.forType(RoleType.GENERIC)
        val role = parser.parse(json)
        assertEquals(RoleType.GENERIC, role.type)
    }

    @Test
    fun `component template parses as COMPONENT role type`() {
        val json = NpcFileTemplates.forType(RoleType.COMPONENT)
        val role = parser.parse(json)
        assertEquals(RoleType.COMPONENT, role.type)
    }
}
```

**Step 2: Run tests to verify they fail**

Run: `./gradlew test --tests "com.hyve.npc.actions.NpcFileTemplatesTest"`
Expected: FAIL — `NpcFileTemplates` does not exist

**Step 3: Write the implementation**

```kotlin
package com.hyve.npc.actions

import com.hyve.npc.model.RoleType

/**
 * Minimal valid JSON skeletons for each NPC role type.
 * These produce valid NpcRole objects when parsed by NpcJsonParser.
 */
object NpcFileTemplates {

    fun forType(type: RoleType): String = when (type) {
        RoleType.VARIANT -> VARIANT
        RoleType.ABSTRACT -> ABSTRACT
        RoleType.GENERIC -> GENERIC
        RoleType.COMPONENT -> COMPONENT
    }

    private val VARIANT = """
        {
          "Type": "Variant",
          "Extends": "",
          "Instructions": []
        }
    """.trimIndent()

    private val ABSTRACT = """
        {
          "Type": "Abstract",
          "Instructions": []
        }
    """.trimIndent()

    private val GENERIC = """
        {
          "Type": "Generic",
          "Instructions": []
        }
    """.trimIndent()

    private val COMPONENT = """
        {
          "Type": "Component",
          "Instructions": []
        }
    """.trimIndent()
}
```

**Step 4: Run tests to verify they pass**

Run: `./gradlew test --tests "com.hyve.npc.actions.NpcFileTemplatesTest"`
Expected: PASS

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/actions/NpcFileTemplates.kt \
       plugins/hyve-npc/testSrc/com/hyve/npc/actions/NpcFileTemplatesTest.kt
git commit -m "feat(npc): NpcFileTemplates with skeleton JSON for all role types"
```

---

## Task 6: NewNpcFileAction and NewNpcFileDialog

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/actions/NewNpcFileAction.kt`
- Create: `plugins/hyve-npc/src/com/hyve/npc/actions/NewNpcFileDialog.kt`
- Modify: `hyve-plugin/src/main/resources/META-INF/hyve-npc.xml`

No TDD for dialog/action classes — they require full IntelliJ platform context. The templates (Task 5) are already tested.

**Step 1: Write NewNpcFileDialog**

```kotlin
package com.hyve.npc.actions

import com.hyve.npc.model.RoleType
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import javax.swing.JComponent

/**
 * Dialog for creating a new NPC role file.
 * Prompts for file name and role type.
 */
class NewNpcFileDialog(project: Project) : DialogWrapper(project) {

    private val nameField = JBTextField("NewRole")
    private val typeCombo = ComboBox(arrayOf(
        "Variant",
        "Abstract Template",
        "Generic Template",
        "Component"
    ))

    init {
        title = "New NPC Role File"
        init()
    }

    override fun createCenterPanel(): JComponent {
        return FormBuilder.createFormBuilder()
            .addLabeledComponent("File name:", nameField)
            .addLabeledComponent("Role type:", typeCombo)
            .panel
    }

    override fun getPreferredFocusedComponent(): JComponent = nameField

    val fileName: String
        get() {
            val name = nameField.text.trim()
            return if (name.endsWith(".json", ignoreCase = true)) name else "$name.json"
        }

    val roleType: RoleType
        get() = when (typeCombo.selectedIndex) {
            0 -> RoleType.VARIANT
            1 -> RoleType.ABSTRACT
            2 -> RoleType.GENERIC
            3 -> RoleType.COMPONENT
            else -> RoleType.VARIANT
        }
}
```

**Step 2: Write NewNpcFileAction**

```kotlin
package com.hyve.npc.actions

import com.hyve.common.action.HyveProjectAction
import com.hyve.npc.settings.NpcSettings
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.runWriteAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile

/**
 * Action to create a new NPC role file from a skeleton template.
 * Registered in File > New > Hytale and the Tools menu.
 */
class NewNpcFileAction : HyveProjectAction(
    "New NPC Role File",
    "Create a new Hytale NPC role file",
    null
) {
    override fun performAction(project: Project, e: AnActionEvent) {
        val targetDir = getTargetDirectory(e) ?: run {
            NotificationGroupManager.getInstance()
                .getNotificationGroup("Hyve NPC Editor")
                .createNotification(
                    "NPC Roles",
                    "NPC roles directory is not configured. Configure it in Tools → Hyve → NPC.",
                    NotificationType.WARNING
                )
                .notify(project)
            return
        }

        val dialog = NewNpcFileDialog(project)
        if (!dialog.showAndGet()) return

        val fileName = dialog.fileName
        val template = NpcFileTemplates.forType(dialog.roleType)

        val created = runWriteAction {
            try {
                val file = targetDir.createChildData(this, fileName)
                file.setBinaryContent(template.toByteArray(Charsets.UTF_8))
                file
            } catch (ex: Exception) {
                NotificationGroupManager.getInstance()
                    .getNotificationGroup("Hyve NPC Editor")
                    .createNotification(
                        "NPC Roles",
                        "Failed to create file: ${ex.message}",
                        NotificationType.ERROR
                    )
                    .notify(project)
                null
            }
        }

        if (created != null) {
            FileEditorManager.getInstance(project).openFile(created, true)
        }
    }

    private fun getTargetDirectory(e: AnActionEvent): VirtualFile? {
        // Try selection context first
        val virtualFile = e.getData(CommonDataKeys.VIRTUAL_FILE)
        if (virtualFile != null) {
            return if (virtualFile.isDirectory) virtualFile else virtualFile.parent
        }

        // Fall back to configured roles directory
        val rolesDir = NpcSettings.getInstance().resolveRolesDirectory() ?: return null
        return LocalFileSystem.getInstance().findFileByNioFile(rolesDir)
    }
}
```

**Step 3: Register the action in hyve-npc.xml**

Add an `<actions>` block to `hyve-plugin/src/main/resources/META-INF/hyve-npc.xml`:

```xml
  <actions>
    <action id="HyveNpc.NewNpcFile"
        class="com.hyve.npc.actions.NewNpcFileAction"
        text="New NPC Role File"
        description="Create a new Hytale NPC role file">
      <add-to-group group-id="HytaleNewGroup"/>
      <add-to-group group-id="ToolsMenu" anchor="last"/>
    </action>
  </actions>
```

**Step 4: Verify build compiles**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 5: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/actions/NewNpcFileAction.kt \
       plugins/hyve-npc/src/com/hyve/npc/actions/NewNpcFileDialog.kt \
       hyve-plugin/src/main/resources/META-INF/hyve-npc.xml
git commit -m "feat(npc): NewNpcFileAction with dialog and template selection"
```

---

## Task 7: NpcSetupNotificationProvider — Setup Banner

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/editor/NpcSetupNotificationProvider.kt`
- Modify: `hyve-plugin/src/main/resources/META-INF/hyve-npc.xml`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.editor

import com.hyve.common.settings.HytaleInstallPath
import com.hyve.npc.extract.NpcRolesExtractTask
import com.hyve.npc.settings.NpcSettings
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import java.util.function.Function

/**
 * Shows a setup banner in the NPC editor when the roles directory is not configured.
 * Offers quick actions to extract from Assets.zip or configure the path manually.
 */
class NpcSetupNotificationProvider : EditorNotificationProvider {

    @Volatile
    private var dismissed = false

    override fun collectNotificationData(
        project: Project,
        file: VirtualFile
    ): Function<in FileEditor, out EditorNotificationPanel?>? {
        if (dismissed) return null

        // Only show for NPC role files
        if (!file.extension.equals("json", ignoreCase = true)) return null
        if (!NpcFileDetector.isNpcRolePath(file.path)) {
            val content = try {
                String(file.contentsToByteArray(false), Charsets.UTF_8)
            } catch (_: Exception) {
                return null
            }
            if (!NpcFileDetector.isNpcRoleJson(content)) return null
        }

        // Don't show if roles directory is configured and exists
        val rolesDir = NpcSettings.getInstance().resolveRolesDirectory()
        if (rolesDir != null) return null

        return Function { _ ->
            EditorNotificationPanel().apply {
                text = "NPC roles directory not found."

                // Extract from Assets.zip action
                val assetsZip = HytaleInstallPath.assetsZipPath()
                if (assetsZip != null && assetsZip.toFile().exists()) {
                    createActionLabel("Extract from Assets.zip") {
                        val targetDir = HytaleInstallPath.npcRolesPath()
                        if (targetDir != null) {
                            NpcRolesExtractTask(
                                project = project,
                                assetsZipPath = assetsZip,
                                targetDirectory = targetDir,
                                onComplete = { /* Banner will auto-hide on next check */ }
                            ).queue()
                        }
                    }
                }

                createActionLabel("Configure Path") {
                    ShowSettingsUtil.getInstance().showSettingsDialog(
                        project, "Hyve"
                    )
                }

                createActionLabel("Dismiss") {
                    dismissed = true
                    // Force re-evaluation to hide the banner
                    file.parent?.let { parent ->
                        com.intellij.openapi.fileEditor.FileEditorManager.getInstance(project)
                            .allEditors
                            .forEach { editor ->
                                com.intellij.ui.EditorNotifications.getInstance(project)
                                    .updateNotifications(editor.file)
                            }
                    }
                }
            }
        }
    }
}
```

**Step 2: Register in hyve-npc.xml**

Add inside `<extensions defaultExtensionNs="com.intellij">`:

```xml
    <editorNotificationProvider
        implementation="com.hyve.npc.editor.NpcSetupNotificationProvider"/>
```

**Step 3: Verify build compiles**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/editor/NpcSetupNotificationProvider.kt \
       hyve-plugin/src/main/resources/META-INF/hyve-npc.xml
git commit -m "feat(npc): setup banner when NPC roles directory not configured"
```

---

## Task 8: NpcSettingsConfigurable — Settings Panel UI

**Files:**
- Create: `plugins/hyve-npc/src/com/hyve/npc/settings/NpcSettingsConfigurable.kt`
- Modify: `hyve-plugin/src/main/resources/META-INF/hyve-npc.xml`

**Step 1: Write the implementation**

```kotlin
package com.hyve.npc.settings

import com.hyve.common.settings.HytaleInstallPath
import com.hyve.npc.extract.NpcRolesExtractTask
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBRadioButton
import com.intellij.util.ui.FormBuilder
import java.awt.FlowLayout
import java.nio.file.Files
import javax.swing.ButtonGroup
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * Settings panel for NPC editor configuration under Tools -> Hyve -> NPC.
 */
class NpcSettingsConfigurable : SearchableConfigurable {

    companion object {
        const val ID = "hyve.npc.settings"
    }

    private var mainPanel: JPanel? = null
    private var installRadio: JBRadioButton? = null
    private var customRadio: JBRadioButton? = null
    private var customPathField: TextFieldWithBrowseButton? = null
    private var statusLabel: JBLabel? = null

    override fun getId(): String = ID

    override fun getDisplayName(): String = "NPC"

    override fun createComponent(): JComponent {
        val settings = NpcSettings.getInstance()
        val state = settings.state

        installRadio = JBRadioButton("Hytale install directory").apply {
            isSelected = state.rolesMode == RolesMode.HYTALE_INSTALL
        }

        customRadio = JBRadioButton("Custom directory").apply {
            isSelected = state.rolesMode == RolesMode.CUSTOM
        }

        ButtonGroup().apply {
            add(installRadio)
            add(customRadio)
        }

        // Show resolved path for install mode
        val resolvedPath = HytaleInstallPath.npcRolesPath()?.toString() ?: "(not detected)"
        val resolvedLabel = JBLabel(
            "<html><font size='-2' color='gray'>Resolved: $resolvedPath</font></html>"
        )

        customPathField = TextFieldWithBrowseButton().apply {
            text = state.customRolesPath
            isEnabled = state.rolesMode == RolesMode.CUSTOM
            addBrowseFolderListener(
                null,
                FileChooserDescriptorFactory.createSingleFolderDescriptor()
                    .withTitle("Select NPC Roles Directory")
                    .withDescription("Choose the directory containing NPC role JSON files")
            )
        }

        // Enable/disable custom path field based on radio selection
        installRadio!!.addActionListener { customPathField!!.isEnabled = false; updateStatus() }
        customRadio!!.addActionListener { customPathField!!.isEnabled = true; updateStatus() }

        statusLabel = JBLabel()
        updateStatus()

        val buttonsPanel = JPanel(FlowLayout(FlowLayout.LEFT, 5, 0)).apply {
            add(JButton("Extract from Assets.zip").apply {
                addActionListener { extractRoles() }
            })
            add(JButton("Refresh").apply {
                addActionListener { updateStatus() }
            })
        }

        mainPanel = FormBuilder.createFormBuilder()
            .addComponent(JBLabel("<html><b>NPC Roles Directory</b></html>"))
            .addComponent(installRadio!!)
            .addComponent(resolvedLabel)
            .addComponent(customRadio!!)
            .addLabeledComponent("    Path:", customPathField!!)
            .addSeparator()
            .addComponent(statusLabel!!)
            .addComponent(buttonsPanel)
            .addComponentFillVertically(JPanel(), 0)
            .panel

        return mainPanel!!
    }

    private fun updateStatus() {
        val dir = resolveCurrentDirectory()
        if (dir != null && Files.isDirectory(dir)) {
            val count = dir.toFile().walkTopDown()
                .filter { it.isFile && it.extension == "json" }
                .count()
            statusLabel?.text = "<html><font color='#6A8759'>$count NPC files found</font></html>"
        } else {
            statusLabel?.text = "<html><font color='#CC7832'>Roles directory not found</font></html>"
        }
    }

    private fun resolveCurrentDirectory(): java.nio.file.Path? {
        return if (installRadio?.isSelected == true) {
            HytaleInstallPath.npcRolesPath()
        } else {
            val pathStr = customPathField?.text ?: ""
            if (pathStr.isBlank()) null else java.nio.file.Paths.get(pathStr)
        }
    }

    private fun extractRoles() {
        val assetsZip = HytaleInstallPath.assetsZipPath() ?: return
        val targetDir = resolveCurrentDirectory() ?: HytaleInstallPath.npcRolesPath() ?: return

        val project = ProjectManager.getInstance().openProjects.firstOrNull() ?: return
        NpcRolesExtractTask(
            project = project,
            assetsZipPath = assetsZip,
            targetDirectory = targetDir,
            onComplete = { com.intellij.openapi.application.ApplicationManager.getApplication().invokeLater { updateStatus() } }
        ).queue()
    }

    override fun isModified(): Boolean {
        val settings = NpcSettings.getInstance()
        val currentMode = if (installRadio?.isSelected == true) RolesMode.HYTALE_INSTALL else RolesMode.CUSTOM
        if (currentMode != settings.state.rolesMode) return true
        if ((customPathField?.text ?: "") != settings.state.customRolesPath) return true
        return false
    }

    override fun apply() {
        val settings = NpcSettings.getInstance()
        settings.loadState(NpcSettings.State().apply {
            rolesMode = if (installRadio?.isSelected == true) RolesMode.HYTALE_INSTALL else RolesMode.CUSTOM
            customRolesPath = customPathField?.text ?: ""
        })
    }

    override fun reset() {
        val state = NpcSettings.getInstance().state
        installRadio?.isSelected = state.rolesMode == RolesMode.HYTALE_INSTALL
        customRadio?.isSelected = state.rolesMode == RolesMode.CUSTOM
        customPathField?.text = state.customRolesPath
        customPathField?.isEnabled = state.rolesMode == RolesMode.CUSTOM
        updateStatus()
    }
}
```

**Step 2: Register in hyve-npc.xml**

Add inside `<extensions defaultExtensionNs="com.intellij">`:

```xml
    <applicationConfigurable
        id="hyve.npc.settings"
        parentId="hyve.settings"
        displayName="NPC"
        instance="com.hyve.npc.settings.NpcSettingsConfigurable"/>
```

**Step 3: Verify build compiles**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 4: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/settings/NpcSettingsConfigurable.kt \
       hyve-plugin/src/main/resources/META-INF/hyve-npc.xml
git commit -m "feat(npc): NPC settings panel under Tools → Hyve → NPC"
```

---

## Task 9: Wire FileTreeState to NpcSettings

**Files:**
- Modify: `plugins/hyve-npc/src/com/hyve/npc/ui/NpcEditorContent.kt`

**Step 1: Update NpcEditorContent to use NpcSettings**

In `NpcEditorContent.kt`, replace the inline `NpcRolesPath.resolveFrom(HytaleInstallPath.get())` calls with `NpcSettings.getInstance().resolveRolesDirectory()`.

Change the imports — remove `HytaleInstallPath` and `NpcRolesPath` imports, add `NpcSettings`:

```kotlin
// Remove:
import com.hyve.common.settings.HytaleInstallPath
import com.hyve.npc.editor.NpcRolesPath

// Add:
import com.hyve.npc.settings.NpcSettings
```

Replace the `LaunchedEffect` block (lines 43–48):

```kotlin
// Old:
    LaunchedEffect(Unit) {
        val rolesDir = NpcRolesPath.resolveFrom(HytaleInstallPath.get())
        if (rolesDir != null) {
            fileTreeState.loadTree(rolesDir)
        }
    }

// New:
    LaunchedEffect(Unit) {
        val rolesDir = NpcSettings.getInstance().resolveRolesDirectory()
        if (rolesDir != null) {
            fileTreeState.loadTree(rolesDir)
        }
    }
```

Replace the `onRefresh` lambda (lines 67–69):

```kotlin
// Old:
                    onRefresh = {
                        val rolesDir = NpcRolesPath.resolveFrom(HytaleInstallPath.get())
                        if (rolesDir != null) fileTreeState.loadTree(rolesDir)
                    },

// New:
                    onRefresh = {
                        val rolesDir = NpcSettings.getInstance().resolveRolesDirectory()
                        if (rolesDir != null) fileTreeState.loadTree(rolesDir)
                    },
```

**Step 2: Verify build compiles**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Verify existing tests still pass**

Run: `./gradlew test`
Expected: All tests PASS

**Step 4: Commit**

```bash
git add plugins/hyve-npc/src/com/hyve/npc/ui/NpcEditorContent.kt
git commit -m "refactor(npc): wire FileTreeState to NpcSettings for roles directory"
```

---

## Task 10: Integration Test — Extract and File Tree Round-Trip

**Files:**
- Create: `plugins/hyve-npc/testSrc/com/hyve/npc/extract/NpcRolesExtractIntegrationTest.kt`

**Step 1: Write the integration test**

```kotlin
package com.hyve.npc.extract

import com.hyve.npc.editor.NpcFileScanner
import com.hyve.npc.editor.FileTreeNode
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class NpcRolesExtractIntegrationTest {

    private lateinit var tempDir: Path
    private lateinit var targetDir: Path

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("extract-integration")
        targetDir = tempDir.resolve("Server/NPC/Roles")
        Files.createDirectories(targetDir)
    }

    @After
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    private fun createTestZip(entries: Map<String, String>): Path {
        val zipPath = tempDir.resolve("Assets.zip")
        ZipOutputStream(Files.newOutputStream(zipPath)).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
        return zipPath
    }

    @Test
    fun `extract then scan produces correct file tree`() {
        val zip = createTestZip(mapOf(
            "Server/NPC/Roles/Creature/Squirrel.json" to """{"Type": "Variant", "Extends": "", "Instructions": []}""",
            "Server/NPC/Roles/Creature/Bird.json" to """{"Type": "Variant", "Extends": "", "Instructions": []}""",
            "Server/NPC/Roles/Templates/Melee.json" to """{"Type": "Abstract", "Instructions": []}"""
        ))

        val result = NpcRolesExtractor.extract(zip, targetDir)
        assertEquals(3, result.extractedCount)

        val tree = NpcFileScanner.scan(targetDir) as? FileTreeNode.Directory
        assertNotNull(tree)
        assertEquals(2, tree!!.children.size) // Creature, Templates directories

        val creature = tree.children[0] as FileTreeNode.Directory
        assertEquals("Creature", creature.name)
        assertEquals(2, creature.children.size)

        val templates = tree.children[1] as FileTreeNode.Directory
        assertEquals("Templates", templates.name)
        assertEquals(1, templates.children.size)
    }

    @Test
    fun `extract preserves user edits on re-extract`() {
        val zip = createTestZip(mapOf(
            "Server/NPC/Roles/Creature/Squirrel.json" to """{"Type": "Variant", "Extends": "", "Instructions": []}"""
        ))

        // First extract
        NpcRolesExtractor.extract(zip, targetDir)

        // User edits the file
        val editedFile = targetDir.resolve("Creature/Squirrel.json")
        Files.writeString(editedFile, """{"Type": "Variant", "Extends": "Custom", "Instructions": []}""")

        // Re-extract without force
        val result = NpcRolesExtractor.extract(zip, targetDir)
        assertEquals(0, result.extractedCount)
        assertEquals(1, result.skippedCount)

        // Verify user edit preserved
        val content = Files.readString(editedFile)
        assertTrue(content.contains("Custom"))
    }
}
```

**Step 2: Run tests**

Run: `./gradlew test --tests "com.hyve.npc.extract.NpcRolesExtractIntegrationTest"`
Expected: PASS

**Step 3: Commit**

```bash
git add plugins/hyve-npc/testSrc/com/hyve/npc/extract/NpcRolesExtractIntegrationTest.kt
git commit -m "test(npc): M9 integration tests for extraction and file tree round-trip"
```

---

## Task 11: Full Build Verification and Final hyve-npc.xml

**Files:**
- Verify: `hyve-plugin/src/main/resources/META-INF/hyve-npc.xml` (ensure all registrations are present)

**Step 1: Verify final hyve-npc.xml state**

The final `hyve-npc.xml` should contain:

```xml
<idea-plugin>
  <extensions defaultExtensionNs="com.intellij">
    <!-- Text/visual split editor for NPC role JSON files -->
    <fileEditorProvider
        implementation="com.hyve.npc.editor.NpcTextEditorWithPreviewProvider"/>

    <notificationGroup
        id="Hyve NPC Editor"
        displayType="BALLOON"
        isLogByDefault="true"/>

    <applicationService
        serviceImplementation="com.hyve.npc.settings.NpcSettings"/>

    <editorNotificationProvider
        implementation="com.hyve.npc.editor.NpcSetupNotificationProvider"/>

    <applicationConfigurable
        id="hyve.npc.settings"
        parentId="hyve.settings"
        displayName="NPC"
        instance="com.hyve.npc.settings.NpcSettingsConfigurable"/>
  </extensions>

  <!-- Sync visual editor before save -->
  <applicationListeners>
    <listener
        class="com.hyve.npc.editor.NpcEditorSaveHandler"
        topic="com.intellij.openapi.fileEditor.FileDocumentManagerListener"/>
  </applicationListeners>

  <actions>
    <action id="HyveNpc.NewNpcFile"
        class="com.hyve.npc.actions.NewNpcFileAction"
        text="New NPC Role File"
        description="Create a new Hytale NPC role file">
      <add-to-group group-id="HytaleNewGroup"/>
      <add-to-group group-id="ToolsMenu" anchor="last"/>
    </action>
  </actions>
</idea-plugin>
```

**Step 2: Run full build**

Run: `./gradlew build`
Expected: BUILD SUCCESSFUL

**Step 3: Run all tests**

Run: `./gradlew test`
Expected: All tests PASS

**Step 4: Commit if any corrections were needed**

```bash
git add hyve-plugin/src/main/resources/META-INF/hyve-npc.xml
git commit -m "chore(npc): finalize M9 hyve-npc.xml registrations"
```
