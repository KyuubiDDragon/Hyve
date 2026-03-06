package com.hyve.npc.extract

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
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
        Files.createDirectories(targetDir.resolve("Creature"))
        Files.writeString(targetDir.resolve("Creature/Squirrel.json"), "user-edited")

        val zip = createTestZip(mapOf(
            "Server/NPC/Roles/Creature/Squirrel.json" to """{"Type": "Variant"}""",
            "Server/NPC/Roles/Creature/Bird.json" to """{"Type": "Variant"}"""
        ))
        val result = NpcRolesExtractor.extract(zip, targetDir)
        assertEquals(1, result.extractedCount)
        assertEquals(1, result.skippedCount)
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
