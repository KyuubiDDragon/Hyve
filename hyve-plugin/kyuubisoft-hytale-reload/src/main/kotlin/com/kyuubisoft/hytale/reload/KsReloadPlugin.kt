package com.kyuubisoft.hytale.reload

import com.hypixel.hytale.server.core.asset.common.events.CommonAssetMonitorEvent
import com.hypixel.hytale.server.core.entity.entities.player.hud.CustomUIHud
import com.hypixel.hytale.server.core.plugin.JavaPlugin
import com.hypixel.hytale.server.core.plugin.JavaPluginInit
import com.hypixel.hytale.server.core.universe.Universe
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.logging.Level

/**
 * Replacement for the original `hyve-hotreload`. Same goal — re-render
 * client HUDs after a `.ui` change — but with three concrete improvements:
 *
 *  1. **Per-file targeting.** The original refreshed every HUD on every
 *     change. We look up which HUDs are driven by the changed source via
 *     [HudRegistry.forSource] and refresh only those, so an edit to one
 *     mod's HUD doesn't repaint another mod's UI.
 *  2. **Per-player API.** [pushFor] lets editor tooling (the IDE-side
 *     "Mount Live" button) push to a single player without disturbing
 *     anyone else.
 *  3. **Best-effort fallback.** If the asset monitor delivers a change
 *     event with no usable path data, we still re-show every registered
 *     HUD instead of dropping the event on the floor.
 *
 * Mod authors integrate by calling [HudRegistry.register] when they
 * mount a HUD and [HudRegistry.unregister] when they tear it down,
 * tagging the source `.ui` paths so we know what to refresh.
 */
class KsReloadPlugin(init: JavaPluginInit) : JavaPlugin(init) {

    override fun setup() {
        eventRegistry.registerGlobal(
            CommonAssetMonitorEvent::class.java,
            ::onAssetChanged,
        )
    }

    override fun start() {
        logger.at(Level.INFO).log("KyuubiSoftHytaleReload enabled — watching for .ui changes")
    }

    override fun shutdown() {
        HudRegistry.clear()
        logger.at(Level.INFO).log("KyuubiSoftHytaleReload disabled")
    }

    /**
     * IDE-driven push: refresh every HUD tagged with [uiPath] that belongs
     * to [playerId]. Returns the number of HUDs that were re-shown.
     *
     * Wired up by the IDE-side "Mount Live" button: the IDE saves the
     * file, the asset monitor picks up the change, *and* the IDE pings
     * this method via a thin IPC bridge so the refresh fires immediately
     * (without waiting for the 500 ms asset-pipeline settling delay used
     * for ambient changes).
     */
    fun pushFor(uiPath: String, playerId: UUID): Int {
        val targets = HudRegistry.forSourceAndPlayer(uiPath, playerId)
        return showAll(targets, why = "IDE push for ${shortenPath(uiPath)} → ${playerId.shortName()}")
    }

    /**
     * IDE-driven push: refresh every HUD tagged with [uiPath], regardless
     * of player. Used by the "Mount Live (all players)" variant.
     */
    fun pushAll(uiPath: String): Int {
        val targets = HudRegistry.forSource(uiPath)
        return showAll(targets, why = "IDE push for ${shortenPath(uiPath)}")
    }

    // ----- internals -----

    private fun onAssetChanged(event: CommonAssetMonitorEvent) {
        val changedUiFiles = event.createdOrModifiedFilesToLoad
            .filter { it.toString().endsWith(".ui") }
        if (changedUiFiles.isEmpty()) return
        if (Universe.get().playerCount == 0) return

        for (path in changedUiFiles) {
            logger.at(Level.INFO).log("UI file changed: %s", path)
        }

        // The engine needs a beat to finish processing the asset reload
        // before the new content is available to packets we send. The
        // original plugin's 500 ms wait has held up in production.
        CompletableFuture.delayedExecutor(RELOAD_DELAY_MS, TimeUnit.MILLISECONDS).execute {
            refreshChanged(changedUiFiles)
        }
    }

    /**
     * Refresh the HUDs whose source `.ui` matches any [changedFiles].
     * Falls back to "refresh everything" when no HUD is registered against
     * any of the changed paths — preserves the legacy behaviour for mods
     * that haven't migrated to the path-tagged `register` overload yet.
     */
    private fun refreshChanged(changedFiles: List<Path>) {
        val targeted = changedFiles
            .flatMap { HudRegistry.forSource(it.toString()) }
            .toSet()

        if (targeted.isNotEmpty()) {
            showAll(targeted, why = "asset change (${changedFiles.size} file(s), ${targeted.size} matched HUD(s))")
            return
        }

        // No tagged HUDs match — broadcast as a safety net. Mods that
        // register with `register(hud, primaryUiPath)` will be filtered;
        // legacy mods that registered without a path bag fall through here.
        val all = HudRegistry.snapshot()
        if (all.isEmpty()) {
            logger.at(Level.INFO).log("No HUDs registered for changed files — skipping refresh")
            return
        }
        showAll(all, why = "asset change (no path-tagged matches, broadcasting to ${all.size} HUD(s))")
    }

    private fun showAll(huds: Collection<CustomUIHud>, why: String): Int {
        if (huds.isEmpty()) return 0
        var ok = 0
        for (hud in huds) {
            try {
                hud.show()
                ok++
            } catch (e: Exception) {
                logger.at(Level.WARNING).log("Failed to refresh HUD: %s", e.message)
            }
        }
        logger.at(Level.INFO).log("Refreshed %d/%d HUD(s) — %s", ok, huds.size, why)
        return ok
    }

    private fun UUID.shortName(): String =
        toString().takeLast(8)

    private fun shortenPath(p: String): String {
        val parts = p.replace('\\', '/').split('/')
        return parts.takeLast(2).joinToString("/")
    }

    companion object {
        private const val RELOAD_DELAY_MS = 500L
    }
}
