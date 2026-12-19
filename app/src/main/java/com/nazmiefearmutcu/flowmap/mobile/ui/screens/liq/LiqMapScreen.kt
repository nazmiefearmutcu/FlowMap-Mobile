package com.nazmiefearmutcu.flowmap.mobile.ui.screens.liq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.FmSheet
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Provenance
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.HlCoinPositions
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.Hyperliquid
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiqSource
import com.nazmiefearmutcu.flowmap.mobile.engine.HeatPalette
import com.nazmiefearmutcu.flowmap.mobile.engine.ObservedLiqField
import com.nazmiefearmutcu.flowmap.mobile.engine.PositionLiqMap
import com.nazmiefearmutcu.flowmap.mobile.ui.brand.PixelLogo
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartFrame
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartViewport
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.HeatmapRasterizer
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.TipLine
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.Tooltip
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.drawCandles
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.drawLastPrice
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.lowerBound
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.paddedRange
import com.nazmiefearmutcu.flowmap.mobile.ui.components.DragHandle
import com.nazmiefearmutcu.flowmap.mobile.ui.components.DropdownChip
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ErrorBanner
import com.nazmiefearmutcu.flowmap.mobile.ui.components.PillTabs
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ProvenanceBadge
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Segmented
import com.nazmiefearmutcu.flowmap.mobile.ui.components.SymbolPickerSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPanelHeight
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPrefInt
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlin.math.max

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LiqMapScreen(fullscreen: Boolean, onFullscreen: (Boolean) -> Unit) {
    val vm: LiqMapViewModel = viewModel { LiqMapViewModel() }
    val ui by vm.ui.collectAsState()
    val live by vm.live.collectAsState()
    val settings = AppGraph.settings
    val palette by settings.palette.collectAsState()
    // Colour scale of the liquidation heatmap (its own setting): lower is brighter.
    var scalePct by rememberPrefInt("liq.scale", 40)
    val threshold = scalePct / 100f
    val haptics by settings.haptics.collectAsState()
    // The open sub-tab is kept across tab switches and launches.
    var sub by rememberPrefInt("liq.sub", 0)
    var picker by remember { mutableStateOf(false) }
    LaunchedEffect(sub, ui.symbol) {
        if (sub == 1) while (true) { vm.loadPositions(); kotlinx.coroutines.delay(180_000) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The chart's height is dragged from the grip above it and remembered.
        val chartH = rememberPanelHeight("liqmap.chart", (maxHeight * 0.62f), 160.dp, maxHeight - 40.dp)
        Column(Modifier.fillMaxSize()) {
            if (!fullscreen) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    PillTabs(listOf(tr("Liq Heatmap", "Liq Isı Haritası"), tr("Liq Map", "Liq Haritası")), sub, { sub = it }, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${ui.symbol}${if (sub == 0 && ui.scope == Scope.SYMBOL) tr(" · all venues", " · tüm borsalar") else ""}",
                            color = Fm.text, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickable { picker = true }.padding(vertical = 6.dp),
                        )
                        IconButton(onClick = { if (sub == 0) vm.reload() else vm.loadPositions(force = true) }) { Icon(Icons.Default.Refresh, tr("Refresh", "Yenile"), tint = Fm.text) }
                        IconButton(onClick = { picker = true }) { Icon(Icons.Default.Search, tr("Search symbol", "Sembol ara"), tint = Fm.text) }
                    }
                    if (sub == 0) HeatmapControls(ui, vm, palette, scalePct) { scalePct = it } else PositionsHeader(ui)
                }
                DragHandle(onDrag = { chartH.drag(-it) }, onDragEnd = chartH::save, onDoubleTap = chartH::reset, height = 20.dp)
            }
            val chartMod = if (fullscreen) Modifier.weight(1f).fillMaxWidth() else Modifier.height(chartH.value).fillMaxWidth()
            Box(chartMod) {
                if (sub == 0) {
                    ui.error?.let { ErrorBanner(it, onRetry = { vm.reload() }, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp)) }
                    val f = ui.field
                    if (f != null) {
                        LiqHeatmapChart(f, ui.fieldKey, palette, threshold, haptics, live)
                        val sources = if (ui.scope == Scope.SYMBOL) "Binance+Bybit+OKX+Gate" else ui.source.short
                        ProvenanceBadge(Provenance.LIVE, extra = tr("$sources · ${f.events} recorded", "$sources · ${f.events} kayıt"), modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
                    }
                    if (ui.loading) CircularProgressIndicator(Modifier.align(Alignment.Center).size(36.dp), color = Fm.cyan)
                } else {
                    val p = ui.positions
                    if (p != null && !p.markPx.isNaN()) PositionMapChart(p, haptics)
                    ui.positionsError?.let { ErrorBanner(it, onRetry = { vm.loadPositions(force = true) }, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp)) }
                    if (ui.positionsLoading && p == null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(36.dp), color = Fm.cyan)
                }
                IconButton(onClick = { onFullscreen(!fullscreen) }, modifier = Modifier.align(Alignment.TopEnd).padding(end = 58.dp)) {
                    Icon(if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, tr("Full screen", "Tam ekran"), tint = Fm.text.copy(alpha = 0.8f))
                }
            }
        }
    }
    if (picker) SymbolPickerSheet(onDismiss = { picker = false }, onPick = { settings.setSymbol(it); picker = false })
}

@Composable
private fun HeatmapControls(ui: LiqMapUi, vm: LiqMapViewModel, palette: HeatPalette, scalePct: Int, onScale: (Int) -> Unit) {
    val settings = AppGraph.settings
    var showStyle by remember { mutableStateOf(false) }
    if (showStyle) FmSheet({ showStyle = false }, tr("Liquidation heatmap", "Likidasyon ısı haritası")) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        DropdownChip(palette.label, HeatPalette.entries, { it.label }, settings::setPalette, leading = { PaletteSwatch(palette); Spacer(Modifier.width(8.dp)) })
        Spacer(Modifier.width(12.dp))
        Text(tr("Brightness", "Parlaklık"), color = Fm.text, fontSize = 13.sp)
        Slider(
            value = 1.05f - scalePct / 100f, onValueChange = { onScale(((1.05f - it) * 100).toInt().coerceIn(5, 100)) }, valueRange = 0.05f..1f,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Fm.cyan, inactiveTrackColor = Fm.surfaceTop),
            modifier = Modifier.weight(1f).padding(start = 8.dp),
        )
    }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Segmented(listOf(tr("Pair", "Parite"), tr("Symbol", "Sembol")), ui.scope.ordinal, { vm.setScope(Scope.entries[it]) }, Modifier.weight(1f))
        DropdownChip("${ui.range.label} · ${ui.range.interval.label}", TimeRange.entries, { tr("${it.label} · ${it.interval.label} columns", "${it.label} · ${it.interval.label} sütun") }, vm::setRange)
        IconButton(onClick = { showStyle = true }) { Icon(Icons.Default.Settings, tr("Heatmap settings", "Isı haritası ayarları"), tint = Fm.text) }
    }
    if (ui.scope == Scope.PAIR) {
        Segmented(LiqSource.entries.map { it.short }, ui.source.ordinal, { vm.setSource(LiqSource.entries[it]) }, Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
    }
    val f = ui.field
    val note = buildString {
        if (f != null) append(tr("Longs ${Fmt.usd(f.totalLong)} · shorts ${Fmt.usd(f.totalShort)} in the window. ", "Pencerede long ${Fmt.usd(f.totalLong)} · short ${Fmt.usd(f.totalShort)}. "))
        append(
            when {
                ui.scope == Scope.PAIR && ui.source == LiqSource.OKX -> tr("OKX publishes the last 24 hours; older data is what this phone recorded.", "OKX son 24 saati yayınlar; daha eskisi bu telefonun kaydettikleridir.")
                ui.scope == Scope.PAIR && ui.source == LiqSource.GATE -> tr("Gate.io publishes about a year of liquidation history; it is downloaded as you open longer windows.", "Gate.io yaklaşık bir yıllık likidasyon geçmişi yayınlar; daha uzun pencereler açtıkça indirilir.")
                ui.scope == Scope.PAIR -> tr("${ui.source.short} publishes liquidations live only: shown from when this phone started recording.", "${ui.source.short} likidasyonları yalnızca canlı yayınlar: bu telefonun kayda başladığı andan itibaren gösterilir.")
                else -> tr("Gate.io history (about a year) and OKX history (24 h), plus live Binance, Bybit and OKX records.", "Gate.io geçmişi (yaklaşık bir yıl) ve OKX geçmişi (24 sa), ayrıca canlı Binance, Bybit, OKX kayıtları.")
            },
        )
        if (ui.recordedFrom > 0) append(tr(" Recorded since ${Fmt.dateTime(ui.recordedFrom)}.", " ${Fmt.dateTime(ui.recordedFrom)} tarihinden beri kayıtlı."))
    }
    Text(note, color = Fm.textFaint, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}

@Composable
private fun PositionsHeader(ui: LiqMapUi) {
    val scan by Hyperliquid.scan.collectAsState()
    val p = ui.positions
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(tr("Real open positions on Hyperliquid at their exact liquidation prices (public on chain).", "Hyperliquid'deki gerçek açık pozisyonlar, kesin likidasyon fiyatlarıyla (zincir üstünde herkese açık)."), color = Fm.textDim, fontSize = 12.sp)
        if (scan.running) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { if (scan.total > 0) scan.scanned / scan.total.toFloat() else 0f }, color = Fm.cyan, trackColor = Fm.surfaceTop, modifier = Modifier.fillMaxWidth())
            Text(tr("Reading accounts: ${scan.scanned} / ${scan.total}", "Hesaplar okunuyor: ${scan.scanned} / ${scan.total}"), color = Fm.textDim, fontSize = 11.sp)
        }
        if (p != null && !p.markPx.isNaN()) {
            Text(
                tr("${p.coin}: ${p.positions.size} positions from the ${p.accountsTotal} most active accounts · ${Fmt.pct(p.coverage * 100, 1, false)} of open interest · ${Fmt.timeMin(p.updatedAt)}",
                    "${p.coin}: en aktif ${p.accountsTotal} hesaptan ${p.positions.size} pozisyon · açık pozisyonun ${Fmt.pct(p.coverage * 100, 1, false)} kadarı · ${Fmt.timeMin(p.updatedAt)}"),
                color = Fm.text, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
fun PaletteSwatch(p: HeatPalette, modifier: Modifier = Modifier) {
    val colors = remember(p) { listOf(0, 64, 128, 192, 255).map { Color(p.lut[it]) } }
    Box(modifier.size(width = 22.dp, height = 28.dp).clip(RoundedCornerShape(4.dp)).background(Brush.horizontalGradient(colors)))
}

private fun fitHeatmap(vp: ChartViewport, h: ObservedLiqField) {
    val first = h.colTime(0).toDouble()
    val last = h.colTime(h.cols - 1).toDouble() + h.colDurationMs
    vp.dataStart = first
    vp.dataEnd = last
    vp.minXSpan = h.colDurationMs * 12.0
    vp.minYSpanFraction = 0.002
    val lo = h.candles.minOfOrNull { it.l } ?: h.priceMin
    val hi = h.candles.maxOfOrNull { it.h } ?: (h.priceMin + h.priceStep * h.rows)
    val (a, b) = paddedRange(lo, hi, 0.12)
    vp.follow = true
    vp.autoY = true
    vp.set(first, last + (last - first) * 0.02, a, b)
}

private class Bubble(val col: Int, val row: Int, val value: Float, val long: Boolean)

@Composable
private fun LiqHeatmapChart(h: ObservedLiqField, fitKey: String, palette: HeatPalette, threshold: Float, haptics: Boolean, live: com.nazmiefearmutcu.flowmap.mobile.data.Candle?) {
    val candles = remember(h, live) {
        val cs = h.candles
        when {
            live == null || cs.isEmpty() -> cs
            live.t == cs.last().t -> cs.dropLast(1) + live
            live.t > cs.last().t -> cs + live
            else -> cs
        }
    }
    val lastPrice = live?.c ?: h.lastPrice
    val vp = remember(fitKey) { ChartViewport() }
    val rasterizer = remember { HeatmapRasterizer() }
    // The largest 1 500 cells, computed once per heatmap (not per frame).
    val bubbles = remember(h) {
        val out = ArrayList<Bubble>()
        for (c in 0 until h.cols) for (r in 0 until h.rows) {
            val l = h.longAt(c, r); val s = h.shortAt(c, r)
            if (l + s > 0f) out += Bubble(c, r, l + s, l >= s)
        }
        out.sortedByDescending { it.value }.take(1500).reversed()
    }
    LaunchedEffect(h, vp) {
        if (!vp.initialized) fitHeatmap(vp, h) else {
            vp.dataStart = h.colTime(0).toDouble()
            vp.dataEnd = h.colTime(h.cols - 1).toDouble() + h.colDurationMs
        }
    }
    fun fitVisiblePrice() {
        val cs = h.candles
        var lo = Double.MAX_VALUE
        var hi = -Double.MAX_VALUE
        var i = cs.lowerBound(vp.xMin.toLong() - h.colDurationMs)
        while (i < cs.size && cs[i].t <= vp.xMax) { lo = minOf(lo, cs[i].l); hi = maxOf(hi, cs[i].h); i++ }
        if (lo < hi) paddedRange(lo, hi, 0.18).let { vp.setY(it.first, it.second) }
        vp.autoY = true
    }
    ChartFrame(
        viewport = vp,
        modifier = Modifier.fillMaxSize(),
        background = Color(palette.background),
        haptics = haptics,
        onReset = { fitHeatmap(vp, h) },
        onAutoFitY = { fitVisiblePrice() },
        liveTag = if (lastPrice.isNaN()) null else lastPrice to com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart.priceFlash(lastPrice, Fm.yellow),
        tooltipAt = { t, p ->
            val c = h.colAt(t.toLong())
            val r = h.rowAt(p)
            if (c < 0 || c >= h.cols || r < 0 || r >= h.rows) null
            else Tooltip(
                Fmt.dateTime(h.colTime(c)),
                listOf(
                    TipLine(tr("Price:", "Fiyat:"), "${Fmt.price(h.priceMin + r * h.priceStep)} – ${Fmt.price(h.priceMin + (r + 1) * h.priceStep)}"),
                    TipLine(tr("Longs liquidated:", "Likide long:"), Fmt.usd(h.longAt(c, r).toDouble())),
                    TipLine(tr("Shorts liquidated:", "Likide short:"), Fmt.usd(h.shortAt(c, r).toDouble())),
                ),
            )
        },
        drawPlot = { s ->
            with(rasterizer) { drawField(h, vp, palette, threshold, smooth = true, dataKey = h, gamma = 0.6, floor = 0.35) }
            drawCandles(vp, candles, h.colDurationMs)
            // Liquidations happen where price trades, so they also sit on the candles as bubbles:
            // area ∝ value, red where longs were liquidated, green where shorts were.
            run {
                val minR = 1.5.dp.toPx()
                val maxR = 11.dp.toPx()
                val ref = (h.scaleMax * threshold * 2f).coerceAtLeast(1f)
                val xMin = vp.xMin
                val xMax = vp.xMax
                for (b in bubbles) {
                    val t = h.colTime(b.col) + h.colDurationMs / 2.0
                    if (t < xMin || t > xMax) continue
                    val k = kotlin.math.sqrt((b.value / ref).coerceAtMost(1f))
                    val col = if (b.long) Fm.sell else Fm.buy
                    val center = Offset(vp.xToPx(t), vp.yToPx(h.rowPrice(b.row)))
                    drawCircle(col.copy(alpha = 0.5f), minR + (maxR - minR) * k, center)
                }
            }
            drawLastPrice(vp, lastPrice, Fm.yellow)
            with(PixelLogo) { drawLogo(Offset(14.dp.toPx(), s.height - 52.dp.toPx()), 2.4.dp.toPx(), alpha = 0.22f) }
        },
    )
}

/**
 * Liquidation map of real Hyperliquid positions: value liquidated per price bucket, stacked by
 * each position's own leverage, with cumulative long (below price) and short (above) curves.
 * Drag vertically to move, pinch to zoom, tap a bar to inspect it.
 */
@Composable
private fun PositionMapChart(data: HlCoinPositions, haptics: Boolean) {
    val price = data.markPx
    var center by remember(data.coin) { mutableDoubleStateOf(price) }
    var span by remember(data.coin) { mutableDoubleStateOf(price * 0.3) }
    // Bucket size follows the zoom level only (power-of-two steps), never the scroll position.
    val stepKey = run { var st = 1e-8; while (st * 2 <= span / 36.0) st *= 2; st }
    val map = remember(data, stepKey) { PositionLiqMap.build(data.positions, price, span) }
    val scales = remember(map) {
        val lo = map.bucketAt(price * 0.75).coerceIn(0, map.buckets - 1)
        val hi = map.bucketAt(price * 1.25).coerceIn(0, map.buckets - 1)
        val maxTotal = (lo..hi).maxOfOrNull { map.total(it) }?.takeIf { it > 0 } ?: 1.0
        val maxCum = (lo..hi).maxOfOrNull { maxOf(map.cumulativeLong[it], map.cumulativeShort[it]) }?.takeIf { it > 0 } ?: 1.0
        maxTotal to maxCum
    }
    var selected by remember(data.coin) { mutableStateOf<Int?>(null) }
    val mapNow = androidx.compose.runtime.rememberUpdatedState(map)
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = Fm.text, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    val bandColors = listOf(Fm.tierColors[1], Fm.tierColors[0], Fm.tierColors[2], Fm.tierColors[3], Fm.tierColors[4])

    Column(Modifier.fillMaxSize().background(Fm.bg)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 36.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PositionLiqMap.BANDS.indices.forEach { i ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(bandColors[i]))
                    Spacer(Modifier.width(3.dp))
                    Text(PositionLiqMap.bandLabel(i), color = Fm.textDim, fontSize = 11.sp)
                }
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().clipToBounds()
                .pointerInput(data.coin) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var moved = 0f
                        val pinch = com.nazmiefearmutcu.flowmap.mobile.ui.chart.PinchGate()
                        var lastCount = 0
                        while (true) {
                            val ev = awaitPointerEvent()
                            val pressed = ev.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                val (pc, _, _) = com.nazmiefearmutcu.flowmap.mobile.ui.chart.spans(pressed.map { it.previousPosition })
                                val (cc, csx, csy) = com.nazmiefearmutcu.flowmap.mobile.ui.chart.spans(pressed.map { it.position })
                                if (pressed.size != lastCount) pinch.reset(csx, csy)
                                lastCount = pressed.size
                                center += (cc.y - pc.y) / size.height * span
                                val (_, fy) = pinch.factors(csx, csy)
                                if (fy != 1f) span = (span / fy).coerceIn(price * 0.004, price * 1.2)
                                moved += 100f
                            } else {
                                lastCount = 1
                                val dy = pressed[0].positionChange().y
                                moved += kotlin.math.abs(dy)
                                center += dy / size.height * span
                            }
                            ev.changes.forEach { it.consume() }
                        }
                        if (moved < 12f) {
                            val p = center + span / 2 - down.position.y / size.height * span
                            val b = mapNow.value.bucketAt(p)
                            selected = if (b in 0 until mapNow.value.buckets && selected != b) b else null
                        }
                    }
                },
        ) {
            val (maxTotal, maxCum) = scales
            Canvas(Modifier.fillMaxSize()) {
                val axisW = 62.dp.toPx()
                val plotW = size.width - axisW
                fun yOf(p: Double) = ((center + span / 2 - p) / span * size.height).toFloat()
                val b0 = map.bucketAt(center - span / 2).coerceIn(0, map.buckets - 1)
                val b1 = map.bucketAt(center + span / 2).coerceIn(0, map.buckets - 1)
                for (b in b0..b1) {
                    val yTop = yOf(map.bucketHigh(b))
                    val bh = yOf(map.bucketLow(b)) - yTop
                    var x = 0f
                    for (t in PositionLiqMap.BANDS.indices) {
                        val v = map.longs[t][b] + map.shorts[t][b]
                        if (v <= 0) continue
                        val w = (v / maxTotal * plotW * 0.92).toFloat().coerceAtMost(plotW - x)
                        drawRect(bandColors[t].copy(alpha = if (selected == null || selected == b) 0.9f else 0.35f), Offset(x, yTop + 1f), Size(w, max(1f, bh - 2f)))
                        x += w
                    }
                    if (map.total(b) / maxTotal * 0.92 > 1.0) drawRect(Fm.ink, Offset(plotW - 4f, yTop + 1f), Size(4f, max(1f, bh - 2f)))
                }
                val lp = Path()
                val sp = Path()
                var ls = false
                var ss = false
                for (b in (b0 - 1).coerceAtLeast(0)..(b1 + 1).coerceAtMost(map.buckets - 1)) {
                    val y = yOf(map.bucketPrice(b))
                    if (map.cumulativeLong[b] > 0) { val x = (map.cumulativeLong[b] / maxCum * plotW).toFloat().coerceAtMost(plotW); if (!ls) { lp.moveTo(x, y); ls = true } else lp.lineTo(x, y) }
                    if (map.cumulativeShort[b] > 0) { val x = (map.cumulativeShort[b] / maxCum * plotW).toFloat().coerceAtMost(plotW); if (!ss) { sp.moveTo(x, y); ss = true } else sp.lineTo(x, y) }
                }
                drawPath(lp, Fm.sell, style = Stroke(2.5f))
                drawPath(sp, Fm.buy, style = Stroke(2.5f))
                val py = yOf(price)
                drawLine(Fm.yellow, Offset(0f, py), Offset(plotW, py), 2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                val step = Fmt.niceStep(span / 7)
                var p = kotlin.math.ceil((center - span / 2) / step) * step
                while (p <= center + span / 2) {
                    val y = yOf(p)
                    val l = measurer.measure(Fmt.axisPrice(p, step), labelStyle)
                    if (y > l.size.height && y < size.height - l.size.height) drawText(l, topLeft = Offset(plotW + 6.dp.toPx(), y - l.size.height / 2))
                    drawLine(Fm.grid, Offset(0f, y), Offset(plotW, y))
                    p += step
                }
                val tag = measurer.measure(Fmt.price(price), labelStyle.copy(color = com.nazmiefearmutcu.flowmap.mobile.ui.chart.onColor(Fm.yellow), fontWeight = FontWeight.Bold))
                drawRect(Fm.yellow, Offset(plotW, py - tag.size.height / 2 - 3), Size(axisW, tag.size.height + 6f))
                drawText(tag, topLeft = Offset(plotW + 4.dp.toPx(), py - tag.size.height / 2))
            }
            selected?.let { b ->
                Column(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 70.dp).clip(RoundedCornerShape(8.dp)).background(Fm.tooltipBg).padding(12.dp)) {
                    Text("${Fmt.price(map.bucketLow(b))} – ${Fmt.price(map.bucketHigh(b))}", color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, style = Fm.num)
                    val n = data.positions.count { map.bucketAt(it.liqPx) == b }
                    Text(tr("$n positions", "$n pozisyon"), color = Fm.textDim, fontSize = 12.sp)
                    PositionLiqMap.BANDS.indices.forEach { t ->
                        val v = map.longs[t][b] + map.shorts[t][b]
                        if (v > 0) Text("${PositionLiqMap.bandLabel(t)}  ${Fmt.usd(v)}", color = bandColors[t], fontSize = 12.sp, style = Fm.num)
                    }
                    if (map.cumulativeLong[b] > 0) Text(tr("Cum. long liq.  ${Fmt.usd(map.cumulativeLong[b])}", "Kümülatif long liq.  ${Fmt.usd(map.cumulativeLong[b])}"), color = Fm.sell, fontSize = 12.sp, style = Fm.num)
                    if (map.cumulativeShort[b] > 0) Text(tr("Cum. short liq.  ${Fmt.usd(map.cumulativeShort[b])}", "Kümülatif short liq.  ${Fmt.usd(map.cumulativeShort[b])}"), color = Fm.buy, fontSize = 12.sp, style = Fm.num)
                }
            }
            Text(
                tr("Drag to move · pinch to zoom · tap a bar", "Taşımak için sürükle · yakınlaştırmak için kıstır · bir çubuğa dokun"),
                color = Fm.textFaint, fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
        }
    }
}
