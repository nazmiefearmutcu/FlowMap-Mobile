package com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.clampTo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.Provenance
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiveMarketSession
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiveState
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.onColor
import com.nazmiefearmutcu.flowmap.mobile.ui.components.DropdownChip
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ProvenanceBadge
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.countdown
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

typealias Levels = List<Pair<Double, Double>>

/** Polls the session's full order book (more levels than the 40 published with every update). */
@Composable
fun rememberLadder(sess: LiveMarketSession, levels: Int, everyMs: Long = 400): Pair<Levels, Levels> {
    var ladder by remember(sess) { mutableStateOf<Pair<Levels, Levels>>(emptyList<Pair<Double, Double>>() to emptyList()) }
    LaunchedEffect(sess, levels) {
        while (true) {
            ladder = sess.ladder(levels)
            delay(everyMs)
        }
    }
    return ladder
}

/** Smallest price step seen in the book, rounded to a power of ten (the venue's tick, near enough). */
fun tickOf(bids: Levels, asks: Levels): Double {
    var m = Double.MAX_VALUE
    for (list in listOf(bids, asks)) for (i in 1 until list.size) {
        val d = kotlin.math.abs(list[i].first - list[i - 1].first)
        if (d > 0 && d < m) m = d
    }
    if (m == Double.MAX_VALUE) return 0.01
    return 10.0.pow(floor(log10(m) + 1e-9))
}

/** Groups levels into [step]-wide price buckets: bids round down, asks round up. */
fun group(levels: Levels, step: Double, bids: Boolean): Levels {
    if (step <= 0) return levels
    val m = LinkedHashMap<Double, Double>()
    for ((p, q) in levels) {
        val k = (if (bids) floor(p / step + 1e-9) else ceil(p / step - 1e-9)) * step
        m[k] = (m[k] ?: 0.0) + q
    }
    return m.entries.map { it.key to it.value }
}

enum class BookMode(private val labelEn: String) { BOTH("Both"), BIDS("Bids"), ASKS("Asks");


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { BOTH -> "İkisi"; BIDS -> "Alışlar"; ASKS -> "Satışlar" })
}

/** Order book with grouping, display modes, base/quote amounts, cumulative depth and a buy/sell ratio bar. */
@Composable
fun OrderBookPanel(sess: LiveMarketSession, st: LiveState, modifier: Modifier = Modifier) {
    val (rawBids, rawAsks) = rememberLadder(sess, 500)
    val tick = remember(rawBids.size > 2, st.symbol) { tickOf(rawBids, rawAsks) }
    val steps = remember(tick) { listOf(tick, tick * 10, tick * 100, tick * 1000) }
    var stepIdx by rememberSaveable(st.symbol) { mutableStateOf(0) }
    var mode by rememberSaveable { mutableStateOf(BookMode.BOTH) }
    var quote by rememberSaveable { mutableStateOf(false) }
    var cumulative by rememberSaveable { mutableStateOf(true) }
    var picked by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    val step = steps.getOrElse(stepIdx) { tick }
    val bids = remember(rawBids, step) { group(rawBids, step, true) }
    val asks = remember(rawAsks, step) { group(rawAsks, step, false) }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            CompactMenu(tr("Group ${Fmt.axisPrice(step, step)}", "Grup ${Fmt.axisPrice(step, step)}"), steps, { Fmt.axisPrice(it, it) }) { stepIdx = steps.indexOf(it) }
            CompactMenu(mode.label, BookMode.entries, { it.label }) { mode = it }
            SmallToggle(if (quote) "USDT" else st.symbol.removeSuffix("USDT"), true) { quote = !quote }
            SmallToggle(tr("Σ Depth", "Σ Derinlik"), cumulative) { cumulative = !cumulative }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val rowH = 20.dp
            // Header 18 dp, the price row in the middle 26 dp, the ratio bar 22 dp.
            val free = maxHeight - 18.dp - 22.dp - (if (mode == BookMode.BOTH) 26.dp else 0.dp)
            val total = max(2, (free / rowH).toInt())
            val perSide = when (mode) { BookMode.BOTH -> max(1, total / 2); else -> total }
            val a = asks.take(if (mode == BookMode.BIDS) 0 else perSide)
            val b = bids.take(if (mode == BookMode.ASKS) 0 else perSide)
            fun amt(p: Double, q: Double) = if (quote) p * q else q
            val cumA = a.runningFold(0.0) { acc, (p, q) -> acc + amt(p, q) }.drop(1)
            val cumB = b.runningFold(0.0) { acc, (p, q) -> acc + amt(p, q) }.drop(1)
            val maxRow = (a + b).maxOfOrNull { amt(it.first, it.second) } ?: 1.0
            val maxCum = max(cumA.lastOrNull() ?: 0.0, cumB.lastOrNull() ?: 0.0).coerceAtLeast(1e-12)
            Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                    Text(tr("Price", "Fiyat"), color = Fm.textDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Text(tr("Amount", "Miktar"), color = Fm.textDim, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                    Text(tr("Total", "Toplam"), color = Fm.textDim, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(88.dp))
                }
                a.indices.reversed().forEach { i ->
                    val (p, q) = a[i]
                    BookRow(p, amt(p, q), cumA[i], if (cumulative) cumA[i] / maxCum else amt(p, q) / maxRow, Fm.sell, picked == (false to i)) { picked = if (picked == (false to i)) null else false to i }
                }
                if (mode == BookMode.BOTH) {
                    val spread = st.bestAsk - st.bestBid
                    Row(Modifier.fillMaxWidth().height(26.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Fmt.price(st.lastPrice), color = priceFlash(st.lastPrice), fontWeight = FontWeight.Bold, fontSize = 16.sp, style = Fm.num, modifier = Modifier.weight(1f))
                        Text(if (spread.isNaN()) "" else tr("spread ${Fmt.price(spread)}", "makas ${Fmt.price(spread)}"), color = Fm.textDim, fontSize = 11.sp, style = Fm.num)
                    }
                }
                b.forEachIndexed { i, (p, q) ->
                    BookRow(p, amt(p, q), cumB[i], if (cumulative) cumB[i] / maxCum else amt(p, q) / maxRow, Fm.buy, picked == (true to i)) { picked = if (picked == (true to i)) null else true to i }
                }
                val sb = cumB.lastOrNull() ?: 0.0
                val sa = cumA.lastOrNull() ?: 0.0
                if (sb + sa > 0) RatioBar(sb / (sb + sa))
            }
            // Average price and sums down to the tapped level, as on exchange order books.
            picked?.let { (isBid, i) ->
                val side = if (isBid) b else a
                if (i < side.size) {
                    val slice = side.take(i + 1)
                    val qty = slice.sumOf { it.second }
                    val usd = slice.sumOf { it.first * it.second }
                    Column(
                        Modifier.align(Alignment.TopCenter).padding(top = 24.dp).clip(RoundedCornerShape(8.dp)).background(Fm.tooltipBg).padding(10.dp),
                    ) {
                        Text(tr("Down to ${Fmt.price(side[i].first)}", "${Fmt.price(side[i].first)} seviyesine kadar"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(tr("Avg price ${Fmt.price(if (qty > 0) usd / qty else Double.NaN)}", "Ort. fiyat ${Fmt.price(if (qty > 0) usd / qty else Double.NaN)}"), color = Fm.text, fontSize = 12.sp, style = Fm.num)
                        Text(tr("Sum ${Fmt.compact(qty, 3)} ${st.symbol.removeSuffix("USDT")}", "Toplam ${Fmt.compact(qty, 3)} ${st.symbol.removeSuffix("USDT")}"), color = Fm.text, fontSize = 12.sp, style = Fm.num)
                        Text(tr("Sum ${Fmt.usd(usd)}", "Toplam ${Fmt.usd(usd)}"), color = Fm.text, fontSize = 12.sp, style = Fm.num)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookRow(price: Double, amount: Double, total: Double, share: Double, color: Color, picked: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(20.dp).background(if (picked) Fm.surfaceTop else Color.Transparent).clickable(onClick = onClick)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = (share.coerceIn(0.0, 1.0) * size.width).toFloat()
            drawRect(color.copy(alpha = 0.16f), Offset(size.width - w, 1f), Size(w, size.height - 2f))
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Text(Fmt.price(price), color = color, fontSize = 12.5.sp, style = Fm.num, modifier = Modifier.weight(1f))
            Text(Fmt.compact(amount, 3), color = Fm.text, fontSize = 12.5.sp, style = Fm.num, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
            Text(Fmt.compact(total, 3), color = Fm.textDim, fontSize = 12.sp, style = Fm.num, textAlign = TextAlign.End, modifier = Modifier.width(88.dp))
        }
    }
}

@Composable
private fun RatioBar(bidShare: Double) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("B ${Fmt.pct(bidShare * 100, 1, false)}", color = Fm.buy, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp))
        Canvas(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50))) {
            val w = (bidShare * size.width).toFloat()
            drawRect(Fm.buy, size = Size(w, size.height))
            drawRect(Fm.sell, Offset(w, 0f), Size(size.width - w, size.height))
        }
        Spacer(Modifier.width(6.dp))
        Text("${Fmt.pct((1 - bidShare) * 100, 1, false)} S", color = Fm.sell, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SmallToggle(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Fm.cyan.copy(alpha = 0.16f) else Fm.surfaceHigh).clickable(onClick = onClick)
            .heightIn(min = 30.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (on) Fm.cyan else Fm.textDim, fontSize = 12.5.sp, fontWeight = FontWeight.Medium) }
}

/** A small dropdown that fits panel toolbars. */
@Composable
fun <T> CompactMenu(label: String, options: List<T>, optionLabel: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.clip(RoundedCornerShape(8.dp)).background(Fm.surfaceHigh).clickable { open = true }
                .heightIn(min = 30.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) { Text("$label ▾", color = Fm.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium) }
        androidx.compose.material3.DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Fm.surfaceHigh) {
            options.forEach { o -> androidx.compose.material3.DropdownMenuItem(text = { Text(optionLabel(o), color = Fm.text) }, onClick = { open = false; onSelect(o) }) }
        }
    }
}

/** Recent trades with a minimum-size filter and the buy share of what is listed. */
@Composable
fun TradesPanel(st: LiveState, modifier: Modifier = Modifier) {
    val sizes = listOf(0.0, 10_000.0, 100_000.0, 1_000_000.0)
    var min by rememberSaveable { mutableStateOf(0.0) }
    val list = remember(st.trades, min) { st.trades.filter { it.usd >= min } }
    val big = remember(st.trades) { st.trades.map { it.usd }.sorted().let { if (it.isEmpty()) 0.0 else it[(it.size * 0.9).toInt().coerceAtMost(it.size - 1)] } }
    Column(modifier.padding(horizontal = 10.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            sizes.forEach { s -> SmallToggle(if (s == 0.0) tr("All", "Tümü") else "≥ ${Fmt.usd(s)}", min == s) { min = s } }
            val buys = list.sumOf { if (it.buyerIsTaker) it.usd else 0.0 }
            val all = list.sumOf { it.usd }
            if (all > 0) Text(tr("Buys ${Fmt.pct(buys / all * 100, 0, false)}", "Alış ${Fmt.pct(buys / all * 100, 0, false)}"), color = if (buys * 2 >= all) Fm.buy else Fm.sell, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(tr("Time", "Saat"), color = Fm.textDim, fontSize = 11.sp, modifier = Modifier.width(72.dp))
            Text(tr("Price", "Fiyat"), color = Fm.textDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(tr("Amount", "Miktar"), color = Fm.textDim, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(80.dp))
            Text(tr("Value", "Değer"), color = Fm.textDim, fontSize = 11.sp, textAlign = TextAlign.End, modifier = Modifier.width(76.dp))
        }
        if (list.isEmpty()) Text(tr("Waiting for trades…", "İşlemler bekleniyor…"), color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(list) { t ->
                val c = if (t.buyerIsTaker) Fm.buy else Fm.sell
                Row(Modifier.fillMaxWidth().heightIn(min = 20.dp).background(if (t.usd >= big && big > 0) c.copy(alpha = 0.12f) else Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
                    Text(Fmt.timeSec(t.t), color = Fm.textDim, fontSize = 12.sp, style = Fm.num, modifier = Modifier.width(72.dp))
                    Text(Fmt.price(t.price), color = c, fontSize = 12.5.sp, style = Fm.num, modifier = Modifier.weight(1f))
                    Text(Fmt.compact(t.qty, 3), color = Fm.text, fontSize = 12.5.sp, style = Fm.num, textAlign = TextAlign.End, modifier = Modifier.width(80.dp))
                    Text(Fmt.usd(t.usd), color = Fm.text, fontSize = 12.5.sp, style = Fm.num, fontWeight = if (t.usd >= big) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.End, modifier = Modifier.width(76.dp))
                }
            }
        }
    }
}

/** Contract details: mark and index price, basis, 24 h statistics, funding with its countdown, open interest. */
@Composable
fun InfoPanel(st: LiveState, t: Ticker?, modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (t == null) { Text(tr("Loading contract details…", "Kontrat bilgileri yükleniyor…"), color = Fm.textDim); return@Column }
        val basis = t.markPrice - t.indexPrice
        InfoRow(tr("Last price", "Son fiyat"), Fmt.price(st.lastPrice.takeIf { !it.isNaN() } ?: t.last))
        InfoRow(tr("Mark price", "İşaret fiyatı"), Fmt.price(t.markPrice))
        InfoRow(tr("Index price", "Endeks fiyatı"), Fmt.price(t.indexPrice))
        InfoRow(tr("Basis (mark − index)", "Baz (işaret − endeks)"), if (basis.isNaN()) "—" else "${Fmt.price(basis)} (${Fmt.pct(basis / t.indexPrice * 100, 3)})")
        InfoRow(tr("24h change", "24 sa değişim"), if (t.open24h.isNaN()) Fmt.pct(t.changePct) else "${Fmt.price(t.last - t.open24h)} (${Fmt.pct(t.changePct)})", if (t.changePct >= 0) Fm.up else Fm.down)
        InfoRow(tr("24h high", "24 sa yüksek"), Fmt.price(t.high))
        InfoRow(tr("24h low", "24 sa düşük"), Fmt.price(t.low))
        InfoRow(tr("24h volume (${t.base})", "24 sa hacim (${t.base})"), Fmt.compact(t.baseVolume))
        InfoRow(tr("24h volume (USDT)", "24 sa hacim (USDT)"), Fmt.compact(t.quoteVolume))
        InfoRow(tr("Funding rate", "Fonlama oranı"), Fmt.funding(t.fundingRate), if (t.fundingRate >= 0) Fm.up else Fm.down)
        InfoRow(tr("Next funding in", "Sonraki fonlamaya"), if (t.nextFundingMs > 0) countdown(t.nextFundingMs - now) else "—")
        InfoRow(tr("Funding, annualised (3×/day)", "Yıllık fonlama (günde 3×)"), if (t.fundingRate.isNaN()) "—" else Fmt.pct(t.fundingRate * 3 * 365 * 100))
        InfoRow(tr("Open interest", "Açık pozisyon"), Fmt.usd(t.openInterestUsd))
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProvenanceBadge(Provenance.REST, extra = tr("${t.venue.short} · every 3 s", "${t.venue.short} · 3 sn'de bir"))
        }
    }
}

@Composable
private fun InfoRow(k: String, v: String, color: Color = Fm.text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(v, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = Fm.num)
    }
}

private val depthRanges = listOf(0.25, 0.5, 1.0, 2.0, 5.0, 10.0)

/** Market depth: cumulative bids and asks around the mid price, with touch inspection. */
@Composable
fun DepthChart(sess: LiveMarketSession, st: LiveState, modifier: Modifier = Modifier) {
    val (bids, asks) = rememberLadder(sess, 1000, everyMs = 500)
    var rangeIdx by rememberSaveable { mutableStateOf(2) }
    var quote by rememberSaveable { mutableStateOf(true) }
    var touchX by remember { mutableStateOf<Float?>(null) }
    val measurer = rememberTextMeasurer()
    val range = depthRanges[rangeIdx]
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            depthRanges.forEachIndexed { i, r -> SmallToggle("±${if (r < 1) r.toString() else r.toInt().toString()}%", i == rangeIdx) { rangeIdx = i } }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallToggle(if (quote) "USDT" else st.symbol.removeSuffix("USDT"), true) { quote = !quote }
            Spacer(Modifier.weight(1f))
            ProvenanceBadge(if (st.synced) Provenance.LIVE_L2 else Provenance.REST, extra = tr("${bids.size + asks.size} levels", "${bids.size + asks.size} kademe"))
        }
        val up = Fm.buy
        val down = Fm.sell
        Canvas(
            Modifier.weight(1f).fillMaxWidth().padding(8.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val d = awaitFirstDown()
                        touchX = d.position.x
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.pressed } ?: break
                            touchX = ch.position.x
                            ch.consume()
                        }
                        touchX = null
                    }
                },
        ) {
            if (bids.isEmpty() || asks.isEmpty()) return@Canvas
            val mid = (bids[0].first + asks[0].first) / 2
            val lo = mid * (1 - range / 100)
            val hi = mid * (1 + range / 100)
            fun amt(p: Double, q: Double) = if (quote) p * q else q
            val bc = ArrayList<Pair<Double, Double>>()
            var acc = 0.0
            for ((p, q) in bids) { if (p < lo) break; acc += amt(p, q); bc += p to acc }
            val ac = ArrayList<Pair<Double, Double>>()
            acc = 0.0
            for ((p, q) in asks) { if (p > hi) break; acc += amt(p, q); ac += p to acc }
            val maxY = max(bc.lastOrNull()?.second ?: 0.0, ac.lastOrNull()?.second ?: 0.0).coerceAtLeast(1e-12) * 1.08
            val axisH = 18.dp.toPx()
            val h = size.height - axisH
            fun x(p: Double) = ((p - lo) / (hi - lo) * size.width).toFloat()
            fun y(v: Double) = (h - v / maxY * h).toFloat()
            // Bids: step line from the mid outwards to the left.
            val bp = Path().apply {
                moveTo(x(mid), h)
                var prevY = h
                for ((p, v) in bc) { lineTo(x(p), prevY); lineTo(x(p), y(v)); prevY = y(v) }
                lineTo(0f, prevY); lineTo(0f, h); close()
            }
            val ap = Path().apply {
                moveTo(x(mid), h)
                var prevY = h
                for ((p, v) in ac) { lineTo(x(p), prevY); lineTo(x(p), y(v)); prevY = y(v) }
                lineTo(size.width, prevY); lineTo(size.width, h); close()
            }
            drawPath(bp, up.copy(alpha = 0.25f)); drawPath(bp, up, style = Stroke(1.6f * density))
            drawPath(ap, down.copy(alpha = 0.25f)); drawPath(ap, down, style = Stroke(1.6f * density))
            drawLine(Fm.textFaint, Offset(x(mid), 0f), Offset(x(mid), h), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            val style = TextStyle(fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Fm.textDim)
            listOf(lo, (lo + mid) / 2, mid, (mid + hi) / 2, hi).forEach { p ->
                val l = measurer.measure(Fmt.price(p), style)
                drawText(l, topLeft = Offset((x(p) - l.size.width / 2).clampTo(size.width - l.size.width), h + 3.dp.toPx()))
            }
            listOf(0.5, 1.0).forEach { f ->
                val v = maxY / 1.08 * f
                val l = measurer.measure(Fmt.compact(v), style)
                drawText(l, topLeft = Offset(size.width - l.size.width, y(v) - l.size.height))
                drawLine(Fm.grid, Offset(0f, y(v)), Offset(size.width, y(v)), 1f)
            }
            touchX?.let { tx ->
                val p = lo + tx / size.width * (hi - lo)
                val bidSide = p < mid
                val list = if (bidSide) bc else ac
                val col = if (bidSide) up else down
                drawLine(col, Offset(tx, 0f), Offset(tx, h), 1f)
                // Cumulative amount from the mid down (or up) to the touched price.
                val v = (if (bidSide) list.lastOrNull { it.first >= p } else list.lastOrNull { it.first <= p })?.second ?: 0.0
                drawCircle(col, 4.dp.toPx(), Offset(tx, y(v)))
                val text = "${Fmt.price(p)}  ·  Σ ${Fmt.compact(v)}${if (quote) " USDT" else ""}  ·  ${Fmt.pct((p / mid - 1) * 100)}"
                val l = measurer.measure(text, style.copy(color = onColor(col), fontWeight = FontWeight.Bold))
                val left = (tx - l.size.width / 2 - 6).clampTo(size.width - l.size.width - 12)
                drawRect(col, Offset(left, 0f), Size(l.size.width + 12f, l.size.height + 8f))
                drawText(l, topLeft = Offset(left + 6, 4f))
            }
        }
    }
}
