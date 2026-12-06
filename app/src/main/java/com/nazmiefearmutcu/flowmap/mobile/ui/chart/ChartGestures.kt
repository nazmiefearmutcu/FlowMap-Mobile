package com.nazmiefearmutcu.flowmap.mobile.ui.chart

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

/** A one-finger gesture taken over by the chart's content (moving a drawing, placing a point). */
interface DragClaim {
    fun onMove(p: Offset)
    /** [moved] is false for a tap. */
    fun onEnd(moved: Boolean)
    /** A second finger landed: undo whatever the claim changed. */
    fun onCancel() {}
}

/** Callbacks raised by [chartGestures]. Positions are in plot pixels. */
class ChartGestureCallbacks(
    val onTap: (Offset) -> Unit,
    val onDoubleTap: (Offset) -> Unit,
    val onScrubStart: (Offset) -> Unit,
    val onScrub: (Offset) -> Unit,
    val onScrubEnd: () -> Unit,
    val onInteraction: () -> Unit = {},
    /** Offered every touch-down first; a non-null claim handles the whole one-finger gesture. */
    val claim: ((Offset) -> DragClaim?)? = null,
    /** Called after any pan or zoom (used to load older history near the left edge). */
    val onViewChanged: () -> Unit = {},
)

/**
 * Holds back one axis of a pan until the gesture clearly means it. While price auto-fit is on,
 * vertical movement is ignored until the finger has travelled [Y_UNLOCK_PX] mostly vertically; while
 * following the live edge, horizontal movement is ignored until [X_UNLOCK_PX]. Once unlocked, the
 * whole accumulated movement is applied so nothing is lost.
 */
internal class PanGate(private val autoY: Boolean, private val follow: Boolean) {
    var xUnlocked = !follow
        private set
    var yUnlocked = !autoY
        private set
    private var heldX = 0f
    private var heldY = 0f
    private var totalX = 0f
    private var totalY = 0f

    fun filter(d: Offset): Offset {
        totalX += d.x
        totalY += d.y
        var dx = d.x
        var dy = d.y
        if (!xUnlocked) {
            heldX += d.x
            if (abs(totalX) >= X_UNLOCK_PX) { xUnlocked = true; dx = heldX } else dx = 0f
        }
        if (!yUnlocked) {
            heldY += d.y
            if (abs(totalY) >= Y_UNLOCK_PX && abs(totalY) > abs(totalX)) { yUnlocked = true; dy = heldY } else dy = 0f
        }
        return Offset(dx, dy)
    }

    companion object {
        const val X_UNLOCK_PX = 32f
        const val Y_UNLOCK_PX = 48f
    }
}

/** Span below which an axis does not take part in a pinch (fingers almost aligned on that axis). */
private const val MIN_AXIS_SPAN_PX = 48f

internal fun spans(points: List<Offset>): Triple<Offset, Float, Float> {
    var cx = 0f
    var cy = 0f
    for (p in points) { cx += p.x; cy += p.y }
    cx /= points.size; cy /= points.size
    var sx = 0f
    var sy = 0f
    for (p in points) { sx += abs(p.x - cx); sy += abs(p.y - cy) }
    return Triple(Offset(cx, cy), 2 * sx / points.size, 2 * sy / points.size)
}

/** Per-axis scale factor from the change in finger span; 1 when that axis span is too small to read. */
internal fun axisZoom(prevSpan: Float, curSpan: Float): Float =
    if (prevSpan > MIN_AXIS_SPAN_PX && curSpan > MIN_AXIS_SPAN_PX) (curSpan / prevSpan).coerceIn(0.5f, 2f) else 1f

/**
 * Two-finger zoom with an axis lock. The fingers must first move apart or together by
 * [UNLOCK_PX] of span (a two-finger drag stays a pure pan). The axis is then chosen once for the
 * whole gesture from the absolute span changes: mostly vertical zooms price only, mostly
 * horizontal zooms time only, and only a clearly diagonal pinch zooms both (fingers placed one
 * above the other always zoom price only, side by side time only). Absolute pixels are
 * used, not ratios: with the fingers nearly aligned vertically the horizontal span is tiny, and a
 * few pixels of wobble would otherwise read as a large horizontal zoom.
 */
internal class PinchGate {
    private var startX = 0f
    private var startY = 0f
    private var appliedX = 1f
    private var appliedY = 1f
    /** 0 undecided, 1 time only, 2 price only, 3 both. Kept for the whole gesture. */
    private var mode = 0
    val xUnlocked: Boolean get() = mode == 1 || mode == 3
    val yUnlocked: Boolean get() = mode == 2 || mode == 3

    /** Call when the set of fingers changes; spans are measured from here (the axis lock stays). */
    fun reset(spanX: Float, spanY: Float) {
        startX = spanX; startY = spanY; appliedX = 1f; appliedY = 1f
    }

    /** Zoom factors to apply this frame for the current spans. */
    fun factors(spanX: Float, spanY: Float): Pair<Float, Float> {
        if (mode == 0) {
            val dx = abs(spanX - startX)
            val dy = abs(spanY - startY)
            if (maxOf(dx, dy) < UNLOCK_PX) return 1f to 1f
            mode = when {
                // Fingers placed one above the other zoom price; side by side zoom time.
                startY > startX * ALIGNED -> 2
                startX > startY * ALIGNED -> 1
                dy > dx * DOMINANCE -> 2
                dx > dy * DOMINANCE -> 1
                else -> 3
            }
        }
        val fx = if (xUnlocked) axis(spanX, startX, appliedX).also { appliedX *= it } else 1f
        val fy = if (yUnlocked) axis(spanY, startY, appliedY).also { appliedY *= it } else 1f
        return fx to fy
    }

    /** The part of the total change since [start] that has not been applied yet. */
    private fun axis(cur: Float, start: Float, applied: Float): Float {
        if (start <= MIN_AXIS_SPAN_PX || cur <= MIN_AXIS_SPAN_PX) return 1f
        return ((cur / start) / applied).coerceIn(0.5f, 2f)
    }

    companion object {
        /** Span change (px) before a two-finger gesture may zoom. */
        const val UNLOCK_PX = 36f
        /** How much one axis must dominate the other to zoom alone. */
        const val DOMINANCE = 1.8f
        /** Finger spans this much longer on one axis mean the fingers lie along that axis. */
        const val ALIGNED = 2.5f
    }
}

/**
 * Multi-touch chart gestures:
 *  - one finger: drag pans freely in both axes, with momentum on release;
 *  - two or more fingers: move together to pan, pinch to zoom — horizontal spread scales time,
 *    vertical spread scales price, diagonal scales both, so any part of the chart can be reached;
 *  - tap: inspect the point (tap again to hide);
 *  - long-press then drag: scrub the crosshair;
 *  - double-tap: reset the view.
 */
fun Modifier.chartGestures(viewport: ChartViewport, scope: CoroutineScope, cb: ChartGestureCallbacks, lockY: Boolean = false): Modifier =
    pointerInput(viewport, lockY) {
        var flingJob: Job? = null
        var lastTapTime = 0L
        var lastTapPos = Offset.Zero
        fun pan(dx: Float, dy: Float) { viewport.pan(dx, if (lockY) 0f else dy); cb.onViewChanged() }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            flingJob?.cancel()
            val claimed = cb.claim?.invoke(down.position)
            if (claimed != null) {
                down.consume()
                var moved = false
                var cancelled = false
                while (true) {
                    val ev = awaitPointerEvent()
                    val pressed = ev.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size > 1) { cancelled = true; claimed.onCancel(); break }
                    val ch = pressed[0]
                    if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (moved) claimed.onMove(ch.position)
                    ch.consume()
                }
                if (cancelled) {
                    // Finish the gesture as a plain two-finger pan so the second finger still works.
                    while (true) {
                        val ev = awaitPointerEvent()
                        val pressed = ev.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            val (pc, _, _) = spans(pressed.map { it.previousPosition })
                            val (cc, _, _) = spans(pressed.map { it.position })
                            pan((cc - pc).x, (cc - pc).y)
                        }
                        ev.changes.forEach { it.consume() }
                    }
                } else claimed.onEnd(moved)
                return@awaitEachGesture
            }
            cb.onInteraction()
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            val slop = viewConfiguration.touchSlop
            var travel = 0f
            var pointerCount = 1

            // Phase 1: tap, drag, second finger, or long-press?
            val outcome: String? = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val ev = awaitPointerEvent()
                    val pressed = ev.changes.filter { it.pressed }
                    if (pressed.isEmpty()) return@withTimeoutOrNull "up"
                    if (pressed.size > 1) return@withTimeoutOrNull "multi"
                    val ch = pressed[0]
                    tracker.addPosition(ch.uptimeMillis, ch.position)
                    travel += ch.positionChange().getDistance()
                    if (travel > slop) return@withTimeoutOrNull "drag"
                }
                @Suppress("UNREACHABLE_CODE")
                null
            }

            when (outcome) {
                "up" -> {
                    val now = System.currentTimeMillis()
                    if (now - lastTapTime < 320 && (down.position - lastTapPos).getDistance() < 80f) {
                        lastTapTime = 0L
                        cb.onDoubleTap(down.position)
                    } else {
                        lastTapTime = now
                        lastTapPos = down.position
                        cb.onTap(down.position)
                    }
                }
                null -> {
                    // Long-press: scrub until every finger lifts.
                    cb.onScrubStart(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val p = ev.changes.firstOrNull { it.pressed } ?: break
                        cb.onScrub(p.position)
                        ev.changes.forEach { it.consume() }
                    }
                    cb.onScrubEnd()
                }
                else -> {
                    // Pan / pinch until every finger lifts. Small drift must not silently switch off
                    // price auto-fit or LIVE follow: each unlocks only after a deliberate movement.
                    val gate = PanGate(viewport.autoY || lockY, viewport.follow)
                    val pinch = PinchGate()
                    var lastCount = 0
                    var lastSingle = true
                    while (true) {
                        val ev: PointerEvent = awaitPointerEvent()
                        val pressed = ev.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        pointerCount = maxOf(pointerCount, pressed.size)
                        if (pressed.size >= 2) {
                            val (pc, _, _) = spans(pressed.map { it.previousPosition })
                            val (cc, csx, csy) = spans(pressed.map { it.position })
                            if (pressed.size != lastCount) pinch.reset(csx, csy)
                            lastCount = pressed.size
                            val pv = gate.filter(cc - pc)
                            pan(pv.x, pv.y)
                            val (fx, fy) = pinch.factors(csx, csy)
                            val fyy = if (lockY) 1f else fy
                            if (fx != 1f || fyy != 1f) { viewport.zoom(fx, fyy, cc.x, cc.y); cb.onViewChanged() }
                            tracker.resetTracking()
                            lastSingle = false
                        } else {
                            lastCount = 1
                            val ch = pressed[0]
                            val d = gate.filter(ch.positionChange())
                            if (!lastSingle) tracker.resetTracking()
                            pan(d.x, d.y)
                            tracker.addPosition(ch.uptimeMillis, ch.position)
                            lastSingle = true
                        }
                        ev.changes.forEach { it.consume() }
                    }
                    if (lastSingle) {
                        val v = tracker.calculateVelocity()
                        if (hypot(v.x, v.y) > 350f) {
                            flingJob = scope.launch {
                                var vx = if (gate.xUnlocked) v.x else 0f
                                var vy = if (gate.yUnlocked) v.y else 0f
                                var last = withFrameNanos { it }
                                while (isActive && hypot(vx, vy) > 25f) {
                                    val now = withFrameNanos { it }
                                    val dt = (now - last) / 1e9f
                                    last = now
                                    pan(vx * dt, vy * dt)
                                    val k = exp(-dt * 4.2f)
                                    vx *= k; vy *= k
                                }
                            }
                        }
                    }
                }
            }
        }
    }

/** Vertical drag on the price axis scales price; double-tap restores auto-fit. */
fun Modifier.priceAxisGestures(viewport: ChartViewport, onAutoFit: () -> Unit): Modifier =
    pointerInput(viewport) {
        var lastTap = 0L
        awaitEachGesture {
            val down = awaitFirstDown()
            var moved = false
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.pressed } ?: break
                val dy = ch.positionChange().y
                if (dy != 0f) {
                    moved = true
                    viewport.zoom(1f, exp(-dy * 0.006f), 0f, viewport.plotH / 2)
                }
                ch.consume()
            }
            if (!moved) {
                val now = System.currentTimeMillis()
                if (now - lastTap < 320) { onAutoFit(); lastTap = 0L } else lastTap = now
            }
            down.consume()
        }
    }

/** Horizontal drag on the time axis scales time around the right edge. */
fun Modifier.timeAxisGestures(viewport: ChartViewport, onReset: () -> Unit): Modifier =
    pointerInput(viewport) {
        var lastTap = 0L
        awaitEachGesture {
            awaitFirstDown()
            var moved = false
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.pressed } ?: break
                val dx = ch.positionChange().x
                if (dx != 0f) {
                    moved = true
                    viewport.zoom(exp(dx * 0.006f), 1f, viewport.plotW, 0f)
                }
                ch.consume()
            }
            if (!moved) {
                val now = System.currentTimeMillis()
                if (now - lastTap < 320) { onReset(); lastTap = 0L } else lastTap = now
            }
        }
    }
