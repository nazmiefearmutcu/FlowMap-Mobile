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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Settings
import com.nazmiefearmutcu.flowmap.mobile.data.Discovery
import com.nazmiefearmutcu.flowmap.mobile.ui.components.MarketStrip
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.TextButton
import com.nazmiefearmutcu.flowmap.mobile.data.Market
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.NasdaqScreener
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockRow
import com.nazmiefearmutcu.flowmap.mobile.ui.components.Segmented
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPrefInt
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPrefString
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.FmSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.SettingToggle
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart.priceFlash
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
private class Row(
    val symbol: String, val title: String, val sub: String, val price: Double, val change: Double,
    val funding: Double, val volume: Double, val stock: Boolean, val marketCap: Double = Double.NaN, val sector: String = "", val currency: String = "USD",
)

/** Sort orders; [ORDER] keeps a watchlist in the user's own order. */
private enum class Sort(private val en: String, private val trk: String) {
    ORDER("My order", "Sıram"), VOLUME("Volume", "Hacim"), CHANGE("Change", "Değişim"), PRICE("Price", "Fiyat"),
    FUNDING("Funding", "Fonlama"), CAP("Market cap", "Piyasa değeri"), NAME("Name", "Ad"), PERSONAL("For you", "Sana özel");
    val label: String get() = tr(en, trk)
}

/** What the second number column shows. */
private enum class Column2(private val en: String, private val trk: String) {
    AUTO("Funding (crypto) / market cap (stocks)", "Fonlama (kripto) / piyasa değeri (hisse)"), VOLUME("Volume", "Hacim"), NONE("Nothing", "Hiçbiri");
    val label: String get() = tr(en, trk)
}

/**
 * Markets: heat tiles, then a sortable, searchable table of one market (crypto perpetuals with
 * live tickers, or every stock of Nasdaq, NYSE or NYSE American) or of one of the user's
 * watchlists. A filter button picks the market or list (and stock sectors), a sort button the
 * order; what the table shows can be customised. Every choice is kept across launches.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MarketsScreen(onOpenChart: (String) -> Unit, onOpenLiqMap: (String) -> Unit) {
    val settings = AppGraph.settings
    val venue by settings.venue.collectAsState()
    val watch by settings.watchlist.collectAsState()
    val lists by settings.watchlists.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val market by settings.market.collectAsState()
    val personal by settings.personal.interests.collectAsState()
    val history by settings.personal.recent.collectAsState()
    val recent = if (personal.history) history else emptyList()
    LaunchedEffect(market) { query = "" }
    // 0 = the whole market, k = watchlist k - 1.
    var scope by rememberPrefInt("markets.scope.${market.name}", 0)
    var sortIx by rememberPrefInt("markets.rank.${market.name}", Sort.PERSONAL.ordinal)
    var desc by rememberPrefInt("markets.desc", 1)
    var tilesOn by rememberPrefInt("markets.tiles", 1)
    var col2 by rememberPrefInt("markets.col2", 0)
    var sectorPref by rememberPrefString("markets.sectors.${market.name}", "")
    val sectors = sectorPref.split('|').filter { it.isNotBlank() }.toSet()
    var sheet by remember { mutableStateOf<String?>(null) }
    var editList by remember { mutableStateOf<Int?>(null) }
    var newList by remember { mutableStateOf(false) }
    val (onStar, chooser) = rememberWatchToggle()
    if (scope > lists.size) scope = 0
    val list = lists.getOrNull(scope - 1)
    val sort = Sort.entries.getOrElse(sortIx) { Sort.PERSONAL }.let {
        when {
            list != null && it == Sort.PERSONAL -> Sort.ORDER
            (it == Sort.ORDER && list == null) || (it == Sort.FUNDING && market.isStock) || (it == Sort.CAP && !market.isStock) -> Sort.PERSONAL
            else -> it
        }
    }

    // Crypto: live tickers. Stocks: Nasdaq's screener every 30 s.
    val hub = AppGraph.tickerHub
    if (!market.isStock) DisposableEffect(venue) { hub.acquire(venue); onDispose { hub.release() } }
    val live by hub.state.collectAsState()
    val tickers = live.list
    var stocks by remember(market) { mutableStateOf<List<StockRow>>(emptyList()) }
    var error by remember(market) { mutableStateOf<String?>(null) }
    LaunchedEffect(market) {
        while (market.isStock) {
            AppGraph.awaitForeground()
            try { stocks = NasdaqScreener.load(market); error = null } catch (e: Exception) { error = e.userMessage() }
            delay(30_000)
        }
    }
    var nonCoin by remember { mutableStateOf<Map<String, String>?>(null) }
    LaunchedEffect(market) { if (!market.isStock) nonCoin = AppGraph.nonCoinPerps() }
    fun perpRow(t: Ticker) = Row(t.symbol, t.base, tr("Vol ${Fmt.usd(t.quoteVolume)}", "Hacim ${Fmt.usd(t.quoteVolume)}"), t.last, t.changePct, t.fundingRate, t.quoteVolume, false)
    fun stockRow(r: StockRow) = Row(r.symbol, r.ticker, r.name, r.last, r.changePct, Double.NaN, r.dollarVolume.takeIf { !it.isNaN() } ?: 0.0, true, r.marketCap, r.sector, r.currency)
    val q = query.trim().uppercase()
    val universe = remember(market, stocks, if (!market.isStock) tickers else null, nonCoin, personal, recent, watch, sort) {
        if (market.isStock) {
            val data = if (sort == Sort.PERSONAL) Discovery.stocks(stocks, personal, recent, watch) else stocks
            data.map(::stockRow)
        } else {
            val data = tickers.filter { nonCoin?.get(it.symbol) == null }
            (if (sort == Sort.PERSONAL) Discovery.crypto(data, personal.crypto, recent, watch) else data).map(::perpRow)
        }
    }
    val bySymbol = remember(universe) { universe.associateBy { it.symbol } }
    val rows = when {
        list != null -> Discovery.inMarket(list.symbols, bySymbol)
        market.isStock && sectors.isNotEmpty() -> universe.filter { it.sector in sectors }
        else -> universe
    }
    val filtered = rows.filter { q.isEmpty() || it.symbol.uppercase().contains(q) || it.title.uppercase().contains(q) || it.sub.uppercase().contains(q) }
    fun Double.orLow() = if (isNaN()) Double.NEGATIVE_INFINITY else this
    val ascending = when (sort) {
        Sort.ORDER, Sort.PERSONAL -> filtered
        Sort.VOLUME -> filtered.sortedBy { it.volume }
        Sort.CHANGE -> filtered.sortedBy { it.change.orLow() }
        Sort.PRICE -> filtered.sortedBy { it.price.orLow() }
        Sort.FUNDING -> filtered.sortedBy { if (it.funding.isNaN()) -1.0 else abs(it.funding) }
        Sort.CAP -> filtered.sortedBy { it.marketCap.orLow() }
        Sort.NAME -> filtered.sortedByDescending { it.title }
    }
    val sorted = if (sort == Sort.ORDER || sort == Sort.PERSONAL || desc != 1) ascending else ascending.reversed()
    val tiles = sorted.take(12)
    val title = list?.title() ?: market.label
    val subtitle = when {
        list != null -> tr("${rows.size} symbols · ${market.label}", "${rows.size} sembol · ${market.label}")
        market.isStock -> tr("${stocks.size} stocks · ${market.provider} · ${if (sectors.isEmpty()) "all sectors" else sectors.joinToString(", ")}", "${stocks.size} hisse · ${market.provider} · ${if (sectors.isEmpty()) "tüm sektörler" else sectors.joinToString(", ")}")
        else -> tr("${venue.label} perpetuals · 24 h · live", "${venue.label} vadelileri · 24 sa · canlı")
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Markets", "Piyasalar"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                    Text("$title · $subtitle", color = Fm.textDim, fontSize = 12.sp, maxLines = 2)
                }
                IconButton(onClick = { sheet = "filter" }) { Icon(Icons.Default.FilterList, tr("Filter", "Filtre"), tint = if (list != null || sectors.isNotEmpty() || market != Market.CRYPTO) Fm.cyan else Fm.text) }
                IconButton(onClick = { sheet = "sort" }) { Icon(Icons.AutoMirrored.Filled.Sort, tr("Sort", "Sırala"), tint = Fm.text) }
                IconButton(onClick = { sheet = "custom" }) { Icon(Icons.Default.Settings, tr("Customize", "Özelleştir"), tint = Fm.text) }
            }
            MarketStrip(market) { settings.setMarket(it); scope = 0; query = "" }
            androidx.compose.foundation.layout.Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ScopeChip(Sort.PERSONAL.label, scope == 0 && sort == Sort.PERSONAL) { scope = 0; sortIx = Sort.PERSONAL.ordinal; sectorPref = "" }
                ScopeChip(tr("All", "Tümü"), scope == 0 && sort != Sort.PERSONAL) { scope = 0; sortIx = Sort.VOLUME.ordinal; desc = 1; sectorPref = "" }
                lists.forEachIndexed { i, w -> ScopeChip(w.title(), scope == i + 1) { scope = i + 1; sortIx = Sort.ORDER.ordinal } }
            }
            error?.let { ErrorBanner(it, modifier = Modifier.padding(12.dp)) }
        }
        if (list == null && tilesOn == 1 && tiles.isNotEmpty()) item {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tiles.chunked(4).forEach { row ->
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { t -> HeatTile(t, Modifier.weight(1f), { onOpenChart(t.symbol) }, { if (t.stock) onOpenChart(t.symbol) else onOpenLiqMap(t.symbol) }) }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) }, placeholder = { Text(if (market.isStock) tr("Search ticker or company", "Hisse kodu ya da şirket ara") else tr("Search symbol", "Sembol ara")) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            )
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("${filtered.size} shown · sorted by ${sort.label.lowercase()}${if (sort != Sort.ORDER && sort != Sort.PERSONAL) if (desc == 1) " ↓" else " ↑" else ""}", "${filtered.size} gösteriliyor · sıralama: ${sort.label.lowercase()}${if (sort != Sort.ORDER && sort != Sort.PERSONAL) if (desc == 1) " ↓" else " ↑" else ""}"), color = Fm.textDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (list != null) IconButton(onClick = { editList = scope - 1 }) { Icon(Icons.Default.Edit, tr("Edit list", "Listeyi düzenle"), tint = Fm.textDim) }
            }
            val c2 = Column2.entries.getOrElse(col2) { Column2.AUTO }
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(start = 60.dp, end = 16.dp, top = 6.dp, bottom = 4.dp)) {
                Text(tr("Symbol", "Sembol"), color = Fm.textDim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(when (c2) { Column2.AUTO -> if (market.isStock) tr("Price / Mkt cap", "Fiyat / P. değeri") else tr("Price / Funding", "Fiyat / Fonlama"); Column2.VOLUME -> tr("Price / Volume", "Fiyat / Hacim"); Column2.NONE -> tr("Price", "Fiyat") }, color = Fm.textDim, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(120.dp))
                Text(if (market.isStock) tr("Today", "Bugün") else tr("24 h", "24 sa"), color = Fm.textDim, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(88.dp))
            }
            if (universe.isEmpty() && error == null) Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Fm.cyan) }
            if (universe.isNotEmpty() && filtered.isEmpty()) Text(tr("No matches in this market.", "Bu piyasada eşleşen sembol yok."), color = Fm.textDim, modifier = Modifier.padding(16.dp))
        }
        val c2 = Column2.entries.getOrElse(col2) { Column2.AUTO }
        items(sorted, key = { it.symbol }) { r ->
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
                            if (!r.stock && nonCoin?.get(r.symbol) == "EQUITY") { Spacer(Modifier.width(6.dp)); Text(tr("STOCK PERP", "HİSSE VADELİ"), color = Fm.orange, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                        }
                        Text(r.sub, color = Fm.textDim, fontSize = 12.sp, style = Fm.num, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Column(Modifier.width(120.dp), horizontalAlignment = Alignment.End) {
                        Text(if (r.stock) "${Fmt.money(r.price)} ${r.currency}" else Fmt.price(r.price), color = priceFlash(r.price), fontSize = 15.sp, style = Fm.num)
                        when (c2) {
                            Column2.AUTO -> if (r.stock) Text(if (r.marketCap.isNaN() || r.marketCap <= 0) "—" else Fmt.compact(r.marketCap) + " " + r.currency, color = Fm.textDim, fontSize = 12.sp, style = Fm.num)
                                else Text(if (r.funding.isNaN()) "—" else Fmt.funding(r.funding), color = if (r.funding < 0) Fm.sell else Fm.textDim, fontSize = 12.sp, style = Fm.num)
                            Column2.VOLUME -> Text(if (r.stock) Fmt.compact(r.volume) + " " + r.currency else Fmt.usd(r.volume), color = Fm.textDim, fontSize = 12.sp, style = Fm.num)
                            Column2.NONE -> Unit
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    if (r.change.isNaN()) Text("—", color = Fm.textDim, modifier = Modifier.width(80.dp), textAlign = TextAlign.End) else ChangeChip(r.change, Modifier.width(80.dp))
                }
                HorizontalDivider(color = Fm.outline.copy(alpha = 0.35f), modifier = Modifier.padding(start = 56.dp, end = 16.dp))
            }
        }
    }
    chooser()
    editList?.let { EditListSheet(it, bySymbol.keys) { editList = null } }
    if (newList) NameDialog(tr("New list", "Yeni liste"), "", onDone = { name -> val i = settings.addList(name); scope = i + 1; sortIx = Sort.ORDER.ordinal; newList = false }, onDismiss = { newList = false })
    when (sheet) {
        "filter" -> FmSheet({ sheet = null }, tr("Filter", "Filtre")) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SheetLabel(tr("Market", "Piyasa"))
                (personal.markets + Market.CRYPTO + Market.countries + Market.entries).distinct().forEach { m ->
                    Choice(m.label, m.description, scope == 0 && market == m) {
                        settings.setMarket(m); scope = 0; sheet = null
                    }
                }
                SheetLabel(tr("My lists", "Listelerim"))
                lists.forEachIndexed { i, w -> Choice("${w.title()} (${w.symbols.count { it in bySymbol }})", null, scope == i + 1) { scope = i + 1; sortIx = Sort.ORDER.ordinal } }
                TextButton(onClick = { sheet = null; newList = true }) { Text(tr("+ New list", "+ Yeni liste"), color = Fm.cyan) }
                if (market.isStock && list == null) {
                    SheetLabel(tr("Sectors", "Sektörler"))
                    val all = stocks.map { it.sector }.filter { it.isNotBlank() }.distinct().sorted()
                    FilterChipRow(all, all.indices.filter { all[it] in sectors }.toSet(), { i ->
                        val sec = all[i]
                        sectorPref = (if (sec in sectors) sectors - sec else sectors + sec).joinToString("|")
                    }, scrollable = true)
                    if (sectors.isNotEmpty()) TextButton(onClick = { sectorPref = "" }) { Text(tr("All sectors", "Tüm sektörler"), color = Fm.cyan) }
                }
            }
        }
        "sort" -> FmSheet({ sheet = null }, tr("Sort by", "Sırala")) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val options = Sort.entries.filter { (it != Sort.PERSONAL || list == null) && (it != Sort.ORDER || list != null) && (it != Sort.FUNDING || !market.isStock) && (it != Sort.CAP || market.isStock) }
                options.forEach { o -> Choice(o.label, null, sort == o) { sortIx = o.ordinal } }
                if (sort != Sort.ORDER && sort != Sort.PERSONAL) {
                    SheetLabel(tr("Direction", "Yön"))
                    Segmented(listOf(tr("High to low", "Yüksekten düşüğe"), tr("Low to high", "Düşükten yükseğe")), if (desc == 1) 0 else 1, { desc = if (it == 0) 1 else 0 })
                }
                Spacer(Modifier.heightIn(min = 8.dp))
            }
        }
        "custom" -> FmSheet({ sheet = null }, tr("Customize Markets", "Piyasaları özelleştir")) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { sheet = null; settings.editingInterests.value = true }) { Text(tr("Edit interests", "İlgi alanlarını düzenle"), color = Fm.cyan) }
                SettingToggle(tr("Heat tiles", "Isı kutucukları"), tr("First 12 symbols in the current list", "Seçili listedeki ilk 12 sembol üstte"), tilesOn == 1) { tilesOn = if (it) 1 else 0 }
                SheetLabel(tr("Second column", "İkinci sütun"))
                Column2.entries.forEach { c -> Choice(c.label, null, col2 == c.ordinal) { col2 = c.ordinal } }
            }
        }
    }
}

@Composable
private fun SheetLabel(t: String) = Text(t, color = Fm.textDim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))

@Composable
private fun Choice(title: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (selected) Fm.cyan.copy(alpha = 0.12f) else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (selected) Fm.cyan else Fm.text, fontWeight = FontWeight.Medium)
            if (detail != null) Text(detail, color = Fm.textDim, fontSize = 12.sp)
        }
        if (selected) Icon(Icons.Default.Check, null, tint = Fm.cyan)
    }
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
private fun HeatTile(t: Row, modifier: Modifier, onClick: () -> Unit, onLong: () -> Unit) {
    val ch = if (t.change.isNaN()) 0.0 else t.change
    val k = (abs(ch) / 8.0).coerceIn(0.12, 1.0).toFloat()
    val c = if (ch >= 0) Fm.buy else Fm.sell
    Box(
        modifier.aspectRatio(1.25f).clip(RoundedCornerShape(10.dp)).background(Color.Black).background(c.copy(alpha = 0.18f + 0.6f * k))
            .combinedClickable(onClick = onClick, onLongClick = onLong).padding(8.dp),
    ) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Text(Fmt.pct(ch, 1), color = Color.White, fontSize = 12.sp, style = Fm.num)
        }
    }
}
