package com.nazmiefearmutcu.flowmap.mobile.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm

/** A height the user can drag, remembered across launches under [key] (one per chart). */
class PanelHeight internal constructor(val key: String, val default: Dp, val min: Dp, val max: Dp, initial: Dp) {
    var value by mutableStateOf(initial)
        internal set

    /** Changes the height by [delta] while a drag is in progress; nothing is saved yet. */
    fun drag(delta: Dp) { value = (value + delta).coerceIn(min, max) }

    fun set(h: Dp) { value = h.coerceIn(min, max); save() }

    fun save() = AppGraph.settings.setPanelHeight(key, value.value)

    fun reset() { value = default; AppGraph.settings.clearPanelHeight(key) }
}

@Composable
fun rememberPanelHeight(key: String, default: Dp, min: Dp = 0.dp, max: Dp = 2000.dp): PanelHeight = remember(key) {
    val saved = AppGraph.settings.panelHeight(key, Float.NaN)
    PanelHeight(key, default, min, max, if (saved.isNaN()) default else saved.dp.coerceIn(min, max))
}

/**
 * The grip between two stacked panels. Dragging reports the finger's vertical movement in dp; a
 * double-tap asks to reset. Large enough to grab (24 dp) but drawn as a slim bar.
 */
@Composable
fun DragHandle(
    onDrag: (Dp) -> Unit,
    onDragEnd: () -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 22.dp,
    line: Boolean = true,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onDragEnd)
    val dbl by rememberUpdatedState(onDoubleTap)
    var active by remember { mutableStateOf(false) }
    Box(
        modifier.fillMaxWidth().height(height)
            .pointerInput(Unit) {
                var lastTap = 0L
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var moved = 0f
                    active = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.pressed } ?: break
                        val dy = ch.positionChange().y
                        if (dy != 0f) {
                            moved += kotlin.math.abs(dy)
                            drag(with(density) { dy.toDp() })
                        }
                        ch.consume()
                    }
                    active = false
                    if (moved > 4f) end() else {
                        val now = System.currentTimeMillis()
                        if (now - lastTap < 320) { lastTap = 0L; dbl() } else lastTap = now
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val cy = size.height / 2
            if (line) drawLine(if (active) Fm.cyan.copy(alpha = 0.6f) else Fm.outline, Offset(0f, cy), Offset(size.width, cy), 1.dp.toPx())
            val w = 36.dp.toPx()
            val gripColor = if (active) Fm.cyan else Fm.textFaint
            drawLine(Fm.surfaceTop, Offset(size.width / 2 - w / 2, cy), Offset(size.width / 2 + w / 2, cy), 6.dp.toPx(), StrokeCap.Round)
            drawLine(gripColor, Offset(size.width / 2 - w / 2 + 6.dp.toPx(), cy), Offset(size.width / 2 + w / 2 - 6.dp.toPx(), cy), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

/**
 * A box whose height is dragged from a grip under it, remembered per [key]. Used for every chart
 * window in the app so each one keeps the size the user last gave it. Double-tap the grip to reset.
 */
@Composable
fun ResizableBox(
    key: String,
    defaultHeight: Dp,
    modifier: Modifier = Modifier,
    minHeight: Dp = 60.dp,
    maxHeight: Dp = 900.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val h = rememberPanelHeight(key, defaultHeight, minHeight, maxHeight)
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(h.value)) { content() }
        DragHandle(onDrag = h::drag, onDragEnd = h::save, onDoubleTap = h::reset, height = 18.dp, line = false)
    }
}

/** Mutable state persisted to preferences on demand (used by split layouts). */
@Composable
fun rememberSavedFloat(key: String, default: Float): MutableState<Float> = remember(key) {
    mutableStateOf(AppGraph.settings.panelHeight(key, default))
}
