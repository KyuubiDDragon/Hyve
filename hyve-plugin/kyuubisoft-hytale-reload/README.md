# KyuubiSoft Hytale Reload

Server-side companion mod for the **KyuubiSoftHytaleUI** IntelliJ plugin.
Watches for `.ui` file changes on disk and re-renders affected client
HUDs so authors get a faster edit/test loop.

Drop-in replacement for the original `hyve-hotreload`, with three concrete
upgrades:

1. **Per-file targeting.** The original refreshed every registered HUD on
   every change, spamming packets and risking visual glitches in HUDs
   unrelated to the edit. We tag registrations with their source `.ui`
   path(s) and refresh only what's actually affected.
2. **Per-player API.** `KsReloadPlugin.pushFor(uiPath, playerId)` lets
   the IDE's "Mount Live" button push a refresh to one logged-in player
   without disturbing anyone else.
3. **Best-effort fallback.** When the asset monitor delivers a change
   without usable path data — or when a HUD is registered without a path
   tag (legacy mods that haven't migrated yet) — we still broadcast a
   refresh so nothing falls through the cracks.

## Building

```bash
./gradlew shadowJar
```

The output JAR will be in `build/libs/kyuubisoft-hytale-reload.jar`.

## Deploying

```bash
./gradlew deployMod
```

Builds the fat JAR and copies it to the Hytale server `mods/` folder
configured via the `hytaleInstallPath` Gradle property (same convention
as `hyve-hotreload`).

## Mod integration

When you mount a HUD, register it against the `.ui` file(s) that drive
it:

```kotlin
import com.kyuubisoft.hytale.reload.HudRegistry

val hud = playerRef.hudManager.setCustomHud("QuestTracker", "QuestTrackerHud.ui")
HudRegistry.register(
    hud,
    primaryUiPath = "QuestTrackerHud.ui",
    importedUiPaths = setOf("Common.ui", "QuestStyles.ui"),
    playerId = playerRef.uuid
)
```

And unregister at teardown:

```kotlin
HudRegistry.unregister(hud)
```

If you skip the registration, the plugin's broadcast fallback still
catches your HUD — but you'll repaint every HUD on every change instead
of only the affected ones.

## Differences vs. `hyve-hotreload`

| | `hyve-hotreload` 1.0 | `kyuubisoft-hytale-reload` 1.0 |
|---|---|---|
| Per-file targeting | No | Yes |
| Per-player API | No | Yes (`pushFor`) |
| IDE push API | No | Yes (`pushFor`, `pushAll`) |
| Refresh fallback | Broadcast everything | Broadcast everything (same) |
| Mod-side API | `HudRegistry.register(hud)` | `HudRegistry.register(hud, path, ...)` |

The mod-side API is source-compatible: the legacy single-arg registration
form is preserved as the broadcast-only fallback path.
