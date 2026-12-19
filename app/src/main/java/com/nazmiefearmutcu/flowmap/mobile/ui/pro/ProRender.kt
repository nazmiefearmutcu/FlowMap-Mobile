package com.nazmiefearmutcu.flowmap.mobile.ui.pro

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ChartType
import com.nazmiefearmutcu.flowmap.mobile.engine.ta.Bars
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartViewport
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** Index of the first bar whose open time is ≥ [t]. */
fun LongArray.lowerBound(t: Long): Int {
    var lo = 0
    var hi = size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (this[mid] < t) lo = mid + 1 else hi = mid
    }
    return lo
}

/** First and last bar index touching the visible window (inclusive); empty when last < first. */
fun visibleRange(t: LongArray, vp: ChartViewport, intervalMs: Long, extra: Int = 1): IntRange {
    if (t.isEmpty()) return IntRange.EMPTY
    val i0 = max(0, t.lowerBound((vp.xMin - intervalMs).toLong()) - extra)
    var i1 = t.lowerBound(vp.xMax.toLong() + 1) - 1 + extra
    i1 = min(t.size - 1, i1)
    return i0..i1
}

/** The candles in the selected style. [o]/[h]/[l]/[c] may be Heikin-Ashi values. */
fun DrawScope.drawSeries(
    type: ChartType,
    vp: ChartViewport,
    t: LongArray,
    o: DoubleArray,
    h: DoubleArray,
    l: DoubleArray,
    c: DoubleArray,
    intervalMs: Long,
    up: Color,
    down: Color,
    line: Color,
) {
    val r = visibleRange(t, vp, intervalMs)
    if (r.isEmpty()) return
    val bw = (intervalMs / vp.xSpan * size.width).toFloat()
    val half = intervalMs / 2.0
    fun x(i: Int) = vp.xToPx(t[i] + half)
    when (type) {
        ChartType.CANDLES, ChartType.HOLLOW, ChartType.HEIKIN_ASHI -> {
            val wickUp = Path()
            val wickDn = Path()
            val bodyUp = Path()
            val bodyDn = Path()
            val hollowUp = Path()
            val hollowDn = Path()
            val body = max(1f, bw * 0.7f)
            val wide = bw >= 3f
            for (i in r) {
                val xx = x(i)
                val rising = if (type == ChartType.HOLLOW) (i == 0 || c[i] >= c[i - 1]) else c[i] >= o[i]
                val yh = vp.yToPx(h[i])
                val yl = vp.yToPx(l[i])
                val wick = if (rising) wickUp else wickDn
                if (!wide) { wick.moveTo(xx, yh); wick.lineTo(xx, yl); continue }
                val yo = vp.yToPx(o[i])
                val yc = vp.yToPx(c[i])
                val top = min(yo, yc)
                val bot = max(yo, yc).let { if (it - top < 1f) top + 1f else it }
                wick.moveTo(xx, min(yh, yl)); wick.lineTo(xx, top)
                wick.moveTo(xx, bot); wick.lineTo(xx, max(yh, yl))
                val rect = androidx.compose.ui.geometry.Rect(xx - body / 2, top, xx + body / 2, bot)
                if (type == ChartType.HOLLOW && c[i] >= o[i]) (if (rising) hollowUp else hollowDn).addRect(rect)
                else (if (rising) bodyUp else bodyDn).addRect(rect)
            }
            val ww = if (wide) max(1f, density * 0.9f) else max(1f, bw * 0.8f)
            drawPath(wickUp, up, style = Stroke(ww))
            drawPath(wickDn, down, style = Stroke(ww))
            drawPath(bodyUp, up)
            drawPath(bodyDn, down)
            drawPath(hollowUp, up, style = Stroke(max(1f, density)))
            drawPath(hollowDn, down, style = Stroke(max(1f, density)))
        }
        ChartType.BARS -> {
            val pu = Path()
            val pd = Path()
            val tick = max(1.5f, bw * 0.35f)
            for (i in r) {
                val xx = x(i)
                val p = if (c[i] >= o[i]) pu else pd
                p.moveTo(xx, vp.yToPx(h[i])); p.lineTo(xx, vp.yToPx(l[i]))
                if (bw >= 3f) {
                    val yo = vp.yToPx(o[i]); val yc = vp.yToPx(c[i])
                    p.moveTo(xx - tick, yo); p.lineTo(xx, yo)
                    p.moveTo(xx, yc); p.lineTo(xx + tick, yc)
                }
            }
            val sw = max(1f, min(density * 1.4f, bw * 0.25f))
            drawPath(pu, up, style = Stroke(sw))
            drawPath(pd, down, style = Stroke(sw))
        }
        ChartType.HIGH_LOW -> {
            val p = Path()
            for (i in r) { val xx = x(i); p.moveTo(xx, vp.yToPx(h[i])); p.lineTo(xx, vp.yToPx(l[i])) }
            drawPath(p, line.copy(alpha = 0.85f), style = Stroke(max(1.5f, bw * 0.55f), cap = StrokeCap.Round))
        }
        ChartType.COLUMNS -> {
            val pu = Path()
            val pd = Path()
            val body = max(1f, bw * 0.7f)
            for (i in r) {
                val xx = x(i)
                val yc = vp.yToPx(c[i])
                val rising = i == 0 || c[i] >= c[i - 1]
                (if (rising) pu else pd).addRect(androidx.compose.ui.geometry.Rect(xx - body / 2, yc, xx + body / 2, size.height))
            }
            drawPath(pu, up.copy(alpha = 0.75f))
            drawPath(pd, down.copy(alpha = 0.75f))
        }
        ChartType.LINE, ChartType.LINE_MARKERS, ChartType.STEP, ChartType.AREA, ChartType.BASELINE -> {
            val path = Path()
            var first = true
            var prevY = 0f
            for (i in r) {
                val xx = x(i)
                val yy = vp.yToPx(c[i])
                if (first) { path.moveTo(xx, yy); first = false }
                else if (type == ChartType.STEP) { path.lineTo(xx, prevY); path.lineTo(xx, yy) }
                else path.lineTo(xx, yy)
                prevY = yy
            }
            val x0 = x(r.first)
            val x1 = x(r.last)
            when (type) {
                ChartType.AREA -> {
                    val area = Path().apply { addPath(path); lineTo(x1, size.height); lineTo(x0, size.height); close() }
                    drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = 0.32f), line.copy(alpha = 0.02f))))
                    drawPath(path, line, style = Stroke(1.8f * density))
                }
                ChartType.BASELINE -> {
                    val baseIdx = max(r.first, t.lowerBound(vp.xMin.toLong()))
                    val baseY = vp.yToPx(c[min(baseIdx, t.size - 1)])
                    val area = Path().apply { addPath(path); lineTo(x1, baseY); lineTo(x0, baseY); close() }
                    clipRect(bottom = baseY) {
                        drawPath(area, up.copy(alpha = 0.22f))
                        drawPath(path, up, style = Stroke(1.8f * density))
                    }
                    clipRect(top = baseY) {
                        drawPath(area, down.copy(alpha = 0.22f))
                        drawPath(path, down, style = Stroke(1.8f * density))
                    }
                    drawLine(line.copy(alpha = 0.4f), Offset(0f, baseY), Offset(size.width, baseY), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                }
                else -> {
                    drawPath(path, line, style = Stroke(1.8f * density))
                    if (type == ChartType.LINE_MARKERS && bw > 5f) for (i in r) drawCircle(line, min(3.5f * density, bw * 0.25f), Offset(x(i), vp.yToPx(c[i])))
                }
            }
        }
    }
}

/** Maps a value to a pane's vertical pixel. */
class PaneScale(val lo: Double, val hi: Double, val height: Float, val top: Float = 0f) {
    fun y(v: Double): Float = (top + (hi - v) / (hi - lo) * height).toFloat()
    fun value(py: Float): Double = hi - (py - top) / height * (hi - lo)
}

/** Fits a pane's value range to its visible values (or its fixed range). */
fun paneScale(out: IndicatorOutput, r: IntRange, height: Float, pad: Double = 0.1): PaneScale? {
    out.range?.let { (a, b) -> return PaneScale(a, b, height) }
    var lo = Double.MAX_VALUE
    var hi = -Double.MAX_VALUE
    var zeroBased = false
    for (p in out.plots) {
        if (p.kind == PlotKind.HIST || p.kind == PlotKind.COLUMNS) zeroBased = true
        for (i in r) {
            val k = i - p.shift
            if (k < 0 || k >= p.values.size) continue
            val v = p.values[k]
            if (v.isNaN() || v.isInfinite()) continue
            lo = min(lo, v); hi = max(hi, v)
        }
    }
    if (lo > hi) return null
    if (zeroBased) { lo = min(lo, 0.0); hi = max(hi, 0.0) }
    if (hi - lo < 1e-12) { hi += 1.0; lo -= 1.0 }
    val span = hi - lo
    val top = hi + span * pad
    val bottom = if (zeroBased && lo >= 0) 0.0 else lo - span * pad
    return PaneScale(bottom, top, height)
}

/** Draws one indicator's bands and plots. [y] maps a value to a pixel in this canvas. */
fun DrawScope.drawIndicator(out: IndicatorOutput, vp: ChartViewport, t: LongArray, intervalMs: Long, y: (Double) -> Float, zeroY: Float = size.height) {
    val r = visibleRange(t, vp, intervalMs, extra = 2)
    if (r.isEmpty()) return
    val half = intervalMs / 2.0
    val bw = (intervalMs / vp.xSpan * size.width).toFloat()
    fun xAt(i: Int): Float {
        // A shifted value lands beyond the last bar: extrapolate the time grid.
        val tt = if (i < t.size) t[i] else t.last() + (i - t.size + 1).toLong() * intervalMs
        val t0 = if (i < 0) t.first() + i.toLong() * intervalMs else tt
        return vp.xToPx(t0 + half)
    }
    // Bands first so lines stay on top.
    for (b in out.bands) {
        val up = out.plots.getOrNull(b.upper) ?: continue
        val lo = out.plots.getOrNull(b.lower) ?: continue
        val shift = up.shift
        val from = r.first
        val to = r.last + max(0, shift)
        var i = from
        while (i <= to) {
            // One polygon per run of valid values with the same ordering.
            val k0 = i - shift
            if (k0 < 0 || k0 >= up.values.size || up.values[k0].isNaN() || lo.values[k0].isNaN()) { i++; continue }
            val above = up.values[k0] >= lo.values[k0]
            val top = Path()
            val bottom = ArrayList<Offset>()
            var j = i
            while (j <= to) {
                val k = j - shift
                if (k < 0 || k >= up.values.size || up.values[k].isNaN() || lo.values[k].isNaN()) break
                if ((up.values[k] >= lo.values[k]) != above && b.altColor != null) break
                val xx = xAt(j)
                if (j == i) top.moveTo(xx, y(up.values[k])) else top.lineTo(xx, y(up.values[k]))
                bottom += Offset(xx, y(lo.values[k]))
                j++
            }
            for (q in bottom.indices.reversed()) top.lineTo(bottom[q].x, bottom[q].y)
            top.close()
            drawPath(top, if (above || b.altColor == null) b.color else b.altColor)
            i = if (j == i) i + 1 else j
        }
    }
    for (p in out.plots) {
        when (p.kind) {
            PlotKind.LINE, PlotKind.STEP -> {
                val signs = p.signs
                if (signs == null) {
                    val path = Path()
                    var started = false
                    var prevY = 0f
                    for (i in r.first..(r.last + max(0, p.shift))) {
                        val k = i - p.shift
                        if (k < 0 || k >= p.values.size) continue
                        val v = p.values[k]
                        if (v.isNaN()) { started = false; continue }
                        val xx = xAt(i)
                        val yy = y(v)
                        if (!started) { path.moveTo(xx, yy); started = true }
                        else if (p.kind == PlotKind.STEP) { path.lineTo(xx, prevY); path.lineTo(xx, yy) }
                        else path.lineTo(xx, yy)
                        prevY = yy
                    }
                    drawPath(path, p.color, style = Stroke(p.width * density))
                } else {
                    // Coloured by direction (Supertrend): break the line where the sign flips.
                    val pu = Path()
                    val pd = Path()
                    var prev = 0
                    var prevY = 0f
                    for (i in r) {
                        if (i >= p.values.size) break
                        val v = p.values[i]
                        if (v.isNaN()) { prev = 0; continue }
                        val xx = xAt(i)
                        val yy = y(v)
                        val path = if (signs[i] >= 0) pu else pd
                        if (signs[i] != prev) path.moveTo(xx, yy) else { path.lineTo(xx, prevY); path.lineTo(xx, yy) }
                        prev = signs[i]
                        prevY = yy
                    }
                    drawPath(pu, p.color, style = Stroke(p.width * density))
                    drawPath(pd, p.altColor ?: p.color, style = Stroke(p.width * density))
                }
            }
            PlotKind.DOTS -> {
                val rad = max(1.2f * density, min(2.5f * density, bw * 0.18f))
                for (i in r) {
                    if (i >= p.values.size) break
                    val v = p.values[i]
                    if (v.isNaN()) continue
                    val col = if ((p.signs?.get(i) ?: 1) >= 0) p.color else (p.altColor ?: p.color)
                    drawCircle(col, rad, Offset(xAt(i), y(v)))
                }
            }
            PlotKind.HIST -> {
                val w = max(1f, bw * 0.6f)
                val z = y(0.0)
                for (i in r) {
                    if (i >= p.values.size) break
                    val v = p.values[i]
                    if (v.isNaN()) continue
                    val prev = if (i > 0) p.values[i - 1] else Double.NaN
                    val growing = prev.isNaN() || abs(v) >= abs(prev)
                    val base = if (v >= 0) p.color else (p.altColor ?: p.color)
                    val col = if (growing) base else base.copy(alpha = 0.45f)
                    val yy = y(v)
                    drawRect(col, Offset(xAt(i) - w / 2, min(z, yy)), Size(w, max(1f, abs(yy - z))))
                }
            }
            PlotKind.COLUMNS -> {
                val w = max(1f, bw * 0.7f)
                val z = if (zeroY.isNaN()) size.height else zeroY
                val pu = Path()
                val pd = Path()
                for (i in r) {
                    if (i >= p.values.size) break
                    val v = p.values[i]
                    if (v.isNaN()) continue
                    val yy = y(v)
                    val xx = xAt(i)
                    val rect = androidx.compose.ui.geometry.Rect(xx - w / 2, min(z, yy), xx + w / 2, max(z, yy).let { if (it - min(z, yy) < 1f) min(z, yy) + 1f else it })
                    if ((p.signs?.get(i) ?: 1) >= 0) pu.addRect(rect) else pd.addRect(rect)
                }
                drawPath(pu, p.color)
                drawPath(pd, p.altColor ?: p.color)
            }
        }
    }
}

/** Price-axis ticks; on a log axis they are evenly spaced in percentage and rounded to nice values. */
fun priceTicks(vp: ChartViewport, count: Int): List<Double> {
    if (!vp.logY) {
        val step = Fmt.niceStep((vp.priceMax - vp.priceMin) / count)
        val out = ArrayList<Double>()
        var p = ceil(vp.priceMin / step) * step
        while (p <= vp.priceMax && out.size < 40) { out += p; p += step }
        return out
    }
    val out = LinkedHashSet<Double>()
    val span = vp.yMax - vp.yMin
    for (k in 0..count) {
        val price = exp(vp.yMin + span * k / count)
        val local = Fmt.niceStep(price * (exp(span / count) - 1) / 2)
        val tick = (price / local).roundToLong() * local
        if (tick > vp.priceMin && tick < vp.priceMax) out += tick
    }
    return out.toList()
}

private val timeSteps = longArrayOf(
    5_000, 10_000, 15_000, 30_000, 60_000, 120_000, 300_000, 900_000, 1_800_000, 3_600_000, 7_200_000, 14_400_000, 21_600_000, 43_200_000,
    86_400_000, 2 * 86_400_000L, 7 * 86_400_000L, 14 * 86_400_000L, 30 * 86_400_000L, 91 * 86_400_000L, 182 * 86_400_000L, 365 * 86_400_000L,
)

fun timeTicks(vp: ChartViewport, count: Int): List<Long> {
    val raw = vp.xSpan / count
    val step = timeSteps.firstOrNull { it >= raw } ?: timeSteps.last()
    val tz = Fmt.timeZone
    val offset = if (step >= 3_600_000L) tz.getOffset(vp.xMin.toLong()).toLong() else 0L
    var t = (floor((vp.xMin + offset) / step) * step).toLong() - offset
    val out = ArrayList<Long>()
    while (t <= vp.xMax && out.size < 24) { if (t >= vp.xMin) out += t; t += step }
    return out
}

class AxisTick(val x: Long, val label: String)

/**
 * Time-axis ticks in chart space. With [session] (stocks, whose closed hours are cut out), ticks
 * sit on bars where the wall-clock day, month or hour changes and are labelled with real times.
 */
fun axisTicks(vp: ChartViewport, bars: Bars, ms: Long, session: Boolean, max: Int = 5): List<AxisTick> {
    if (!session) {
        val span = vp.xSpan.toLong()
        if (span >= 2 * 365 * 86_400_000L) {
            // Anchor multi-year ticks to January, not to 365-day offsets from 1970.
            val cal = java.util.Calendar.getInstance(Fmt.timeZone)
            cal.timeInMillis = vp.xMin.toLong()
            val year = cal.get(java.util.Calendar.YEAR)
            val stride = ceil(span / (365.25 * 86_400_000.0 * max)).toInt().coerceAtLeast(1)
            cal.clear()
            cal.set(year, java.util.Calendar.JANUARY, 1)
            val ticks = ArrayList<AxisTick>()
            while (cal.timeInMillis <= vp.xMax) {
                val t = cal.timeInMillis
                if (t >= vp.xMin) ticks += AxisTick(t, Fmt.format("yyyy", t))
                cal.add(java.util.Calendar.YEAR, stride)
            }
            return ticks
        }
        return timeTicks(vp, 4).map { AxisTick(it, Fmt.axisTime(it, span)) }
    }
    val r = visibleRange(bars.t, vp, ms, 0)
    if (r.isEmpty() || r.first == r.last) return emptyList()
    val tz = Fmt.timeZone
    fun local(t: Long) = t + tz.getOffset(t)
    val spanReal = bars.real[r.last] - bars.real[r.first]
    val day = 86_400_000L
    val out = ArrayList<AxisTick>()
    val cal = java.util.Calendar.getInstance(tz)
    fun monthKey(t: Long): Int { cal.timeInMillis = t; return cal.get(java.util.Calendar.YEAR) * 12 + cal.get(java.util.Calendar.MONTH) }
    for (i in (r.first + 1)..r.last) {
        val a = bars.real[i - 1]
        val b = bars.real[i]
        val label: String? = when {
            ms >= day && spanReal > 400 * day -> if (monthKey(a) / 12 != monthKey(b) / 12) Fmt.format("yyyy", b) else null
            ms >= day -> if (monthKey(a) != monthKey(b)) Fmt.format("MMM", b) else null
            spanReal > 36 * 3_600_000L -> if (Math.floorDiv(local(a), day) != Math.floorDiv(local(b), day)) Fmt.format("MMM d", b) else null
            else -> if (Math.floorDiv(local(a), 3_600_000L) != Math.floorDiv(local(b), 3_600_000L)) Fmt.format("HH:mm", b) else null
        }
        if (label != null) out += AxisTick(bars.t[i], label)
    }
    if (out.size <= max) return out
    val k = (out.size + max - 1) / max
    return out.filterIndexed { idx, _ -> idx % k == 0 }
}

/** Countdown to a candle's close: "42s", "12:05", "3:12:05" or "2d 4h". */
fun countdown(ms: Long): String {
    if (ms <= 0) return "0s"
    val s = ms / 1000
    return when {
        s < 60 -> "${s}s"
        s < 3600 -> String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60)
        s < 86_400 -> String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
        else -> "${s / 86_400}d ${(s % 86_400) / 3600}h"
    }
}

/** Keeps [Bars] arrays compatible with [drawSeries] for Heikin-Ashi or plain candles. */
fun seriesArrays(b: Bars, type: ChartType): List<DoubleArray> =
    if (type == ChartType.HEIKIN_ASHI) com.nazmiefearmutcu.flowmap.mobile.engine.ta.TA.heikinAshi(b) else listOf(b.o, b.h, b.l, b.c)
