package com.nazmiefearmutcu.flowmap.mobile.ui.screens.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import com.nazmiefearmutcu.flowmap.mobile.data.Discovery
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
import androidx.compose.material.icons.filled.Settings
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

private data class Row(val symbol: String, val title: String, val last: Double, val changePct: Double, val volume: Double)
private fun Ticker.row() = Row(symbol, base, last, changePct, quoteVolume)
private fun StockRow.row() = Row(symbol, ticker, last, changePct, dollarVolume.takeIf(Double::isFinite) ?: 0.0)

@Composable
fun OverviewScreen(onOpenChart: (String) -> Unit) {
    val s = AppGraph.settings
    val market by s.market.collectAsState()
    val layout by s.overview.collectAsState()
    val prefs by s.personal.interests.collectAsState()
    val history by s.personal.recent.collectAsState()
    val watch by s.watchlist.collectAsState()
    val lists by s.watchlists.collectAsState()
    val recent = if (prefs.history) history else emptyList()
    val venue by s.venue.collectAsState()
    var customize by remember { mutableStateOf(false) }
    val hub = AppGraph.tickerHub
    val live by hub.state.collectAsState()
    val liq by AppGraph.liquidations.state.collectAsState()
    var stocks by remember(market) { mutableStateOf(emptyList<StockRow>()) }
    var indices by remember(market) { mutableStateOf(emptyList<IndexQuote>()) }
    var fng by remember(market) { mutableStateOf(emptyList<FearGreed>()) }
    var error by remember(market) { mutableStateOf<String?>(null) }
    var nonCoin by remember { mutableStateOf<Map<String, String>?>(null) }
    DisposableEffect(market, venue) {
        if (!market.isStock) hub.acquire(venue)
        onDispose { if (!market.isStock) hub.release() }
    }
    LaunchedEffect(market) {
        if (!market.isStock) nonCoin = AppGraph.nonCoinPerps()
        while (market.isStock) {
            AppGraph.awaitForeground()
            try { stocks = NasdaqScreener.load(market); error = null } catch (e: Exception) { error = e.userMessage() }
            delay(30_000)
        }
    }
    LaunchedEffect(market) {
        while (market.isStock) {
            AppGraph.awaitForeground()
            indices = UsIndices.load(market)
            delay(60_000)
        }
    }
    LaunchedEffect(market) {
        while (market.us || !market.isStock) {
            AppGraph.awaitForeground()
            runCatching { if (market.us) StockFearGreed.history() else FearGreedRepository.history(60) }.onSuccess { fng = it }
            delay(600_000)
        }
    }
    val ranked = remember(market, stocks, if (market.isStock) null else live.list, nonCoin, prefs, recent, watch) {
        if (market.isStock) Discovery.stocks(stocks, prefs, recent, watch).map { it.row() }
        else Discovery.crypto(live.list.filter { nonCoin?.get(it.symbol) == null }, prefs.crypto, recent, watch).map { it.row() }
    }
    val bySymbol = remember(ranked) { ranked.associateBy { it.symbol } }
    val favs = Discovery.inMarket(lists.firstOrNull()?.symbols.orEmpty(), bySymbol)
    val viewed = Discovery.inMarket(recent, bySymbol)
    val topics = if (market.isStock && prefs.includes(market)) prefs.topics else emptySet()
    val focused = remember(stocks, topics) { if (topics.isEmpty()) emptySet() else stocks.filter { prefs.matches(it) }.map { it.symbol }.toSet() }
    val candidates = if (focused.isNotEmpty()) ranked.filter { it.symbol in focused } else ranked
    val movers = candidates.filter { it.changePct.isFinite() && it.volume > 0 && (market.isStock || it.volume > 5_000_000) }
    val sections = layout.filter { it.shown }.map { it.section }
    val tabs = sections.filter { it !in setOf(OverviewSection.SENTIMENT, OverviewSection.INDICES, OverviewSection.LIQUIDATIONS) &&
        (it != OverviewSection.RECENT || prefs.history) }
    var requested by remember(market) { mutableStateOf<OverviewSection?>(null) }
    val tab = requested?.takeIf { it in tabs } ?: tabs.firstOrNull()
    val shown = when (tab) {
        OverviewSection.FAVORITES -> favs
        OverviewSection.RECENT -> viewed
        OverviewSection.PERSONAL -> candidates.filter { it.symbol !in recent && it.symbol !in watch }.take(6)
        OverviewSection.GAINERS -> movers.filter { it.changePct > 0 }.sortedByDescending { it.changePct }.take(6)
        OverviewSection.LOSERS -> movers.filter { it.changePct < 0 }.sortedBy { it.changePct }.take(6)
        OverviewSection.ACTIVE -> candidates.sortedByDescending { it.volume }.take(6)
        else -> emptyList()
    }
    val up = ranked.count { it.changePct > 0 }
    val down = ranked.count { it.changePct < 0 }
    val currency = if (market.isStock) stocks.firstOrNull()?.currency.orEmpty() else "USDT"
    val value = if (market.isStock && stocks.any { it.currency != currency }) "—" else Fmt.compact(ranked.sumOf { it.volume }) + " " + currency
    val applicable = layout.filter { if (market.isStock) it.section != OverviewSection.LIQUIDATIONS else it.section != OverviewSection.INDICES }
    val activeLayout = applicable.filter { it.section !in tabs || it.section == tabs.firstOrNull() }
    androidx.compose.runtime.key(market) {
        OverviewList(activeLayout, { customize = true }, if (market.isStock) stocks.isNotEmpty() else live.live, header = {
            error?.let { ErrorBanner(it, modifier = Modifier.padding(12.dp)) }
        }) { section ->
            when (section) {
                OverviewSection.SENTIMENT -> item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!market.isStock || market.us) Card(Modifier.weight(1f)) {
                            FearGreedCard(fng, if (market.us) tr("US stocks · CNN", "ABD hisseleri · CNN") else tr("Crypto · Alternative.me", "Kripto · Alternative.me"))
                        }
                        Card(Modifier.weight(1f)) {
                            if (ranked.isEmpty()) Text(if (error == null) tr("Loading…", "Yükleniyor…") else "—", color = Fm.textDim)
                            else Breadth(up, down, if (market.isStock) tr("stocks up · ${market.label}", "hisse yükselişte · ${market.label}") else tr("coins up in 24 h", "coin 24 saatte yükselişte"),
                                if (market.isStock) tr("Session volume", "Seans hacmi") else tr("24 h volume", "24 sa hacim"), value)
                        }
                    }
                }
                OverviewSection.INDICES -> if (market.isStock) items(indices.size) { idx ->
                    val ix = indices[idx]
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { BigRow(ix.name, ix.quote.price, ix.quote.changePct, ix.line.map { it.c }, null) }
                }
                OverviewSection.LIQUIDATIONS -> if (!market.isStock) item {
                    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Column {
                            Text(tr("Liquidations since ${Fmt.timeMin(liq.since)} · Binance, Bybit", "${Fmt.timeMin(liq.since)} itibarıyla likidasyonlar · Binance, Bybit"), color = Fm.textDim, fontSize = 12.sp)
                            Row {
                                LabeledValue(tr("Total", "Toplam"), Fmt.usd(liq.totals.totalUsd), Modifier.weight(1f))
                                LabeledValue("Long", Fmt.usd(liq.totals.longUsd), Modifier.weight(1f), Fm.sell)
                                LabeledValue("Short", Fmt.usd(liq.totals.shortUsd), Modifier.weight(1f), Fm.buy)
                            }
                        }
                    }
                }
                else -> if (section == tabs.firstOrNull()) {
                    item {
                        com.nazmiefearmutcu.flowmap.mobile.ui.components.TopTabs(tabs.map { it.label }, tabs.indexOf(tab), { requested = tabs[it] }, Modifier.padding(vertical = 6.dp))
                        if (tab == OverviewSection.PERSONAL) {
                            val basis = when {
                                topics.isNotEmpty() && focused.isEmpty() && ranked.isNotEmpty() -> tr("No theme matches. Showing the wider market.", "Tema eşleşmedi. Piyasanın geneli gösteriliyor.")
                                topics.isNotEmpty() -> topics.joinToString(" · ") { it.label }
                                !market.isStock -> prefs.crypto.label
                                else -> market.label
                            }
                            val reason = if (viewed.isNotEmpty()) tr("Based on your views", "Baktıklarına göre") else if (favs.isNotEmpty()) tr("Based on favourites", "Favorilerine göre") else tr("Discover", "Keşfet")
                            Text("$reason · $basis", color = Fm.textDim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        }
                        if (shown.isEmpty() && ranked.isNotEmpty()) Text(when (tab) {
                            OverviewSection.FAVORITES -> tr("Star a symbol in this market to see it here.", "Bu piyasadan bir sembolü yıldızlayarak favorilerine ekle.")
                            OverviewSection.RECENT -> tr("Symbols you open here will appear here.", "Bu piyasada açtığın semboller burada görünecek.")
                            else -> tr("No other symbols match.", "Eşleşen başka sembol yok.")
                        }, color = Fm.textDim, modifier = Modifier.padding(16.dp))
                    }
                    items(shown.size, key = { shown[it].symbol }) { idx ->
                        val r = shown[idx]
                        var line by remember(r.symbol, venue) { mutableStateOf(emptyList<Double>()) }
                        LaunchedEffect(r.symbol, venue) {
                            val now = System.currentTimeMillis()
                            line = runCatching {
                                val cs = if (market.isStock) YahooStocks.chart(stockTicker(r.symbol), Interval.M5, null, null, range = "1d").second
                                else AppGraph.withVenue(venue) { it.candles(r.symbol, Interval.H1, now - 48 * Interval.H1.ms, now) }.second
                                cs.map { it.c }
                            }.getOrDefault(emptyList())
                        }
                        Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            BigRow(r.title, r.last, r.changePct, if (line.isEmpty()) line else line + r.last) { onOpenChart(r.symbol) }
                        }
                    }
                }
            }
        }
    }
    if (customize) CustomizeSheet(applicable, { changed ->
        s.setOverview(changed + layout.filter { old -> changed.none { it.section == old.section } })
    }) { customize = false }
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
    val activeMarket by AppGraph.settings.market.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(if (live) Fm.green else Fm.textFaint))
                Spacer(Modifier.width(6.dp))
                Text(if (activeMarket.isStock) "${activeMarket.label} · ${activeMarket.provider} · ${tr("May be delayed", "Gecikmeli olabilir")}" else if (live) tr("Live", "Canlı") else tr("Connecting…", "Bağlanıyor…"), color = Fm.textDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onCustomize) {
                    Icon(Icons.Default.Settings, null, tint = Fm.cyan, modifier = Modifier.size(18.dp))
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
private fun FearGreedCard(h: List<FearGreed>, source: String) {
    val cur = h.lastOrNull()
    Column {
        Text(source, color = Fm.text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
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
        Column(Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 14.dp)) {
            TextButton(onClick = { onDismiss(); AppGraph.settings.editingInterests.value = true }) { Text(tr("Edit interests", "İlgi alanlarını düzenle"), color = Fm.cyan) }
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
