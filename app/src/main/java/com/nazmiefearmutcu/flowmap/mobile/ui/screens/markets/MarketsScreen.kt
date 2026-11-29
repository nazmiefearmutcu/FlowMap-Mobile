package com.nazmiefearmutcu.flowmap.mobile.ui.screens.markets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockQuote
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockQuotes
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.YahooStocks
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.isStock
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.stockTicker
import com.nazmiefearmutcu.flowmap.mobile.data.userMessage
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ChangeChip
import com.nazmiefearmutcu.flowmap.mobile.ui.components.EditListSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ErrorBanner
import com.nazmiefearmutcu.flowmap.mobile.ui.components.FilterChipRow
import com.nazmiefearmutcu.flowmap.mobile.ui.components.NameDialog
import com.nazmiefearmutcu.flowmap.mobile.ui.components.displaySymbol
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberWatchToggle
import com.nazmiefearmutcu.flowmap.mobile.ui.components.title
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlin.math.abs

/** One row of the table: a perpetual or a US stock. */
private class Row(val symbol: String, val title: String, val sub: String, val price: Double, val change: Double, val funding: Double, val volume: Double, val stock: Boolean)

/**
 * Markets (showMe-style monitor): heat tiles of the most traded perpetuals, then a sortable,
 * searchable table and the user's watchlists (perpetuals and US stocks, in their own order). Tap
 * opens the chart; long-press opens the Liq Map.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MarketsScreen(onOpenChart: (String) -> Unit, onOpenLiqMap: (String) -> Unit) {
    val settings = AppGraph.settings
    val venue by settings.venue.collectAsState()
    val watch by settings.watchlist.collectAsState()
    val lists by settings.watchlists.collectAsState()
    var tickers by remember { mutableStateOf<List<Ticker>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    // -1 keeps a list in the user's own order.
    var sort by rememberSaveable { mutableStateOf(0) }
    // 0 = all perpetuals, k = watchlist k - 1.
    var scope by rememberSaveable { mutableStateOf(0) }
    var editList by remember { mutableStateOf<Int?>(null) }
    var newList by remember { mutableStateOf(false) }
    val (onStar, chooser) = rememberWatchToggle()
    val sortLabels = listOf(tr("Volume", "Hacim"), tr("Gainers", "Yükselenler"), tr("Losers", "Düşenler"), tr("Funding", "Fonlama"), tr("Price", "Fiyat"))

    LaunchedEffect(venue) {
        while (true) {
            AppGraph.awaitForeground()
            try {
                tickers = AppGraph.withVenue(venue) { AppGraph.tickers(it.venue) }.second
                error = null
            } catch (e: Exception) {
                error = e.userMessage()
            }
            delay(15_000)
        }
    }
    val list = lists.getOrNull(scope - 1)
    if (scope > lists.size) scope = 0
    // Stocks on the open list are quoted from Yahoo every 15 s.
    val stockSyms = list?.symbols?.filter { isStock(it) }.orEmpty()
    var quotes by remember { mutableStateOf<Map<String, StockQuote>>(emptyMap()) }
    LaunchedEffect(stockSyms) {
        while (stockSyms.isNotEmpty()) {
            AppGraph.awaitForeground()
            val got = coroutineScope {
                stockSyms.map { s ->
                    async {
                        runCatching {
                            val t = stockTicker(s)
                            val (q, _) = YahooStocks.chart(t, Interval.M5, null, null, range = "1d", prePost = true)
                            StockQuotes.put(t, q)
                            s to StockQuotes.flow(t).value!!
                        }.getOrNull()
                    }
                }.awaitAll().filterNotNull().toMap()
            }
            quotes = quotes + got
            delay(15_000)
        }
    }
    val bySymbol = tickers.associateBy { it.symbol }
    fun perpRow(t: Ticker) = Row(t.symbol, t.base, Fmt.usd(t.quoteVolume), t.last, t.changePct, t.fundingRate, t.quoteVolume, false)
    val q = query.trim().uppercase()
    val rows: List<Row> = if (list == null) tickers.map(::perpRow) else list.symbols.mapNotNull { s ->
        if (isStock(s)) quotes[s]?.let { sq -> Row(s, stockTicker(s), sq.name, sq.latest, sq.changePct, Double.NaN, sq.volume * sq.price, true) }
            ?: Row(s, stockTicker(s), tr("Stock · loading…", "Hisse · yükleniyor…"), Double.NaN, Double.NaN, Double.NaN, 0.0, true)
        else bySymbol[s]?.let(::perpRow)
    }
    val filtered = rows.filter { q.isEmpty() || it.symbol.contains(q) || it.title.uppercase().contains(q) }
    val sorted = when (sort) {
        -1 -> filtered
        0 -> filtered.sortedByDescending { it.volume }
        1 -> filtered.sortedByDescending { it.change.takeIf { c -> !c.isNaN() } ?: -1e9 }
        2 -> filtered.sortedBy { it.change.takeIf { c -> !c.isNaN() } ?: 1e9 }
        3 -> filtered.sortedByDescending { if (it.funding.isNaN()) -1.0 else abs(it.funding) }
        else -> filtered.sortedByDescending { it.price.takeIf { p -> !p.isNaN() } ?: -1.0 }
    }
    val tiles = tickers.sortedByDescending { it.quoteVolume }.take(12)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            Text(tr("Markets", "Piyasalar"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
            Text(tr("${venue.label} perpetuals · 24 h", "${venue.label} vadelileri · 24 sa"), color = Fm.textDim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
            error?.let { ErrorBanner(it, modifier = Modifier.padding(12.dp)) }
        }
        if (tiles.isNotEmpty()) item {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tiles.chunked(4).forEach { row ->
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { t -> HeatTile(t, Modifier.weight(1f), { onOpenChart(t.symbol) }, { onOpenLiqMap(t.symbol) }) }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) }, placeholder = { Text(tr("Search symbol", "Sembol ara")) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            )
            // All perpetuals, then each watchlist, then "+" to make another.
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                ScopeChip(tr("All", "Tümü"), scope == 0) { scope = 0; if (sort < 0) sort = 0 }
                lists.forEachIndexed { i, w -> ScopeChip("${w.title()} (${w.symbols.size})", scope == i + 1) { scope = i + 1; sort = -1 } }
                ScopeChip("+", false) { newList = true }
                if (list != null) IconButton(onClick = { editList = scope - 1 }) { Icon(Icons.Default.Edit, tr("Edit list", "Listeyi düzenle"), tint = Fm.textDim) }
            }
            val labels = if (list != null) listOf(tr("My order", "Sıram")) + sortLabels else sortLabels
            val selected = if (list != null) sort + 1 else sort
            FilterChipRow(labels, setOf(selected), { i -> sort = if (list != null) i - 1 else i }, Modifier.padding(horizontal = 12.dp))
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(start = 60.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)) {
                Text(tr("Symbol / Vol", "Sembol / Hacim"), color = Fm.textDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(tr("Price / Funding", "Fiyat / Fonlama"), color = Fm.textDim, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(120.dp))
                Text(tr("24 h", "24 sa"), color = Fm.textDim, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(88.dp))
            }
            if (tickers.isEmpty() && error == null) Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Fm.cyan) }
            if (list != null && list.symbols.isEmpty()) Text(tr("Star perpetuals or stocks to fill this list.", "Bu listeyi doldurmak için vadeli ya da hisselerdeki yıldıza dokun."), color = Fm.textDim, modifier = Modifier.padding(16.dp))
        }
        items(sorted.take(300), key = { it.symbol }) { r ->
            Column(Modifier.combinedClickable(onClick = { onOpenChart(r.symbol) }, onLongClick = { if (r.stock) onOpenChart(r.symbol) else onOpenLiqMap(r.symbol) })) {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val on = r.symbol in watch
                    IconButton(onClick = { if (list != null) settings.setInList(scope - 1, r.symbol, false) else onStar(r.symbol) }) {
                        Icon(if (on) Icons.Default.Star else Icons.Default.StarBorder, tr("Watchlist", "İzleme listesi"), tint = if (on) Fm.yellow else Fm.textFaint)
                    }
                    Column(Modifier.weight(1f)) {
                        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(displaySymbol(r.title), color = Fm.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            if (r.stock) { Spacer(Modifier.width(6.dp)); Text(tr("STOCK", "HİSSE"), color = Fm.cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                        }
                        Text(r.sub, color = Fm.textDim, fontSize = 12.sp, style = Fm.num, maxLines = 1)
                    }
                    Column(Modifier.width(120.dp), horizontalAlignment = Alignment.End) {
                        Text(if (r.stock) Fmt.money(r.price) else Fmt.price(r.price), color = Fm.text, fontSize = 15.sp, style = Fm.num)
                        Text(if (r.funding.isNaN()) "—" else Fmt.funding(r.funding), color = if (r.funding < 0) Fm.sell else Fm.textDim, fontSize = 12.sp, style = Fm.num)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (r.change.isNaN()) Text("—", color = Fm.textDim, modifier = Modifier.width(80.dp), textAlign = TextAlign.End) else ChangeChip(r.change, Modifier.width(80.dp))
                }
                HorizontalDivider(color = Fm.outline.copy(alpha = 0.35f), modifier = Modifier.padding(start = 56.dp, end = 16.dp))
            }
        }
    }
    chooser()
    editList?.let { EditListSheet(it) { editList = null } }
    if (newList) NameDialog(tr("New list", "Yeni liste"), "", onDone = { name -> val i = settings.addList(name); scope = i + 1; sort = -1; newList = false }, onDismiss = { newList = false })
}

@Composable
private fun ScopeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) Fm.cyan.copy(alpha = 0.16f) else Fm.surface)
            .border(1.dp, if (selected) Fm.cyan.copy(alpha = 0.6f) else Fm.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick).heightIn(min = 36.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) Fm.cyan else Fm.textDim, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeatTile(t: Ticker, modifier: Modifier, onClick: () -> Unit, onLong: () -> Unit) {
    val k = (abs(t.changePct) / 8.0).coerceIn(0.12, 1.0).toFloat()
    val c = if (t.changePct >= 0) Fm.buy else Fm.sell
    Box(
        modifier.aspectRatio(1.25f).clip(RoundedCornerShape(10.dp)).background(Color.Black).background(c.copy(alpha = 0.18f + 0.6f * k))
            .combinedClickable(onClick = onClick, onLongClick = onLong).padding(8.dp),
    ) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t.base, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Text(Fmt.pct(t.changePct, 1), color = Color.White, fontSize = 12.sp, style = Fm.num)
        }
    }
}
