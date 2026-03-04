package com.hyve.npc.editor

import java.nio.file.Files
import java.nio.file.Path

/**
 * Resolves the NPC roles directory and provides type sniffing for NPC JSON files.
 */
object NpcRolesPath {

    private const val ROLES_SUBPATH = "Server/NPC/Roles"
    private val TYPE_PATTERN = Regex(""""Type"\s*:\s*"(\w+)"""")

    /** Resolve the NPC roles directory from a given data root. Returns null if missing. */
    fun resolveFrom(dataRoot: Path?): Path? {
        if (dataRoot == null) return null
        val rolesDir = dataRoot.resolve(ROLES_SUBPATH)
        return if (Files.isDirectory(rolesDir)) rolesDir else null
    }

    /** Quick-sniff the "Type" field from a JSON file without full parsing. */
    fun sniffRoleType(file: Path): String? {
        return try {
            val head = Files.newInputStream(file).bufferedReader().use { reader ->
                val buf = CharArray(512)
                val read = reader.read(buf)
                if (read > 0) String(buf, 0, read) else ""
            }
            TYPE_PATTERN.find(head)?.groupValues?.get(1)
        } catch (_: Exception) {
            null
        }
    }
}
