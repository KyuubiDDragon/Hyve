package com.hyve.npc.editor

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class NpcFileScannerTest {

    @Test
    fun `scan returns directory with npc files`() {
        val tempDir = Files.createTempDirectory("npc-scan-test")
        try {
            val creature = Files.createDirectories(tempDir.resolve("Creature"))
            Files.writeString(creature.resolve("Bear.json"), """{"Type": "Variant"}""")
            Files.writeString(creature.resolve("Sheep.json"), """{"Type": "Variant"}""")
            Files.writeString(creature.resolve("readme.txt"), "not an npc file")

            val result = NpcFileScanner.scan(tempDir)
            assertNotNull(result)
            assertTrue(result is FileTreeNode.Directory)
            val dir = result as FileTreeNode.Directory
            assertEquals(1, dir.children.size) // Creature/

            val creatureDir = dir.children[0] as FileTreeNode.Directory
            assertEquals("Creature", creatureDir.name)
            assertEquals(2, creatureDir.children.size) // Bear.json, Sheep.json (no readme.txt)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `scan sniffs role types from json files`() {
        val tempDir = Files.createTempDirectory("npc-scan-type-test")
        try {
            Files.writeString(tempDir.resolve("Variant.json"), """{"Type": "Variant", "Reference": "X"}""")
            Files.writeString(tempDir.resolve("Abstract.json"), """{"Type": "Abstract", "StartState": "Idle"}""")

            val result = NpcFileScanner.scan(tempDir) as FileTreeNode.Directory
            val files = result.children.filterIsInstance<FileTreeNode.NpcFile>()
            assertEquals(2, files.size)

            val variant = files.find { it.name == "Variant.json" }!!
            assertEquals("Variant", variant.roleType)

            val abstract = files.find { it.name == "Abstract.json" }!!
            assertEquals("Abstract", abstract.roleType)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `scan prunes empty directories`() {
        val tempDir = Files.createTempDirectory("npc-scan-empty-test")
        try {
            Files.createDirectories(tempDir.resolve("Empty"))
            Files.createDirectories(tempDir.resolve("HasFile"))
            Files.writeString(tempDir.resolve("HasFile/test.json"), """{"Type": "Component"}""")

            val result = NpcFileScanner.scan(tempDir) as FileTreeNode.Directory
            assertEquals(1, result.children.size) // Only HasFile/
            assertEquals("HasFile", (result.children[0] as FileTreeNode.Directory).name)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `filter matches by filename substring`() {
        val dir = FileTreeNode.Directory(
            name = "Root",
            path = java.nio.file.Path.of("/root"),
            children = listOf(
                FileTreeNode.NpcFile("Bear.json", java.nio.file.Path.of("/root/Bear.json"), "Variant"),
                FileTreeNode.NpcFile("Sheep.json", java.nio.file.Path.of("/root/Sheep.json"), "Variant"),
                FileTreeNode.Directory(
                    name = "Templates",
                    path = java.nio.file.Path.of("/root/Templates"),
                    children = listOf(
                        FileTreeNode.NpcFile("Template_Bear.json", java.nio.file.Path.of("/root/Templates/Template_Bear.json"), "Abstract")
                    )
                )
            )
        )

        val filtered = NpcFileScanner.filter(dir, "bear")
        assertNotNull(filtered)
        val root = filtered as FileTreeNode.Directory
        assertEquals(2, root.children.size)
    }
}
