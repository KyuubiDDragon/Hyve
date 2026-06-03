package com.kyuubisoft.hytale.reload

import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe registry of active HUD instances, tagged by the `.ui` file
 * that drives them and (optionally) the player they belong to.
 *
 * Mods register HUDs at mount time and unregister at unmount. On a `.ui`
 * file change the reload plugin asks the registry which HUDs are driven
 * by *that file* and re-`show()`s only those — rather than the legacy
 * "refresh everything" behaviour that the original `hyve-hotreload`
 * plugin used, which spammed packets and could thrash unrelated HUDs.
 *
 * Per-player tagging makes the IDE-side "Mount Live" workflow possible:
 * push a refresh to one logged-in player while everyone else keeps the
 * version they're rendering.
 */
object HudRegistry {

    /**
     * One row per registered HUD. The same `CustomUIHud` instance can be
     * tracked against multiple `.ui` source paths (a HUD that imports
     * `$Common = "..."` should react to changes in either file).
     */
    private data class Entry(
        val hud: CustomUIHud,
        val sourcePaths: Set<String>,
        val playerId: UUID?
    )

    private val entries: MutableSet<Entry> = ConcurrentHashMap.newKeySet()

    /**
     * Track [hud] as being driven by [primaryUiPath] (and optionally any
     * [importedUiPaths]). [playerId] lets us scope refreshes to a single
     * player; pass `null` to broadcast on file change.
     *
     * Idempotent: re-registering the same HUD replaces its prior entry so
     * mods can call `register` after a re-mount without piling up stale
     * rows.
     */
    fun register(
        hud: CustomUIHud,
        primaryUiPath: String,
        importedUiPaths: Set<String> = emptySet(),
        playerId: UUID? = null
    ) {
        // Remove any pre-existing entry for the same HUD instance, then re-insert.
        entries.removeAll { it.hud === hud }
        entries.add(Entry(
            hud = hud,
            sourcePaths = (importedUiPaths + primaryUiPath).map(::normalize).toSet(),
            playerId = playerId
        ))
    }

    fun unregister(hud: CustomUIHud) {
        entries.removeAll { it.hud === hud }
    }

    /**
     * Snapshot of every registered HUD, regardless of source. Used as a
     * fallback when the asset-monitor event does not give us specific paths.
     */
    fun snapshot(): Set<CustomUIHud> = entries.mapTo(mutableSetOf()) { it.hud }

    /**
     * Subset of registered HUDs whose source-path set contains [uiPath]
     * (compared case-insensitively, with `\` normalized to `/`). Empty
     * when no HUD references that file.
     */
    fun forSource(uiPath: String): Set<CustomUIHud> {
        val n = normalize(uiPath)
        return entries.filter { n in it.sourcePaths }.mapTo(mutableSetOf()) { it.hud }
    }

    /** All HUDs that were registered against [playerId]. */
    fun forPlayer(playerId: UUID): Set<CustomUIHud> =
        entries.filter { it.playerId == playerId }.mapTo(mutableSetOf()) { it.hud }

    /** Combined filter: HUDs driven by [uiPath] AND owned by [playerId]. */
    fun forSourceAndPlayer(uiPath: String, playerId: UUID): Set<CustomUIHud> {
        val n = normalize(uiPath)
        return entries
            .filter { n in it.sourcePaths && it.playerId == playerId }
            .mapTo(mutableSetOf()) { it.hud }
    }

    fun clear() {
        entries.clear()
    }

    /**
     * Normalize a path string so registry comparisons survive cross-platform
     * differences (`C:\mods\X.ui` ↔ `C:/mods/X.ui`) and case-sensitivity
     * (Hytale's asset monitor lower-cases on some filesystems).
     */
    private fun normalize(path: String): String =
        path.trim().replace('\\', '/').lowercase()
}
