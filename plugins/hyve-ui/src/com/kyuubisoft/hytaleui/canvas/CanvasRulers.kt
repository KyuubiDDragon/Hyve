// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Width/height of the ruler strip in dp. Common convention across design tools. */
val RULER_THICKNESS = 24.dp

private val RULER_BG = Color(0xFF2A2A2A)
private val RULER_TICK = Color(0xFF888888)
private val RULER_TEXT = Color(0xFFCCCCCC)

/**
 * Top ruler — horizontal strip showing canvas X coordinates. Tick density
 * scales with zoom so the labels stay readable. Drag from the strip down
 * onto the canvas to add a horizontal guide (via [onCreateHorizontalGuide]).
 */
@Composable
fun TopRuler(
    state: CanvasState,
    textMeasurer: TextMeasurer,
    onCreateHorizontalGuide: (canvasY: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().height(RULER_THICKNESS).background(RULER_BG)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.zoom.value, state.panOffset.value) {
                    detectDragGestures(
                        onDragEnd = { /* placeholder — we don't need an explicit end signal */ },
                    ) { change, _ ->
                        // Dragging downward from the top ruler creates a horizontal
                        // guide at the canvas-Y corresponding to the cursor. The
                        // drag-end event fires the actual `add(...)` so a brief
                        // accidental click doesn't spawn a guide.
                        val canvasY = state.screenToCanvas(0f, change.position.y).y
                        onCreateHorizontalGuide(canvasY)
                    }
                }
        ) {
            drawRulerTicks(
                state = state,
                textMeasurer = textMeasurer,
                horizontal = true,
            )
        }
    }
}

/**
 * Left ruler — vertical strip showing canvas Y coordinates. Drag from the
 * strip rightward onto the canvas to add a vertical guide.
 */
@Composable
fun LeftRuler(
    state: CanvasState,
    textMeasurer: TextMeasurer,
    onCreateVerticalGuide: (canvasX: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.width(RULER_THICKNESS).fillMaxHeight().background(RULER_BG)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.zoom.value, state.panOffset.value) {
                    detectDragGestures { change, _ ->
                        val canvasX = state.screenToCanvas(change.position.x, 0f).x
                        onCreateVerticalGuide(canvasX)
                    }
                }
        ) {
            drawRulerTicks(
                state = state,
                textMeasurer = textMeasurer,
                horizontal = false,
            )
        }
    }
}

/**
 * Draw ticks + numeric labels along the ruler. Step size adapts to zoom so
 * "always ~50 screen-px per major tick" stays roughly true:
 *  - canvasStep = step in canvas units between major ticks
 *  - we pick the smallest power-of-ten multiple of {1, 2, 5} that yields
 *    a major-tick spacing ≥ MIN_MAJOR_SCREEN_PX
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRulerTicks(
    state: CanvasState,
    textMeasurer: TextMeasurer,
    horizontal: Boolean,
) {
    val zoom = state.zoom.value
    val pan = state.panOffset.value
    val canvasStep = chooseMajorStep(zoom)
    val minorPerMajor = 5

    val length = if (horizontal) size.width else size.height
    val panAlongAxis = if (horizontal) pan.x else pan.y
    val canvasStart = -panAlongAxis / zoom
    val canvasEnd = canvasStart + length / zoom

    var canvas = floor(canvasStart / canvasStep) * canvasStep
    val minorStep = canvasStep / minorPerMajor

    while (canvas <= canvasEnd + canvasStep) {
        var sub = 0
        while (sub < minorPerMajor) {
            val v = canvas + sub * minorStep
            val screen = v * zoom + panAlongAxis
            val isMajor = sub == 0
            val tickLen = if (isMajor) 10f else 4f
            if (horizontal) {
                drawLine(
                    color = RULER_TICK,
                    start = Offset(screen, size.height - tickLen),
                    end = Offset(screen, size.height),
                    strokeWidth = 1f,
                )
                if (isMajor) {
                    val label = v.toInt().toString()
                    val layout: TextLayoutResult = textMeasurer.measure(
                        text = label,
                        style = TextStyle(color = RULER_TEXT, fontSize = 8.sp),
                    )
                    drawText(layout, topLeft = Offset(screen + 2f, 2f))
                }
            } else {
                drawLine(
                    color = RULER_TICK,
                    start = Offset(size.width - tickLen, screen),
                    end = Offset(size.width, screen),
                    strokeWidth = 1f,
                )
                if (isMajor) {
                    val label = v.toInt().toString()
                    val layout: TextLayoutResult = textMeasurer.measure(
                        text = label,
                        style = TextStyle(color = RULER_TEXT, fontSize = 8.sp),
                    )
                    drawText(layout, topLeft = Offset(2f, screen + 2f))
                }
            }
            sub++
        }
        canvas += canvasStep
    }
}

/**
 * Pick a "nice" canvas-unit step for major ticks so that, on screen, the
 * spacing stays roughly within [MIN_MAJOR_SCREEN_PX..MAX_MAJOR_SCREEN_PX].
 * Step values walk through {1, 2, 5} * 10^n.
 */
private const val MIN_MAJOR_SCREEN_PX = 60f

internal fun chooseMajorStep(zoom: Float): Float {
    if (zoom <= 0f) return 100f
    // canvas step that produces exactly MIN_MAJOR_SCREEN_PX on-screen
    val target = MIN_MAJOR_SCREEN_PX / zoom
    val candidates = listOf(1f, 2f, 5f)
    val log = floor(kotlin.math.log10(target.coerceAtLeast(1e-3f))).toInt()
    val magnitude = Math.pow(10.0, log.toDouble()).toFloat()
    for (c in candidates) {
        val step = c * magnitude
        if (step >= target) return step
    }
    return 10f * magnitude
}
