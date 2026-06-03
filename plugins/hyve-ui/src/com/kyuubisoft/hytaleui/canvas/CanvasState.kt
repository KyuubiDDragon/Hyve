// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.kyuubisoft.hytaleui.core.domain.elements.ElementMetadata
import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.anchor.AnchorValue
import com.kyuubisoft.hytaleui.state.EditDeltaTracker
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyValue
import com.kyuubisoft.hytaleui.core.id.ElementId
import com.kyuubisoft.hytaleui.core.id.ElementType
import com.kyuubisoft.hytaleui.core.id.PropertyName
import com.kyuubisoft.hytaleui.registry.ElementCapability
import com.kyuubisoft.hytaleui.registry.ElementTypeRegistry
import com.kyuubisoft.hytaleui.rendering.layout.LayoutEngine
import com.kyuubisoft.hytaleui.rendering.layout.Rect
import com.kyuubisoft.hytaleui.rendering.layout.ElementBounds
import com.kyuubisoft.hytaleui.rendering.painter.resolveStyleToTuple
import com.kyuubisoft.hytaleui.rendering.painter.get
import com.hyve.common.undo.UndoManager
import com.kyuubisoft.hytaleui.state.command.*
import com.kyuubisoft.hytaleui.schema.SchemaRegistry
import com.kyuubisoft.hytaleui.schema.ElementSchema
import com.kyuubisoft.hytaleui.schema.RuntimeSchemaRegistry
import com.kyuubisoft.hytaleui.rendering.layout.ContentMeasurer
import com.kyuubisoft.hytaleui.components.colorpicker.ProjectColorHarvester
import com.kyuubisoft.hytaleui.components.colorpicker.ProjectColorPalette
import java.io.File

/**
 * State management for the canvas view.
 *
 * Handles:
 * - UI element tree for rendering
 * - Zoom level (0.1 to 5.0)
 * - Pan offset (camera position)
 * - Selected elements
 * - Grid visibility
 * - Layout calculation caching
 * - Undo/redo command history
 *
 * This is the single source of truth for canvas state,
 * following Compose best practices for state management.
 */
class CanvasState(
    private val layoutEngine: LayoutEngine = LayoutEngine(SchemaRegistry.default()),
    initialZoom: Float = 1.0f,
    initialPan: Offset = Offset.Zero,
    val undoManager: UndoManager<UIElement> = UndoManager(),
    private val onStatusChange: ((String) -> Unit)? = null
) {
    /** Manages the set of selected elements. */
    val selection = SelectionManager()

    /** Creates new elements with unique IDs and default properties. */
    val elementFactory = ElementFactory()
    companion object {
        const val MIN_ZOOM = 0.3f  // Don't allow zooming out too far
        const val MAX_ZOOM = 5.0f
        const val ZOOM_STEP = 0.1f

        // Resize handle configuration
        const val HANDLE_SIZE = 8f
        const val HANDLE_HIT_PADDING = 4f // Extra padding for easier clicking

        /**
         * Hytale UI reference viewport (1920x1080)
         * This is the "safe zone" where UI will be visible in-game
         */
        const val VIEWPORT_WIDTH = 1920f
        const val VIEWPORT_HEIGHT = 1080f

        /**
         * Canvas bounds - 1 screen of padding on each side
         * Canvas ranges from (-1920, -1080) to (3840, 2160)
         * The viewport (0,0)-(1920,1080) is centered in this space
         */
        const val CANVAS_MIN_X = -VIEWPORT_WIDTH
        const val CANVAS_MIN_Y = -VIEWPORT_HEIGHT
        const val CANVAS_MAX_X = VIEWPORT_WIDTH * 2
        const val CANVAS_MAX_Y = VIEWPORT_HEIGHT * 2
        const val CANVAS_WIDTH = CANVAS_MAX_X - CANVAS_MIN_X  // 5760
        const val CANVAS_HEIGHT = CANVAS_MAX_Y - CANVAS_MIN_Y // 3240

        /**
         * Default canvas viewport size (matches Hytale's 1920x1080)
         */
        val DEFAULT_VIEWPORT = Rect.screen()
    }

    /**
     * Represents a resize handle position
     */
    enum class ResizeHandle {
        TOP_LEFT, TOP_CENTER, TOP_RIGHT,
        LEFT_CENTER, RIGHT_CENTER,
        BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT;

        /**
         * Check if this handle affects width
         */
        fun affectsWidth(): Boolean = this in setOf(
            TOP_LEFT, TOP_RIGHT, LEFT_CENTER, RIGHT_CENTER, BOTTOM_LEFT, BOTTOM_RIGHT
        )

        /**
         * Check if this handle affects height
         */
        fun affectsHeight(): Boolean = this in setOf(
            TOP_LEFT, TOP_CENTER, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT
        )

        /**
         * Check if this handle affects left edge
         */
        fun affectsLeft(): Boolean = this in setOf(TOP_LEFT, LEFT_CENTER, BOTTOM_LEFT)

        /**
         * Check if this handle affects right edge
         */
        fun affectsRight(): Boolean = this in setOf(TOP_RIGHT, RIGHT_CENTER, BOTTOM_RIGHT)

        /**
         * Check if this handle affects top edge
         */
        fun affectsTop(): Boolean = this in setOf(TOP_LEFT, TOP_CENTER, TOP_RIGHT)

        /**
         * Check if this handle affects bottom edge
         */
        fun affectsBottom(): Boolean = this in setOf(BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT)
    }

    /**
     * Editing tool. Mirrors the Photoshop/Figma convention:
     *  - [SELECT] (V): default, click-to-select, drag elements
     *  - [HAND]   (H): left-drag pans the canvas, no modifier required
     *  - [ZOOM]   (Z): click zooms in, Alt+click zooms out, both at cursor
     *
     * Pan was previously only reachable via Space-hold or middle-mouse, neither
     * of which is discoverable. The Hand tool is the canonical answer.
     */
    enum class Tool { SELECT, HAND, ZOOM }

    private val _activeTool = mutableStateOf(Tool.SELECT)
    val activeTool: State<Tool> = _activeTool

    fun setActiveTool(tool: Tool) {
        _activeTool.value = tool
    }

    /**
     * Convenience: should the next left-drag pan the viewport rather than
     * move elements? Three triggers — any of them sends the drag into pan
     * mode for the duration of one mouse-down.
     */
    fun shouldPanForLeftDrag(spacePressed: Boolean, ctrlPressed: Boolean = false): Boolean =
        spacePressed || ctrlPressed || _activeTool.value == Tool.HAND

    // --- UI Element Tree ---

    private val _rootElement = mutableStateOf<UIElement?>(null)
    val rootElement: State<UIElement?> = _rootElement

    /** Incremented every time the tree is structurally modified (drag, resize, add, delete, etc.) */
    private val _treeVersion = mutableStateOf(0L)
    val treeVersion: State<Long> = _treeVersion

    /**
     * Set the root UI element to render on the canvas.
     * Bumps [treeVersion] to invalidate the drawWithCache render cache.
     */
    fun setRootElement(element: UIElement?) {
        _rootElement.value = element
        _treeVersion.value++
        invalidateLayout()
        ProjectColorPalette.setFromDocument(ProjectColorHarvester.harvest(element))
    }

    /**
     * Update the root element as the result of a user edit and bump [treeVersion].
     */
    private fun commitTreeEdit(newRoot: UIElement) {
        _rootElement.value = newRoot
        _treeVersion.value++
        ProjectColorPalette.setFromDocument(ProjectColorHarvester.harvest(newRoot))
    }

    /**
     * Report a status message to the UI.
     * Use this for operations that don't go through executeCommand.
     */
    fun reportStatus(message: String) {
        onStatusChange?.invoke(message)
    }

    // --- Source File Path (for relative asset resolution) ---

    private val _sourceFilePath = mutableStateOf<File?>(null)
    val sourceFilePath: State<File?> = _sourceFilePath

    /**
     * Set the source file path for the current document.
     * This is used to resolve relative texture paths in .ui files.
     */
    fun setSourceFilePath(file: File?) {
        _sourceFilePath.value = file
    }

    /**
     * Get the base directory for resolving relative paths.
     * Returns the parent directory of the source file, or null if no source file is set.
     */
    val sourceBaseDir: File?
        get() = _sourceFilePath.value?.parentFile

    // --- Edit Delta Tracker (for dual-document export) ---

    private var _editDeltaTracker: EditDeltaTracker? = null

    /**
     * Set the edit delta tracker for recording user edits.
     */
    fun setEditDeltaTracker(tracker: EditDeltaTracker) {
        _editDeltaTracker = tracker
    }

    /**
     * Record an edit delta for the export pipeline.
     * Used by external callers (e.g. hierarchy tree operations) that execute
     * commands but need to record structural deltas themselves.
     */
    fun recordDelta(delta: EditDeltaTracker.EditDelta) {
        _editDeltaTracker?.record(delta)
    }

    // --- Runtime Schema Registry (for schema-driven element defaults) ---

    private var _runtimeRegistry: RuntimeSchemaRegistry? = null

    /**
     * Set the runtime schema registry for schema-driven element creation.
     * When set, newly created elements will get default properties based on
     * discovered schema data from the game files.
     */
    fun setRuntimeRegistry(registry: RuntimeSchemaRegistry?) {
        _runtimeRegistry = registry
    }

    // --- Zoom and Pan ---

    private val _zoom = mutableStateOf(initialZoom.coerceIn(MIN_ZOOM, MAX_ZOOM))
    val zoom: State<Float> = _zoom

    private val _panOffset = mutableStateOf(initialPan)
    val panOffset: State<Offset> = _panOffset

    /**
     * Actual on-screen size of the canvas container, measured by `CanvasView`
     * via `onSizeChanged`. Pan-clamp and fit-to-screen math need the real size
     * — defaulting to 1920×1080 (the in-game viewport) is wrong whenever the
     * editor pane has been resized, which is almost always.
     */
    private val _viewportSize = mutableStateOf(IntSize.Zero)
    val viewportSize: State<IntSize> = _viewportSize

    fun setViewportSize(size: IntSize) {
        _viewportSize.value = size
    }

    /** Effective screen width for pan/zoom math, falling back to the in-game viewport. */
    private fun effectiveScreenWidth(fallback: Float = VIEWPORT_WIDTH): Float =
        _viewportSize.value.width.takeIf { it > 0 }?.toFloat() ?: fallback

    private fun effectiveScreenHeight(fallback: Float = VIEWPORT_HEIGHT): Float =
        _viewportSize.value.height.takeIf { it > 0 }?.toFloat() ?: fallback

    /**
     * Set zoom level (clamped between MIN_ZOOM and MAX_ZOOM)
     */
    fun setZoom(newZoom: Float) {
        _zoom.value = newZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    /**
     * Zoom while keeping the canvas point that is currently under
     * (`pivotX`, `pivotY`) in *screen* coordinates pinned to the same screen
     * point. This is the standard "zoom to cursor" behaviour expected from any
     * design tool — `setZoom` alone leaves pan untouched and yanks content out
     * from under the cursor.
     */
    fun setZoomAt(newZoom: Float, pivotX: Float, pivotY: Float) {
        val oldZoom = _zoom.value
        val clamped = newZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (clamped == oldZoom) return
        val canvasX = (pivotX - _panOffset.value.x) / oldZoom
        val canvasY = (pivotY - _panOffset.value.y) / oldZoom
        _zoom.value = clamped
        val newPan = Offset(
            pivotX - canvasX * clamped,
            pivotY - canvasY * clamped
        )
        _panOffset.value = clampPanOffset(newPan, effectiveScreenWidth(), effectiveScreenHeight())
    }

    /**
     * Zoom in by ZOOM_STEP, pivoting on the centre of the viewport.
     */
    fun zoomIn() {
        setZoomAt(_zoom.value + ZOOM_STEP, effectiveScreenWidth() / 2f, effectiveScreenHeight() / 2f)
    }

    /**
     * Zoom out by ZOOM_STEP, pivoting on the centre of the viewport.
     */
    fun zoomOut() {
        setZoomAt(_zoom.value - ZOOM_STEP, effectiveScreenWidth() / 2f, effectiveScreenHeight() / 2f)
    }

    /**
     * Reset zoom to 1.0 (100%)
     */
    fun resetZoom() {
        _zoom.value = 1.0f
    }

    /**
     * Reset zoom to 100% and recenter the in-game viewport in the editor pane.
     * Equivalent to Photoshop's `Ctrl+1`.
     */
    fun resetView() {
        _zoom.value = 1.0f
        recenter()
    }

    /**
     * Move pan so the in-game viewport (0,0)–(VIEWPORT_WIDTH, VIEWPORT_HEIGHT)
     * is centred in the current editor pane, leaving zoom untouched.
     */
    fun recenter() {
        val screenW = effectiveScreenWidth()
        val screenH = effectiveScreenHeight()
        val z = _zoom.value
        _panOffset.value = Offset(
            (screenW - VIEWPORT_WIDTH * z) / 2f,
            (screenH - VIEWPORT_HEIGHT * z) / 2f
        )
    }

    /**
     * Zoom and pan so the full in-game viewport is visible with [padding] px
     * of breathing room on the smaller axis. Mapped to Shift+1 / Ctrl+Shift+0.
     */
    fun fitToScreen(padding: Float = 40f) {
        val screenW = effectiveScreenWidth()
        val screenH = effectiveScreenHeight()
        if (screenW <= 0f || screenH <= 0f) return
        val zoomX = (screenW - 2f * padding) / VIEWPORT_WIDTH
        val zoomY = (screenH - 2f * padding) / VIEWPORT_HEIGHT
        val newZoom = minOf(zoomX, zoomY).coerceIn(MIN_ZOOM, MAX_ZOOM)
        _zoom.value = newZoom
        _panOffset.value = Offset(
            (screenW - VIEWPORT_WIDTH * newZoom) / 2f,
            (screenH - VIEWPORT_HEIGHT * newZoom) / 2f
        )
    }

    /**
     * Zoom and pan so the given canvas-space [bounds] rectangle fits in the
     * viewport. Used by "Fit Selection" (F key). Caller passes the union of
     * selected element bounds.
     */
    fun fitToBounds(bounds: Rect, padding: Float = 40f) {
        val screenW = effectiveScreenWidth()
        val screenH = effectiveScreenHeight()
        val w = bounds.width
        val h = bounds.height
        if (screenW <= 0f || screenH <= 0f || w <= 0f || h <= 0f) return
        val zoomX = (screenW - 2f * padding) / w
        val zoomY = (screenH - 2f * padding) / h
        val newZoom = minOf(zoomX, zoomY).coerceIn(MIN_ZOOM, MAX_ZOOM)
        _zoom.value = newZoom
        _panOffset.value = Offset(
            screenW / 2f - bounds.centerX * newZoom,
            screenH / 2f - bounds.centerY * newZoom
        )
    }

    /**
     * Fit-to-selection convenience: unions bounds of currently selected
     * elements and calls [fitToBounds]. Falls back to [fitToScreen] when
     * nothing is selected.
     */
    fun fitToSelection(padding: Float = 60f) {
        val sel = selection.selectedElements.value
        if (sel.isEmpty()) { fitToScreen(padding); return }
        val boundsList = sel.mapNotNull { _calculatedLayout.value[it]?.bounds }
        if (boundsList.isEmpty()) { fitToScreen(padding); return }
        val minX = boundsList.minOf { it.x }
        val minY = boundsList.minOf { it.y }
        val maxX = boundsList.maxOf { it.right }
        val maxY = boundsList.maxOf { it.bottom }
        fitToBounds(Rect(minX, minY, maxX - minX, maxY - minY), padding)
    }

    /**
     * Set pan offset (camera position), clamped to canvas bounds
     */
    fun setPanOffset(offset: Offset, screenWidth: Float = effectiveScreenWidth(), screenHeight: Float = effectiveScreenHeight()) {
        _panOffset.value = clampPanOffset(offset, screenWidth, screenHeight)
    }

    /**
     * Set zoom and pan without clamping. Used by the Composer preview panel
     * where the viewport is much smaller than the main canvas and needs
     * zoom values below [MIN_ZOOM] to fit content.
     */
    fun setViewportTransform(zoom: Float, pan: Offset) {
        _zoom.value = zoom
        _panOffset.value = pan
    }

    /**
     * Pan by delta offset, clamped to canvas bounds. Defaults to the actual
     * editor pane size measured via [setViewportSize] — without that, clamp
     * math was hardcoded to 1920×1080 and let users push content off-screen
     * whenever the editor was resized.
     */
    fun pan(delta: Offset, screenWidth: Float = effectiveScreenWidth(), screenHeight: Float = effectiveScreenHeight()) {
        val newOffset = _panOffset.value + delta
        _panOffset.value = clampPanOffset(newOffset, screenWidth, screenHeight)
    }

    /**
     * Clamp pan offset to keep canvas bounds visible.
     * Ensures user can't pan so far that the entire canvas is off-screen.
     */
    private fun clampPanOffset(offset: Offset, screenWidth: Float, screenHeight: Float): Offset {
        val zoom = _zoom.value

        // Calculate pan limits to keep at least 20% of canvas visible on screen
        // This prevents the user from losing the canvas entirely

        // How much of the canvas (in screen pixels) must remain visible
        val minVisibleX = screenWidth * 0.2f
        val minVisibleY = screenHeight * 0.2f

        // Maximum pan (panning right/down): canvas left edge can go to (screen right - minVisible)
        val maxPanX = -CANVAS_MIN_X * zoom + screenWidth - minVisibleX
        val maxPanY = -CANVAS_MIN_Y * zoom + screenHeight - minVisibleY

        // Minimum pan (panning left/up): canvas right edge must stay at least minVisible from left
        val minPanX = -CANVAS_MAX_X * zoom + minVisibleX
        val minPanY = -CANVAS_MAX_Y * zoom + minVisibleY

        // When zoomed out far enough, the entire canvas fits on screen
        // In this case, min > max, so we need to handle this gracefully
        val clampedX = if (minPanX <= maxPanX) {
            offset.x.coerceIn(minPanX, maxPanX)
        } else {
            // Canvas fits entirely - center it or allow free movement
            offset.x.coerceIn(maxPanX, minPanX)
        }

        val clampedY = if (minPanY <= maxPanY) {
            offset.y.coerceIn(minPanY, maxPanY)
        } else {
            // Canvas fits entirely - center it or allow free movement
            offset.y.coerceIn(maxPanY, minPanY)
        }

        return Offset(clampedX, clampedY)
    }

    /**
     * Reset pan to origin
     */
    fun resetPan() {
        _panOffset.value = Offset.Zero
    }

    // --- Keyboard Modifier State ---
    // Tracked at the editor level (onPreviewKeyEvent) so they work regardless of focus

    private val _spacePressed = mutableStateOf(false)
    val spacePressed: State<Boolean> = _spacePressed

    private val _shiftPressed = mutableStateOf(false)
    val shiftPressed: State<Boolean> = _shiftPressed

    fun setSpacePressed(pressed: Boolean) {
        _spacePressed.value = pressed
    }

    fun setShiftPressed(pressed: Boolean) {
        _shiftPressed.value = pressed
    }

    private val _altPressed = mutableStateOf(false)
    val altPressed: State<Boolean> = _altPressed

    fun setAltPressed(pressed: Boolean) {
        _altPressed.value = pressed
    }

    /**
     * Ctrl/Cmd state. Ctrl+left-drag pans the viewport (treated as a hand-
     * tool override) — matches the convention from Figma / Sketch. Tracked
     * at the editor level so it works regardless of focus.
     */
    private val _ctrlPressed = mutableStateOf(false)
    val ctrlPressed: State<Boolean> = _ctrlPressed

    fun setCtrlPressed(pressed: Boolean) {
        _ctrlPressed.value = pressed
    }

    // --- Grid ---

    private val _showGrid = mutableStateOf(true)
    val showGrid: State<Boolean> = _showGrid

    /**
     * Toggle grid visibility
     */
    fun toggleGrid() {
        _showGrid.value = !_showGrid.value
    }

    /**
     * Set grid visibility
     */
    fun setShowGrid(visible: Boolean) {
        _showGrid.value = visible
    }

    // --- Dark Canvas Mode ---

    private val _darkCanvas = mutableStateOf(false)
    val darkCanvas: State<Boolean> = _darkCanvas

    fun toggleDarkCanvas() {
        _darkCanvas.value = !_darkCanvas.value
    }

    fun setDarkCanvas(dark: Boolean) {
        _darkCanvas.value = dark
    }

    // --- Show Hidden Elements ---

    private val _showHiddenElements = mutableStateOf(true)
    val showHiddenElements: State<Boolean> = _showHiddenElements

    fun toggleShowHiddenElements() {
        _showHiddenElements.value = !_showHiddenElements.value
    }

    // --- Screenshot Reference Overlay ---

    private val _showScreenshot = mutableStateOf(false)
    val showScreenshot: State<Boolean> = _showScreenshot

    private val _screenshotOpacity = mutableStateOf(0.3f)
    val screenshotOpacity: State<Float> = _screenshotOpacity

    private val _screenshotMode = mutableStateOf(ScreenshotMode.NO_HUD)
    val screenshotMode: State<ScreenshotMode> = _screenshotMode

    /**
     * Toggle screenshot reference overlay visibility.
     * Hotkey: B
     */
    fun toggleScreenshot() {
        _showScreenshot.value = !_showScreenshot.value
    }

    fun setShowScreenshot(visible: Boolean) {
        _showScreenshot.value = visible
    }

    /**
     * Set screenshot overlay opacity (0.0 to 1.0).
     */
    fun setScreenshotOpacity(opacity: Float) {
        _screenshotOpacity.value = opacity.coerceIn(0f, 1f)
    }

    /**
     * Cycle to the next screenshot mode (HUD / NO_HUD).
     * Hotkey: Shift+B
     */
    fun cycleScreenshotMode() {
        _screenshotMode.value = _screenshotMode.value.next()
    }

    fun setScreenshotMode(mode: ScreenshotMode) {
        _screenshotMode.value = mode
    }

    // --- Snap Guides ---

    private val _snapGuidesEnabled = mutableStateOf(true)
    val snapGuidesEnabled: State<Boolean> = _snapGuidesEnabled

    /** Rulers visible? Toggles the 24-dp top/left ruler strips in [CanvasView]. */
    private val _rulersVisible = mutableStateOf(true)
    val rulersVisible: State<Boolean> = _rulersVisible

    fun toggleRulers() {
        _rulersVisible.value = !_rulersVisible.value
        reportStatus(if (_rulersVisible.value) "Rulers shown" else "Rulers hidden")
    }

    /** Snap emitted positions to integer pixels (no sub-pixel drift). */
    private val _pixelSnapEnabled = mutableStateOf(false)
    val pixelSnapEnabled: State<Boolean> = _pixelSnapEnabled

    fun togglePixelSnap() {
        _pixelSnapEnabled.value = !_pixelSnapEnabled.value
        reportStatus(if (_pixelSnapEnabled.value) "Pixel snap on" else "Pixel snap off")
    }

    /**
     * User-placed guides for this document. Persisted in sidecar metadata —
     * not in the .ui file. Rendered as full-canvas magenta lines + acts as
     * snap targets when [snapGuidesEnabled] is on.
     */
    val customGuides: CanvasGuides = CanvasGuides()

    private val _activeSnapGuides = mutableStateOf<List<SnapGuide>>(emptyList())
    val activeSnapGuides: State<List<SnapGuide>> = _activeSnapGuides

    /** Raw (un-snapped) drag offset — _dragOffset becomes the snapped value. */
    private val _rawDragOffset = mutableStateOf(Offset.Zero)

    /** Cached snap targets (computed once at drag start). */
    private var _snapTargetBounds: List<Rect> = emptyList()

    /**
     * Toggle snap alignment guides on/off.
     * Hotkey: S
     */
    fun toggleSnapGuides() {
        _snapGuidesEnabled.value = !_snapGuidesEnabled.value
        reportStatus(if (_snapGuidesEnabled.value) "Snap guides enabled" else "Snap guides disabled")
    }

    /**
     * Eyedropper sample at canvas-screen position [x],[y]. Walks the tree
     * top-down (front-most first) and returns the first hex colour found
     * either on `Background` or `Background.Color` of the topmost element
     * under the cursor. Returns `null` if nothing addressable sits there.
     *
     * Not a true pixel read against the rendered ImageBitmap — those bytes
     * aren't cached cheaply across paints. Property-derived sampling gives
     * the user the *source* colour (which is what you usually want to copy
     * to another widget) without round-tripping through a screenshot.
     */
    fun sampleColorAtScreen(x: Float, y: Float): String? {
        val element = findElementAt(x, y) ?: return null
        var current: UIElement? = element
        while (current != null) {
            val color = colorFrom(current.getProperty("Background"))
            if (color != null) return color
            current = parentOf(current)
        }
        return null
    }

    private fun parentOf(child: UIElement): UIElement? {
        val root = _rootElement.value ?: return null
        var found: UIElement? = null
        root.visitDescendants { el ->
            if (el.children.any { it === child }) found = el
        }
        return found
    }

    private fun colorFrom(value: PropertyValue?): String? {
        return when (value) {
            is PropertyValue.Color -> value.hex.lowercase()
            is PropertyValue.Tuple -> value.values.values
                .asSequence()
                .mapNotNull { colorFrom(it) }
                .firstOrNull()
            else -> null
        }
    }

    /**
     * Walk the tree once to collect bounds of snap-eligible elements.
     * Called at drag start to cache targets for the duration of the drag.
     * Excludes: root, selected elements, descendants of selected, hidden, locked.
     */
    fun prepareSnapTargets() {
        val root = _rootElement.value ?: return
        val selectedSet = selection.selectedElements.value
        val selectedIds = selectedSet.mapNotNull { it.id }.toSet()
        val descendantIds = selectedSet.flatMap { collectDescendantIds(it) }.toSet()

        val targets = mutableListOf<Rect>()
        root.visitDescendants { element ->
            val isRoot = element === root
            val isSelected = element in selectedSet ||
                    (element.id != null && element.id in selectedIds)
            val isDescendant = element.id?.value in descendantIds
            if (!isRoot && !isSelected && !isDescendant &&
                element.metadata.visible && !element.metadata.locked) {
                val bounds = _calculatedLayout.value[element]?.bounds
                if (bounds != null) {
                    targets.add(bounds)
                }
            }
        }
        _snapTargetBounds = targets
    }

    /**
     * Clear all snap-related transient state.
     */
    private fun clearSnapState() {
        _activeSnapGuides.value = emptyList()
        _rawDragOffset.value = Offset.Zero
        _snapTargetBounds = emptyList()
    }

    // --- Text Editing ---

    private val _textEditingElement = mutableStateOf<UIElement?>(null)
    val textEditingElement: State<UIElement?> = _textEditingElement

    /**
     * Check if an element supports inline text editing.
     */
    fun hasEditableText(element: UIElement): Boolean {
        val info = ElementTypeRegistry.getOrDefault(element.type.value)
        return ElementCapability.TEXT_EDITABLE in info.capabilities &&
                element.getProperty("Text") != null
    }

    /**
     * Start inline text editing for an element.
     * Returns the current text value if editing can start, null otherwise.
     */
    fun startTextEditing(element: UIElement): String? {
        if (!hasEditableText(element)) return null
        val currentText = (element.getProperty("Text") as? PropertyValue.Text)?.value ?: ""
        _textEditingElement.value = element
        return currentText
    }

    /**
     * Cancel text editing without saving changes.
     */
    fun cancelTextEditing() {
        _textEditingElement.value = null
    }

    /**
     * Commit text editing and update the element's text property.
     */
    fun commitTextEditing(newText: String) {
        val element = _textEditingElement.value ?: return
        _textEditingElement.value = null

        // Update the element's Text property
        updateElementProperty(element, "Text", PropertyValue.Text(newText))

        val name = element.id?.value ?: element.type.value
        reportStatus("Updated text on $name")
    }

    /**
     * Check if we're currently editing text.
     */
    fun isTextEditing(): Boolean = _textEditingElement.value != null

    // --- Undo/Redo ---

    /**
     * Execute a command with undo support.
     * @param command The command to execute
     * @param allowMerge Whether to allow merging with previous command
     * @return true if the command was executed successfully
     */
    /**
     * Optional callback fired once for every successful [executeCommand].
     * `KyuubiSoftHytaleUIEditorContent` uses this to register an `UndoableAction` with the
     * IntelliJ platform undo stack so that the IDE's `Edit › Undo` menu and
     * the canvas Hotkey Ctrl+Z share the same source-of-truth (the canvas's
     * own undo manager). Null when running headless or in tests.
     */
    var onCommandExecuted: (() -> Unit)? = null

    fun executeCommand(command: DocumentCommand, allowMerge: Boolean = true): Boolean {
        val root = _rootElement.value ?: return false
        val newRoot = undoManager.execute(command, root, allowMerge)
        if (newRoot != null) {
            commitTreeEdit(newRoot)
            invalidateLayout()
            // Update selection to point to elements in new tree
            updateSelectionAfterTreeChange()
            // Record deltas for ReplaceElementCommand (Composer, ID changes)
            // Other command types record deltas at their call sites.
            if (command is ReplaceElementCommand) {
                recordDeltasForReplace(command)
            }
            // Report status
            onStatusChange?.invoke(command.description)
            onCommandExecuted?.invoke()
            return true
        }
        return false
    }

    /**
     * Diff old vs new element from a ReplaceElementCommand and record
     * individual property deltas so the export pipeline writes changes to file.
     */
    private fun recordDeltasForReplace(command: ReplaceElementCommand) {
        val tracker = _editDeltaTracker ?: return

        // Detect ID changes (rename) and record a RenameElement delta
        val oldId = command.oldElement.id
        val newId = command.newElement.id
        if (oldId != null && newId != null && oldId != newId) {
            tracker.record(EditDeltaTracker.EditDelta.RenameElement(oldId = oldId, newId = newId))
        }

        // Use the new element's ID for property deltas; fall back to old if new has none
        val elementId = newId ?: oldId ?: return

        val oldProps = command.oldElement.properties
        val newProps = command.newElement.properties

        // Record set/changed properties
        for ((name, value) in newProps.entries()) {
            val oldValue = oldProps[name]
            if (oldValue != value) {
                tracker.record(EditDeltaTracker.EditDelta.SetProperty(
                    elementId = elementId,
                    propertyName = name.value,
                    value = value
                ))
            }
        }

        // Record removed properties
        for (name in oldProps.keys()) {
            if (newProps[name] == null) {
                tracker.record(EditDeltaTracker.EditDelta.RemoveProperty(
                    elementId = elementId,
                    propertyName = name.value
                ))
            }
        }
    }

    /**
     * Undo the last command.
     * @return true if undo was successful
     */
    fun undo(): Boolean {
        val root = _rootElement.value ?: return false
        // Get description before undo (it will be moved to redo stack)
        val description = undoManager.undoDescription.value
        val newRoot = undoManager.undo(root)
        if (newRoot != null) {
            commitTreeEdit(newRoot)
            invalidateLayout()
            // Keep selection but update references to point to elements in new tree
            updateSelectionAfterTreeChange()
            // Report status
            description?.let { onStatusChange?.invoke("Undo: $it") }
            return true
        }
        return false
    }

    /**
     * Redo the last undone command.
     * @return true if redo was successful
     */
    fun redo(): Boolean {
        val root = _rootElement.value ?: return false
        // Get description before redo (it will be moved to undo stack)
        val description = undoManager.redoDescription.value
        val newRoot = undoManager.redo(root)
        if (newRoot != null) {
            commitTreeEdit(newRoot)
            invalidateLayout()
            // Keep selection but update references to point to elements in new tree
            updateSelectionAfterTreeChange()
            // Report status
            description?.let { onStatusChange?.invoke("Redo: $it") }
            return true
        }
        return false
    }

    private fun updateSelectionAfterTreeChange() {
        val root = _rootElement.value ?: return
        selection.updateAfterTreeChange(root)
    }

    // --- Selection (delegated to SelectionManager) ---

    val selectedElements: State<Set<UIElement>> get() = selection.selectedElements

    // --- Drag State (for performant dragging without tree recreation) ---

    /**
     * Offset applied to selected elements during active drag.
     * This avoids recreating the tree on every mouse movement.
     * Reset to Zero when drag ends and tree is committed.
     */
    private val _dragOffset = mutableStateOf(Offset.Zero)
    val dragOffset: State<Offset> = _dragOffset

    /**
     * Whether a drag operation is currently in progress.
     * When true, rendering applies dragOffset to selected elements.
     */
    private val _isDragging = mutableStateOf(false)
    val isDragging: State<Boolean> = _isDragging

    /**
     * Set of element IDs that are descendants of selected elements during drag.
     * Pre-computed once when drag starts or selection changes to avoid O(N^2) tree walks.
     */
    private val _dragDescendantIds: Set<String> by derivedStateOf {
        if (_isDragging.value) {
            selection.selectedElements.value.flatMap { collectDescendantIds(it) }.toSet()
        } else {
            emptySet()
        }
    }

    /**
     * Computed drag preview anchor for single-selected element during drag.
     * Returns null when not dragging or when multi-selecting.
     */
    val dragPreviewAnchor: State<AnchorValue?> = derivedStateOf {
        if (!_isDragging.value) return@derivedStateOf null
        val selected = selection.selectedElements.value
        if (selected.size != 1) return@derivedStateOf null

        val element = selected.first()
        val anchorProp = element.getProperty("Anchor") as? PropertyValue.Anchor
            ?: return@derivedStateOf null

        val parent = findParent(element)
        val parentBounds = parent?.let { getBounds(it)?.bounds }
        calculateMovedAnchor(anchorProp.anchor, _dragOffset.value, parentBounds)
    }

    // --- Resize Drag State (for performant resizing without tree recreation) ---

    /**
     * Accumulated resize delta during active resize drag.
     */
    private val _resizeDragDelta = mutableStateOf(Offset.Zero)
    val resizeDragDelta: State<Offset> = _resizeDragDelta

    /**
     * Whether a resize operation is currently in progress.
     */
    private val _isResizing = mutableStateOf(false)
    val isResizing: State<Boolean> = _isResizing

    /**
     * The resize handle being dragged (for calculating visual bounds).
     */
    private val _resizeHandle = mutableStateOf<ResizeHandle?>(null)
    val resizeHandle: State<ResizeHandle?> = _resizeHandle

    /**
     * The element being resized (for calculating visual bounds).
     */
    private val _resizeElement = mutableStateOf<UIElement?>(null)
    val resizeElement: State<UIElement?> = _resizeElement

    // --- Marquee (rubber-band) selection ---
    //
    // Drag in an empty area of the canvas paints a translucent rectangle;
    // release selects every element whose layout-bounds intersect that
    // rectangle. Shift-drag adds to the current selection instead of
    // replacing it. The bounds are stored in canvas (not screen) space so
    // pan/zoom mid-drag wouldn't change which elements end up inside.

    private val _marqueeStart = mutableStateOf<Offset?>(null)
    val marqueeStart: State<Offset?> = _marqueeStart

    private val _marqueeEnd = mutableStateOf<Offset?>(null)
    val marqueeEnd: State<Offset?> = _marqueeEnd

    /** Current marquee rectangle in canvas coordinates, or null when inactive. */
    val marqueeRect: Rect?
        get() {
            val s = _marqueeStart.value ?: return null
            val e = _marqueeEnd.value ?: return null
            val l = minOf(s.x, e.x)
            val t = minOf(s.y, e.y)
            val r = maxOf(s.x, e.x)
            val b = maxOf(s.y, e.y)
            return Rect.fromEdges(l, t, r, b)
        }

    /** Begin a marquee at canvas-space [canvasX], [canvasY]. */
    fun beginMarquee(canvasX: Float, canvasY: Float) {
        _marqueeStart.value = Offset(canvasX, canvasY)
        _marqueeEnd.value = Offset(canvasX, canvasY)
    }

    /** Update the marquee's moving corner. */
    fun updateMarquee(canvasX: Float, canvasY: Float) {
        if (_marqueeStart.value == null) return
        _marqueeEnd.value = Offset(canvasX, canvasY)
    }

    /**
     * Commit the marquee: select every direct-or-deeper descendant of the
     * root whose bounds intersect the marquee. With [additive] = true the
     * new hits are added to the existing selection (Shift+drag).
     */
    fun finishMarquee(additive: Boolean) {
        val rect = marqueeRect
        _marqueeStart.value = null
        _marqueeEnd.value = null
        if (rect == null) return
        selectInRect(rect, additive)
    }

    /** Abandon the marquee without changing selection (Escape). */
    fun cancelMarquee() {
        _marqueeStart.value = null
        _marqueeEnd.value = null
    }

    /**
     * Select every visible, non-locked element whose layout-bounds
     * intersect [canvasRect]. The root is never selected — it is not
     * canvas-addressable.
     */
    fun selectInRect(canvasRect: Rect, additive: Boolean) {
        val root = _rootElement.value ?: return
        val hits = mutableSetOf<UIElement>()
        fun walk(el: UIElement) {
            if (el !== root) {
                val b = _calculatedLayout.value[el]?.bounds
                if (b != null && b.intersects(canvasRect) && el.metadata.visible && !el.metadata.locked) {
                    hits += el
                }
            }
            el.children.forEach(::walk)
        }
        walk(root)

        if (additive) selection.setSelection(selection.selectedElements.value + hits)
        else selection.setSelection(hits)
    }

    /**
     * Commit the current drag operation to the element tree.
     * Called when drag ends - applies the accumulated drag offset to the actual elements.
     * This is when tree recreation and layout recalculation happen (once, not per-frame).
     */
    fun commitDrag() {
        if (!_isDragging.value || _dragOffset.value == Offset.Zero) {
            cancelDrag()
            return
        }

        val totalDelta = _dragOffset.value

        // Apply the accumulated drag to the tree (this does the expensive tree recreation once)
        applyDragToTree(totalDelta)

        // Reset drag state
        _isDragging.value = false
        _dragOffset.value = Offset.Zero
        clearSnapState()
    }

    /**
     * Cancel the current drag operation without applying changes.
     */
    fun cancelDrag() {
        _isDragging.value = false
        _dragOffset.value = Offset.Zero
        clearSnapState()
    }

    /**
     * Commit the current resize operation to the element tree.
     * Called when resize drag ends - applies the accumulated resize delta.
     */
    fun commitResize(): UIElement? {
        if (!_isResizing.value || _resizeDragDelta.value == Offset.Zero) {
            cancelResize()
            return null
        }

        val element = _resizeElement.value ?: run { cancelResize(); return null }
        val handle = _resizeHandle.value ?: run { cancelResize(); return null }
        val totalDelta = _resizeDragDelta.value

        // Apply the accumulated resize to the tree
        val result = applyResizeToTree(element, handle, totalDelta)

        // Reset resize state
        cancelResize()

        return result
    }

    /**
     * Cancel the current resize operation without applying changes.
     */
    fun cancelResize() {
        _isResizing.value = false
        _resizeDragDelta.value = Offset.Zero
        _resizeHandle.value = null
        _resizeElement.value = null
    }

    /**
     * Apply resize to tree and recalculate layout (called once at end of resize drag).
     */
    private fun applyResizeToTree(element: UIElement, handle: ResizeHandle, delta: Offset): UIElement? {
        if (_rootElement.value == null) return null

        val anchorProp = element.getProperty("Anchor")
        if (anchorProp !is PropertyValue.Anchor) return null

        val newAnchor = calculateResizedAnchor(anchorProp.anchor, handle, delta)

        // Record delta for export (DL-002)
        element.id?.let { elementId ->
            _editDeltaTracker?.record(EditDeltaTracker.EditDelta.MoveElement(
                elementId = elementId,
                newAnchor = PropertyValue.Anchor(newAnchor)
            ))
        }

        var newElement: UIElement? = null

        val newRoot = _rootElement.value!!.mapDescendants { el ->
            if (el == element || el.id == element.id) {
                val updated = el.setProperty("Anchor", PropertyValue.Anchor(newAnchor))
                newElement = updated
                updated
            } else {
                el
            }
        }

        commitTreeEdit(newRoot)

        newElement?.let { updated ->
            selection.setSelection(
                selection.selectedElements.value
                    .filter { it != element && it.id != element.id }
                    .toSet() + updated
            )
        }

        invalidateLayout()
        return newElement
    }

    /**
     * Apply drag offset to tree and recalculate layout (called once at end of drag).
     * Skips locked and layout-managed elements.
     */
    private fun applyDragToTree(delta: Offset) {
        val selectedSet = selection.selectedElements.value
        if (selectedSet.isEmpty() || _rootElement.value == null) return

        val selectedIds = selectedSet.mapNotNull { it.id }.toSet()
        val newSelectedElements = mutableSetOf<UIElement>()

        val rootElement = _rootElement.value!!

        val newRoot = rootElement.mapDescendants { element ->
            val isSelected = element in selectedSet ||
                    (element.id != null && element.id in selectedIds)

            val isRoot = element === rootElement

            if (isSelected && !element.metadata.locked && !isRoot) {
                val anchorProp = element.getProperty("Anchor")
                if (anchorProp !is PropertyValue.Anchor) {
                    newSelectedElements.add(element)
                    return@mapDescendants element
                }

                val parent = findParent(element)
                val pBounds = if (parent != null) getBounds(parent)?.bounds else null
                val newAnchor = calculateMovedAnchor(anchorProp.anchor, delta, pBounds)

                // Record delta for export (DL-002)
                element.id?.let { elementId ->
                    _editDeltaTracker?.record(EditDeltaTracker.EditDelta.MoveElement(
                        elementId = elementId,
                        newAnchor = PropertyValue.Anchor(newAnchor)
                    ))
                }

                val newElement = element.setProperty("Anchor", PropertyValue.Anchor(newAnchor))
                newSelectedElements.add(newElement)
                newElement
            } else {
                if (isSelected) newSelectedElements.add(element)
                element
            }
        }

        commitTreeEdit(newRoot)
        selection.setSelection(newSelectedElements)
        invalidateLayout()
    }

    /**
     * Recursively collect all descendant element IDs (not including the element itself).
     */
    private fun collectDescendantIds(element: UIElement): Set<String> {
        val ids = mutableSetOf<String>()
        element.visitDescendants { descendant ->
            if (descendant !== element) {
                descendant.id?.let { ids.add(it.value) }
            }
        }
        return ids
    }

    fun selectElement(element: UIElement) = selection.select(element)
    fun addToSelection(element: UIElement) = selection.addToSelection(element)
    fun removeFromSelection(element: UIElement) = selection.removeFromSelection(element)
    fun clearSelection() = selection.clearSelection()


    fun isSelected(element: UIElement): Boolean = selection.isSelected(element)
    fun isLocked(element: UIElement): Boolean = selection.isLocked(element)

    /**
     * Move selected elements by delta offset with undo support.
     * Updates the Anchor property of each selected element.
     * Skips locked and layout-managed elements.
     *
     * @param delta The offset to move by
     * @param recordUndo Whether to record for undo (default: true)
     * @param allowMerge Whether to merge with previous move command (default: true)
     */
    fun moveSelectedElements(delta: Offset, recordUndo: Boolean = true, allowMerge: Boolean = true) {
        if (selection.selectedElements.value.isEmpty() || _rootElement.value == null) return

        if (recordUndo) {
            val root = _rootElement.value!!
            val selectedSet = selection.selectedElements.value
            // Build set of selected IDs for lookup
            val selectedIds = selectedSet.mapNotNull { it.id }.toSet()

            // Find the current version of selected elements in the tree
            // Excluding locked and root elements (layout-managed can move on free axis)
            val currentSelectedElements = mutableListOf<UIElement>()
            root.visitDescendants { element ->
                val isSelected = element in selectedSet ||
                        (element.id != null && element.id in selectedIds)
                val isRoot = element === root
                if (isSelected && !element.metadata.locked && !isRoot) {
                    currentSelectedElements.add(element)
                }
            }

            if (currentSelectedElements.isEmpty()) return

            // Build commands for all selected elements (using current tree references)
            val commands = currentSelectedElements.mapNotNull { element ->
                val anchorProp = element.getProperty("Anchor")
                if (anchorProp !is PropertyValue.Anchor) return@mapNotNull null
                val currentAnchor = anchorProp.anchor

                val parent = findParent(element)
                val pBounds = if (parent != null) getBounds(parent)?.bounds else null
                val newAnchor = calculateMovedAnchor(currentAnchor, delta, pBounds)
                MoveElementCommand.forElement(element, anchorProp, PropertyValue.Anchor(newAnchor))
            }

            if (commands.isEmpty()) return

            // Execute as composite command if multiple, otherwise single
            val command = if (commands.size == 1) {
                commands.first()
            } else {
                CompositeCommand(commands, "Move ${commands.size} elements")
            }

            if (executeCommand(command, allowMerge)) {
                // Record deltas for export so keyboard moves persist to file
                for (element in currentSelectedElements) {
                    val anchorProp = element.getProperty("Anchor")
                    if (anchorProp !is PropertyValue.Anchor) continue
                    val currentAnchor = anchorProp.anchor
                    val parent = findParent(element)
                    val pBounds = if (parent != null) getBounds(parent)?.bounds else null
                    val newAnchor = calculateMovedAnchor(currentAnchor, delta, pBounds)
                    element.id?.let { elementId ->
                        _editDeltaTracker?.record(EditDeltaTracker.EditDelta.MoveElement(
                            elementId = elementId,
                            newAnchor = PropertyValue.Anchor(newAnchor)
                        ))
                    }
                }
            }
        } else {
            // During drag: check if ALL selected elements are locked
            val allLocked = selection.selectedElements.value.all { it.metadata.locked }
            if (allLocked) return

            // Update visual offset (no tree modifications) — O(1)
            _isDragging.value = true
            _rawDragOffset.value = _rawDragOffset.value + delta

            // Apply snap (if enabled and Alt not pressed)
            if (_snapGuidesEnabled.value && !_altPressed.value && _snapTargetBounds.isNotEmpty()) {
                val selectedBounds = selection.selectedElements.value.mapNotNull {
                    _calculatedLayout.value[it]?.bounds
                }
                val bbox = boundingBoxOf(selectedBounds)
                if (bbox != null) {
                    val movedBBox = bbox.offset(_rawDragOffset.value.x, _rawDragOffset.value.y)
                    // Snap threshold is given in canvas coordinates, but the
                    // user's perception is screen-pixel-based. At zoom 5x the
                    // default 5px threshold becomes 25 screen-px of "stickiness",
                    // and at zoom 0.3x it becomes ~1.5px (almost unreachable).
                    // Divide by zoom so the on-screen feel stays consistent.
                    val scaledThreshold = SNAP_THRESHOLD / _zoom.value.coerceAtLeast(0.01f)
                    val baseResult = calculateSnap(
                        movingBounds = movedBBox,
                        targetBounds = _snapTargetBounds,
                        threshold = scaledThreshold,
                        customVertical = customGuides.verticals(),
                        customHorizontal = customGuides.horizontals(),
                    )
                    // Equal-distribution only kicks in if pure edge-snap on
                    // an axis didn't already win — otherwise the user-visible
                    // alignment guide is more useful than an even-spacing
                    // adjustment.
                    val eqX = if (baseResult.snapDelta.x == 0f)
                        equalDistributionSnapX(movedBBox, _snapTargetBounds, scaledThreshold)
                    else SnapResult.NONE
                    val eqY = if (baseResult.snapDelta.y == 0f)
                        equalDistributionSnapY(movedBBox, _snapTargetBounds, scaledThreshold)
                    else SnapResult.NONE
                    val finalDelta = Offset(
                        baseResult.snapDelta.x + eqX.snapDelta.x,
                        baseResult.snapDelta.y + eqY.snapDelta.y,
                    )
                    _activeSnapGuides.value = baseResult.guides + eqX.guides + eqY.guides
                    val composed = _rawDragOffset.value + finalDelta
                    _dragOffset.value = Offset(
                        pixelSnap(composed.x, _pixelSnapEnabled.value),
                        pixelSnap(composed.y, _pixelSnapEnabled.value),
                    )
                } else {
                    _activeSnapGuides.value = emptyList()
                    _dragOffset.value = _rawDragOffset.value
                }
            } else {
                _activeSnapGuides.value = emptyList()
                _dragOffset.value = _rawDragOffset.value
            }
        }
    }

    /**
     * Record the cumulative move operation for undo after drag ends.
     * The elements have already been moved directly - this just records the undo command.
     *
     * @param totalDelta The total movement that was applied during the drag
     */
    fun recordMoveUndo(totalDelta: Offset) {
        if (selection.selectedElements.value.isEmpty() || _rootElement.value == null) return
        if (totalDelta == Offset.Zero) return

        val root = _rootElement.value!!
        val selectedSet = selection.selectedElements.value
        val selectedIds = selectedSet.mapNotNull { it.id }.toSet()

        // Find current elements and calculate what their OLD anchors were (before the drag)
        val commands = mutableListOf<DocumentCommand>()
        root.visitDescendants { element ->
            val isSelected = element in selectedSet ||
                    (element.id != null && element.id in selectedIds)
            val isRoot = element === root
            if (isSelected && !element.metadata.locked && !isRoot) {
                val currentAnchorProp = element.getProperty("Anchor")
                if (currentAnchorProp is PropertyValue.Anchor) {
                    // Calculate what the anchor was BEFORE the move (reverse the delta)
                    val parent = findParent(element)
                    val pBounds = if (parent != null) getBounds(parent)?.bounds else null
                    val oldAnchor = calculateMovedAnchor(currentAnchorProp.anchor, Offset(-totalDelta.x, -totalDelta.y), pBounds)
                    commands.add(
                        MoveElementCommand.forElement(
                            element,
                            PropertyValue.Anchor(oldAnchor), // Old value
                            currentAnchorProp // New value (current)
                        )
                    )
                }
            }
        }

        if (commands.isEmpty()) return

        // Create the command - it won't re-apply (elements already moved)
        // but will be recorded for undo
        val command = if (commands.size == 1) {
            commands.first()
        } else {
            CompositeCommand(commands, "Move ${commands.size} elements")
        }

        // Push to undo stack without executing (elements already in correct position)
        undoManager.pushWithoutExecute(command)
        onStatusChange?.invoke(command.description)
        onCommandExecuted?.invoke()
    }

    /**
     * Record the cumulative resize operation for undo after drag ends.
     * The element has already been resized directly - this just records the undo command.
     *
     * @param originalElement The element reference from before the drag started
     * @param handle The resize handle that was dragged
     * @param totalDelta The total resize delta that was applied during the drag
     */
    fun recordResizeUndo(originalElement: UIElement, handle: ResizeHandle, totalDelta: Offset) {
        if (_rootElement.value == null) return
        if (totalDelta == Offset.Zero) return

        // Find the current element in the tree
        val currentElement = originalElement.id?.let { id ->
            _rootElement.value?.findDescendantById(id)
        } ?: return

        val currentAnchorProp = currentElement.getProperty("Anchor")
        if (currentAnchorProp !is PropertyValue.Anchor) return

        // Calculate what the anchor was BEFORE the resize (reverse the delta)
        val oldAnchor = calculateResizedAnchor(currentAnchorProp.anchor, handle, Offset(-totalDelta.x, -totalDelta.y))
        val command = ResizeElementCommand.forElement(
            currentElement,
            PropertyValue.Anchor(oldAnchor), // Old value
            currentAnchorProp // New value (current)
        )

        // Push to undo stack without executing (element already in correct position)
        undoManager.pushWithoutExecute(command)
        onStatusChange?.invoke(command.description)
        onCommandExecuted?.invoke()
    }

    // calculateMovedAnchor → see AnchorMath.kt (top-level function)

    /**
     * Update a property on a specific element with undo support.
     * Used by the property editor for real-time updates.
     * Returns the new element reference (since UIElement is immutable).
     *
     * @param element The element to update
     * @param propertyName The property to change
     * @param value The new value
     * @param recordUndo Whether to record this change for undo (default: true)
     * @param allowMerge Whether to allow merging with previous command (default: true)
     */
    fun updateElementProperty(
        element: UIElement,
        propertyName: String,
        value: PropertyValue,
        recordUndo: Boolean = true,
        allowMerge: Boolean = true
    ): UIElement? {
        if (_rootElement.value == null) return null

        val oldValue = element.getProperty(propertyName)

        // If recording undo, use command system
        if (recordUndo) {
            val command = SetPropertyCommand.forElement(element, propertyName, oldValue, value)
            if (!executeCommand(command, allowMerge)) {
                return null
            }

            // Record delta after successful command execution
            element.id?.let { elementId ->
                _editDeltaTracker?.record(EditDeltaTracker.EditDelta.SetProperty(
                    elementId = elementId,
                    propertyName = propertyName,
                    value = value
                ))
            }

            // Find the updated element in the new tree
            return findElementInTree(element)
        }

        // Direct update without undo tracking (for internal use)
        return updateElementPropertyDirect(element, propertyName, value)
    }

    /**
     * Update a property directly without undo tracking.
     * Used internally or for transient changes that shouldn't be undoable.
     */
    private fun updateElementPropertyDirect(
        element: UIElement,
        propertyName: String,
        value: PropertyValue
    ): UIElement? {
        if (_rootElement.value == null) return null

        var newElement: UIElement? = null

        // Update the root element tree
        val newRoot = _rootElement.value!!.mapDescendants { el ->
            if (el == element) {
                val updated = el.setProperty(propertyName, value)
                newElement = updated
                updated
            } else {
                el
            }
        }

        // Update root and selection
        commitTreeEdit(newRoot)

        // Update selection to point to new element instance
        newElement?.let { updated ->
            if (element in selection.selectedElements.value) {
                selection.setSelection(selection.selectedElements.value
                    .filter { it != element }
                    .toSet() + updated)
            }
        }

        invalidateLayout()
        return newElement
    }

    /**
     * Remove a property from a specific element with undo support.
     * Used by the schema-driven property inspector.
     * Returns the new element reference (since UIElement is immutable).
     *
     * @param element The element to update
     * @param propertyName The property to remove
     * @param recordUndo Whether to record this change for undo (default: true)
     */
    fun removeElementProperty(
        element: UIElement,
        propertyName: String,
        recordUndo: Boolean = true
    ): UIElement? {
        if (_rootElement.value == null) return null

        val oldValue = element.getProperty(propertyName) ?: return null // Nothing to remove

        // If recording undo, use command system
        if (recordUndo) {
            val command = RemovePropertyCommand.forElement(element, propertyName, oldValue)
            if (!executeCommand(command, allowMerge = false)) return null

            // Record delta after successful command execution
            element.id?.let { elementId ->
                _editDeltaTracker?.record(EditDeltaTracker.EditDelta.RemoveProperty(
                    elementId = elementId,
                    propertyName = propertyName
                ))
            }

            // Find the updated element in the new tree
            val name = element.id?.value ?: element.type.value
            reportStatus("Removed $propertyName from $name")
            return findElementInTree(element)
        }

        // Direct removal without undo tracking
        return removeElementPropertyDirect(element, propertyName)
    }

    /**
     * Remove a property directly without undo tracking.
     */
    private fun removeElementPropertyDirect(
        element: UIElement,
        propertyName: String
    ): UIElement? {
        if (_rootElement.value == null) return null

        var newElement: UIElement? = null

        val newRoot = _rootElement.value!!.mapDescendants { el ->
            if (el == element) {
                val updated = el.removeProperty(PropertyName(propertyName))
                newElement = updated
                updated
            } else {
                el
            }
        }

        commitTreeEdit(newRoot)

        newElement?.let { updated ->
            if (element in selection.selectedElements.value) {
                selection.setSelection(selection.selectedElements.value
                    .filter { it != element }
                    .toSet() + updated)
            }
        }

        invalidateLayout()
        return newElement
    }

    /**
     * Update the metadata of a specific element without undo tracking.
     * Metadata is editor-only state (not exported to .ui files),
     * so undo is intentionally skipped.
     *
     * @param element The element to update
     * @param transform Function to produce the new metadata from the current metadata
     * @return The updated element in the tree, or null if not found
     */
    fun updateElementMetadata(
        element: UIElement,
        transform: (ElementMetadata) -> ElementMetadata
    ): UIElement? {
        if (_rootElement.value == null) return null

        var newElement: UIElement? = null

        val newRoot = _rootElement.value!!.mapDescendants { el ->
            if (el == element || (element.id != null && el.id == element.id)) {
                val updated = el.copy(metadata = transform(el.metadata))
                newElement = updated
                updated
            } else {
                el
            }
        }

        if (newElement != null) {
            // Use commitTreeEdit so the sidecar save flow picks up the change
            commitTreeEdit(newRoot)

            // Update selection to point to new element instance
            val updated: UIElement = newElement
            if (element in selection.selectedElements.value || (element.id != null && selection.selectedElements.value.any { it.id == element.id })) {
                selection.setSelection(selection.selectedElements.value
                    .filter { it != element && it.id != element.id }
                    .toSet() + updated)
            }

            invalidateLayout()
        }

        return newElement
    }

    /**
     * Replace an element in the tree with a new version.
     * Used to apply changes from an external editor.
     *
     * @param oldElement The element to replace (matched by ID)
     * @param newElement The new element to replace with
     * @return The new element in the updated tree, or null if replacement failed
     */
    fun replaceElement(oldElement: UIElement, newElement: UIElement): UIElement? {
        if (_rootElement.value == null) return null

        // Match by ID if available, otherwise by reference
        val oldId = oldElement.id

        var result: UIElement? = null

        val newRoot = _rootElement.value!!.mapDescendants { el ->
            val isMatch = if (oldId != null) {
                el.id == oldId
            } else {
                el == oldElement
            }

            if (isMatch) {
                result = newElement
                newElement
            } else {
                el
            }
        }

        if (result != null) {
            commitTreeEdit(newRoot)

            // Update selection to point to new element
            if (oldElement in selection.selectedElements.value || (oldId != null && selection.selectedElements.value.any { it.id == oldId })) {
                selection.setSelection(selection.selectedElements.value
                    .filter { it != oldElement && it.id != oldId }
                    .toSet() + newElement)
            }

            invalidateLayout()
            reportStatus("Updated ${newElement.displayName()}")
        }

        return result
    }

    /**
     * Find an element in the current tree by ID.
     * Returns the element from the current tree that matches the given element's ID.
     */
    private fun findElementInTree(element: UIElement): UIElement? {
        val root = _rootElement.value ?: return null
        val id = element.id ?: return null
        return root.findDescendantById(id)
    }

    // --- Layout Calculation ---

    private val _calculatedLayout = mutableStateOf<Map<UIElement, ElementBounds>>(emptyMap())
    val calculatedLayout: State<Map<UIElement, ElementBounds>> = _calculatedLayout

    /**
     * Recalculate layout for the current root element.
     * Called automatically when root element changes.
     */
    private fun invalidateLayout() {
        val root = _rootElement.value
        if (root != null) {
            _calculatedLayout.value = layoutEngine.calculateLayout(root, DEFAULT_VIEWPORT)
        } else {
            _calculatedLayout.value = emptyMap()
        }
    }

    /**
     * Get bounds for a specific element (returns null if not in layout).
     * During drag operations, applies drag offset to selected elements.
     */
    fun getBounds(element: UIElement): ElementBounds? {
        val baseBounds = _calculatedLayout.value[element] ?: return null

        // During move drag, offset selected elements and their descendants visually
        if (_isDragging.value && (isSelected(element) || element.id?.value in _dragDescendantIds)) {
            val offset = _dragOffset.value
            return baseBounds.copy(
                bounds = baseBounds.bounds.offset(offset.x, offset.y)
            )
        }

        // During resize drag, calculate visual bounds based on resize handle and delta
        if (_isResizing.value) {
            val resizeEl = _resizeElement.value
            val handle = _resizeHandle.value
            val delta = _resizeDragDelta.value
            if (resizeEl != null && handle != null && (element == resizeEl || element.id == resizeEl.id)) {
                val adjustedBounds = calculateResizedBounds(baseBounds.bounds, handle, delta)
                return baseBounds.copy(bounds = adjustedBounds)
            }
        }

        return baseBounds
    }

    /**
     * Get base layout bounds for an element without drag/resize offsets.
     * Falls back to ID-based lookup when identity lookup fails (stale references).
     * Use this for anchor recalculation during reparenting.
     */
    fun getBaseBounds(element: UIElement): ElementBounds? {
        // Fast path: identity-based lookup
        _calculatedLayout.value[element]?.let { return it }

        // Fallback: search by element ID (handles stale references from recomposition)
        val targetId = element.id ?: return null
        return _calculatedLayout.value.entries.firstOrNull { (_, bounds) ->
            bounds.elementId == targetId
        }?.value
    }

    // calculateResizedBounds → see AnchorMath.kt (top-level function)

    // --- Coordinate Transformations ---

    /**
     * Convert screen coordinates to canvas coordinates (accounting for zoom and pan)
     */
    fun screenToCanvas(screenX: Float, screenY: Float): Offset {
        val canvasX = (screenX - _panOffset.value.x) / _zoom.value
        val canvasY = (screenY - _panOffset.value.y) / _zoom.value
        return Offset(canvasX, canvasY)
    }

    /**
     * Convert canvas coordinates to screen coordinates (accounting for zoom and pan)
     */
    fun canvasToScreen(canvasX: Float, canvasY: Float): Offset {
        val screenX = canvasX * _zoom.value + _panOffset.value.x
        val screenY = canvasY * _zoom.value + _panOffset.value.y
        return Offset(screenX, screenY)
    }

    /**
     * Find element at screen coordinates (for click detection)
     * Returns the topmost element at the given position
     */
    fun findElementAt(screenX: Float, screenY: Float): UIElement? {
        val canvasPos = screenToCanvas(screenX, screenY)
        val layout = _calculatedLayout.value
        val root = _rootElement.value ?: return null

        // Search in reverse depth-first order (children before parents, later siblings before earlier)
        // This ensures elements drawn on top are selected first
        return findElementAtRecursive(root, canvasPos.x, canvasPos.y, layout)
    }

    /**
     * Recursively find element at position, checking children first (reverse depth-first).
     * Returns the deepest (topmost visually) element that contains the point.
     * Skips locked elements - clicks pass through to elements behind them.
     */
    private fun findElementAtRecursive(
        element: UIElement,
        x: Float,
        y: Float,
        layout: Map<UIElement, ElementBounds>
    ): UIElement? {
        // First check children in reverse order (later children are drawn on top)
        for (i in element.children.indices.reversed()) {
            val child = element.children[i]
            val found = findElementAtRecursive(child, x, y, layout)
            if (found != null) return found
        }

        // Then check this element
        // Skip if locked (clicks pass through) or if root (not selectable on canvas)
        if (element.metadata.locked) return null
        if (element === _rootElement.value) return null

        val bounds = layout[element]
        if (bounds != null && bounds.contains(x, y)) {
            return element
        }

        return null
    }

    /**
     * Find which resize handle (if any) is at the given screen coordinates.
     * Returns null if no handle is hit, or if no element is selected.
     * Skips locked elements - they cannot be resized.
     */
    fun findResizeHandleAt(screenX: Float, screenY: Float): Pair<UIElement, ResizeHandle>? {
        val canvasPos = screenToCanvas(screenX, screenY)

        // Only check handles for selected elements (skip locked and root elements)
        for (element in selection.selectedElements.value) {
            if (element.metadata.locked) continue
            if (element === _rootElement.value) continue
            val bounds = getBounds(element) ?: continue

            // Filter handles by what's allowed for this element
            val allowed = allowedResizeHandles(element)

            // Get handle positions in canvas coordinates
            val allHandles = mapOf(
                ResizeHandle.TOP_LEFT to Offset(bounds.x, bounds.y),
                ResizeHandle.TOP_CENTER to Offset(bounds.x + bounds.width / 2, bounds.y),
                ResizeHandle.TOP_RIGHT to Offset(bounds.x + bounds.width, bounds.y),
                ResizeHandle.LEFT_CENTER to Offset(bounds.x, bounds.y + bounds.height / 2),
                ResizeHandle.RIGHT_CENTER to Offset(bounds.x + bounds.width, bounds.y + bounds.height / 2),
                ResizeHandle.BOTTOM_LEFT to Offset(bounds.x, bounds.y + bounds.height),
                ResizeHandle.BOTTOM_CENTER to Offset(bounds.x + bounds.width / 2, bounds.y + bounds.height),
                ResizeHandle.BOTTOM_RIGHT to Offset(bounds.x + bounds.width, bounds.y + bounds.height)
            )

            // Check if we're clicking on an allowed handle
            val handleHitRadius = (HANDLE_SIZE / 2 + HANDLE_HIT_PADDING) / _zoom.value

            for ((handle, handlePos) in allHandles) {
                if (handle !in allowed) continue
                val dx = canvasPos.x - handlePos.x
                val dy = canvasPos.y - handlePos.y
                val distance = kotlin.math.sqrt(dx * dx + dy * dy)

                if (distance <= handleHitRadius) {
                    return element to handle
                }
            }
        }

        return null
    }

    /**
     * Resize selected element by dragging a resize handle with undo support.
     * Updates the Anchor property based on which handle is being dragged.
     * Returns the new element reference (since UIElement is immutable).
     * Skips locked elements - they cannot be resized.
     *
     * @param element The element to resize
     * @param handle The resize handle being dragged
     * @param delta The drag delta
     * @param recordUndo Whether to record for undo (default: true)
     * @param allowMerge Whether to merge with previous resize command (default: true)
     */
    fun resizeSelectedElement(
        element: UIElement,
        handle: ResizeHandle,
        delta: Offset,
        recordUndo: Boolean = true,
        allowMerge: Boolean = true
    ): UIElement? {
        if (_rootElement.value == null) return null

        // Skip locked elements - they cannot be resized
        if (element.metadata.locked) return null

        val anchorProp = element.getProperty("Anchor")
        if (anchorProp !is PropertyValue.Anchor) return null

        if (recordUndo) {
            val newAnchor = calculateResizedAnchor(anchorProp.anchor, handle, delta)
            val command = ResizeElementCommand.forElement(element, anchorProp, PropertyValue.Anchor(newAnchor))
            if (!executeCommand(command, allowMerge)) return null
            return findElementInTree(element)
        }

        // During drag: just update visual offset (no tree modifications)
        // This is O(1) instead of O(n) tree recreation
        _isResizing.value = true
        _resizeElement.value = element
        _resizeHandle.value = handle

        // Resize snapping: while we don't yet snap each handle to its
        // own moved edge, we DO surface the same alignment guides used
        // for moves so users get the same Figma-style "edges line up"
        // feedback. Snap delta is projected onto the axes this handle
        // actually affects (left/right → X; top/bottom → Y) so a
        // bottom-center drag never gets a horizontal nudge.
        val deltaCandidate = _resizeDragDelta.value + delta
        val currentBounds = _calculatedLayout.value[element]?.bounds
        val snapAdjusted =
            if (currentBounds != null && _snapGuidesEnabled.value && !_altPressed.value && _snapTargetBounds.isNotEmpty()) {
                val scaledThreshold = SNAP_THRESHOLD / _zoom.value.coerceAtLeast(0.01f)
                // The "moved bbox" for a resize is the element's bounds with
                // the dragged handle's edges shifted by the candidate delta.
                val resizedBBox = applyResizeBoundsDelta(currentBounds, handle, deltaCandidate)
                val result = calculateSnap(
                    movingBounds = resizedBBox,
                    targetBounds = _snapTargetBounds,
                    threshold = scaledThreshold,
                    customVertical = customGuides.verticals(),
                    customHorizontal = customGuides.horizontals(),
                )
                _activeSnapGuides.value = result.guides
                val snapX = if (handle.affectsLeft() || handle.affectsRight()) result.snapDelta.x else 0f
                val snapY = if (handle.affectsTop() || handle.affectsBottom()) result.snapDelta.y else 0f
                Offset(snapX, snapY)
            } else {
                _activeSnapGuides.value = emptyList()
                Offset.Zero
            }

        _resizeDragDelta.value = deltaCandidate + snapAdjusted
        return element // Return same element reference during drag
    }

    /**
     * Compute the bounding box that results from dragging [handle] by [delta].
     * Used by the resize-drag snap pass so the snap engine can compare the
     * dragged edges against sibling alignment lines.
     */
    private fun applyResizeBoundsDelta(b: Rect, handle: ResizeHandle, delta: Offset): Rect {
        var l = b.x; var t = b.y; var r = b.right; var bot = b.bottom
        if (handle.affectsLeft()) l += delta.x
        if (handle.affectsRight()) r += delta.x
        if (handle.affectsTop()) t += delta.y
        if (handle.affectsBottom()) bot += delta.y
        return Rect.fromEdges(l, t, r, bot)
    }

    // calculateResizedAnchor → see AnchorMath.kt (top-level function)

    // --- Element Creation (delegated to ElementFactory) ---

    /**
     * Create a new element of the given type and add it to the canvas at the specified position.
     */
    fun addElement(
        schema: ElementSchema,
        canvasX: Float,
        canvasY: Float,
        parentElement: UIElement? = null
    ): UIElement? {
        val root = _rootElement.value ?: return null
        val parent = parentElement ?: root

        val newElement = elementFactory.createElement(schema, canvasX, canvasY, _runtimeRegistry)
        val elementId = newElement.id!!

        // Create and execute the command
        val command = if (parent == root) {
            AddElementCommand.toRoot(newElement)
        } else {
            AddElementCommand.toParent(parent, newElement)
        }

        if (executeCommand(command, allowMerge = false)) {
            // Record structural delta after successful command execution
            _editDeltaTracker?.record(EditDeltaTracker.EditDelta.AddElement(
                parentId = if (parent == root) null else parent.id,
                index = parent.children.size,
                element = newElement
            ))

            // Select the newly created element
            // Note: Must use findElementInTreeById since _rootElement.value has been updated
            // by executeCommand, but the local 'root' variable still points to old tree
            val createdElement = findElementInTreeById(elementId)
            if (createdElement != null) {
                selectElement(createdElement)
                return createdElement
            }
        }

        return null
    }

    /**
     * Create a new element at screen coordinates.
     * Converts screen position to canvas coordinates before adding.
     */
    fun addElementAtScreenPosition(
        schema: ElementSchema,
        screenX: Float,
        screenY: Float,
        parentElement: UIElement? = null
    ): UIElement? {
        // Drop-zone validation: if the user dropped the toolbox card on a
        // non-canvas surface (sidebar, hierarchy tree, even outside the
        // editor window) the screen→canvas conversion still produces a
        // coordinate, but it lands far outside the workspace and spawns
        // an element the user has no way to find. Anything outside the
        // valid canvas range is rejected.
        val canvasPos = screenToCanvas(screenX, screenY)
        if (canvasPos.x !in CANVAS_MIN_X..CANVAS_MAX_X ||
            canvasPos.y !in CANVAS_MIN_Y..CANVAS_MAX_Y) {
            reportStatus("Drop cancelled (outside canvas)")
            return null
        }
        return addElement(schema, canvasPos.x, canvasPos.y, parentElement)
    }

    /**
     * Delete the selected elements from the canvas.
     * Skips locked elements - they cannot be deleted.
     * @return true if any elements were deleted
     */
    fun deleteSelectedElements(): Boolean {
        if (selection.selectedElements.value.isEmpty() || _rootElement.value == null) return false

        val root = _rootElement.value!!
        // Filter out locked elements - they cannot be deleted
        val toDelete = selection.selectedElements.value.filter { !it.metadata.locked }

        if (toDelete.isEmpty()) {
            // All selected elements are locked
            reportStatus("Cannot delete locked elements")
            return false
        }

        // Build delete commands for each selected element
        val commands = toDelete.mapNotNull { element ->
            findParentAndIndex(root, element)?.let { (parent, index) ->
                if (parent == root) {
                    DeleteElementCommand.fromRoot(element, root, index)
                } else {
                    DeleteElementCommand.forElement(element, parent, index)
                }
            }
        }

        if (commands.isEmpty()) return false

        // Execute as composite command
        val command = if (commands.size == 1) {
            commands.first()
        } else {
            CompositeCommand(commands, "Delete ${commands.size} elements")
        }

        val success = executeCommand(command, allowMerge = false)
        if (success) {
            // Record structural deltas after successful deletion
            toDelete.forEach { element ->
                element.id?.let { elementId ->
                    _editDeltaTracker?.record(EditDeltaTracker.EditDelta.DeleteElement(
                        elementId = elementId
                    ))
                }
            }
            clearSelection()
        }
        return success
    }

    // --- High-level editing operations (Select All, Duplicate, Clipboard, Lock, Group) ---

    /**
     * Select every direct child of the root — i.e. "select everything addressable
     * by the user". The root itself is never selectable. Mapped to Ctrl+A.
     */
    fun selectAllChildrenOfRoot(): Boolean {
        val root = _rootElement.value ?: return false
        val all = root.children.filter { it.metadata.visible && !it.metadata.locked }
        if (all.isEmpty()) return false
        selection.setSelection(all.toSet())
        return true
    }

    /**
     * Deep-clone every selected element, appending `_copy` to every ID in the
     * subtree, and insert each clone immediately after its source. Skips locked
     * elements. Used by Ctrl+D and Alt+drag.
     */
    fun duplicateSelectedElements(): Boolean {
        val root = _rootElement.value ?: return false
        val candidates = selection.selectedElements.value.filter { !it.metadata.locked }
        if (candidates.isEmpty()) return false

        val newSelection = mutableSetOf<UIElement>()
        val commands = mutableListOf<DocumentCommand>()
        val deltas = mutableListOf<Pair<ElementId?, UIElement>>() // (parentId, clone) for delta tracker

        for (element in candidates) {
            val (parent, index) = findParentAndIndex(root, element) ?: continue
            val clone = element.mapDescendants { el ->
                if (el.id != null) el.copy(id = ElementId("${el.id.value}_copy")) else el
            }
            commands += if (parent == root) {
                AddElementCommand.toRoot(clone, index + 1)
            } else {
                AddElementCommand.toParent(parent, clone, index + 1)
            }
            deltas += (if (parent == root) null else parent.id) to clone
            newSelection += clone
        }
        if (commands.isEmpty()) return false

        val composite = if (commands.size == 1) commands.first()
                        else CompositeCommand(commands, "Duplicate ${commands.size} elements")
        val ok = executeCommand(composite, allowMerge = false)
        if (ok) {
            deltas.forEach { (parentId, clone) ->
                _editDeltaTracker?.record(EditDeltaTracker.EditDelta.AddElement(
                    parentId = parentId, index = -1, element = clone
                ))
            }
            // Re-resolve selection against the new tree (clones replaced w/ same instances).
            selection.setSelection(newSelection)
            updateSelectionAfterTreeChange()
        }
        return ok
    }

    /**
     * Toggle the `locked` metadata flag for every selected element. Locked
     * elements can't be moved, resized, or deleted from the canvas. Mapped to
     * Ctrl+L. Metadata-only edit — does not push an undo entry (matches the
     * Hierarchy panel's existing lock toggle behaviour).
     */
    fun toggleLockSelected(): Boolean {
        val root = _rootElement.value ?: return false
        val sel = selection.selectedElements.value
        if (sel.isEmpty()) return false
        // If any are unlocked, lock them all; otherwise unlock them all.
        val anyUnlocked = sel.any { !it.metadata.locked }
        val targetLocked = anyUnlocked
        val newRoot = root.mapDescendants { el ->
            if (sel.any { it.id != null && it.id == el.id }) {
                el.copy(metadata = el.metadata.copy(locked = targetLocked))
            } else el
        }
        commitTreeEdit(newRoot)
        updateSelectionAfterTreeChange()
        reportStatus(if (targetLocked) "Locked ${sel.size} element(s)" else "Unlocked ${sel.size} element(s)")
        return true
    }

    /**
     * Toggle the `visible` metadata flag for every selected element. Mapped to
     * Ctrl+; (the Figma convention; `H` is taken by the Hand tool).
     */
    fun toggleVisibilitySelected(): Boolean {
        val root = _rootElement.value ?: return false
        val sel = selection.selectedElements.value
        if (sel.isEmpty()) return false
        val anyVisible = sel.any { it.metadata.visible }
        val targetVisible = !anyVisible
        val newRoot = root.mapDescendants { el ->
            if (sel.any { it.id != null && it.id == el.id }) {
                el.copy(metadata = el.metadata.copy(visible = targetVisible))
            } else el
        }
        commitTreeEdit(newRoot)
        updateSelectionAfterTreeChange()
        reportStatus(if (targetVisible) "Showed ${sel.size} element(s)" else "Hid ${sel.size} element(s)")
        return true
    }

    /**
     * Copy the current selection into the in-process [UIElementClipboard].
     * Mapped to Ctrl+C. The clipboard is editor-wide, not OS-level — paste
     * works inside Hyve only.
     */
    fun copySelectedToClipboard(): Boolean {
        val sel = selection.selectedElements.value
        if (sel.isEmpty()) return false
        UIElementClipboard.replace(sel.toList())
        reportStatus("Copied ${sel.size} element(s)")
        return true
    }

    /** Copy then delete — Ctrl+X. */
    fun cutSelectedToClipboard(): Boolean {
        if (!copySelectedToClipboard()) return false
        return deleteSelectedElements()
    }

    /**
     * Paste the clipboard contents as children of the root, generating fresh
     * IDs by appending `_paste` to avoid collisions. Mapped to Ctrl+V.
     */
    fun pasteFromClipboard(): Boolean {
        val root = _rootElement.value ?: return false
        val items = UIElementClipboard.peek()
        if (items.isEmpty()) return false
        val commands = mutableListOf<DocumentCommand>()
        val deltas = mutableListOf<UIElement>()
        val newSelection = mutableSetOf<UIElement>()
        for (item in items) {
            val withFreshIds = item.mapDescendants { el ->
                if (el.id != null) el.copy(id = ElementId("${el.id.value}_paste")) else el
            }
            commands += AddElementCommand.toRoot(withFreshIds, root.children.size)
            deltas += withFreshIds
            newSelection += withFreshIds
        }
        val composite = if (commands.size == 1) commands.first()
                        else CompositeCommand(commands, "Paste ${commands.size} element(s)")
        val ok = executeCommand(composite, allowMerge = false)
        if (ok) {
            deltas.forEach { clone ->
                _editDeltaTracker?.record(EditDeltaTracker.EditDelta.AddElement(
                    parentId = null, index = -1, element = clone
                ))
            }
            selection.setSelection(newSelection)
            updateSelectionAfterTreeChange()
        }
        return ok
    }

    /**
     * Wrap selected elements (which must share a parent) in a new Group. Lifted
     * from the Hierarchy panel's existing "Wrap in Group" so it's reachable via
     * Ctrl+G as well as right-click. Falls through silently if siblings span
     * multiple parents.
     */
    fun groupSelected(): Boolean {
        val root = _rootElement.value ?: return false
        val sel = selection.selectedElements.value.toList()
        if (sel.isEmpty()) return false

        // All selected elements must share a parent.
        val parentInfos = sel.map { findParentAndIndex(root, it) ?: return false }
        val parents = parentInfos.map { it.first }.distinct()
        if (parents.size != 1) {
            reportStatus("Group requires elements with the same parent")
            return false
        }
        val parent = parents.first()
        // Sort by index so the new group inherits the lowest insertion point.
        val sortedPairs = sel.zip(parentInfos.map { it.second }).sortedBy { it.second }
        val insertIndex = sortedPairs.first().second

        val newGroup = UIElement(
            type = ElementType("Group"),
            id = elementFactory.generateUniqueId("Group"),
            properties = com.kyuubisoft.hytaleui.core.domain.properties.PropertyMap.empty(),
            children = sortedPairs.map { it.first }
        )

        // Delete originals in reverse order so indices stay valid, then insert the new group.
        val deletes = sortedPairs.reversed().map { (el, idx) ->
            if (parent == root) DeleteElementCommand.fromRoot(el, root, idx)
            else DeleteElementCommand.forElement(el, parent, idx)
        }
        val add = if (parent == root) AddElementCommand.toRoot(newGroup, insertIndex)
                  else AddElementCommand.toParent(parent, newGroup, insertIndex)
        val composite = CompositeCommand(deletes + add, "Group ${sel.size} elements")
        val ok = executeCommand(composite, allowMerge = false)
        if (ok) {
            selection.setSelection(setOf(newGroup))
            updateSelectionAfterTreeChange()
        }
        return ok
    }

    /**
     * Find the parent element of a given element in the tree.
     * Returns null if the element is the root or not found.
     */
    fun findParent(element: UIElement): UIElement? {
        val root = _rootElement.value ?: return null
        if (element === root || (element.id != null && element.id == root.id)) return null
        return findParentAndIndex(root, element)?.first
    }

    /**
     * Check if an element's position is controlled by its parent's LayoutMode.
     *
     * Returns true when the parent has a flow LayoutMode (Top, Left, Center, etc.),
     * meaning the layout engine overrides child positions in the flow direction.
     */
    fun isLayoutManaged(element: UIElement): Boolean {
        val parent = findParent(element) ?: return false
        val layoutMode = ((parent.getProperty("LayoutMode")
            ?: resolveStyleToTuple(parent.getProperty("Style"))?.get("LayoutMode"))
            as? PropertyValue.Text)?.value
        return layoutMode in LayoutEngine.FLOW_MODES
    }

    /**
     * Get the parent's LayoutMode for an element, if it is layout-managed.
     * Returns the layout mode string, or null if not flow-managed.
     */
    fun getParentLayoutMode(element: UIElement): String? {
        val parent = findParent(element) ?: return null
        val layoutMode = ((parent.getProperty("LayoutMode")
            ?: resolveStyleToTuple(parent.getProperty("Style"))?.get("LayoutMode"))
            as? PropertyValue.Text)?.value
        return if (layoutMode in LayoutEngine.FLOW_MODES) layoutMode else null
    }

    /**
     * Determine which axes an element can be dragged on.
     * Returns a pair of (canMoveHorizontally, canMoveVertically).
     *
     * Rules:
     * - Layout-managed by "Top": vertical position is fixed → horizontal only
     * - Layout-managed by "Left": horizontal position is fixed → vertical only
     * - Center constraint (only Width, no Left/Right): no horizontal anchor to move → vertical only
     * - Middle constraint (only Height, no Top/Bottom): no vertical anchor to move → horizontal only
     * - If a parent is immovable on an axis, the child is also immovable on that axis
     * - Otherwise: both axes
     */
    fun getDragAxes(element: UIElement): Pair<Boolean, Boolean> {
        var (canH, canV) = getOwnDragAxes(element)

        // Walk up the tree: if any ancestor is immovable on an axis, lock that axis
        val root = _rootElement.value
        var current = element
        while (canH || canV) {
            val parent = findParent(current) ?: break
            if (parent === root || (root != null && parent.id != null && parent.id == root.id)) break
            val (parentH, parentV) = getOwnDragAxes(parent)
            if (!parentH) canH = false
            if (!parentV) canV = false
            current = parent
        }

        return Pair(canH, canV)
    }

    /**
     * Get the drag axes for an element based only on its own constraints,
     * without considering parent restrictions.
     */
    private fun getOwnDragAxes(element: UIElement): Pair<Boolean, Boolean> {
        val layoutMode = getParentLayoutMode(element)
        val anchor = (element.getProperty("Anchor") as? PropertyValue.Anchor)?.anchor

        if (layoutMode in setOf("Top", "Bottom", "Middle", "MiddleCenter", "TopScrolling", "BottomScrolling")) {
            val hasHPos = anchor?.left != null || anchor?.right != null
            return Pair(hasHPos, false)
        }
        if (layoutMode in setOf("Left", "Right", "Center", "CenterMiddle", "LeftScrolling", "RightScrolling")) {
            val hasVPos = anchor?.top != null || anchor?.bottom != null
            return Pair(false, hasVPos)
        }

        if (anchor == null) return Pair(true, true) // no anchor at all → free

        val hasHPos = anchor.left != null || anchor.right != null
        val hasVPos = anchor.top != null || anchor.bottom != null

        // Each axis is moveable only if it has a position anchor.
        // Center (Width only) → can't move H. Middle (Height only) → can't move V.
        // Both missing → immovable (centered on both axes).
        return Pair(hasHPos, hasVPos)
    }

    /**
     * Get the set of allowed resize handles for an element.
     * Layout-managed elements only get size handles relevant to their layout direction.
     * Free elements get all 8 handles.
     */
    fun allowedResizeHandles(element: UIElement): Set<ResizeHandle> {
        val layoutMode = getParentLayoutMode(element)
        return when (layoutMode) {
            "Top", "Bottom", "Middle", "MiddleCenter", "TopScrolling", "BottomScrolling" ->
                setOf(ResizeHandle.BOTTOM_CENTER, ResizeHandle.BOTTOM_RIGHT, ResizeHandle.RIGHT_CENTER)
            "Left", "Right", "Center", "CenterMiddle", "LeftScrolling", "RightScrolling" ->
                setOf(ResizeHandle.RIGHT_CENTER, ResizeHandle.BOTTOM_RIGHT, ResizeHandle.BOTTOM_CENTER)
            else -> ResizeHandle.entries.toSet()
        }
    }

    /**
     * Find the nearest draggable ancestor of a layout-managed element.
     * Walks up the tree until it finds an element that is:
     * - Not layout-managed (its parent doesn't have a stack LayoutMode)
     * - Not the root element
     * - Not locked
     * Returns null if no draggable ancestor exists.
     */
    fun findDraggableAncestor(element: UIElement): UIElement? {
        val root = _rootElement.value ?: return null
        var current = element
        while (true) {
            val parent = findParent(current) ?: return null
            if (parent == root || parent.id == root.id) return null
            if (!parent.metadata.locked && !isLayoutManaged(parent)) return parent
            current = parent
        }
    }

    /**
     * Find the nearest ancestor of [element] that is currently selected.
     * Returns null if no ancestor is selected (only checks proper ancestors, not the element itself).
     */
    fun findSelectedAncestor(element: UIElement): UIElement? {
        return selection.findSelectedAncestor(element) { findParent(it) }
    }

    /**
     * Find the parent element and index of a child element.
     */
    private fun findParentAndIndex(root: UIElement, target: UIElement): Pair<UIElement, Int>? {
        // Check if target is a direct child of root
        val rootIndex = root.children.indexOf(target)
        if (rootIndex >= 0) {
            return root to rootIndex
        }

        // Search descendants
        var result: Pair<UIElement, Int>? = null
        root.visitDescendants { element ->
            if (result == null) {
                val index = element.children.indexOf(target)
                if (index >= 0) {
                    result = element to index
                }
            }
        }
        return result
    }

    /**
     * Find an element in the current tree by ID.
     */
    private fun findElementInTreeById(id: ElementId): UIElement? {
        return _rootElement.value?.findDescendantById(id)
    }

    // --- Z-Order Reordering ---

    /**
     * Reorder the single selected element within its parent's children list.
     * Returns true if the reorder was applied, false if at boundary or no selection.
     */
    fun reorderElement(direction: ReorderDirection): Boolean {
        val selected = selection.selectedElements.value
        if (selected.size != 1) return false
        val element = selected.first()
        val root = _rootElement.value ?: return false

        // Can't reorder the root element
        if (element === root || (element.id != null && element.id == root.id)) return false

        val (parent, currentIndex) = findParentAndIndex(root, element) ?: return false
        val siblingCount = parent.children.size

        val newIndex = when (direction) {
            ReorderDirection.FORWARD -> currentIndex + 1
            ReorderDirection.BACKWARD -> currentIndex - 1
            ReorderDirection.TO_FRONT -> siblingCount - 1
            ReorderDirection.TO_BACK -> 0
        }

        // Already at boundary
        if (newIndex < 0 || newIndex >= siblingCount || newIndex == currentIndex) return false

        val command = if (parent === root || (parent.id != null && parent.id == root.id)) {
            ReorderElementCommand.forRootChild(element, currentIndex, newIndex)
        } else {
            ReorderElementCommand.forElement(parent, element, currentIndex, newIndex)
        }

        val success = executeCommand(command, allowMerge = false)
        if (success) {
            element.id?.let { elementId ->
                val parentId = if (parent === root || (parent.id != null && parent.id == root.id)) null else parent.id
                _editDeltaTracker?.record(EditDeltaTracker.EditDelta.ReorderElement(
                    parentId = parentId,
                    elementId = elementId,
                    fromIndex = currentIndex,
                    toIndex = newIndex
                ))
            }
        }
        return success
    }

    // --- Sibling Selection Cycling ---

    /**
     * Select the next sibling of the currently selected element (wraps around).
     * If nothing is selected, selects the first child of root.
     */
    fun selectNextSibling() {
        cycleSibling(forward = true)
    }

    /**
     * Select the previous sibling of the currently selected element (wraps around).
     * If nothing is selected, selects the last child of root.
     */
    fun selectPrevSibling() {
        cycleSibling(forward = false)
    }

    private fun cycleSibling(forward: Boolean) {
        val root = _rootElement.value ?: return

        val selected = selection.selectedElements.value
        if (selected.isEmpty()) {
            // Nothing selected: select first/last child of root
            if (root.children.isEmpty()) return
            val index = if (forward) 0 else root.children.lastIndex
            selectElement(root.children[index])
            return
        }

        val element = selected.first()
        val (parent, currentIndex) = findParentAndIndex(root, element) ?: return
        if (parent.children.size <= 1) return

        val newIndex = if (forward) {
            (currentIndex + 1) % parent.children.size
        } else {
            (currentIndex - 1 + parent.children.size) % parent.children.size
        }

        selectElement(parent.children[newIndex])
    }

    // getDefaultSizeForType, buildDefaultProperties → see ElementFactory.kt
}

/**
 * Direction for z-order reordering operations.
 */
enum class ReorderDirection {
    /** Move one step forward (higher index = drawn later = visually on top) */
    FORWARD,
    /** Move one step backward (lower index = drawn earlier = visually behind) */
    BACKWARD,
    /** Move to front (last index) */
    TO_FRONT,
    /** Move to back (index 0) */
    TO_BACK
}

/**
 * Remember canvas state across recompositions
 */
@Composable
fun rememberCanvasState(
    initialZoom: Float = 1.0f,
    initialPan: Offset = Offset.Zero,
    onStatusChange: ((String) -> Unit)? = null,
    contentMeasurer: ContentMeasurer? = null
): CanvasState {
    // Create layout engine inside remember to ensure stability
    return remember(onStatusChange, contentMeasurer) {
        val layoutEngine = LayoutEngine(SchemaRegistry.default(), contentMeasurer)
        CanvasState(
            layoutEngine = layoutEngine,
            initialZoom = initialZoom,
            initialPan = initialPan,
            onStatusChange = onStatusChange
        )
    }
}
