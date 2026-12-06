package com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.ChartStyle
import com.nazmiefearmutcu.flowmap.mobile.data.Provenance
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiveMarketSession
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiveState
import com.nazmiefearmutcu.flowmap.mobile.engine.DepthMode
import com.nazmiefearmutcu.flowmap.mobile.engine.HeatPalette
import com.nazmiefearmutcu.flowmap.mobile.engine.Indicators
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartFrame
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartViewport
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.HeatmapRasterizer
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.TipLine
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.Tooltip
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.drawBbo
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.drawCandles
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.drawLastPrice
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.drawPriceLine
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.drawSeries
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.drawTradeBubbles
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.lowerBound
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.paddedRange
import com.nazmiefearmutcu.flowmap.mobile.ui.components.DropdownChip
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ErrorBanner
import com.nazmiefearmutcu.flowmap.mobile.ui.components.FilterChipRow
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ProvenanceBadge
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Segmented
import com.nazmiefearmutcu.flowmap.mobile.ui.components.SymbolPickerSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.liq.PaletteSwatch
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlin.math.roundToInt

/** Colour for a live price: flashes green after an uptick or red after a downtick, then fades to [base]. */
@Composable
fun priceFlash(price: Double, base: Color = Fm.text): Color {
    val previous = remember { doubleArrayOf(Double.NaN) }
    val pulse = remember { androidx.compose.animation.core.Animatable(0f) }
    var up by remember { mutableStateOf(true) }
    LaunchedEffect(price) {
        val prev = previous[0]
        previous[0] = price
        if (prev.isNaN() || price.isNaN() || prev == price) return@LaunchedEffect
        up = price > prev
        pulse.snapTo(1f)
        pulse.animateTo(0f, androidx.compose.animation.core.tween(900))
    }
    return androidx.compose.ui.graphics.lerp(base, if (up) Fm.buy else Fm.sell, pulse.value)
}

private fun fitLive(vp: ChartViewport, sess: LiveMarketSession, st: LiveState) {
    val now = System.currentTimeMillis().toDouble()
    vp.dataStart = st.candles.firstOrNull()?.t?.toDouble() ?: (now - 3_600_000)
    vp.dataEnd = now
    vp.minXSpan = 20_000.0
    vp.minYSpanFraction = 0.0003
    vp.follow = true
    vp.autoY = true
    val mid = if (!st.lastPrice.isNaN()) st.lastPrice else st.candles.lastOrNull()?.c ?: return
    // Open on the last 60 candles of the chosen timeframe, with the live edge at the right.
    val tf = st.interval.ms.toDouble()
    vp.minXSpan = maxOf(20_000.0, tf * 3)
    vp.set(now - 60 * tf, now + 1.5 * tf, mid * 0.99, mid * 1.01)
}

@Composable
internal fun LiveHeatmap(
    sess: LiveMarketSession,
    vp: ChartViewport,
    st: LiveState,
    mode: DepthMode,
    overlays: Set<Int>,
    palette: HeatPalette,
    threshold: Float,
    style: ChartStyle,
    haptics: Boolean,
) {
    val rasterizer = remember { HeatmapRasterizer() }
    val historyRasterizer = remember { HeatmapRasterizer() }
    val depth = sess.depth
    depth.mode = mode
    val history by sess.backfill.collectAsState()
    history?.mode = mode
    val hasPrice = !st.lastPrice.isNaN() || st.candles.isNotEmpty()

    LaunchedEffect(sess, hasPrice) { if (hasPrice && !vp.initialized) fitLive(vp, sess, st) }
    // A new timeframe opens on its own last 60 candles once they have loaded.
    var fittedInterval by remember(sess) { mutableStateOf(st.interval) }
    LaunchedEffect(st.interval, st.candles.firstOrNull()?.t) {
        if (vp.initialized && st.interval != fittedInterval && st.candles.size > 2) {
            fittedInterval = st.interval
            fitLive(vp, sess, sess.state.value)
        }
    }
    // Advance the live edge with every update (4 per second while trades flow).
    LaunchedEffect(st) {
        if (!vp.initialized) return@LaunchedEffect
        val now = System.currentTimeMillis().toDouble()
        vp.dataEnd = now
        st.candles.firstOrNull()?.let { vp.dataStart = it.t.toDouble() }
        vp.followTo(now)
    }
    // Price is fitted on request (first view, double-tap, double-tap on the price axis) and when
    // new data arrives while following the live edge — never in response to panning, so
    // navigation cannot change the scale. State is read fresh from the session, never captured.
    fun fitY(force: Boolean = false) {
        if (!vp.initialized || (!force && !vp.autoY)) return
        var lo = Double.MAX_VALUE
        var hi = -Double.MAX_VALUE
        val cs = sess.state.value.candles
        var i = cs.lowerBound(vp.xMin.toLong() - 60_000)
        while (i < cs.size && cs[i].t <= vp.xMax) { lo = minOf(lo, cs[i].l); hi = maxOf(hi, cs[i].h); i++ }
        val c0 = maxOf(0, depth.colAt(vp.xMin.toLong()))
        val c1 = depth.colAt(vp.xMax.toLong())
        var c = c0
        while (c in 0..c1) {
            val b = depth.bestBidAt(c); val a = depth.bestAskAt(c)
            if (!b.isNaN()) { lo = minOf(lo, b); hi = maxOf(hi, a) }
            c += 1
        }
        if (lo < hi) paddedRange(lo, hi, 0.35).let { vp.setY(it.first, it.second) }
    }
    LaunchedEffect(st.version) { if (vp.follow) fitY() }
    val vwap = remember(st.candles) {
        if (st.candles.size > 2) LongArray(st.candles.size) { st.candles[it].t } to Indicators.vwap(st.candles) else null
    }

    Box(Modifier.fillMaxSize()) {
        ChartFrame(
            viewport = vp,
            modifier = Modifier.fillMaxSize(),
            background = Color(palette.background),
            haptics = haptics,
            onReset = { fitLive(vp, sess, sess.state.value); fitY(force = true) },
            onAutoFitY = { vp.autoY = true; fitY(force = true) },
            liveTag = if (st.lastPrice.isNaN()) null else st.lastPrice to priceFlash(st.lastPrice, Fm.cyan),
            tooltipAt = { t, p ->
                val lines = ArrayList<TipLine>()
                val c = depth.colAt(t.toLong())
                val inDepth = c >= 0 && t < depth.colTime(c) + depth.colDurationMs
                if (inDepth) {
                    val r = depth.rowAt(p)
                    if (r in 0 until depth.rows) {
                        lines += TipLine(tr("Bids:", "Alışlar:"), Fmt.usd(depth.bidAt(c, r).toDouble()), Fm.buy)
                        lines += TipLine(tr("Asks:", "Satışlar:"), Fmt.usd(depth.askAt(c, r).toDouble()), Fm.sell)
                    }
                    val bu = depth.buyUsdAt(c); val su = depth.sellUsdAt(c)
                    if (bu > 0 || su > 0) lines += TipLine(tr("Trades:", "İşlemler:"), "${Fmt.usd(bu)} / ${Fmt.usd(su)}")
                }
                val bf = history
                if (!inDepth && bf != null && t < bf.until) {
                    val bc = bf.colAt(t.toLong())
                    val br = bf.rowAt(p)
                    if (bc >= 0 && br in 0 until bf.rows) {
                        lines += TipLine(tr("Est. traded:", "Tahmini işlem:"), Fmt.usd(bf.value(bc, br).toDouble()), Fm.yellow)
                        lines += TipLine(tr("Source:", "Kaynak:"), tr("1-min candle", "1 dk mum"))
                    }
                }
                val cs = st.candles
                val k = cs.lowerBound(t.toLong() - st.interval.ms + 1)
                if (k < cs.size && cs[k].t <= t) {
                    val cd = cs[k]
                    lines += TipLine(tr("O / C:", "A / K:"), "${Fmt.price(cd.o)} / ${Fmt.price(cd.c)}")
                    lines += TipLine(tr("H / L:", "Y / D:"), "${Fmt.price(cd.h)} / ${Fmt.price(cd.l)}")
                }
                Tooltip(if (inDepth) Fmt.timeSec(t.toLong()) else Fmt.dateTime(t.toLong()), listOf(TipLine(tr("Price:", "Fiyat:"), Fmt.price(p))) + lines)
            },
            drawPlot = { s ->
                st.version // redraw on every new column
                val smooth = style == ChartStyle.SMOOTH
                history?.let { bf -> with(historyRasterizer) { drawField(bf, vp, palette, threshold, smooth, dataKey = bf to mode) } }
                if (depth.cols > 0) with(rasterizer) {
                    drawField(depth, vp, palette, threshold, smooth, dataKey = st.version to mode)
                }
                // Candles when chosen; otherwise a price line over the heatmap (FlowMap's heat line).
                if (0 in overlays) drawCandles(vp, st.candles, st.interval.ms, alpha = 0.85f)
                else drawPriceLine(vp, st.candles, st.interval.ms, depth, st.lastPrice, System.currentTimeMillis())
                if (3 in overlays && vwap != null) drawSeries(vp, vwap.first, vwap.second, Fm.yellow, 2f, 30_000L)
                if (1 in overlays) drawBbo(vp, depth)
                // Bubble sizes use a reference learnt once, so recorded bubbles never resize.
                if (2 in overlays && depth.tradeRefUsd > 0) drawTradeBubbles(vp, depth, depth.tradeRefUsd)
                drawLastPrice(vp, st.lastPrice, Fm.cyan)
                // Marks where on-device recording started.
                if (depth.cols > 0) {
                    val x = vp.xToPx(depth.colTime(0).toDouble())
                    if (x > 0 && x < s.width) drawLine(Fm.cyan.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, s.height), 1.5f)
                }
            },
            overlay = {
                Column(Modifier.align(Alignment.TopStart).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (history != null) ProvenanceBadge(Provenance.REST, extra = tr("history: value traded at each price (${history!!.trades} trades)", "geçmiş: her fiyatta işlem gören tutar (${history!!.trades} işlem)"))
                    if (depth.cols == 0) ProvenanceBadge(Provenance.REST, extra = tr("order-book recording starts now", "emir defteri kaydı şimdi başlıyor"))
                    else ProvenanceBadge(Provenance.LIVE_L2, extra = tr("recorded ${Fmt.ago(depth.colTime(0)).removeSuffix(" ago")}", "${Fmt.ago(depth.colTime(0)).removeSuffix(" önce")} kayıtlı"))
                }
                if (!vp.follow) {
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(RoundedCornerShape(50)).background(Fm.cyan)
                            .clickable { vp.follow = true; vp.followTo(System.currentTimeMillis().toDouble()) }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr("LIVE", "CANLI"), color = Fm.bg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Fm.bg, modifier = Modifier.size(16.dp))
                    }
                }
            },
        )
    }
}

/**
 * Cumulative volume delta of aggressive trades since recording started, on the chart's own time
 * axis. Its vertical range spans the whole recording, so navigating never rescales it.
 */
@Composable
internal fun CvdPanel(sess: LiveMarketSession, vp: ChartViewport, modifier: Modifier) {
    val st by sess.state.collectAsState()
    val d = sess.depth
    Box(modifier.background(Fm.surface)) {
        Canvas(Modifier.fillMaxSize().padding(end = 58.dp)) {
            st.version
            vp.revision
            val n = d.cols
            if (n < 2) return@Canvas
            val lo = d.cvdMin
            val hi = if (d.cvdMax - lo < 1e-9) lo + 1 else d.cvdMax
            val sx = size.width / vp.plotW
            val c0 = maxOf(0, d.colAt(vp.xMin.toLong()))
            val c1 = minOf(n - 1, maxOf(c0, d.colAt(vp.xMax.toLong()) + 1))
            val p = Path()
            var started = false
            for (c in c0..c1) {
                // Break the line across recording gaps instead of bridging them.
                if (c > c0 && d.isGap(d.colTime(c - 1), d.colTime(c))) started = false
                val x = vp.xToPx(d.colTime(c) + d.colDurationMs.toDouble()) * sx
                val y = (size.height - (d.cvdAt(c) - lo) / (hi - lo) * size.height * 0.85 - size.height * 0.07).toFloat()
                if (!started) { p.moveTo(x, y); started = true } else p.lineTo(x, y)
            }
            val zero = (size.height - (0 - lo) / (hi - lo) * size.height * 0.85 - size.height * 0.07).toFloat()
            drawLine(Fm.outline, Offset(0f, zero), Offset(size.width, zero), 1f)
            drawPath(p, if (d.cvdAt(n - 1) >= 0) Fm.buy else Fm.sell, style = Stroke(2f))
        }
        Text("CVD ${if (d.cols > 0) Fmt.usd(d.cvdAt(d.cols - 1)) else ""}", color = Fm.textDim, fontSize = 11.sp, modifier = Modifier.padding(6.dp))
    }
}

