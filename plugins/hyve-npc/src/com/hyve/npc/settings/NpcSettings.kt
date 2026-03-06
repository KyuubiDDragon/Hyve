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
