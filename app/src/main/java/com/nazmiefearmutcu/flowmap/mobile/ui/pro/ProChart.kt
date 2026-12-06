package com.nazmiefearmutcu.flowmap.mobile.ui.pro

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.clampTo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.ChartInk
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.OiPoint
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ChartType
import com.nazmiefearmutcu.flowmap.mobile.data.pro.GridMode
import com.nazmiefearmutcu.flowmap.mobile.data.pro.IndicatorConfig
import com.nazmiefearmutcu.flowmap.mobile.data.pro.PriceScale
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProData
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProSettings
import com.nazmiefearmutcu.flowmap.mobile.engine.ta.Bars
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartGestureCallbacks
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartViewport
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.chartGestures
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.onColor
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.priceAxisGestures
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.timeAxisGestures
import com.nazmiefearmutcu.flowmap.mobile.ui.components.DragHandle
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPanelHeight
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The crosshair: a bar time shared by every pane, plus a value in the pane being touched. */
@Stable
class ProCrosshair {
    var barT by mutableLongStateOf(Long.MIN_VALUE)
    var pane by mutableIntStateOf(-1)
    var value by mutableDoubleStateOf(Double.NaN)
    var sticky = false
    val active: Boolean get() = barT != Long.MIN_VALUE
    fun clear() { barT = Long.MIN_VALUE; value = Double.NaN; sticky = false }
}

/** Live lines drawn over the price pane. NaN hides a line. */
class PriceMarks(
    val last: Double = Double.NaN,
    val bid: Double = Double.NaN,
    val ask: Double = Double.NaN,
    val mark: Double = Double.NaN,
    val alerts: List<Double> = emptyList(),
)

/** A compared symbol drawn as a percentage line against the main series. */
class CompareSeries(val symbol: String, val candles: List<Candle>, val color: Color)

private val axisText = TextStyle(fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
val PRO_AXIS_W: Dp = 64.dp

/**
 * FlowMap's technical chart: a price pane in any of eleven styles with overlay indicators and
 * drawings, any number of resizable indicator panes below it sharing the time axis, a crosshair
 * across all panes, and live price, bid/ask, mark and alert lines.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProChart(
    symbol: String,
    interval: Interval,
    data: ProData,
    settings: ProSettings,
    marks: PriceMarks,
    compare: List<CompareSeries>,
    oi: List<OiPoint>,
    draw: DrawController,
    vp: ChartViewport,
    cross: ProCrosshair,
    haptics: Boolean,
    onLoadOlder: () -> Unit,
    onEditIndicator: (IndicatorConfig, Boolean) -> Unit,
    onPriceLongPress: (Double) -> Unit,
    modifier: Modifier = Modifier,
    /** Cuts closed-market hours out of the time axis (US stocks); null for 24/7 markets. */
    timeMap: com.nazmiefearmutcu.flowmap.mobile.data.stocks.UsSessionTime? = null,
    /** Whether the market is trading now (no candle countdown otherwise). */
    liveSession: Boolean = true,
    /** Latest time a candle can close today (end of the stock session). */
    countdownCap: Long = Long.MAX_VALUE,
    /** Currency of traded value in the volume pane. */
    quoteName: String = "USDT",
    /** Marks pre-market and after-hours bars (by wall-clock time) so they are shaded. */
    extendedAt: ((Long) -> Boolean)? = null,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 128)
    val candles = remember(data.candles, timeMap) { if (timeMap == null) data.candles else data.candles.map { it.copy(t = timeMap.toAxis(it.t)) } }
    val ms = interval.ms
    val session = timeMap != null
    draw.toAxis = timeMap?.let { m -> { t: Long -> m.toAxis(t) } } ?: { t: Long -> t }
    draw.toReal = timeMap?.let { m -> { x: Long -> m.toReal(x) } } ?: { x: Long -> x }
    val bars = remember(data.version, candles) { Bars.of(candles, if (timeMap == null) null else LongArray(data.candles.size) { data.candles[it].t }) }
    val series = remember(bars, settings.chartType) { seriesArrays(bars, settings.chartType) }
    val up = Fm.up
    val down = Fm.down
    val ctx = remember(ms, oi, quoteName) { IndCtx(ms, oi, quoteName) }
    val overlayOut = remember(bars, settings.overlays, ctx, up, down) {
        settings.overlays.filter { !it.hidden }.mapNotNull { c -> IndicatorDefs.get(c.id)?.let { d -> c to d.compute(bars, c.params, ctx) } }
    }
    val paneOut = remember(bars, settings.panes, ctx, up, down) {
        settings.panes.mapNotNull { c -> IndicatorDefs.get(c.id)?.let { d -> c to d.compute(bars, c.params, ctx) } }
    }
    // Gesture handlers start once per viewport and outlive recompositions: they read the latest
    // data through these references instead of capturing values that go stale.
    val refs = remember { ProRefs() }
    refs.bars = bars
    refs.candles = candles
    refs.data = data
    refs.haptics = haptics
    refs.panes = paneOut.map { it.second }
    val loadOlder by rememberUpdatedState(onLoadOlder)
    val longPressPrice by rememberUpdatedState(onPriceLongPress)
    val tol = with(density) { 16.dp.toPx() }

    // Scale mode
    vp.logY = settings.scale == PriceScale.LOG
    vp.invertY = settings.invert

    // First view: the last ~90 bars with room on the right.
    LaunchedEffect(symbol, interval, candles.isNotEmpty()) {
        if (candles.isEmpty()) return@LaunchedEffect
        val last = candles.last().t
        vp.dataStart = candles.first().t.toDouble()
        vp.dataEnd = (last + ms).toDouble()
        vp.minXSpan = ms * 8.0
        if (!vp.initialized) {
            vp.follow = true
            vp.autoY = true
            val c = candles.last().c
            vp.set((last - 90 * ms).toDouble(), (last + 8 * ms).toDouble(), vp.toSpace(c * 0.98), vp.toSpace(c * 1.02))
        }
    }
    // Keep the data limits and the live edge current.
    LaunchedEffect(data.version) {
        if (candles.isEmpty() || !vp.initialized) return@LaunchedEffect
        vp.dataStart = candles.first().t.toDouble()
        vp.dataEnd = (candles.last().t + ms).toDouble()
        vp.followTo((candles.last().t + ms).toDouble(), 0.08)
    }
    // Price auto-fit follows the visible bars (and overlays) whenever the view or the data moves.
    // Height of the legend over the price pane: auto-fit keeps the bars below it.
    var legendPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(vp, bars, overlayOut, settings.chartType, settings.scale) {
        snapshotFlow { listOf(vp.revision, vp.autoY, vp.logY, legendPx) }.distinctUntilChanged().collect {
            if (!vp.autoY || bars.size == 0) return@collect
            val r = visibleRange(bars.t, vp, ms, extra = 0)
            if (r.isEmpty()) return@collect
            var lo = Double.MAX_VALUE
            var hi = -Double.MAX_VALUE
            val lineOnly = settings.chartType in setOf(ChartType.LINE, ChartType.LINE_MARKERS, ChartType.STEP, ChartType.AREA, ChartType.BASELINE)
            for (i in r) {
                if (lineOnly) { lo = min(lo, series[3][i]); hi = max(hi, series[3][i]) }
                else { lo = min(lo, series[2][i]); hi = max(hi, series[1][i]) }
            }
            for ((_, out) in overlayOut) for (p in out.plots) {
                if (p.shift != 0) continue
                for (i in r) { val v = p.values.getOrElse(i) { Double.NaN }; if (!v.isNaN()) { lo = min(lo, v); hi = max(hi, v) } }
            }
            if (settings.chartType == ChartType.COLUMNS) lo -= (hi - lo) * 0.6
            if (lo < hi) {
                val a = vp.toSpace(lo)
                val b = vp.toSpace(hi)
                val span = b - a
                val bottom = a - span * 0.07
                // Reserve the legend's share of the height at the top, plus a small margin.
                val top = (legendPx / vp.plotH).toDouble().coerceIn(0.0, 0.45)
                val total = (b + span * 0.05 - bottom) / (1 - top)
                vp.setY(bottom, bottom + total)
            }
        }
    }
    // Load older history when the left edge comes near the first bar.
    fun maybeLoadOlder() {
        val d = refs.data
        if (d.reachedStart || d.loadingOlder || d.candles.isEmpty()) return
        if (vp.xMin < vp.dataStart + vp.xSpan * 0.3) loadOlder()
    }
    LaunchedEffect(data.version) { maybeLoadOlder() }

    // One-second clock for the candle countdown.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(settings.countdown) {
        while (settings.countdown) { now = System.currentTimeMillis(); delay(1000 - now % 1000) }
    }

    fun barAt(px: Float): Int {
        val b = refs.bars
        if (b.size == 0) return -1
        val t = vp.pxToX(px).toLong()
        val i = b.t.lowerBound(t + 1) - 1
        return i.coerceIn(0, b.size - 1)
    }
    fun setCross(px: Float, pane: Int, value: Double, tick: Boolean) {
        val i = barAt(px)
        if (i < 0) return
        val bt = refs.bars.t[i]
        if (tick && refs.haptics && bt != cross.barT) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        cross.barT = bt
        cross.pane = pane
        cross.value = value
    }
    val reset = {
        cross.clear()
        val cs = refs.candles
        if (cs.isNotEmpty()) {
            val last = cs.last().t
            vp.follow = true
            vp.autoY = true
            vp.set((last - 90 * ms).toDouble(), (last + 8 * ms).toDouble(), vp.yMin, vp.yMax)
        }
    }

    // Percent / indexed axes use the first visible close as their base.
    fun baseClose(): Double {
        if (bars.size == 0) return Double.NaN
        val i = bars.t.lowerBound(vp.xMin.toLong()).coerceIn(0, bars.size - 1)
        return bars.c[i]
    }

    ChartTone.update(settings)
    val ink = ChartTone.ink
    val bg = ChartTone.bg
    // Indicator panes take a share of the chart's height, so the price pane keeps at least 40 %
    // however small the window is made; each share is remembered.
    val fractions = paneOut.map { (cfg, _) -> rememberPaneFraction(cfg.id) }
    BoxWithConstraints(modifier.background(bg)) {
    val totalDp = (maxHeight - 20.dp - 10.dp * paneOut.size).coerceAtLeast(1.dp)
    val sum = fractions.sumOf { it.value.toDouble() }.toFloat()
    val scaleDown = if (sum > 0.6f) 0.6f / sum else 1f
    Column(Modifier.fillMaxSize()) {
        // ── Price pane ──────────────────────────────────────────────────────────────────────────
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(
                Modifier.weight(1f).fillMaxHeight().clipToBounds()
                    .onSizeChanged { vp.plotW = it.width.toFloat().coerceAtLeast(1f); vp.plotH = it.height.toFloat().coerceAtLeast(1f) }
                    .chartGestures(
                        vp, scope,
                        ChartGestureCallbacks(
                            onTap = { p ->
                                if (!draw.tap(p, vp, ms, tol)) {
                                    if (cross.active && cross.sticky) cross.clear() else { setCross(p.x, -1, vp.pxToY(p.y), false); cross.sticky = true }
                                }
                            },
                            onDoubleTap = { reset() },
                            onScrubStart = { p ->
                                if (refs.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                setCross(p.x, -1, vp.pxToY(p.y), false); cross.sticky = true
                            },
                            onScrub = { p -> setCross(p.x, -1, vp.pxToY(p.y), true) },
                            onScrubEnd = { },
                            onInteraction = { if (!cross.sticky) cross.clear() },
                            claim = { p -> draw.claim(p, vp, refs.candles, ms, tol) },
                            onViewChanged = { maybeLoadOlder() },
                        ),
                    ),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    vp.revision
                    vp.plotW = size.width
                    vp.plotH = size.height
                    drawPricePane(
                        vp, bars, series, settings, overlayOut, compare, marks, draw, cross, measurer, ms, symbol, interval, ink, bg, ::baseClose, session, extendedAt,
                    )
                }
                // Legend and data bar
                Column(Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 4.dp, end = 6.dp).onSizeChanged { legendPx = it.height + 8 }) {
                    if (settings.dataBar && bars.size > 0) {
                        val i = if (cross.active) bars.t.lowerBound(cross.barT).coerceIn(0, bars.size - 1) else bars.size - 1
                        DataBar(bars, i)
                    }
                    if (settings.legend) {
                        overlayOut.forEach { (cfg, out) ->
                            val i = if (cross.active) bars.t.lowerBound(cross.barT).coerceIn(0, max(0, bars.size - 1)) else bars.size - 1
                            Legend(out, i, Modifier.clickable { onEditIndicator(cfg, false) })
                        }
                        compare.forEach { cs ->
                            val base = baseClose()
                            val ci = cs.candles.lastOrNull()?.c
                            val b0 = cs.candles.firstOrNull { it.t >= vp.xMin }?.c
                            val pct = if (ci != null && b0 != null && b0 > 0) (ci / b0 - 1) * 100 else Double.NaN
                            if (!base.isNaN()) Text("${cs.symbol.removeSuffix("USDT")} ${Fmt.pct(pct)}", color = cs.color, fontSize = 10.sp, style = Fm.num)
                        }
                    }
                }
                // Crosshair on the price pane: a quick way to set a price alert at that level.
                if (cross.active && cross.pane == -1 && !cross.value.isNaN()) {
                    vp.revision
                    val yDp = with(density) { vp.yToPx(cross.value).toDp() }
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(top = (yDp - 12.dp).coerceAtLeast(0.dp), end = 4.dp)
                            .clip(RoundedCornerShape(6.dp)).background(Fm.orange).clickable { longPressPrice(cross.value) }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) { Text(tr("+ Alert", "+ Alarm"), color = onColor(Fm.orange), fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                }
                if (data.loading && candles.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Fm.cyan, strokeWidth = 3.dp)
                if (data.loadingOlder) CircularProgressIndicator(Modifier.align(Alignment.CenterStart).padding(8.dp).size(20.dp), color = Fm.textDim, strokeWidth = 2.dp)
                if (!vp.follow && candles.isNotEmpty()) {
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(Fm.surfaceTop)
                            .clickable { vp.follow = true; vp.autoY = true; vp.followTo((candles.last().t + ms).toDouble(), 0.08) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, tr("Back to the latest bar", "Son muma dön"), tint = Fm.text, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Box(
                Modifier.width(PRO_AXIS_W).fillMaxHeight()
                    .priceAxisGestures(vp) { vp.autoY = true },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    vp.revision
                    drawPriceAxis(vp, settings, marks, cross, bars, interval, now, measurer, ::baseClose, draw, if (liveSession) countdownCap else Long.MIN_VALUE)
                }
            }
        }
        // ── Indicator panes ─────────────────────────────────────────────────────────────────────
        paneOut.forEachIndexed { k, (cfg, out) ->
            val frac = fractions[k]
            val paneH = totalDp * (frac.value * scaleDown)
            refs.paneH[k] = paneH

            DragHandle(
                onDrag = { d -> frac.drag(-d / totalDp, others = sum - frac.value) },
                onDragEnd = frac::save, onDoubleTap = frac::reset, height = 10.dp,
            )
            Row(Modifier.fillMaxWidth().height(paneH)) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().clipToBounds()
                        .chartGestures(
                            vp, scope,
                            ChartGestureCallbacks(
                                onTap = { p -> if (cross.active && cross.sticky) cross.clear() else { setCross(p.x, k, Double.NaN, false); cross.sticky = true; cross.value = refs.paneValue(k, vp, ms, p.y, density) } },
                                onDoubleTap = { reset() },
                                onScrubStart = { p -> if (refs.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress); setCross(p.x, k, refs.paneValue(k, vp, ms, p.y, density), false); cross.sticky = true },
                                onScrub = { p -> setCross(p.x, k, refs.paneValue(k, vp, ms, p.y, density), true) },
                                onScrubEnd = { },
                                onInteraction = { if (!cross.sticky) cross.clear() },
                                onViewChanged = { maybeLoadOlder() },
                            ),
                            lockY = true,
                        ),
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        vp.revision
                        drawPane(out, vp, bars, ms, cross, k, settings.grid, ink, session)
                    }
                    val i = if (cross.active) bars.t.lowerBound(cross.barT).coerceIn(0, max(0, bars.size - 1)) else bars.size - 1
                    Legend(out, i, Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 2.dp).clickable { onEditIndicator(cfg, true) })
                }
                Box(Modifier.width(PRO_AXIS_W).fillMaxHeight()) {
                    Canvas(Modifier.fillMaxSize()) {
                        vp.revision
                        drawPaneAxis(out, vp, bars, ms, cross, k, measurer)
                    }
                }
            }
        }
        // ── Time axis ───────────────────────────────────────────────────────────────────────────
        Row(Modifier.fillMaxWidth().height(20.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().timeAxisGestures(vp) { reset() }) {
                Canvas(Modifier.fillMaxSize()) {
                    vp.revision
                    drawTimeAxis(vp, cross, ms, measurer, bars, session)
                }
            }
            Spacer(Modifier.width(PRO_AXIS_W))
        }
    }
    }
}

/** A pane's share of the chart height (0.08–0.45), remembered per indicator. */
@Stable
class PaneFraction(private val key: String, private val default: Float, initial: Float) {
    var value by androidx.compose.runtime.mutableFloatStateOf(initial)
        private set

    /** Changes the share by [delta], keeping the price pane at 40 % or more given the [others]. */
    fun drag(delta: Float, others: Float) { value = (value + delta).coerceIn(0.08f, maxOf(0.08f, minOf(0.45f, 0.6f - others))) }
    fun save() = com.nazmiefearmutcu.flowmap.mobile.data.AppGraph.settings.setPanelHeight(key, value)
    fun reset() { value = default; com.nazmiefearmutcu.flowmap.mobile.data.AppGraph.settings.clearPanelHeight(key) }
}

@Composable
fun rememberPaneFraction(id: String, default: Float = 0.17f): PaneFraction = remember(id) {
    val key = "pro.frac.$id"
    PaneFraction(key, default, com.nazmiefearmutcu.flowmap.mobile.data.AppGraph.settings.panelHeight(key, default).coerceIn(0.08f, 0.45f))
}

/** Latest values for long-lived gesture handlers (plain fields: reading them must not recompose). */
class ProRefs {
    var bars: Bars = Bars.of(emptyList())
    var candles: List<Candle> = emptyList()
    var data: ProData = ProData()
    var haptics: Boolean = true
    var panes: List<IndicatorOutput> = emptyList()
    val paneH = HashMap<Int, Dp>()

    /** The value under [py] in pane [k], on that pane's current scale. */
    fun paneValue(k: Int, vp: ChartViewport, ms: Long, py: Float, density: androidx.compose.ui.unit.Density): Double {
        val out = panes.getOrNull(k) ?: return Double.NaN
        val hp = with(density) { (paneH[k] ?: 0.dp).toPx() }
        val s = paneScale(out, visibleRange(bars.t, vp, ms, 0), hp) ?: return Double.NaN
        return s.value(py)
    }
}

@Composable
private fun DataBar(b: Bars, i: Int) {
    if (i < 0 || i >= b.size) return
    val prev = if (i > 0) b.c[i - 1] else b.o[i]
    val chg = b.c[i] - prev
    val pct = if (prev != 0.0) chg / prev * 100 else 0.0
    val amp = if (prev != 0.0) (b.h[i] - b.l[i]) / prev * 100 else 0.0
    val col = if (chg >= 0) Fm.up else Fm.down
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(Fmt.format(if (b.size > 1 && b.t[1] - b.t[0] < 60_000L) "MM-dd HH:mm:ss" else "MM-dd HH:mm", b.real[i]), color = ChartTone.textDim, fontSize = 10.sp, style = Fm.num)
        Kv("O", Fmt.price(b.o[i]), col)
        Kv("H", Fmt.price(b.h[i]), col)
        Kv("L", Fmt.price(b.l[i]), col)
        Kv("C", Fmt.price(b.c[i]), col)
        Kv("", Fmt.pct(pct), col)
        Kv(tr("Amp", "Genlik"), Fmt.pct(amp, 2, false), ChartTone.textDim)
        Kv("V", Fmt.compact(b.qv[i]), ChartTone.textDim)
    }
}

@Composable
private fun Kv(k: String, v: String, c: Color) {
    Row {
        if (k.isNotEmpty()) Text("$k ", color = ChartTone.textDim, fontSize = 10.sp, style = Fm.num)
        Text(v, color = c, fontSize = 10.sp, style = Fm.num)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(out: IndicatorOutput, i: Int, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(out.title, color = ChartTone.textDim, fontSize = 10.sp, style = Fm.num)
        out.plots.filter { it.inLegend }.forEach { p ->
            val k = i - p.shift
            val v = if (k in p.values.indices) p.values[k] else Double.NaN
            Text("${p.name}:${if (v.isNaN()) "—" else out.format(v)}", color = if (p.kind == PlotKind.COLUMNS || p.kind == PlotKind.HIST) Fm.textDim else p.color, fontSize = 10.sp, style = Fm.num)
        }
    }
}

private fun DrawScope.grid(vp: ChartViewport, mode: GridMode, horizontal: List<Float>, color: Color, vertical: List<AxisTick>) {
    if (mode == GridMode.BOTH || mode == GridMode.HORIZONTAL) for (y in horizontal) drawLine(color, Offset(0f, y), Offset(size.width, y), 1f)
    if (mode == GridMode.BOTH || mode == GridMode.VERTICAL) for (tick in vertical) {
        val x = vp.xToPx(tick.x.toDouble())
        drawLine(color, Offset(x, 0f), Offset(x, size.height), 1f)
    }
}

private val dashed = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))

private fun DrawScope.drawPricePane(
    vp: ChartViewport,
    bars: Bars,
    series: List<DoubleArray>,
    s: ProSettings,
    overlays: List<Pair<IndicatorConfig, IndicatorOutput>>,
    compare: List<CompareSeries>,
    marks: PriceMarks,
    draw: DrawController,
    cross: ProCrosshair,
    measurer: TextMeasurer,
    ms: Long,
    symbol: String,
    interval: Interval,
    ink: Color,
    bg: Color,
    baseClose: () -> Double,
    session: Boolean,
    extendedAt: ((Long) -> Boolean)?,
) {
    grid(vp, s.grid, priceTicks(vp, 6).map { vp.yToPx(it) }, ChartTone.grid, axisTicks(vp, bars, ms, session))
    // Pre-market and after hours sit on a shaded band with a line at each session edge.
    if (extendedAt != null && s.sessionBands && bars.size > 0) {
        val r = visibleRange(bars.t, vp, ms, 1)
        val shade = ChartTone.ink.copy(alpha = if (ChartTone.bg.luminance() < 0.4f) 0.07f else 0.06f)
        val edge = Fm.orange.copy(alpha = 0.55f)
        var start = -1
        fun band(from: Int, to: Int) {
            val x0 = vp.xToPx(bars.t[from].toDouble())
            val x1 = vp.xToPx((bars.t[to] + ms).toDouble())
            drawRect(shade, Offset(x0, 0f), Size(x1 - x0, size.height))
            drawLine(edge, Offset(x0, 0f), Offset(x0, size.height), 1.5f, pathEffect = dashed)
            drawLine(edge, Offset(x1, 0f), Offset(x1, size.height), 1.5f, pathEffect = dashed)
        }
        if (!r.isEmpty()) {
            for (i in r) {
                val e = extendedAt(bars.real[i])
                if (e && start < 0) start = i
                if (!e && start >= 0) { band(start, i - 1); start = -1 }
            }
            if (start >= 0) band(start, r.last)
        }
    }
    if (s.watermark) {
        val wm = measurer.measure("$symbol · ${interval.label}", TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, color = ink.copy(alpha = 0.05f)))
        drawText(wm, topLeft = Offset((size.width - wm.size.width) / 2, (size.height - wm.size.height) / 2))
    }
    if (bars.size == 0) return
    // Compared symbols, rebased on the first visible close.
    val base = baseClose()
    for (cs in compare) {
        if (cs.candles.isEmpty() || base.isNaN()) continue
        val ct = LongArray(cs.candles.size) { cs.candles[it].t }
        val c0 = cs.candles.getOrNull(ct.lowerBound(vp.xMin.toLong()))?.c ?: continue
        val vals = DoubleArray(cs.candles.size) { base * cs.candles[it].c / c0 }
        drawIndicator(IndicatorOutput(cs.symbol, listOf(Plot(cs.symbol, vals, cs.color, width = 1.6f))), vp, ct, ms, { vp.yToPx(it) })
    }
    for ((_, out) in overlays) drawIndicator(out, vp, bars.t, ms, { vp.yToPx(it) })
    drawSeries(s.chartType, vp, bars.t, series[0], series[1], series[2], series[3], ms, Fm.up, Fm.down, ChartTone.line)

    // Highest high and lowest low on screen.
    if (s.highLow) {
        val r = visibleRange(bars.t, vp, ms, 0)
        if (!r.isEmpty()) {
            var hi = r.first
            var lo = r.first
            for (i in r) { if (series[1][i] > series[1][hi]) hi = i; if (series[2][i] < series[2][lo]) lo = i }
            fun marker(i: Int, price: Double) {
                val x = vp.xToPx(bars.t[i] + ms / 2.0)
                val y = vp.yToPx(price)
                val label = measurer.measure(Fmt.price(price), axisText.copy(color = ChartTone.textDim))
                val toLeft = x > size.width * 0.6f
                val len = 14.dp.toPx()
                val x2 = if (toLeft) x - len else x + len
                drawLine(ChartTone.textDim, Offset(x, y), Offset(x2, y), 1f)
                val tx = if (toLeft) x2 - label.size.width - 2.dp.toPx() else x2 + 2.dp.toPx()
                drawText(label, topLeft = Offset(tx, y - label.size.height / 2))
            }
            marker(hi, series[1][hi])
            marker(lo, series[2][lo])
        }
    }
    // Live lines
    if (s.bidAsk) {
        if (!marks.bid.isNaN()) vp.yToPx(marks.bid).let { drawLine(Fm.up.copy(alpha = 0.7f), Offset(0f, it), Offset(size.width, it), 1f, pathEffect = dashed) }
        if (!marks.ask.isNaN()) vp.yToPx(marks.ask).let { drawLine(Fm.down.copy(alpha = 0.7f), Offset(0f, it), Offset(size.width, it), 1f, pathEffect = dashed) }
    }
    if (s.markLine && !marks.mark.isNaN()) vp.yToPx(marks.mark).let { drawLine(IndColors.c3, Offset(0f, it), Offset(size.width, it), 1.2f, pathEffect = dashed) }
    if (s.alertLines) for (a in marks.alerts) vp.yToPx(a).let { drawLine(Fm.orange, Offset(0f, it), Offset(size.width, it), 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f))) }
    val last = if (!marks.last.isNaN()) marks.last else bars.c[bars.size - 1]
    if (s.lastPriceLine) {
        val col = if (bars.c[bars.size - 1] >= bars.o[bars.size - 1]) Fm.up else Fm.down
        val y = vp.yToPx(last)
        drawLine(col.copy(alpha = 0.85f), Offset(0f, y), Offset(size.width, y), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 4f)))
    }
    // Drawings
    if (!draw.hidden) {
        val g = DrawGeom(vp, ms / 2, draw.toAxis)
        val sel = draw.selected
        for (d in draw.store.items.value) drawDrawing(d, g, d.id == sel, measurer, ms, bg)
        draw.pending?.let { drawDrawing(it, g, true, measurer, ms, bg) }
    }
    // Crosshair
    if (cross.active) {
        val x = vp.xToPx(cross.barT + ms / 2.0)
        drawLine(ChartTone.cross, Offset(x, 0f), Offset(x, size.height), 1f, pathEffect = dashed)
        if (cross.pane == -1 && !cross.value.isNaN()) {
            val y = vp.yToPx(cross.value)
            drawLine(ChartTone.cross, Offset(0f, y), Offset(size.width, y), 1f, pathEffect = dashed)
            drawCircle(ChartTone.cross, 3.dp.toPx(), Offset(x, y))
        }
    }
}

private fun DrawScope.axisTag(text: String, y: Float, fill: Color, measurer: TextMeasurer, sub: String? = null) {
    val l = measurer.measure(text, axisText.copy(color = onColor(fill), fontWeight = FontWeight.Bold))
    val s2 = sub?.let { measurer.measure(it, axisText.copy(color = onColor(fill), fontSize = 9.sp)) }
    val h = l.size.height + (s2?.size?.height ?: 0) + 4.dp.toPx()
    val top = (y - l.size.height / 2f - 2.dp.toPx()).clampTo(size.height - h)
    drawRect(fill, Offset(0f, top), Size(size.width, h))
    drawText(l, topLeft = Offset(4.dp.toPx(), top + 2.dp.toPx()))
    s2?.let { drawText(it, topLeft = Offset(4.dp.toPx(), top + 2.dp.toPx() + l.size.height)) }
}

private fun DrawScope.drawPriceAxis(
    vp: ChartViewport,
    s: ProSettings,
    marks: PriceMarks,
    cross: ProCrosshair,
    bars: Bars,
    interval: Interval,
    now: Long,
    measurer: TextMeasurer,
    baseClose: () -> Double,
    draw: DrawController,
    /** Latest close time for the countdown; Long.MIN_VALUE hides it (market closed). */
    countdownCap: Long,
) {
    val base = baseClose()
    fun label(p: Double): String = when (s.scale) {
        PriceScale.PERCENT -> if (base.isNaN() || base == 0.0) Fmt.price(p) else Fmt.pct((p / base - 1) * 100)
        PriceScale.INDEXED -> if (base.isNaN() || base == 0.0) Fmt.price(p) else String.format(java.util.Locale.US, "%.2f", p / base * 100)
        else -> Fmt.price(p)
    }
    val style = axisText.copy(color = ChartTone.text)
    for (p in priceTicks(vp, 6)) {
        val y = vp.yToPx(p)
        val l = measurer.measure(label(p), style)
        if (y - l.size.height / 2 < 0 || y + l.size.height / 2 > size.height) continue
        drawText(l, topLeft = Offset(5.dp.toPx(), y - l.size.height / 2))
    }
    if (s.alertLines) for (a in marks.alerts) axisTag(Fmt.price(a), vp.yToPx(a), Fm.orange, measurer)
    if (s.markLine && !marks.mark.isNaN()) axisTag(Fmt.price(marks.mark), vp.yToPx(marks.mark), IndColors.c3, measurer, tr("Mark", "İşaret"))
    if (bars.size > 0) {
        val last = if (!marks.last.isNaN()) marks.last else bars.c[bars.size - 1]
        val col = if (bars.c[bars.size - 1] >= bars.o[bars.size - 1]) Fm.up else Fm.down
        val closeAt = minOf(interval.closeOf(bars.real[bars.size - 1]), countdownCap)
        axisTag(label(last), vp.yToPx(last), col, measurer, if (s.countdown && countdownCap != Long.MIN_VALUE && closeAt > now) countdown(closeAt - now) else null)
    }
    // Selected horizontal drawings show their price on the axis.
    draw.selectedDrawing()?.let { d ->
        if (d.tool == DrawTool.HLINE || d.tool == DrawTool.HRAY) axisTag(Fmt.price(d.pts[0].p), vp.yToPx(d.pts[0].p), Color(d.color), measurer)
    }
    if (cross.active && cross.pane == -1 && !cross.value.isNaN()) axisTag(label(cross.value), vp.yToPx(cross.value), Fm.surfaceTop.copy(alpha = 1f).let { if (Fm.dark) Color(0xFF3A4566) else Color(0xFF3A4566) }, measurer)
}

private fun DrawScope.drawPane(out: IndicatorOutput, vp: ChartViewport, bars: Bars, ms: Long, cross: ProCrosshair, k: Int, gridMode: GridMode, ink: Color, session: Boolean) {
    val r = visibleRange(bars.t, vp, ms, 0)
    val sc = paneScale(out, r, size.height) ?: return
    val ticks = listOf(sc.lo + (sc.hi - sc.lo) * 0.25, sc.lo + (sc.hi - sc.lo) * 0.75)
    grid(vp, gridMode, ticks.map { sc.y(it) }, ChartTone.grid, axisTicks(vp, bars, ms, session))
    for (lv in out.levels) {
        val y = sc.y(lv)
        if (y in 0f..size.height) drawLine(ink.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), 1f, pathEffect = dashed)
    }
    drawIndicator(out, vp, bars.t, ms, { sc.y(it) }, zeroY = sc.y(0.0).coerceIn(0f, size.height))
    if (cross.active) {
        val x = vp.xToPx(cross.barT + ms / 2.0)
        drawLine(ChartTone.cross, Offset(x, 0f), Offset(x, size.height), 1f, pathEffect = dashed)
        if (cross.pane == k && !cross.value.isNaN()) {
            val y = sc.y(cross.value)
            drawLine(ChartTone.cross, Offset(0f, y), Offset(size.width, y), 1f, pathEffect = dashed)
        }
    }
}

private fun DrawScope.drawPaneAxis(out: IndicatorOutput, vp: ChartViewport, bars: Bars, ms: Long, cross: ProCrosshair, k: Int, measurer: TextMeasurer) {
    val r = visibleRange(bars.t, vp, ms, 0)
    val sc = paneScale(out, r, size.height) ?: return
    val style = axisText.copy(color = ChartTone.textDim)
    for (v in listOf(sc.lo + (sc.hi - sc.lo) * 0.25, sc.lo + (sc.hi - sc.lo) * 0.75)) {
        val l = measurer.measure(out.format(v), style)
        val y = sc.y(v)
        drawText(l, topLeft = Offset(5.dp.toPx(), (y - l.size.height / 2).clampTo(size.height - l.size.height)))
    }
    if (cross.active && cross.pane == k && !cross.value.isNaN()) axisTag(out.format(cross.value), sc.y(cross.value), Color(0xFF3A4566), measurer)
}

private fun DrawScope.drawTimeAxis(vp: ChartViewport, cross: ProCrosshair, ms: Long, measurer: TextMeasurer, bars: Bars, session: Boolean) {
    val style = axisText.copy(color = ChartTone.textDim)
    for (tick in axisTicks(vp, bars, ms, session)) {
        val x = vp.xToPx(tick.x.toDouble())
        val l = measurer.measure(tick.label, style)
        val left = x - l.size.width / 2
        if (left < 0 || left + l.size.width > size.width) continue
        drawText(l, topLeft = Offset(left, (size.height - l.size.height) / 2))
    }
    if (cross.active) {
        val x = vp.xToPx(cross.barT + ms / 2.0)
        val real = if (bars.size > 0) bars.real[bars.t.lowerBound(cross.barT).coerceIn(0, bars.size - 1)] else cross.barT
        val text = if (ms >= 86_400_000L) Fmt.format("yyyy-MM-dd", real) else if (ms < 60_000L) Fmt.format("HH:mm:ss", real) else Fmt.format("MM-dd HH:mm", real)
        val l = measurer.measure(text, axisText.copy(color = Color.White, fontWeight = FontWeight.Bold))
        val w = l.size.width + 8.dp.toPx()
        val left = (x - w / 2).clampTo(size.width - w)
        drawRect(Color(0xFF3A4566), Offset(left, 0f), Size(w, size.height))
        drawText(l, topLeft = Offset(left + 4.dp.toPx(), (size.height - l.size.height) / 2))
    }
}

/** Colours of the technical chart: the theme's, or the user's own from Chart settings. */
internal object ChartTone {
    var bg = Color.Black; private set
    var ink = Color.White; private set
    var grid = Color.White; private set
    var text = Color.White; private set
    var textDim = Color.Gray; private set
    var cross = Color.White; private set
    var line = Color.Cyan; private set

    fun update(s: ProSettings) {
        val custom = s.bgColor != 0
        bg = if (custom) Color(s.bgColor) else Fm.bg
        val ci = ChartInk.forBackground(bg)
        ink = if (custom) ci.line else Fm.ink
        text = if (custom) ci.text else Fm.text
        textDim = if (custom) ci.textDim else Fm.textDim
        // Visible but quiet: about twice the old 7 % so lines read on phone screens.
        grid = if (s.gridColor != 0) Color(s.gridColor) else ink.copy(alpha = if (bg.luminance() < 0.4f) 0.13f else 0.11f)
        cross = if (s.crossColor != 0) Color(s.crossColor) else if (custom) ci.crosshair else Fm.crosshair
        line = if (s.lineColor != 0) Color(s.lineColor) else Fm.cyan
    }
}
