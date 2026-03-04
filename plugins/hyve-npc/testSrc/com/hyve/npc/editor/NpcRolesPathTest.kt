package com.hyve.npc.editor

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class NpcRolesPathTest {

    @Test
    fun `resolveFrom returns roles dir when it exists`() {
        val tempDir = Files.createTempDirectory("npc-roles-test")
        try {
            val rolesDir = tempDir.resolve("Server/NPC/Roles")
            Files.createDirectories(rolesDir)
            val result = NpcRolesPath.resolveFrom(tempDir)
            assertEquals(rolesDir, result)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `resolveFrom returns null when roles dir missing`() {
        val tempDir = Files.createTempDirectory("npc-roles-test")
        try {
            val result = NpcRolesPath.resolveFrom(tempDir)
            assertNull(result)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `resolveFrom returns null for null input`() {
        val result = NpcRolesPath.resolveFrom(null)
        assertNull(result)
    }

    @Test
    fun `sniffRoleType reads Type field from simple json`() {
        val tempDir = Files.createTempDirectory("npc-sniff-test")
        try {
            val file = tempDir.resolve("test.json")
            Files.writeString(file, """{"Type": "Variant", "Reference": "Foo"}""")
            val result = NpcRolesPath.sniffRoleType(file)
            assertEquals("Variant", result)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `sniffRoleType returns null for non-json`() {
        val tempDir = Files.createTempDirectory("npc-sniff-test")
        try {
            val file = tempDir.resolve("test.txt")
            Files.writeString(file, "not json")
            val result = NpcRolesPath.sniffRoleType(file)
            assertNull(result)
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }
}
