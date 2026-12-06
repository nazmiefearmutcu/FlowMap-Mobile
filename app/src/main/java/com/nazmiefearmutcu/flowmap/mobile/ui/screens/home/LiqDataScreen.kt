package com.nazmiefearmutcu.flowmap.mobile.ui.screens.home

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ResizableBox
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Liquidation
import com.nazmiefearmutcu.flowmap.mobile.data.Provenance
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Card
import com.nazmiefearmutcu.flowmap.mobile.ui.components.FilterChipRow
import com.nazmiefearmutcu.flowmap.mobile.ui.components.LabeledValue
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ProvenanceBadge
import com.nazmiefearmutcu.flowmap.mobile.ui.components.SectionTitle
import com.nazmiefearmutcu.flowmap.mobile.ui.components.SplitBar
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput

private val minSizes = listOf(0.0, 10_000.0, 100_000.0, 1_000_000.0)
private val minLabels get() = listOf(tr("All sizes", "Tüm büyüklükler"), "≥ $10K", "≥ $100K", "≥ $1M")

/** Live forced liquidations across Binance and Bybit, since the feed started. */
@Composable
fun LiqDataScreen() {
    val st by AppGraph.liquidations.state.collectAsState()
    var minIdx by remember { mutableStateOf(0) }
    var symbolFilter by remember { mutableStateOf(0) } // 0 all, 1 BTC, 2 ETH, 3 SOL
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val symbols = listOf(null, "BTCUSDT", "ETHUSDT", "SOLUSDT")
    val list = st.recent.filter { it.usd >= minSizes[minIdx] && (symbols[symbolFilter] == null || it.symbol == symbols[symbolFilter]) }
    // Recorded history: minute (last hour), hourly (last day) or daily (last 30 days) totals.
    var rangeIx by com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPrefInt("liqdata.range", 1)
    val ranges = listOf(Triple(tr("Minute · 1 h", "Dakikalık · 1 sa"), 3_600_000L, 60_000L), Triple(tr("Hourly · 24 h", "Saatlik · 24 sa"), 86_400_000L, 3_600_000L), Triple(tr("Daily · 30 d", "Günlük · 30 gün"), 30 * 86_400_000L, 86_400_000L))
    val (rangeLabel, rangeMs, bucketMs) = ranges[rangeIx.coerceIn(0, 2)]
    var series by remember { mutableStateOf(Triple(0L, DoubleArray(0), DoubleArray(0))) }
    var top by remember { mutableStateOf<List<Triple<String, Double, Double>>>(emptyList()) }
    var oldest by remember { mutableLongStateOf(0L) }
    val base = symbols[symbolFilter]?.let { com.nazmiefearmutcu.flowmap.mobile.data.live.liqBase(it) }
    LaunchedEffect(Unit) {
        // OKX's 24-hour history for the largest coins fills the hourly view at once.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            // Gate.io: every contract's liquidations, hour by hour (the last day at once, more later).
            runCatching { com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.ensure(AppGraph.archive, null, System.currentTimeMillis() - 30 * 86_400_000L, System.currentTimeMillis(), maxWindows = 48) }
            for (f in listOf("BTC-USDT", "ETH-USDT", "SOL-USDT", "XRP-USDT", "DOGE-USDT")) runCatching { com.nazmiefearmutcu.flowmap.mobile.data.exchange.Okx.sync(AppGraph.archive, f) }
        }
    }
    LaunchedEffect(rangeIx, symbolFilter) {
        while (true) {
            val end = (System.currentTimeMillis() / bucketMs + 1) * bucketMs
            val start = end - rangeMs
            val n = (rangeMs / bucketMs).toInt()
            val (rows, t, o) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                AppGraph.archive.flush()
                Triple(AppGraph.archive.totals(start, end, bucketMs, base), AppGraph.archive.topCoins(start, end, 10), AppGraph.archive.oldest(base))
            }
            val l = DoubleArray(n)
            val s = DoubleArray(n)
            for ((b, lv, sv) in rows) { val i = ((b - start) / bucketMs).toInt(); if (i in 0 until n) { l[i] = lv; s[i] = sv } }
            series = Triple(start, l, s)
            top = t
            oldest = o
            delay(if (bucketMs <= 60_000L) 5_000 else 30_000)
            // Keep Gate's newest hour current (one request).
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.ensure(AppGraph.archive, null, System.currentTimeMillis() - 3_600_000L, System.currentTimeMillis(), maxWindows = 2) } }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Liquidations", "Likidasyonlar"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        ProvenanceBadge(Provenance.LIVE, extra = Venue.entries.joinToString(" ") { v -> v.short + if (st.connected[v] == true) " ●" else " ○" })
                    }
                    Text(tr("Since ${Fmt.timeMin(st.since)} (${Fmt.ago(st.since, now).removeSuffix(" ago")})", "${Fmt.timeMin(st.since)} itibarıyla (${Fmt.ago(st.since, now).removeSuffix(" ago")})") + if (st.hadPause) tr(" · excludes time in background", " · arka planda geçen süre hariç") else "", color = Fm.textDim, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    Row {
                        LabeledValue(tr("Total", "Toplam"), Fmt.usd(st.totals.totalUsd), Modifier.weight(1f))
                        LabeledValue(tr("Longs", "Long'lar"), Fmt.usd(st.totals.longUsd), Modifier.weight(1f), valueColor = Fm.sell)
                        LabeledValue(tr("Shorts", "Short'lar"), Fmt.usd(st.totals.shortUsd), Modifier.weight(1f), valueColor = Fm.buy)
                    }
                    Spacer(Modifier.height(10.dp))
                    val share = if (st.totals.totalUsd > 0) (st.totals.longUsd / st.totals.totalUsd).toFloat() else 0.5f
                    SplitBar(share, Fm.sell, Fm.buy)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text(tr("Longs ${Fmt.pct(share * 100.0, 1, false)}", "Long ${Fmt.pct(share * 100.0, 1, false)}"), color = Fm.textDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(tr("Shorts ${Fmt.pct((1 - share) * 100.0, 1, false)}", "Short ${Fmt.pct((1 - share) * 100.0, 1, false)}"), color = Fm.textDim, fontSize = 12.sp)
                    }
                    st.totals.largest?.let { l ->
                        Spacer(Modifier.height(8.dp))
                        Text(tr("Largest: ${l.symbol} ${if (l.longLiquidated) "long" else "short"} ${Fmt.usd(l.usd)} on ${l.venue.short}", "En büyük: ${l.symbol} ${if (l.longLiquidated) "long" else "short"} ${Fmt.usd(l.usd)} · ${l.venue.short}"), color = Fm.yellow, fontSize = 13.sp)
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                Column {
                    Text(tr("Recorded liquidations", "Kayıtlı likidasyonlar"), color = Fm.text, fontWeight = FontWeight.SemiBold)
                    Text(tr("Shorts liquidated above, longs below · tap a bar", "Üstte likide olan short'lar, altta long'lar · bir çubuğa dokun"), color = Fm.textDim, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    FilterChipRow(ranges.map { it.first }, setOf(rangeIx), { rangeIx = it })
                    Spacer(Modifier.height(8.dp))
                    val (sStart, sl, ss) = series
                    Row {
                        LabeledValue(tr("Total", "Toplam"), Fmt.usd(sl.sum() + ss.sum()), Modifier.weight(1f))
                        LabeledValue(tr("Longs", "Long'lar"), Fmt.usd(sl.sum()), Modifier.weight(1f), valueColor = Fm.sell)
                        LabeledValue(tr("Shorts", "Short'lar"), Fmt.usd(ss.sum()), Modifier.weight(1f), valueColor = Fm.buy)
                    }
                    Spacer(Modifier.height(8.dp))
                    ResizableBox("liqdata.minutes", 150.dp, Modifier.fillMaxWidth(), minHeight = 70.dp, maxHeight = 520.dp) {
                        TimeBars(sStart, bucketMs, sl, ss, Modifier.fillMaxSize())
                    }
                    Text(
                        tr("Gate.io's published history (about a year, filled in as you browse), OKX's last 24 hours, and Binance, Bybit and OKX as they happen. ", "Gate.io'nun yayınladığı geçmiş (yaklaşık bir yıl, gezdikçe dolar), OKX'in son 24 saati ve Binance, Bybit, OKX canlı kayıtları. ") +
                            if (oldest > 0) tr("Recorded since ${Fmt.dateTime(oldest)}.", "${Fmt.dateTime(oldest)} tarihinden beri kayıtlı.") else tr("Nothing recorded yet.", "Henüz kayıt yok."),
                        color = Fm.textFaint, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        if (top.isNotEmpty()) {
            item { SectionTitle(tr("By coin · $rangeLabel", "Coine göre · $rangeLabel")) }
            items(top, key = { "s" + it.first }) { (sym, l, s) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(sym, color = Fm.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(70.dp))
                    Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        SplitBar(if (l + s > 0) (l / (l + s)).toFloat() else 0.5f, Fm.sell, Fm.buy, height = 6.dp)
                    }
                    Text(Fmt.usd(l + s), color = Fm.text, style = Fm.num, fontSize = 13.sp, modifier = Modifier.width(76.dp))
                }
            }
        }
        item {
            SectionTitle(tr("Live feed", "Canlı akış"))
            FilterChipRow(listOf(tr("All", "Tümü"), "BTC", "ETH", "SOL"), setOf(symbolFilter), { symbolFilter = it }, Modifier.padding(horizontal = 12.dp))
            Spacer(Modifier.height(8.dp))
            FilterChipRow(minLabels, setOf(minIdx), { minIdx = it }, Modifier.padding(horizontal = 12.dp))
            Spacer(Modifier.height(4.dp))
        }
        if (list.isEmpty()) item {
            Text(
                tr("Waiting for liquidations… Venues publish them live only, so this list starts empty and fills as positions are closed.", "Likidasyonlar bekleniyor… Borsalar bunları yalnızca canlı yayınlar; liste boş başlar ve pozisyonlar kapandıkça dolar."),
                color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.padding(16.dp),
            )
        }
        items(list.take(150)) { l -> LiqRow(l, now) }
    }
}

@Composable
private fun LiqRow(l: Liquidation, now: Long) {
    val c = if (l.longLiquidated) Fm.sell else Fm.buy
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(c))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${l.symbol.removeSuffix("USDT")} ${if (l.longLiquidated) "Long" else "Short"}", color = Fm.text, fontWeight = FontWeight.SemiBold)
                Text("${l.venue.short} · @ ${Fmt.price(l.price)} · ${Fmt.ago(l.time, now)}", color = Fm.textDim, fontSize = 12.sp, style = Fm.num)
            }
            Text(Fmt.usd(l.usd), color = c, fontWeight = FontWeight.Bold, style = Fm.num, fontSize = if (l.usd >= 100_000) 17.sp else 14.sp)
        }
        HorizontalDivider(color = Fm.outline.copy(alpha = 0.4f), modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** Long (down) and short (up) totals per bucket; tap a bar to read its time and values. */
@Composable
private fun TimeBars(start: Long, bucketMs: Long, longs: DoubleArray, shorts: DoubleArray, modifier: Modifier) {
    var sel by remember(start, bucketMs) { mutableStateOf(-1) }
    val n = longs.size
    Box(modifier) {
        Canvas(
            Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Fm.bg)
                .pointerInput(n) { detectTapGestures { p -> if (n > 0) { val i = (p.x / size.width * n).toInt().coerceIn(0, n - 1); sel = if (sel == i) -1 else i } } },
        ) {
            if (n == 0) return@Canvas
            val max = maxOf(longs.maxOrNull() ?: 0.0, shorts.maxOrNull() ?: 0.0).takeIf { it > 0 } ?: 1.0
            val mid = size.height / 2
            val w = size.width / n
            drawLine(Fm.outline, Offset(0f, mid), Offset(size.width, mid))
            for (i in 0 until n) {
                val hs = (shorts[i] / max * (mid - 4)).toFloat()
                val hl = (longs[i] / max * (mid - 4)).toFloat()
                val a = if (sel < 0 || sel == i) 1f else 0.4f
                if (hs > 0) drawRect(Fm.buy.copy(alpha = a), Offset(i * w + w * 0.1f, mid - hs), Size(w * 0.8f, hs))
                if (hl > 0) drawRect(Fm.sell.copy(alpha = a), Offset(i * w + w * 0.1f, mid), Size(w * 0.8f, hl))
            }
        }
        if (sel in 0 until n) {
            val t = start + sel * bucketMs
            Column(Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Fm.tooltipBg).padding(8.dp)) {
                Text(if (bucketMs >= 86_400_000L) Fmt.format("yyyy-MM-dd", t) else Fmt.format("MM-dd HH:mm", t), color = Fm.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(tr("Longs ${Fmt.usd(longs[sel])}", "Long ${Fmt.usd(longs[sel])}"), color = Fm.sell, fontSize = 12.sp, style = Fm.num)
                Text(tr("Shorts ${Fmt.usd(shorts[sel])}", "Short ${Fmt.usd(shorts[sel])}"), color = Fm.buy, fontSize = 12.sp, style = Fm.num)
            }
        }
    }
}

@Composable
private fun MinuteBars(longs: DoubleArray, shorts: DoubleArray, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(Fm.bg)) {
        val n = longs.size
        val max = maxOf(longs.maxOrNull() ?: 0.0, shorts.maxOrNull() ?: 0.0).takeIf { it > 0 } ?: 1.0
        val mid = size.height / 2
        val w = size.width / n
        drawLine(Fm.outline, Offset(0f, mid), Offset(size.width, mid))
        for (i in 0 until n) {
            val hs = (shorts[i] / max * (mid - 4)).toFloat()
            val hl = (longs[i] / max * (mid - 4)).toFloat()
            if (hs > 0) drawRect(Fm.buy, Offset(i * w + 1, mid - hs), Size(w - 2, hs))
            if (hl > 0) drawRect(Fm.sell, Offset(i * w + 1, mid), Size(w - 2, hl))
        }
    }
}
