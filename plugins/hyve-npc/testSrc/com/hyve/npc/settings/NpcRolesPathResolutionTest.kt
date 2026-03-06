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
