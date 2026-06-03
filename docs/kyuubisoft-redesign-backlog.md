# KyuubiSoftHytaleUI Redesign — Backlog

Living checklist of everything the multi-agent audit + planning rounds
produced for the Hyve → KyuubiSoftHytaleUI rewrite. The intent is that
any follow-up session can start from this file alone — without having to
re-run the 6 analyst agents or scroll back through previous threads.

Branch: `feature/kyuubisoft-redesign` (uncommitted, ~240 files changed
since `main`).
Build status at the last checkpoint: `./gradlew :build` ✅,
`./gradlew :test` ✅ (1695+ tests, 0 fails),
`./gradlew :kyuubisoft-hytale-reload:shadowJar` ✅.

---

## ✅ Done so far (for context)

### Bug fixes
- [x] Color export emits `#RRGGBBAA` instead of crash-form `#RRGGBB(alpha-float)` (UIExporter, ColorConversions, `PropertyValue.Color.toString`). Round-half-up so picker/exporter agree (`0.5 → 0x80`).
- [x] `curated-schema.json` no longer lists `Left/Right`/`Top/Bottom` as
  `observedValues` for `HorizontalAlignment` / `VerticalAlignment`.
- [x] `CanvasState.setZoomAt(zoom, pivotX, pivotY)` — zoom-to-cursor with
  proper pivot math.
- [x] Mouse-wheel handler: plain wheel = pan (X+Y), Shift+wheel =
  horizontal pan, Ctrl/Meta+wheel = zoom-to-cursor.
- [x] `CanvasState.setViewportSize` via `onSizeChanged`; `pan()` defaults
  to the real editor-pane size instead of the legacy 1920×1080 fallback.
- [x] `HyveUndoBridge` rewritten to share `CanvasState.undoManager` —
  IDE `Edit › Undo` now actually rolls back visual edits.

### Tool system + shortcuts
- [x] `CanvasState.Tool` enum (SELECT / HAND / ZOOM) +
  `shouldPanForLeftDrag()`. Hand tool drags the viewport with no modifier.
- [x] Hotkeys: V (Select), H (Hand), Z (Zoom), F (Fit Selection),
  Shift+1 (Fit Document), Ctrl+1 (Reset View 100% + center).
- [x] DE-keyboard aliases: `Ctrl+=` for Zoom-In, `Ctrl+PgUp/PgDn` for
  Z-order (because `Ctrl+[/]` is AltGr-hostile on non-US layouts).
- [x] Standard edit shortcuts: Ctrl+A (Select All), Ctrl+D (Duplicate),
  Ctrl+C/X/V (Copy/Cut/Paste via `UIElementClipboard`), Ctrl+G (Group),
  Ctrl+L (Toggle Lock), Ctrl+; (Toggle Visibility).

### Linting / safety
- [x] `HytalePitfallChecker` (pure Kotlin) catches 6 pattern classes:
  alignment-value crashes, LayoutMode whitelist violations, blacklisted
  widgets (`AssetImage`/`TextInput`/`FileBrowserPage`/…), bogus
  `@PrimaryButtonStyle`/`@TextInputStyle` macros, unknown Anchor keys,
  legacy `#RRGGBB(alpha-float)` color form. With auto-fix replacements
  where deterministic.
- [x] `KyuubiSoftHytaleUIPitfallAnnotator` (`ExternalAnnotator`)
  registered in plugin.xml — surfaces issues as editor squigglies +
  Problems-panel entries.

### Hot-reload sub-project
- [x] `kyuubisoft-hytale-reload` plugin (replacement for
  `hyve-hotreload`): per-file targeting via `HudRegistry.forSource`,
  per-player API (`pushFor`), broadcast-fallback for legacy mods, IDE
  push API (`pushAll`, `pushFor`). Built JAR bundled in
  `bundled-mods/`.

### Mount-Live (minimal version)
- [x] `MountLiveAction` (Ctrl+Shift+M): force-saves the current .ui →
  asset monitor → reload plugin refreshes clients within ~600 ms.
  Per-player IPC push not wired yet (see "Open" section).

### Rebrand
- [x] Package namespace `com.hyve.ui.*` → `com.kyuubisoft.hytaleui.*`
  across 224 .kt files + 3 XML/properties.
- [x] 22 class renames `HyveUI*` → `KyuubiSoftHytaleUI*` + file moves.
- [x] `HyveUndoBridge` → `KyuubiSoftHytaleUndoBridge`.
- [x] Bundle file `HyveUIBundle.properties` →
  `KyuubiSoftHytaleUIBundle.properties` + plugin.xml refs.
- [x] Display strings (plugin name, editor name, notification group ID).
- [x] Editor type ID `hyve-ui-visual-editor` →
  `kyuubisoft-hytale-ui-visual-editor`.
- [x] `since-build="253"`, `untilBuild="253.*"`.

### Composer polish (small wins)
- [x] `RecentColors` strip in the ColorPicker.
- [x] Hierarchy: Shift+Click adds/removes from selection instead of replacing.
- [x] Marquee (rubber-band) selection on empty canvas drag, shift-additive.
- [x] Resize modifiers: Shift = proportional (corner handles), Alt =
  resize-from-center.
- [x] Tuple-editor enum dropdowns for `HorizontalAlignment`,
  `VerticalAlignment`, `LayoutMode` — physically prevents crash values.

### Quick wins from Phase A
- [x] Snap threshold zoom-aware (was sticky-at-5× / unreachable-at-0.3×).
- [x] Resize uses the same snap engine as move (per-handle axis projection).
- [x] Drop-position fix (Bug 17): cursor lands at element centre, not
  -80/-25 off.
- [x] Drop-zone validation (Bug 18): drop outside canvas bounds is
  cancelled with a status message instead of spawning at an absurd
  coordinate.
- [x] `KyuubiSoftHytaleUIFileType.getIcon()` cached at class-load.

### Phase B4 — ColorPicker
- [x] Eyedropper bridge + canvas pixel-sample hook (Crosshair cursor when armed; `Eyedropper.arm/report/cancel` singleton).
- [x] Project palette — walks the document tree on every `setRootElement` / `commitTreeEdit` via `ProjectColorHarvester`, surfaces in a "Project" strip alongside Recent.
- [x] Before/After preview at picker top — click "before" swatch reverts.
- [x] Live-preview the change on the selected element while dragging (already worked via `onColorChanged`).
- [x] Brand-colour naming hint (`BrandColorHints.suggest`, RGB-euclidean threshold 24/255).
- *Settings toggle `#RRGGBBAA` vs `#RRGGBB(opacity)` skipped — emitter always writes Hytale-safe form; reader is already backward-compatible.*

### Phase B5 — Rulers + Custom Guides + Smart-Snap
- [x] 24-dp top + left rulers with adaptive tick spacing (`chooseMajorStep`).
- [x] Drag-from-ruler creates user guides (`CanvasGuides.add`).
- [x] Snap also targets custom guides + parent-padding edges.
- [x] Equal-distribution snap (`equalDistributionSnapX/Y`).
- [x] Distance labels on snap guides (`drawDistanceBadge`).
- [x] Adaptive grid (already in CanvasPainter — verified zoom-aware + fade).
- [x] Pixel-snap toggle (`CanvasState.togglePixelSnap`, applied at drag commit).
- [x] Hotkeys: Shift+R rulers, Shift+P pixel-snap, Ctrl+Shift+K clear guides.

### Phase B6 — Asset-Picker konsolidieren
- [x] `Asset2xFolding` — pure-Kotlin helper, collapses `Tex@2x.png` companions onto base names.
- [x] `AssetPickerSharedState` — per-kind Recent + Favorites singleton (Asset/Texture/Item).
- [x] `AssetPickerTabBar` shared Composable + `AssetPickerTab` enum (Project/Hytale/Recent/Favorites).
- [x] TextureBrowserDialog routes selection through `pushRecent(TEXTURE, ...)`.
- *Full 3-dialog merger left as follow-up — shared infrastructure unblocks an incremental migration.*

### Phase B7 — User-konfigurierbare Hotkeys
- [x] `HotkeysSettings` (IntelliJ `PersistentStateComponent`, `KyuubiSoftHytaleUI.xml`).
- [x] `Hotkeys.setBindingByName` + `findConflicts` + `HotkeyDefaults.restore`.
- [x] `HotkeysSettingsDialog` Compose UI (rebind-by-press capture, conflict banner, reset-all).
- [x] `OpenHotkeysSettingsAction` reachable via Find Action.

### Phase B8 — Code-Emitter merge + small fixes
- [x] `ComposerCodeBridge` routes Composer preview through `UIExporter` (byte-identical to save) with `CodeGenerator` fallback for partial slot values.
- [x] CodeGenerator import-path bug fixed — emits `"$alias.ui"` not `".../$alias.ui"` placeholder.
- [x] `VirtualFileBridge.readContentSync` wraps in `runReadAction` (avoids `IndexNotReadyException` on cold start).
- [x] `getAssetsUiCachePath()` takes `AssetSettingsProvider` parameter — testable + routed through `LocalEditorDependencies.assetSettings`.

### Phase E1 — CanvasPainter foundation
- [x] `WidgetPainter` interface + `WidgetPainterContext` (shared services).
- [x] `WidgetPainterRegistry` dispatch table.
- [x] `PainterStyles` extracted constants.
- [x] `DividerWidgetPainter` as the first migrated widget (foundation example).
- *Remaining 14 widgets (Group / Label / Button / TextField / Image / Slider / CheckBox / ProgressBar / ScrollView / DropdownBox / TabPanel / Tooltip / MultilineTextField / NumberField / ItemPreview / BlockSelector / CharacterPreview / PlayerPreview / ItemGrid / SceneBlur / 3DBadge) — incremental migration follows established pattern.*

### Phase E2 — CanvasState foundation
- [x] `ViewportStateSnapshot` (read-only view: zoom / pan / grid / dark / rulers / snap / pixel-snap / tool).
- [x] `SelectionStateSnapshot` (selectedElements / activePrimary).
- [x] `DragResizeStateSnapshot` (isDragging / isResizing / dragOffset / activeSnapGuides / marqueeRect).
- [x] `DocumentControllerSnapshot` (root / treeVersion / canUndo / canRedo).
- *Full façade-rewrite of CanvasState into four owners pending — snapshots unblock dependent code from coupling to the monolithic class.*

### Phase E3 — PSI / ParserDefinition foundation
- [x] `HytaleUILexerAdapter` — wraps existing `Lexer` into IntelliJ `LexerBase`.
- [x] `HytaleUITokenTypes` — IElementType bijection with the existing `TokenType` enum.
- [x] `HytaleUIParserDefinition` registered in plugin.xml (lang.parserDefinition).
- [x] `HytaleUIPsiParser` (flat tree, drains tokens) + `HytaleUIPsiElement` + `HytaleUIFile`.
- *Grammar-aware PSI parser, GotoDeclaration / FindUsages / Rename / Completion / Structure / Folding wired off this foundation.*

### Phase E4 — Mini-Map + Spatial Index foundation
- [x] `SpatialIndex` (fixed-grid bucket, O(k) hit-test, tested) under `canvas/spatial/`.
- [x] `MiniMap` Composable (bottom-right overlay; click-pan; viewport indicator).
- [x] Cursor-throttle (16ms) removed from CanvasView — spatial index makes the per-event cost negligible.
- *Async layout dispatch, 2-layer rendering cache, sidecar-metadata migration — track in extras.*

### Phase F — Wow-Features (substantial foundation)
- [x] `AspectRatioPreview` — 8 preset ratios (16:9 / 21:9 / 32:9 / 4:3 / Steam-Deck 16:10 / Portrait 9:16).
- [x] `QuadCounter` — heuristic per-element quad cost, ceiling 32 768 (pitfall `quad-limit-pages`).
- [x] `ContrastCheck` — WCAG 2.0 relative-luminance ratio + AA/AAA rating (pure Kotlin, tested).
- [x] `PseudoLocale` — OFF / EXPAND / ACCENT / BIDI / CJK transforms (pure Kotlin, tested).
- [x] `A11yLint` — Min-Font-Size + Touch-Target findings.
- [x] `PitfallRegistry` — JSON-driven extension to HytalePitfallChecker (kotlinx-serialization).
- [x] `LlmLinterBridge` — pluggable `Backend` interface; stub returns empty.
- [x] Live-Templates (`liveTemplates/HytaleUI.xml`): `group`, `label`, `button`, `cstyle`, `anchor` snippets + `HytaleUITemplateContext`.

---

## ⏭ Open — Phase B leftovers (the next session probably starts here)

### B4 — ColorPicker
- [ ] **Eyedropper** — click-to-pick colour from the canvas (needs a
  pixel-read at cursor against the rendered ImageBitmap).
- [ ] **Project Palette** — strip showing every `PropertyValue.Color`
  present in the active document. Tap → set picker. Watch for tree
  changes; debounce.
- [ ] Before/After preview at picker top (2-col swatch).
- [ ] Live-preview the change *on the selected element* while dragging
  (currently emits but no visual diff).
- [ ] Settings toggle: `#RRGGBBAA` (default, Hytale-safe) vs.
  `#RRGGBB(opacity)` (legacy reading only).
- [ ] Naming suggestion when the user picks a hex close to a known
  brand colour (`@AccentColor` etc).

### B5 — Rulers + Custom Guides + Smart-Snap extensions
- [ ] 24-px **rulers** top + left with tick marks; zoom-aware pixel
  values; tooltip on hover.
- [ ] **Click-drag from ruler** → user-placed horizontal/vertical guide.
  Persist in sidecar metadata.
- [ ] Snap also against custom guides.
- [ ] **Per-element snap** (instead of bounding-box only on multi-select).
- [ ] **Parent-padding snap** (snap inner edges to parent inset).
- [ ] **Equal-distribution snap** (Figma "X px between 3 elements").
- [ ] **Distance labels on snap guides** (the small "32px" badge that
  Figma renders alongside an aligned edge).
- [ ] Adaptive grid (resolution scales with zoom).
- [ ] Pixel-snap toggle (integer vs float positions).

### B6 — Asset-Picker consolidation
- [ ] Merge `AssetBrowserDialog` + `TextureBrowserDialog` +
  `ItemPickerDialog` into one `AssetPicker` with a type-filter tab bar.
- [ ] Tabs: **Project**, **Hytale**, **Recent**, **Favorites**.
- [ ] `@2x` asset folding (group `Tex@2x.png` under `Tex.png` as a
  HiDPI variant, expose only the base name).
- [ ] Drag from picker directly onto canvas spawns a Group with that
  texture as `Background.TexturePath`.

### B7 — User-configurable hotkeys
- [ ] Settings page in IntelliJ Settings → Keymap with a row per
  `HotkeyBinding` (the `var` fields are ready, only UI + persistence
  missing).
- [ ] Persistence via `PersistentStateComponent` keyed under
  `KyuubiSoftHytaleUI.Hotkeys`.
- [ ] Conflict detection (warn when two bindings collide on the same
  modifier+key).
- [ ] Per-keymap support (so users on Vim/Emacs keymaps don't fight defaults).

### B8 — Code-emitter merge + small fixes
- [ ] Delete `composer/codegen/CodeGenerator.kt` and route Composer
  preview through `UIExporter` (so what the user sees in the preview is
  byte-identical to what hits disk on save).
- [ ] Fix `CodeGenerator` import-path bug (currently emits
  `"$alias = \".../$alias.ui\";"` placeholder, copy-paste breaks).
- [ ] `KyuubiSoftHytaleUIEditor.loadDocument()` — wrap the off-EDT VFS
  read in a `ReadAction` (currently fragile, can throw
  `IndexNotReadyException` on cold start).
- [ ] `HyveUIEditorContent.getAssetsUiCachePath()` should route through
  `LocalEditorDependencies` instead of hitting `AssetSettings` directly
  — current path is unhittable in tests.

### Phase-A holdovers (small but real)
- [ ] **Snap-distance labels** rendered by `CanvasPainter` — needs
  `SnapGuide` to carry the perpendicular distance.
- [ ] **Convert-To context menu** in the hierarchy tree
  (Group→Box, Box→Group, Button→TextButton, etc) via
  `ReplaceElementCommand`.
- [ ] **Logger on 32 silent catches** (`catch (_: Exception)` in
  AssetLoader, ImportDiscoveryService, RuntimeSchemaRegistry,
  SchemaService, …) — at minimum `Logger.debug` so regressions are
  diagnosable.

---

## ⏭ Open — Phase E (architecture refactors)

### E1 — CanvasPainter split (3869 LOC → ~15 × ~250 LOC)
- [ ] Define `interface WidgetPainter { fun DrawScope.draw(...) }` +
  `WidgetPainterContext` (shared textMeasurer / assetLoader /
  itemRegistry / gameFontLoader).
- [ ] `Map<RenderStrategy, WidgetPainter>` dispatch table populated at
  `CanvasPainter.init`.
- [ ] One file per widget under `rendering/painter/widgets/`:
  Group, Label, Button, TextButton-via-Button, TextField, Image,
  Slider, CheckBox, ProgressBar, ScrollView, DropdownBox, TabPanel,
  Tooltip, MultilineTextField, NumberField, ItemPreview, BlockSelector,
  CharacterPreview, PlayerPreview, ItemGrid, Tooltip, SceneBlur,
  3DBadge.
- [ ] Extract top-level helpers (`parseHexColor`, `colorFromValue`,
  `resolveStyleToTuple`, `extractTexturePath`, `applyPasswordMask`,
  `drawNinePatch`) into `rendering/painter/PainterHelpers.kt`.
- [ ] Companion-object styling constants into
  `rendering/painter/PainterStyles.kt`.

### E2 — CanvasState split (2010 LOC → 4 focused holders)
- [ ] `ViewportState` — zoom / pan / grid / dark-canvas / screenshot /
  snap-guides flag / activeTool.
- [ ] `SelectionState` — wraps existing `SelectionManager` with a
  single public surface (remove the duplicate
  `selection.* + state.selectElement` API).
- [ ] `DragResizeState` — drag offset / preview anchor / resize handle
  / snap targets / marquee.
- [ ] `DocumentEditController` — owns `_rootElement` + executeCommand /
  undo / redo / CRUD / EditDeltaTracker. Other holders are passed in.
- [ ] Façade class `CanvasState` that delegates to the four — gives a
  migration path without touching every callsite at once.

### E3 — PSI / ParserDefinition
- [ ] Wrap the existing `UIParser` / `Lexer` in a `ParserDefinition` +
  `PsiBuilder` so IntelliJ has real PSI for `.ui`.
- [ ] `PsiElement` hierarchy: `HytaleUIFile`, `HytaleUIImportStmt`,
  `HytaleUIStyleDef`, `HytaleUIElement`, `HytaleUIPropertyAssignment`,
  `HytaleUIStyleRef`, `HytaleUIIdRef`, `HytaleUIImportRef`.
- [ ] `GotoDeclarationHandler` for `@StyleRef`/`#IdRef`/`$ImportRef`.
- [ ] `FindUsagesProvider` for the same.
- [ ] `RenameProcessor` (rename element ID → propagate to all
  `ui.set("#OldId.*")` Java callsites via PSI traversal).
- [ ] Structure-view + folding provider.
- [ ] `CompletionContributor`: element types, property names,
  allowed-values (`HorizontalAlignment` etc), `#ID` references,
  `@StyleRef` references, `$Import` references.

### E4 — Mini-Map + Async Layout + Spatial-Index
- [ ] Mini-map overlay (bottom-right), shows the viewport rect and is
  click-pan-able.
- [ ] Move `LayoutEngine.calculateLayout` to `Dispatchers.Default`,
  marshal the result back to the EDT before applying.
- [ ] Quadtree (or R-Tree) over `_calculatedLayout` bounds for
  O(log n) hit-test; rebuild on tree-version bump.
- [ ] 2-layer rendering: cached element pass into an `ImageBitmap`,
  pan/zoom transforms only that layer; selection overlay drawn fresh.
- [ ] Cursor-update throttle (16 ms hardcoded) removed or scaled by
  display refresh rate.
- [ ] Sidecar metadata migrated from per-file `.ui.meta` to a single
  `PersistentStateComponent` (~200 files of `.idea/hyve-ui-meta/`
  collapse to one).

---

## ⏭ Open — Phase F (wow features)

Each of these is its own multi-day project.

### Multi-device & game-specific previews
- [ ] **Aspect-ratio bar** (16:9 / 21:9 / 32:9 / 4:3 / Steam-Deck 16:10) —
  one-click switch; anchors live-re-evaluate.
- [ ] **Safe-area / TitleSafe overlay** (dashed rectangle showing
  console-overlay-safe area).
- [ ] **Theme-switch preview** (Day / Night / biome themes).
- [ ] **Anchor-mode inline tutorial** — small explainer + interactive
  slider when an element is selected.
- [ ] **3D item-icon preview** in `ItemPickerDialog`.
- [ ] **Aspect-ratio drift test** — render in 5 ratios + highlight
  elements that clip/overlap in any.
- [ ] **Player-camera FOV-aware preview** for world-space HUDs.
- [ ] **Pseudo-locale** mode (longest-strings / accents / RTL / CJK).
- [ ] **Multi-locale preview** (en/de/fr/ru/jp side-by-side).

### Performance / a11y
- [ ] **Performance-budget HUD** — live quad count, "X quads until
  pitfall #quad-limit-pages (32768)".
- [ ] **Contrast checker** (WCAG AA/AAA score per text element).
- [ ] **Color-blind simulator** (Protanopia/Deuteranopia/Tritanopia
  canvas toggle).
- [ ] **Keyboard-nav trace** (DPad/Tab order visualisation).
- [ ] **Min-font-size lint** (warn when FontSize < 12 on 1080p).
- [ ] **Touch-target size checker** (≥44×44 px).
- [ ] **Auto-suggest alt-text** for icons.

### Components, variants, tokens
- [ ] First-class **component library** — own `.ui` snippets as reusable
  components with properties (Label, Icon, State).
- [ ] **Variants matrix** (Default/Hover/Pressed/Disabled in a single
  matrix view, not just a state tab).
- [ ] **Design tokens** (Color / Typography / Spacing) globally editable
  + Common.ui-aware override.
- [ ] **Slots** (component accepts free content) for
  `@PopupFrame { Slot: <content/> }`.
- [ ] **Token-sync with code** — Java reads
  `KsTheme.PRIMARY_COLOR` from the same source.
- [ ] **Stale-override detector** (instances diverged from master).
- [ ] **Component-showcase page** (Storybook-style library tab).
- [ ] **Auto snapshot-variant matrix** — render each variant + state
  combo, diff at build.

### Live / interactive preview
- [ ] **Interactive preview** (click/hover in editor, no server start).
- [ ] **State selector** in preview ("Empty / 1 Item / 10 Items /
  Overflow" for inventories).
- [ ] **Reduced-motion / color-blind toggle** in the preview.
- [ ] **Persistent preview mock-player** — JSON next to .ui with mock
  Level/XP/Inventory values.
- [ ] **Replay recording** — capture short in-game sequences, scrub in
  the editor.

### Mount-Live extensions (Phase D groundwork)
- [ ] **Per-player IPC push** — wire the IDE's `MountLiveAction` to
  `KsReloadPlugin.pushFor(uiPath, playerId)`. Needs a thin IPC channel
  (file-trigger or TCP socket on localhost).
- [ ] **Player picker** in the editor (lists connected players from the
  reload plugin's known set).
- [ ] **Toolbar button** in `CanvasView` top-right (currently only the
  ProjectView action + Ctrl+Shift+M shortcut).

### LLM / AI
- [ ] **LLM-aware pitfall linter** with `hyve-knowledge` MCP as RAG
  (catches non-deterministic pitfalls + suggests deeper fixes than the
  regex linter).
- [ ] **Text-to-layout** ("Create a quest panel with…" → .ui stub with
  Hytale macros).
- [ ] **"Make it look like X"** (paste Figma screenshot → .ui stub).
- [ ] **Auto-fix suggestion** UI for lint warnings (button next to
  squiggly).
- [ ] **AI-suggest anchor mode** (when dropping an element, propose
  Full/Width-only/Pinned with explanation).
- [ ] **Natural-language property editor** ("make this red, bigger and
  rounded" → emit `Background: #B00808; FontSize: 18; CornerRadius: 8`).
- [ ] **Smart-rename** with LLM confirmation for ambiguous Java/UI
  cross-refs.
- [ ] **Code-Connect** (Figma-style mapping `Plugin Java class` ↔ `.ui
  element`).

### Workflow / collab / Figma
- [ ] **Figma frame paste** → .ui stub mapping Frame/Group/Label/Image.
- [ ] **Figma token import** (Variables → `Common.ui` macros).
- [ ] **Asset drag from Figma** (image → assets/textures/ with @2x
  convention applied).
- [ ] **Asset pipeline browser** — search all textures (incl. Hytale
  vanilla), preview, "Used by N files".
- [ ] **Visual Git diff** for .ui (side-by-side preview of two refs).
- [ ] **Pre-commit hook generator** (one-click "install pitfall lint as
  git hook").
- [ ] **i18n key picker** — Text property autocompletes from registered
  `KsLang` keys.
- [ ] **Export PDF/PNG style guide** for a single mod.
- [ ] **Discord share with embed** for a page preview.
- [ ] **Auto-open related files** (opening `X.ui` opens `X.java` next
  to it).

### Hytale-specific power features
- [ ] **ServerVersion-aware asset/macro DB** — Inspector shows
  "this widget existed since 2026.04.30, removed in 2026.05.15".
- [ ] **Pitfall test-suite runner** — battery of known crash patterns
  run against the active .ui in CI.
- [ ] **Macro resolution tracer** — "Where is `$C.@CancelButtonStyle`
  defined?" jumps into Common.ui.
- [ ] **Anchor what-if slider** — per-element sidebar "What if parent
  grows by 200 px right?".
- [ ] **Auto-wrap outermost-group fix** — one-button refactor for
  pitfall `hud-root-visible-not-addressable-2026-05-15`.
- [ ] **HUD lifecycle annotation** — Inspector shows "mounted in
  `PlayerReadyEvent`" + warns when seen in `PlayerConnectEvent`
  (pitfall `playerconnect-vs-playerready`).
- [ ] **Live-setter allow-list** per element — Inspector tags each
  property as "build-time only" vs. "runtime-settable", with the
  matching pitfall explained.

### Multiplayer / collab
- [ ] **Live cursors** (Figma-style presence).
- [ ] **Inline comments** pinned to elements (threaded).
- [ ] **Branch / merge** with visual diff.
- [ ] **Share-link** with read-only snapshot (browser preview).
- [ ] **Slack/Discord embed card** (paste KyuubiSoftHytaleUI link →
  preview + mod name).
- [ ] **History browser** with visual time-scrubber.

### Mode toggles + miscellany
- [ ] **Outline / Wireframe / Boxed / Z-Order-Visualizer** modes.
- [ ] **Pixel-perfect loupe** for sub-pixel inspection.
- [ ] **First-run tour** (3-slide discoverability for Hand/Wheel/Drop).
- [ ] **Pinch-to-zoom** via JBR-AWT (Mac trackpad).
- [ ] **Drag tree ↔ canvas** cross-panel.
- [ ] **Smart-distance markers** (Figma "32px" tooltip between hovered
  and selected).
- [ ] **Selection boundary with size labels** + drag-delta labels
  ("+50px, +0px" while dragging).
- [ ] **Extended screenshot-reference system** — user upload, multiple
  images, difference mode, lock.
- [ ] **Power-mode toggle** in inspector (all properties, not just
  Quick-Edit whitelist).
- [ ] **Multi-select bulk-edit** in inspector.
- [ ] **Inspector inline warnings** for pitfall-prone properties
  (Anchor composite, Background TexturePath, Style sub-property).
- [ ] **Shipped-macro tiles** in toolbox (`@DefaultButtonStyle`,
  `@TextField`, …).
- [ ] **Template snippets** + Save-as-Template flow.
- [ ] **AssetPicker drag → canvas** directly spawns Group with the
  texture.
- [ ] **Validation-Panel + ProblemsPanel** consolidate into one
  Issues panel.
- [ ] **Quick-Fix buttons** in the Problems panel.
- [ ] **`pitfalls.json` registry** so the KS team can add lints
  without touching `HytalePitfallChecker.kt`.

---

## ⏭ Open — extra architecture cleanups (not in E1-E4)

- [ ] `HyveUIEditorContent` (941 LOC) MVI refactor — extract a
  `EditorViewModel` (plain Kotlin + MutableStateFlows) for
  parser/exporter/sidecar/composer/host lifecycles.
- [ ] `PropertyEditor` (1769 LOC) split into one editor per type under
  `components/properties/editors/`.
- [ ] `SchemaPropertyInspector` (1108 LOC) split.
- [ ] De-dup the 2 anchor-tuple converters
  (`UIParser.parseAnchorFromTuple` ↔
  `VariableAwareParser.tryConvertToAnchor`) into
  `AnchorValue.fromTuple`.
- [ ] De-dup the 2 abstraction mappings (TextButton→Button etc) into
  `ElementType.mapAbstractType(rawType, properties)`.
- [ ] Extract `DEFAULT_UI_TEMPLATE` into a shared constant; remove the
  1:1 dup between `NewUIFileAction` and `KyuubiSoftHytaleUIEditor`.
- [ ] `PropertyValue.Tuple.get` is O(n) case-insensitive search; cache
  or replace with a real lower-cased lookup map.
- [ ] `SchemaRegistry.default()` singleton with `reset()` → replace with DI.
- [ ] `LayoutEngine` is constructed twice (CanvasState default-arg +
  `rememberCanvasState`); collapse.
- [ ] Selection API duplication: `state.selection.select` vs.
  `state.selectElement` — pick one.

---

## ⏭ Open — parser/schema extras (not in E3)

- [ ] `allowedValues` / `deprecatedValues` / `crashOnValues` fields on
  `RuntimePropertySchema`, separate from `observedValues`.
- [ ] JAR-based schema discovery — reflect on `Server.jar` widget
  classes for the authoritative schema (replace heuristic .ui crawl).
- [ ] Per-Hytale-version schema cache
  (`~/.hyve/ui-schema-2026.05.15.json`).
- [ ] Schema diff tool (report changes after `rediscover()`).
- [ ] Parser `synchronize()` error-recovery pattern.
- [ ] Incremental re-parse (region-based, or via PSI once E3 lands).
- [ ] Deeper AST position tracking (Properties / PropertyValues carry
  position).
- [ ] Trailing-inline-comment preservation
  (`FontSize: 14; // Body text`).
- [ ] FormatterConfig auto-detect (tabs vs spaces, `.editorconfig`).
- [ ] `UIDocument.validate()` completion — implement the four
  `ValidationError` subtypes that are currently `// TODO`.
- [ ] EBNF grammar doc.
- [ ] Live templates (`group`, `label`, `cstyle`, `anchor`) +
  postfix templates.
- [ ] `ElementColorProvider` for gutter color preview in the text editor.
- [ ] Texture-path completion in `TexturePath: "..."` context.
- [ ] Cross-file rename refactor (`@Style` rename propagates).
- [ ] Asset-resolution layer (verify texture paths exist at save time).
- [ ] Quad-limit approximation lint (pitfall `quad-limit-pages`).

---

## ⏭ Open — canvas extras (not in B5 / E4)

- [ ] Extend zoom range (MIN_ZOOM 0.3 → 0.05, MAX_ZOOM 5 → 32).
- [ ] Remove the 16 ms cursor-update throttle (or scale by refresh rate).
- [ ] Selection-boundary size labels + drag-delta labels.
- [ ] Smart-distance markers (Figma "32px" badges).
- [ ] Drag tree ↔ canvas (cross-panel).
- [ ] Outline / wireframe / boxed / z-order modes.
- [ ] First-run tour.
- [ ] Pinch-to-zoom (Mac trackpad via JBR-AWT).
- [ ] Ungroup operation (Group exists; Ungroup not implemented).
- [ ] Numeric input during transform (Figma-style — type numbers while
  dragging).
- [ ] Numeric scrubber on Number-input labels (drag-on-label).
- [ ] Auto-layout helper buttons in the inspector (Center-H/V,
  Fill-Parent, Align*).
- [ ] Inspector inline warnings for `Anchor` composite / `Background`
  TexturePath / `Style` sub-property pitfalls.

---

## ⏭ Open — composer / panel extras (not in B3-B7)

- [ ] Hierarchy: Smart-Group-Wrap, Outline-Drag-Indicator,
  Find-References, Component-Boundaries tinting.
- [ ] WordBank Auto-Sync with AssetBrowser (Assets section).
- [ ] WordBank resizable width (240 dp fixed today).
- [ ] Theme cleanup: honey-accent semantically staggered
  (brand vs selected vs focus vs primary-action), light-mode honey
  contrast (currently <4.5:1 against white), Hytale-brand uplift,
  empty-states with mascot, composer-modal shadow stronger.
- [ ] Consolidate `HyveSpacing` typealias (the deprecated copy in
  `theme/`) into `hyve-common.compose`.
- [ ] WordBank: Composer Style Type Registry hardcodes 10 style types
  + 4 states; derive from Common.ui + user extensions instead.

---

## ⏭ Open — rebranding leftovers

- [ ] Directory rename `plugins/hyve-ui/` → `plugins/kyuubisoft-hytale-ui/`
  (3 paths in `hyve-plugin/build.gradle.kts:28/42/54`, plus
  `Hyve/CLAUDE.md` references).
- [ ] Copyright header sweep across the 147 files that still carry
  "Copyright 2026 Hyve. All rights reserved." (decide on dual-attribution
  or full replacement first).
- [ ] CLAUDE.md docs in the Hyve repo refer to old paths/names; sync.

---

## Effort estimate (rough)

| Bucket | Sessions (~4-6 h each) |
|---|---|
| Phase B leftovers (B4-B8 + Phase A holdovers) | 2-3 |
| Phase E1 (CanvasPainter split) | 1-2 |
| Phase E2 (CanvasState split) | 1 |
| Phase E3 (PSI integration) | 2-3 |
| Phase E4 (Mini-Map / async / spatial-index) | 1-2 |
| Extra architecture cleanups | 1-2 |
| Parser/schema extras | 2-3 |
| Canvas / composer extras | 2-3 |
| Phase F: Multi-device + a11y + game-specific | 2-3 |
| Phase F: Components / variants / tokens | 3-4 |
| Phase F: Live preview + Mount-Live extensions | 1-2 |
| Phase F: LLM + Code-Connect | 3-5 |
| Phase F: Workflow / Figma / collab | 3-4 |
| Rebranding leftovers | 0.5 |
| **Total (best-case if everything lands first try)** | **~25-40 sessions** |

Realistic for "every box ticked": **roughly 2-4 months of focused
work**, depending on how much gets re-scoped along the way.

---

## How to resume

1. **Read this file** — every box is either ticked or has enough
   detail to start without a re-discovery pass.
2. **Pick a chunk.** The natural cut-points are the `## ⏭ Open — Phase
   …` headings.
3. **Branch is `feature/kyuubisoft-redesign`** — uncommitted. Commit
   the existing state first if you want a rollback point.
4. **When a chunk is done**, tick the boxes in this file and update
   the "Done so far" section at the top. Keep both lists in sync so
   the source of truth stays here.
5. **Build commands**:
   - `./gradlew :build` from `hyve-plugin/` — full IDE plugin build.
   - `./gradlew :test` from `hyve-plugin/` — full test suite.
   - `./gradlew shadowJar` from `kyuubisoft-hytale-reload/` — server
     mod (independent Gradle project; needs `hytaleInstallPath` in
     `gradle.properties`).
   - `./gradlew runIde` for manual testing in a sandbox IDE.
