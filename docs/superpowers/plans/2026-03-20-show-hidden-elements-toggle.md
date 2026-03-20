# Show Hidden Elements Toggle Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a canvas toolbar toggle that shows/hides game-authored `Visible: false` elements, rendering them at reduced opacity when shown.

**Architecture:** New boolean state in `CanvasState`, new eye-icon toolbar button in `CanvasView`, modified visibility check in `CanvasPainter.drawElementTree()` that wraps the entire subtree in an opacity layer when `showHiddenElements` is true.

**Tech Stack:** Compose/Jewel UI, IntelliJ Platform, Kotlin, JUnit 4

**Build system:** All Gradle commands run from `hyve-plugin/` directory (`cd hyve-plugin && ./gradlew ...`).

---

## File Map

| File | Action | Responsibility |
|------|--------|----------------|
| `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt` | Modify | Add `_showHiddenElements` toggle state |
| `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt` | Modify | Add eye icon toggle button to toolbar row |
| `plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt` | Modify | Replace hard return with conditional opacity rendering |

---

### Task 1: Add toggle state to CanvasState

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt:383-384` (after dark canvas section)

- [ ] **Step 1: Add the toggle state**

After the dark canvas section (line 383, after `fun setDarkCanvas`), add the new toggle following the same pattern:

```kotlin
    // --- Show Hidden Elements ---

    private val _showHiddenElements = mutableStateOf(true)
    val showHiddenElements: State<Boolean> = _showHiddenElements

    fun toggleShowHiddenElements() {
        _showHiddenElements.value = !_showHiddenElements.value
    }
```

Default is `true` — hidden elements are shown by default so files with `Visible: false` on root never render a blank canvas.

- [ ] **Step 2: Verify build compiles**

Run: `cd hyve-plugin && ./gradlew :classes 2>&1 | tail -5`

Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasState.kt
git commit -m "feat: add showHiddenElements toggle state to CanvasState

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

---

### Task 2: Add toolbar button to CanvasView

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt:585-649` (toolbar Row, before the hotkey button)

- [ ] **Step 1: Add Jewel icon imports**

Add these imports at the top of `CanvasView.kt` (with the existing imports):

```kotlin
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.icons.AllIconsKeys
```

- [ ] **Step 2: Add the eye toggle button**

Inside the toolbar `Row` (line 585), insert the eye toggle button as the FIRST child — before the hotkey `?` button (line 587). This places it leftmost in the toolbar row.

Insert after line 585 (`horizontalArrangement = Arrangement.spacedBy(HyveSpacing.sm)`) and its opening brace `{`:

```kotlin
            // Show/hide hidden elements toggle (eye icon)
            val showHidden = state.showHiddenElements.value
            val eyeInteraction = remember { MutableInteractionSource() }
            val eyeHovered by eyeInteraction.collectIsHoveredAsState()
            val eyeBg = when {
                darkCanvas && eyeHovered -> Color(0xFF363650)
                darkCanvas -> Color(0xFF2A2A3E)
                eyeHovered -> Color(0xFFE8E8E8)
                else -> Color.White.copy(alpha = 0.85f)
            }
            val eyeFg = if (darkCanvas) Color(0xFFCCCCDD) else Color(0xFF555555)
            TooltipArea(
                tooltip = {
                    Box(
                        modifier = Modifier
                            .background(
                                color = if (darkCanvas) Color(0xFF2A2A3E) else Color(0xFFF5F5F5),
                                shape = HyveShapes.card
                            )
                            .border(1.dp, toggleBorderColor, HyveShapes.card)
                            .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs)
                    ) {
                        Text(
                            text = if (showHidden) "Hide hidden elements" else "Show hidden elements",
                            color = eyeFg,
                            style = TextStyle(fontSize = 11.sp)
                        )
                    }
                },
                delayMillis = 400
            ) {
                Box(
                    modifier = Modifier
                        .hoverable(eyeInteraction)
                        .background(color = eyeBg, shape = HyveShapes.card)
                        .border(1.dp, toggleBorderColor, HyveShapes.card)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    if (event.type == PointerEventType.Press) {
                                        state.toggleShowHiddenElements()
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        .padding(horizontal = HyveSpacing.sm, vertical = HyveSpacing.xs),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        key = if (showHidden) AllIconsKeys.Actions.Show else AllIconsKeys.General.HideToolWindow,
                        contentDescription = if (showHidden) "Hidden elements visible" else "Hidden elements hidden",
                        modifier = androidx.compose.ui.Modifier.size(14.dp),
                        tint = eyeFg
                    )
                }
            }
```

- [ ] **Step 3: Verify build compiles**

Run: `cd hyve-plugin && ./gradlew :classes 2>&1 | tail -5`

Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/canvas/CanvasView.kt
git commit -m "feat: add show hidden elements toggle button to canvas toolbar

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

---

### Task 3: Modify CanvasPainter to render hidden elements at reduced opacity

**Files:**
- Modify: `plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt:937-938`

- [ ] **Step 1: Replace the hard return with conditional opacity rendering**

In `drawElementTree()`, replace lines 937-938:

```kotlin
        // Game-authored Visible property: skip element AND children (WPF Collapsed behavior)
        if (!element.booleanProperty("Visible", true)) return
```

With:

```kotlin
        // Game-authored Visible property
        val gameVisible = element.booleanProperty("Visible", true)
        if (!gameVisible && !state.showHiddenElements.value) return

        // If game-hidden but showing hidden elements, wrap entire subtree in 30% opacity layer
        val hiddenElementAlpha = !gameVisible && state.showHiddenElements.value
        if (hiddenElementAlpha) {
            drawIntoCanvas { canvas ->
                val paint = Paint().apply { alpha = 0.3f }
                val screenPos = state.canvasToScreen(bounds.x, bounds.y)
                val zoom = state.zoom.value
                canvas.saveLayer(
                    androidx.compose.ui.geometry.Rect(
                        screenPos.x, screenPos.y,
                        screenPos.x + bounds.width * zoom,
                        screenPos.y + bounds.height * zoom
                    ),
                    paint
                )
            }
        }
```

Then, at the end of `drawElementTree()`, AFTER the children recursion (line 1051) and BEFORE the closing `}` of the function (line 1052), add the restore:

```kotlin
        // Restore hidden-element opacity layer (must come after children are drawn)
        if (hiddenElementAlpha) {
            drawIntoCanvas { canvas -> canvas.restore() }
        }
```

The full function end should look like:

```kotlin
        // Always draw children (they may be visible even if parent is off-screen or culled)
        element.children.forEach { child ->
            drawElementTree(child, layout, state)
        }

        // Restore hidden-element opacity layer (must come after children are drawn)
        if (hiddenElementAlpha) {
            drawIntoCanvas { canvas -> canvas.restore() }
        }
    }
```

**Why wrap children too:** The opacity layer must encompass the entire subtree so the 30% alpha applies uniformly — otherwise each child would individually be 30% and overlapping regions would be darker.

- [ ] **Step 2: Verify `Paint` import exists**

The file already imports `androidx.compose.ui.graphics.Paint` (used at line 976 for the existing opacity layer). No new import needed.

- [ ] **Step 3: Verify build compiles**

Run: `cd hyve-plugin && ./gradlew :classes 2>&1 | tail -5`

Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Run all tests**

Run: `cd hyve-plugin && ./gradlew :test --info 2>&1 | tail -20`

Expected: BUILD SUCCESSFUL (all tests pass)

- [ ] **Step 5: Commit**

```bash
git add plugins/hyve-ui/src/com/hyve/ui/rendering/painter/CanvasPainter.kt
git commit -m "feat: render game-hidden elements at 30% opacity when toggle is on

Co-Authored-By: Claude Opus 4.6 (1M context) <noreply@anthropic.com>"
```

---

### Task 4: Manual verification with runIde

- [ ] **Step 1: Launch the dev IDE**

Run: `cd hyve-plugin && ./gradlew runIde`

- [ ] **Step 2: Open the test file**

Open `C:\Users\logan\Documents\hytale-mods\hyve-demo2\src\main\resources\Common\UI\Custom\TameworkLinkedNpcPanel.ui`

- [ ] **Step 3: Verify default behavior (toggle ON)**

The canvas should show the root `#TameworkLinkedPanelRoot` and all its children rendered at ~30% opacity (since `Visible: false` is set on the root). The eye icon in the toolbar should show the open-eye icon.

- [ ] **Step 4: Toggle OFF**

Click the eye icon. The canvas should go blank (current behavior — hidden elements skipped). The icon should change to the closed-eye icon.

- [ ] **Step 5: Toggle back ON**

Click again. Elements should reappear at 30% opacity. Icon returns to open eye.

- [ ] **Step 6: Open a normal file**

Open any `.ui` file without `Visible: false` on root. Verify it renders at full opacity as before, unaffected by the toggle.

- [ ] **Step 7: Commit any fixes**

```bash
git add -A
git commit -m "fix: adjustments from manual verification"
```
