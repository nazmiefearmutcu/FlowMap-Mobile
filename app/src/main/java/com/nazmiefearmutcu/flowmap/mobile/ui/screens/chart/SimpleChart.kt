package com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.clampTo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockQuote
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProData
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ResizableBox
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlin.math.max
import kotlin.math.min

/**
 * The calm chart: one line for the chosen period, its change, and a finger that scrubs through it.
 * No indicators, no settings — the price, how it moved, and the key numbers.
 */
@Composable
fun SimpleChartView(
    symbol: String,
    data: ProData,
    period: SimplePeriod,
    onPeriod: (SimplePeriod) -> Unit,
    livePrice: Double,
    ticker: Ticker?,
    haptics: Boolean,
    stockQuote: StockQuote? = null,
    onOpenPro: () -> Unit,
    onAlert: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = System.currentTimeMillis()
    val stock = stockQuote != null
    val pts = remember(data.version, period, stock) {
        val cs = data.candles
        // Periods end at the newest bar, so a closed stock market still shows its last session.
        val lastT = cs.lastOrNull()?.t ?: now
        if (stock && period == SimplePeriod.D1) {
            val ny = java.util.TimeZone.getTimeZone(if (com.nazmiefearmutcu.flowmap.mobile.data.Market.forTicker(symbol).us) "America/New_York" else "UTC")
            fun day(t: Long) = Math.floorDiv(t + ny.getOffset(t), 86_400_000L)
            val last = day(lastT)
            cs.filter { day(it.t) == last }
        } else {
            val from = period.spanMs?.let { lastT - it } ?: Long.MIN_VALUE
            cs.filter { it.t >= from }
        }
    }
    // The newest point follows the live trade price.
    val closes = remember(pts, livePrice) {
        val c = pts.map { it.c }.toMutableList()
        if (c.isNotEmpty() && !livePrice.isNaN()) c[c.size - 1] = livePrice
        c
    }
    var scrub by remember(period, symbol) { mutableStateOf<Int?>(null) }
    // A stock's day is measured from the previous close, as brokers show it.
    val first = if (stock && period == SimplePeriod.D1 && !stockQuote!!.previousClose.isNaN()) stockQuote.previousClose else pts.firstOrNull()?.o ?: Double.NaN
    val shownIdx = scrub ?: (closes.size - 1)
    val shown = closes.getOrNull(shownIdx) ?: livePrice
    val change = shown - first
    val pct = if (first > 0) change / first * 100 else Double.NaN
    val upPeriod = (closes.lastOrNull() ?: 0.0) >= first
    val col = if (upPeriod) Fm.up else Fm.down
    val haptic = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()

    Column(modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
            Text(Fmt.price(shown), color = Fm.text, fontSize = 34.sp, fontWeight = FontWeight.Bold, style = Fm.num)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${if (change >= 0) "+" else ""}${Fmt.price(change)} (${Fmt.pct(pct)})",
                    color = if (change >= 0) Fm.up else Fm.down, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = Fm.num,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (scrub != null) pts.getOrNull(shownIdx)?.let { Fmt.dateTime(it.t) } ?: "" else if (stock && period == SimplePeriod.D1) (if (stockQuote!!.state == com.nazmiefearmutcu.flowmap.mobile.data.stocks.MarketState.OPEN) tr("Today", "Bugün") else tr("Last session", "Son seans")) else periodName(period),
                    color = Fm.textDim, fontSize = 13.sp,
                )
            }
        }
        ResizableBox("simple.chart", 280.dp, Modifier.fillMaxWidth(), minHeight = 160.dp, maxHeight = 700.dp) {
            if (pts.size < 2) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (data.loading) CircularProgressIndicator(color = Fm.cyan) else Text(data.error ?: tr("No data for this period", "Bu dönem için veri yok"), color = Fm.textDim)
                }
            } else {
                Canvas(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 18.dp)
                        .pointerInput(pts.size) {
                            // One finger scrubs the line: the Simple chart never pans or zooms.
                            awaitEachGesture {
                                val d = awaitFirstDown()
                                fun idx(x: Float) = ((x / size.width) * (closes.size - 1)).toInt().coerceIn(0, closes.size - 1)
                                scrub = idx(d.position.x)
                                if (haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.pressed } ?: break
                                    val i = idx(ch.position.x)
                                    if (i != scrub && haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scrub = i
                                    ch.consume()
                                }
                                scrub = null
                            }
                        },
                ) {
                    val lo = min(closes.min(), first)
                    val hi = max(closes.max(), first)
                    val span = (hi - lo).takeIf { it > 0 } ?: 1.0
                    fun x(i: Int) = i / (closes.size - 1f) * size.width
                    fun y(v: Double) = (size.height - (v - lo) / span * size.height).toFloat()
                    val path = Path()
                    closes.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
                    val area = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
                    drawPath(area, Brush.verticalGradient(listOf(col.copy(alpha = 0.28f), col.copy(alpha = 0.0f))))
                    // The period's opening price, so up and down are obvious at a glance.
                    drawLine(Fm.textFaint, Offset(0f, y(first)), Offset(size.width, y(first)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
                    drawPath(path, col, style = Stroke(2.2f * density))
                    // High and low labels
                    val hiI = closes.indices.maxBy { closes[it] }
                    val loI = closes.indices.minBy { closes[it] }
                    val st = TextStyle(fontSize = 11.sp, color = Fm.textDim)
                    measurer.measure(Fmt.price(closes[hiI]), st).let { l -> drawText(l, topLeft = Offset((x(hiI) - l.size.width / 2).clampTo(size.width - l.size.width), y(closes[hiI]) - l.size.height - 2)) }
                    measurer.measure(Fmt.price(closes[loI]), st).let { l -> drawText(l, topLeft = Offset((x(loI) - l.size.width / 2).clampTo(size.width - l.size.width), y(closes[loI]) + 2)) }
                    val s = scrub
                    if (s != null) {
                        drawLine(Fm.textDim, Offset(x(s), 0f), Offset(x(s), size.height), 1f)
                        drawCircle(Fm.bg, 7.dp.toPx(), Offset(x(s), y(closes[s])))
                        drawCircle(col, 5.dp.toPx(), Offset(x(s), y(closes[s])))
                    } else {
                        val i = closes.size - 1
                        drawCircle(col.copy(alpha = 0.3f), 8.dp.toPx(), Offset(x(i), y(closes[i])))
                        drawCircle(col, 4.dp.toPx(), Offset(x(i), y(closes[i])))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            SimplePeriod.entries.forEach { p ->
                val sel = p == period
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (sel) col.copy(alpha = 0.18f) else Fm.bg).clickable { onPeriod(p) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text(p.label, color = if (sel) col else Fm.textDim, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            }
        }
        // Key numbers in plain words.
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val periodHigh = pts.maxOfOrNull { it.h }
            val periodLow = pts.minOfOrNull { it.l }
            StatPair(tr("Period high", "Dönem yükseği"), periodHigh?.let { Fmt.price(it) } ?: "—", tr("Period low", "Dönem düşüğü"), periodLow?.let { Fmt.price(it) } ?: "—")
            if (stockQuote != null) {
                val q = stockQuote
                StatPair(tr("Day high", "Gün yükseği"), Fmt.price(q.dayHigh), tr("Day low", "Gün düşüğü"), Fmt.price(q.dayLow))
                StatPair(tr("Previous close", "Önceki kapanış"), Fmt.price(q.previousClose), tr("Volume", "Hacim"), Fmt.compact(q.volume))
                StatPair(tr("52-week high", "52 hafta yükseği"), Fmt.price(q.high52), tr("52-week low", "52 hafta düşüğü"), Fmt.price(q.low52))
                StatPair(tr("Exchange", "Borsa"), q.exchange, tr("Status", "Durum"), q.state.label)
            } else {
                StatPair(tr("24h high", "24 sa yüksek"), ticker?.let { Fmt.price(it.high) } ?: "—", tr("24h low", "24 sa düşük"), ticker?.let { Fmt.price(it.low) } ?: "—")
                StatPair(tr("24h volume", "24 sa hacim"), ticker?.let { Fmt.usd(it.quoteVolume) } ?: "—", tr("Open interest", "Açık pozisyon"), ticker?.let { Fmt.usd(it.openInterestUsd) } ?: "—")
                StatPair(tr("Funding", "Fonlama"), ticker?.let { Fmt.funding(it.fundingRate) } ?: "—", tr("Mark price", "İşaret fiyatı"), ticker?.let { Fmt.price(it.markPrice) } ?: "—")
            }
            Text(rangeLine(pts, shown), color = Fm.textDim, fontSize = 13.sp)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton(Icons.Default.CandlestickChart, tr("Pro chart", "Pro grafik"), Modifier.weight(1f), onOpenPro)
            BigButton(Icons.Default.NotificationsNone, tr("Price alert", "Fiyat alarmı"), Modifier.weight(1f), onAlert)
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun periodName(p: SimplePeriod) = when (p) {
    SimplePeriod.D1 -> tr("Past day", "Son gün")
    SimplePeriod.W1 -> tr("Past week", "Son hafta")
    SimplePeriod.M1 -> tr("Past month", "Son ay")
    SimplePeriod.M3 -> tr("Past 3 months", "Son 3 ay")
    SimplePeriod.Y1 -> tr("Past year", "Son yıl")
    SimplePeriod.ALL -> tr("All time", "Tüm zamanlar")
}

/** Where the price sits inside the period's range, in one sentence. */
private fun rangeLine(pts: List<Candle>, price: Double): String {
    val hi = pts.maxOfOrNull { it.h } ?: return ""
    val lo = pts.minOfOrNull { it.l } ?: return ""
    if (hi <= lo || price.isNaN()) return ""
    val pos = ((price - lo) / (hi - lo) * 100).coerceIn(0.0, 100.0)
    return tr("Price is ${Fmt.pct(pos, 0, false)} of the way from the period's low to its high (${Fmt.pct((hi / price - 1) * 100, 1, false)} below the high).", "Fiyat, dönemin en düşüğünden en yükseğine giden yolun ${Fmt.pct(pos, 0, false)} kadarında (en yüksekten ${Fmt.pct((hi / price - 1) * 100, 1, false)} aşağıda).")
}

@Composable
private fun StatPair(k1: String, v1: String, k2: String, v2: String) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(k1, color = Fm.textDim, fontSize = 12.sp)
            Text(v1, color = Fm.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = Fm.num)
        }
        Column(Modifier.weight(1f)) {
            Text(k2, color = Fm.textDim, fontSize = 12.sp)
            Text(v2, color = Fm.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = Fm.num)
        }
    }
}

@Composable
private fun BigButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(Fm.surfaceHigh).clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Fm.cyan, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = Fm.text, fontWeight = FontWeight.SemiBold)
    }
}
