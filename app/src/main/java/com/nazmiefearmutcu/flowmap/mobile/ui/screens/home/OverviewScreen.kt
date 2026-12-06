package com.nazmiefearmutcu.flowmap.mobile.ui.screens.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.FearGreed
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.Market
import com.nazmiefearmutcu.flowmap.mobile.data.OverviewItem
import com.nazmiefearmutcu.flowmap.mobile.data.OverviewLayout
import com.nazmiefearmutcu.flowmap.mobile.data.OverviewSection
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.news.FearGreedRepository
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.IndexQuote
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.NasdaqScreener
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockFearGreed
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockQuote
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockRow
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.UsIndices
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.YahooStocks
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.isStock
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.stockTicker
import com.nazmiefearmutcu.flowmap.mobile.data.userMessage
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Card
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ChangeChip
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ErrorBanner
import com.nazmiefearmutcu.flowmap.mobile.ui.components.LabeledValue
import com.nazmiefearmutcu.flowmap.mobile.ui.components.SectionTitle
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Sparkline
import com.nazmiefearmutcu.flowmap.mobile.ui.components.SplitBar
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.FmSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart.priceFlash
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

private val majors = listOf("BTCUSDT", "ETHUSDT", "SOLUSDT")

/** A row of the overview lists, from a perpetual or a stock. */
private data class Row(val symbol: String, val title: String, val subtitle: String, val last: Double, val changePct: Double)

private fun Ticker.row() = Row(symbol, base, tr("Vol ${Fmt.usd(quoteVolume)}", "Hacim ${Fmt.usd(quoteVolume)}"), last, changePct)
private fun StockRow.row() = Row(symbol, ticker, name, last, changePct)

/**
 * Market pulse for the market chosen on Home: Fear & Greed, breadth, indices or majors, the
 * user's favourites, liquidations and movers. Prices update live (perpetuals every second from
 * the venue's stream, US stocks every 15–30 s). Sections can be reordered and hidden.
 */
@Composable
fun OverviewScreen(onOpenChart: (String) -> Unit) {
    val s = AppGraph.settings
    val market by s.market.collectAsState()
    val layout by s.overview.collectAsState()
    var customize by remember { mutableStateOf(false) }
    if (market == Market.CRYPTO) CryptoOverview(layout, onOpenChart) { customize = true } else StockOverview(market, layout, onOpenChart) { customize = true }
    if (customize) CustomizeSheet(layout, s::setOverview) { customize = false }
}

/** Favourites (the default watchlist), split into perpetual symbols and stock tickers. */
@Composable
private fun favourites(): List<String> {
    val lists by AppGraph.settings.watchlists.collectAsState()
    return lists.firstOrNull()?.symbols.orEmpty()
}

/** Quotes for the favourite stocks, refreshed every 20 s while shown. */
@Composable
private fun stockQuotes(symbols: List<String>): Map<String, StockQuote> {
    var quotes by remember { mutableStateOf<Map<String, StockQuote>>(emptyMap()) }
    val stocks = symbols.filter { isStock(it) }
    LaunchedEffect(stocks) {
        if (stocks.isEmpty()) return@LaunchedEffect
        while (true) {
            AppGraph.awaitForeground()
            val fresh = coroutineScope {
                stocks.map { sym -> async { try { sym to YahooStocks.chart(stockTicker(sym), Interval.M5, null, null, range = "1d", prePost = true).first } catch (_: Exception) { null } } }.mapNotNull { it.await() }
            }
            quotes = quotes + fresh
            delay(20_000)
        }
    }
    return quotes
}

@Composable
private fun CryptoOverview(layout: List<OverviewItem>, onOpenChart: (String) -> Unit, onCustomize: () -> Unit) {
    val venuePref by AppGraph.settings.venue.collectAsState()
    val hub = AppGraph.tickerHub
    DisposableEffect(venuePref) { hub.acquire(venuePref); onDispose { hub.release() } }
    val live by hub.state.collectAsState()
    var fng by remember { mutableStateOf<List<FearGreed>>(emptyList()) }
    var sparks by remember { mutableStateOf<Map<String, List<Candle>>>(emptyMap()) }
    var nonCoin by remember { mutableStateOf<Map<String, String>?>(null) }
    val liq by AppGraph.liquidations.state.collectAsState()
    LaunchedEffect(Unit) { try { fng = FearGreedRepository.history(60) } catch (_: Exception) { } }
    LaunchedEffect(Unit) { nonCoin = AppGraph.nonCoinPerps() }
    LaunchedEffect(venuePref) {
        val now = System.currentTimeMillis()
        sparks = coroutineScope {
            majors.map { s -> async { s to try { AppGraph.withVenue(venuePref) { it.candles(s, Interval.H1, now - 48 * 3_600_000L, now) }.second } catch (_: Exception) { emptyList() } } }
                .associate { it.await() }
        }
    }
    val favs = favourites()
    val quotes = stockQuotes(favs)
    val tickers = live.list
    // Coins only: stock perpetuals belong to the US markets.
    val coins = tickers.filter { nonCoin?.get(it.symbol) == null }
    val liquid = coins.filter { it.quoteVolume > 5_000_000 }
    val up = liquid.count { it.changePct > 0 }

    OverviewList(layout, onCustomize, live.live) { section ->
        when (section) {
            OverviewSection.SENTIMENT -> item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Card(Modifier.weight(1f)) { FearGreedCard(fng, tr("Crypto · alternative.me", "Kripto · alternative.me")) }
                    Card(Modifier.weight(1f)) {
                        Breadth(up, liquid.size - up, tr("coins up in 24 h", "coin 24 saatte yükselişte"), tr("24 h volume", "24 sa hacim"), Fmt.usd(coins.sumOf { it.quoteVolume }))
                    }
                }
            }
            OverviewSection.INDICES -> item {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    majors.forEach { sym ->
                        val t = live.bySymbol[sym]
                        BigRow(sym.removeSuffix("USDT"), t?.last ?: Double.NaN, t?.changePct ?: 0.0, sparks[sym].orEmpty().map { it.c } + listOfNotNull(t?.last)) { onOpenChart(sym) }
                    }
                }
            }
            OverviewSection.FAVORITES -> item {
                val rows = favs.mapNotNull { f ->
                    if (isStock(f)) quotes[f]?.let { q -> Row(f, stockTicker(f), q.name, q.latest, q.changePct) }
                    else live.bySymbol[f]?.row()
                }
                SectionTitle(tr("Favourites", "Favoriler"))
                if (favs.isEmpty()) Text(tr("Star a symbol in Markets or on a chart to see it here.", "Burada görmek için Piyasalar'da ya da grafikte bir sembolü yıldızla."), color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
                else MoverList(rows, onOpenChart)
            }
            OverviewSection.LIQUIDATIONS -> item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Column {
                        Text(tr("Liquidations since ${Fmt.timeMin(liq.since)} · Binance, Bybit", "${Fmt.timeMin(liq.since)} itibarıyla likidasyonlar · Binance, Bybit"), color = Fm.textDim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row {
                            LabeledValue(tr("Total", "Toplam"), Fmt.usd(liq.totals.totalUsd), Modifier.weight(1f))
                            LabeledValue(tr("Longs", "Long'lar"), Fmt.usd(liq.totals.longUsd), Modifier.weight(1f), Fm.sell)
                            LabeledValue(tr("Shorts", "Short'lar"), Fmt.usd(liq.totals.shortUsd), Modifier.weight(1f), Fm.buy)
                        }
                    }
                }
            }
            OverviewSection.GAINERS -> item {
                SectionTitle(tr("Top gainers · 24 h", "En çok yükselenler · 24 sa"))
                MoverList(liquid.sortedByDescending { it.changePct }.take(5).map { it.row() }, onOpenChart)
            }
            OverviewSection.LOSERS -> item {
                SectionTitle(tr("Top losers · 24 h", "En çok düşenler · 24 sa"))
                MoverList(liquid.sortedBy { it.changePct }.take(5).map { it.row() }, onOpenChart)
            }
            OverviewSection.ACTIVE -> item {
                SectionTitle(tr("Most traded · 24 h", "En çok işlem görenler · 24 sa"))
                MoverList(coins.sortedByDescending { it.quoteVolume }.take(5).map { it.row() }, onOpenChart)
            }
        }
    }
}

@Composable
private fun StockOverview(market: Market, layout: List<OverviewItem>, onOpenChart: (String) -> Unit, onCustomize: () -> Unit) {
    var rows by remember(market) { mutableStateOf<List<StockRow>>(emptyList()) }
    var indices by remember(market) { mutableStateOf<List<IndexQuote>>(emptyList()) }
    var fng by remember { mutableStateOf<List<FearGreed>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var updated by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { try { fng = StockFearGreed.history() } catch (_: Exception) { } }
    LaunchedEffect(market) {
        while (true) {
            AppGraph.awaitForeground()
            try { rows = NasdaqScreener.load(market); error = null; updated = System.currentTimeMillis() } catch (e: Exception) { error = e.userMessage() }
            delay(30_000)
        }
    }
    LaunchedEffect(market) {
        while (true) {
            AppGraph.awaitForeground()
            UsIndices.load(market).takeIf { it.isNotEmpty() }?.let { indices = it }
            delay(15_000)
        }
    }
    val favs = favourites()
    val quotes = stockQuotes(favs)
    val hub = AppGraph.tickerHub
    val venuePref by AppGraph.settings.venue.collectAsState()
    DisposableEffect(venuePref) { hub.acquire(venuePref); onDispose { hub.release() } }
    val live by hub.state.collectAsState()
    val liq by AppGraph.liquidations.state.collectAsState()
    var nonCoin by remember { mutableStateOf<Map<String, String>?>(null) }
    LaunchedEffect(Unit) { nonCoin = AppGraph.nonCoinPerps() }
    // Movers among real companies: at least $1 and $5 M traded today, so penny stocks do not fill the lists.
    val liquid = rows.filter { it.last >= 1.0 && it.dollarVolume >= 5_000_000 && !it.changePct.isNaN() }
    val up = rows.count { it.changePct > 0 }
    val down = rows.count { it.changePct < 0 }

    OverviewList(layout, onCustomize, rows.isNotEmpty(), header = {
        error?.let { ErrorBanner(it, modifier = Modifier.padding(12.dp)) }
        if (updated > 0) Text(tr("${rows.size} ${market.label} stocks · Nasdaq.com · ${Fmt.timeMin(updated)}", "${rows.size} ${market.label} hissesi · Nasdaq.com · ${Fmt.timeMin(updated)}"), color = Fm.textFaint, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp))
    }) { section ->
        when (section) {
            OverviewSection.SENTIMENT -> item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Card(Modifier.weight(1f)) { FearGreedCard(fng, tr("US stocks · CNN", "ABD hisseleri · CNN")) }
                    Card(Modifier.weight(1f)) {
                        Breadth(up, down, tr("stocks up today", "hisse bugün yükselişte"), tr("Traded today", "Bugünkü işlem"), Fmt.usd(rows.sumOf { it.dollarVolume.takeIf { v -> !v.isNaN() } ?: 0.0 }))
                    }
                }
            }
            OverviewSection.INDICES -> item {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (indices.isEmpty()) Text(tr("Loading indices…", "Endeksler yükleniyor…"), color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.padding(4.dp))
                    indices.forEach { ix -> BigRow(ix.name, ix.quote.price, ix.quote.changePct, ix.line.map { it.c }, null) }
                }
            }
            OverviewSection.FAVORITES -> item {
                val list = favs.mapNotNull { f ->
                    if (isStock(f)) quotes[f]?.let { q -> Row(f, stockTicker(f), q.name, q.latest, q.changePct) } else live.bySymbol[f]?.row()
                }
                SectionTitle(tr("Favourites", "Favoriler"))
                if (favs.isEmpty()) Text(tr("Star a symbol in Markets or on a chart to see it here.", "Burada görmek için Piyasalar'da ya da grafikte bir sembolü yıldızla."), color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
                else MoverList(list, onOpenChart)
            }
            OverviewSection.LIQUIDATIONS -> item {
                val nc = nonCoin.orEmpty()
                val eq = liq.bySymbol.filter { nc[it.first] == "EQUITY" }
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Column {
                        Text(tr("Stock perpetual liquidations since ${Fmt.timeMin(liq.since)}", "${Fmt.timeMin(liq.since)} itibarıyla hisse vadeli likidasyonları"), color = Fm.textDim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row {
                            LabeledValue(tr("Total", "Toplam"), Fmt.usd(eq.sumOf { it.second.totalUsd }), Modifier.weight(1f))
                            LabeledValue(tr("Longs", "Long'lar"), Fmt.usd(eq.sumOf { it.second.longUsd }), Modifier.weight(1f), Fm.sell)
                            LabeledValue(tr("Shorts", "Short'lar"), Fmt.usd(eq.sumOf { it.second.shortUsd }), Modifier.weight(1f), Fm.buy)
                        }
                    }
                }
            }
            OverviewSection.GAINERS -> item {
                SectionTitle(tr("Top gainers · today", "En çok yükselenler · bugün"))
                MoverList(liquid.sortedByDescending { it.changePct }.take(6).map { it.row() }, onOpenChart)
            }
            OverviewSection.LOSERS -> item {
                SectionTitle(tr("Top losers · today", "En çok düşenler · bugün"))
                MoverList(liquid.sortedBy { it.changePct }.take(6).map { it.row() }, onOpenChart)
            }
            OverviewSection.ACTIVE -> item {
                SectionTitle(tr("Most traded · today", "En çok işlem görenler · bugün"))
                MoverList(rows.sortedByDescending { it.dollarVolume.takeIf { v -> !v.isNaN() } ?: 0.0 }.take(6).map { it.row() }, onOpenChart)
            }
        }
    }
}

/** Sections in the user's order, then a "Customize" button. */
@Composable
private fun OverviewList(
    layout: List<OverviewItem>,
    onCustomize: () -> Unit,
    live: Boolean,
    header: @Composable () -> Unit = {},
    section: androidx.compose.foundation.lazy.LazyListScope.(OverviewSection) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(if (live) Fm.green else Fm.textFaint))
                Spacer(Modifier.width(6.dp))
                Text(if (live) tr("Live", "Canlı") else tr("Connecting…", "Bağlanıyor…"), color = Fm.textDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onCustomize) {
                    Icon(Icons.Default.Tune, null, tint = Fm.cyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Customize", "Özelleştir"), color = Fm.cyan, fontSize = 13.sp)
                }
            }
            header()
        }
        layout.filter { it.shown }.forEach { section(it.section) }
    }
}

@Composable
private fun Breadth(up: Int, down: Int, caption: String, volLabel: String, vol: String) {
    Column {
        Text(tr("Market breadth", "Piyasa genişliği"), color = Fm.textDim, fontSize = 12.sp)
        Text("$up / ${up + down}", color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 22.sp, style = Fm.num)
        Text(caption, color = Fm.textDim, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        SplitBar(if (up + down > 0) up / (up + down).toFloat() else 0.5f, Fm.buy, Fm.sell)
        Spacer(Modifier.height(10.dp))
        LabeledValue(volLabel, vol)
    }
}

/** A large row with a sparkline; the price flashes green or red on every change. */
@Composable
private fun BigRow(title: String, last: Double, changePct: Double, line: List<Double>, onClick: (() -> Unit)?) {
    Card(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(132.dp)) {
                Text(title, color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (last.isNaN()) "—" else Fmt.price(last), color = priceFlash(last), style = Fm.num, fontSize = 15.sp)
            }
            Sparkline(line, if (changePct >= 0) Fm.buy else Fm.sell, Modifier.weight(1f).height(44.dp).padding(horizontal = 10.dp))
            ChangeChip(changePct, Modifier.width(84.dp))
        }
    }
}

@Composable
private fun MoverList(list: List<Row>, onOpenChart: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 12.dp)) {
        if (list.isEmpty()) Text(tr("Loading…", "Yükleniyor…"), color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.padding(6.dp))
        list.forEach { r ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpenChart(r.symbol) }.heightIn(min = 50.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.title, color = Fm.text, fontWeight = FontWeight.SemiBold)
                    Text(r.subtitle, color = Fm.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(Fmt.price(r.last), color = priceFlash(r.last), style = Fm.num, modifier = Modifier.padding(horizontal = 10.dp))
                ChangeChip(r.changePct, Modifier.width(84.dp))
            }
        }
    }
}

@Composable
private fun FearGreedCard(h: List<FearGreed>, source: String) {
    val cur = h.lastOrNull()
    Column {
        Text(tr("Fear & Greed", "Korku ve Açgözlülük"), color = Fm.textDim, fontSize = 12.sp)
        Box(Modifier.fillMaxWidth().height(70.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.size(width = 120.dp, height = 64.dp)) {
                val stroke = 10.dp.toPx()
                val arcSize = Size(size.width - stroke, (size.width - stroke))
                val tl = Offset(stroke / 2, stroke / 2)
                drawArc(Brush.horizontalGradient(listOf(Fm.sell, Fm.orange, Fm.yellow, Fm.buy)), 180f, 180f, false, tl, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                cur?.let {
                    val a = Math.toRadians(180.0 + it.value / 100.0 * 180.0)
                    val c = Offset(size.width / 2, tl.y + arcSize.height / 2)
                    val r = arcSize.width / 2
                    drawCircle(Fm.ink, 6.dp.toPx(), Offset(c.x + (r * kotlin.math.cos(a)).toFloat(), c.y + (r * kotlin.math.sin(a)).toFloat()))
                }
            }
            Text(cur?.value?.toString() ?: "—", color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 24.sp, style = Fm.num)
        }
        Text(cur?.label ?: tr("Loading…", "Yükleniyor…"), color = fgColor(cur?.value ?: 50), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (h.size > 2) Sparkline(h.map { it.value.toDouble() }, Fm.yellow, Modifier.fillMaxWidth().height(28.dp).padding(top = 6.dp), fill = false)
        Text(source, color = Fm.textFaint, fontSize = 10.sp)
    }
}

private fun fgColor(v: Int) = when {
    v < 25 -> Fm.sell
    v < 45 -> Fm.orange
    v < 56 -> Fm.yellow
    else -> Fm.buy
}

/** Show, hide and reorder the overview sections. */
@Composable
private fun CustomizeSheet(layout: List<OverviewItem>, onChange: (List<OverviewItem>) -> Unit, onDismiss: () -> Unit) {
    FmSheet(onDismiss, tr("Customize overview", "Genel bakışı özelleştir")) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
            Text(tr("Choose what the overview shows and in which order.", "Genel bakışta neyin, hangi sırayla görüneceğini seç."), color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
            layout.forEachIndexed { i, item ->
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.section.label, color = if (item.shown) Fm.text else Fm.textDim, modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (i > 0) onChange(layout.toMutableList().apply { add(i - 1, removeAt(i)) }) }, enabled = i > 0) {
                        Icon(Icons.Default.KeyboardArrowUp, tr("Move up", "Yukarı taşı"), tint = if (i > 0) Fm.text else Fm.textFaint)
                    }
                    IconButton(onClick = { if (i < layout.size - 1) onChange(layout.toMutableList().apply { add(i + 1, removeAt(i)) }) }, enabled = i < layout.size - 1) {
                        Icon(Icons.Default.KeyboardArrowDown, tr("Move down", "Aşağı taşı"), tint = if (i < layout.size - 1) Fm.text else Fm.textFaint)
                    }
                    Switch(item.shown, { v -> onChange(layout.mapIndexed { j, x -> if (j == i) x.copy(shown = v) else x }) }, colors = SwitchDefaults.colors(checkedTrackColor = Fm.cyan, checkedThumbColor = Fm.bg))
                }
            }
            TextButton(onClick = { onChange(OverviewLayout.default) }) { Text(tr("Restore defaults", "Varsayılana döndür"), color = Fm.red) }
        }
    }
}
