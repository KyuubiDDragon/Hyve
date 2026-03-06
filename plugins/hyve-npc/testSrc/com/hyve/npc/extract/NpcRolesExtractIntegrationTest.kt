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
