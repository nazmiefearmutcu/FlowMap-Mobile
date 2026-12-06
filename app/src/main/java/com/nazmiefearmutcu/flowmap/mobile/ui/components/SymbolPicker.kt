package com.nazmiefearmutcu.flowmap.mobile.ui.components

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockDirectory
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockListing
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm

/**
 * Whether US stocks are listed above perpetuals for [query]. A ticker that names a real company
 * (SNDK) opens the listed stock first, even when a perpetual tracks it; a coin ticker (SOL, BTC)
 * keeps its perpetual first. [nonCoin] is Binance's underlying type per non-coin perpetual, or null
 * when unknown (then an exact match that is not an ETF wins).
 */
fun stocksFirst(query: String, stocks: List<StockListing>, perpByBase: Map<String, String>, nonCoin: Map<String, String>?): Boolean {
    val q = query.trim().uppercase()
    val exact = stocks.firstOrNull { it.ticker == q } ?: return perpByBase.isEmpty() && stocks.isNotEmpty()
    val perp = perpByBase[q] ?: return true
    return if (nonCoin == null) !exact.etf else nonCoin[perp] == "EQUITY"
}

/**
 * Bottom sheet listing the venue's USDT perpetuals, watchlist first, searchable. With [stocks], a
 * search also lists US-listed stocks and ETFs (picked as "US:TICKER").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymbolPickerSheet(onDismiss: () -> Unit, onPick: (String) -> Unit, stocks: Boolean = false) {
    val settings = AppGraph.settings
    val venue by settings.venue.collectAsState()
    val watch by settings.watchlist.collectAsState()
    var query by remember { mutableStateOf("") }
    var tickers by remember { mutableStateOf<List<Ticker>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var directory by remember { mutableStateOf<List<StockListing>>(emptyList()) }
    var directoryError by remember { mutableStateOf(false) }
    var nonCoin by remember { mutableStateOf<Map<String, String>?>(null) }
    LaunchedEffect(venue) {
        try {
            tickers = AppGraph.withVenue(venue) { AppGraph.tickers(it.venue) }.second.sortedByDescending { it.quoteVolume }
        } catch (e: Exception) {
            error = tr("Could not load symbols.", "Semboller yüklenemedi.")
        }
    }
    if (stocks) {
        LaunchedEffect(Unit) { directory = try { StockDirectory.all() } catch (_: Exception) { directoryError = true; emptyList() } }
        LaunchedEffect(Unit) { nonCoin = AppGraph.nonCoinPerps() }
    }
    val q = query.trim().uppercase()
    val list = tickers.filter { q.isEmpty() || it.symbol.contains(q) }
        .sortedWith(compareByDescending<Ticker> { it.symbol in watch }.thenByDescending { it.base == q }.thenByDescending { it.quoteVolume })
    val stockHits = remember(directory, q) { if (stocks && q.isNotEmpty()) StockDirectory.search(directory, q, 8) else emptyList() }
    val watchedStocks = remember(directory, watch, q) {
        if (stocks && q.isEmpty()) directory.filter { "US:${it.ticker}" in watch } else emptyList()
    }
    val first = stocksFirst(q, stockHits, list.associate { it.base to it.symbol }, nonCoin)
    // A stock perpetual is listed right under its stock, so "Nvidia" shows NVDA, then NVDAUSDT.
    val linked: Map<String, Ticker> = remember(stockHits, tickers, nonCoin) {
        val nc = nonCoin ?: return@remember emptyMap()
        stockHits.mapNotNull { h -> tickers.firstOrNull { it.base == h.ticker && nc[it.symbol] == "EQUITY" }?.let { h.ticker to it } }.toMap()
    }
    val perpsRest = if (first) list.filter { t -> linked.values.none { it.symbol == t.symbol } } else list

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fm.surface) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(tr("Select symbol", "Sembol seç"), color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.heightIn(min = 10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text(if (stocks) tr("Coins or US stocks: BTC, SNDK, Apple", "Coin ya da ABD hissesi: BTC, SNDK, Apple") else tr("Search, e.g. BTC", "Ara, ör. BTC")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fm.cyan, unfocusedBorderColor = Fm.outline),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { ErrorBanner(it, modifier = Modifier.padding(top = 8.dp)) }
            if (stocks && directoryError && q.isNotEmpty()) Text(tr("US stock list unavailable offline.", "ABD hisse listesi çevrimdışıyken kullanılamıyor."), color = Fm.textDim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(top = 8.dp)) {
                fun LazyListScope.stockSection(items: List<StockListing>, title: String, withLinked: Boolean) {
                    if (items.isEmpty()) return
                    item(key = "h-stocks") { SectionLabel(title) }
                    items.forEach { s ->
                        item(key = "s-" + s.ticker) { StockRow(s, "US:${s.ticker}" in watch, { settings.toggleWatch("US:${s.ticker}") }) { onPick(s.symbol) } }
                        val perp = if (withLinked) linked[s.ticker] else null
                        if (perp != null) item(key = "l-" + perp.symbol) { PerpRow(perp, perp.symbol in watch, nonCoin?.get(perp.symbol), { settings.toggleWatch(perp.symbol) }) { onPick(perp.symbol) } }
                    }
                }
                fun LazyListScope.perpSection(perps: List<Ticker>) {
                    if (perps.isEmpty()) return
                    if (stocks && (stockHits.isNotEmpty() || watchedStocks.isNotEmpty())) item(key = "h-perps") { SectionLabel(tr("Perpetual futures · ${venue.short}", "Vadeli işlemler · ${venue.short}")) }
                    items(perps, key = { it.symbol }) { t -> PerpRow(t, t.symbol in watch, nonCoin?.get(t.symbol), { settings.toggleWatch(t.symbol) }) { onPick(t.symbol) } }
                }
                if (q.isEmpty()) stockSection(watchedStocks, tr("Watched US stocks", "İzlenen ABD hisseleri"), false)
                if (first) { stockSection(stockHits, tr("US stocks · Nasdaq, NYSE", "ABD hisseleri · Nasdaq, NYSE"), true); perpSection(perpsRest) }
                else { perpSection(list); stockSection(stockHits, tr("US stocks · Nasdaq, NYSE", "ABD hisseleri · Nasdaq, NYSE"), false) }
            }
            Spacer(Modifier.heightIn(min = 24.dp))
        }
    }
}

@Composable
private fun SectionLabel(t: String) {
    Text(t.uppercase(), color = Fm.textDim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
}

@Composable
private fun StockRow(s: StockListing, watched: Boolean, onWatch: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconButton(onClick = onWatch) {
            Icon(if (watched) Icons.Default.Star else Icons.Default.StarBorder, tr("Watch", "İzle"), tint = if (watched) Fm.yellow else Fm.textFaint)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.ticker, color = Fm.text, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Tag(if (s.etf) "ETF" else tr("STOCK", "HİSSE"), if (s.etf) Fm.yellow else Fm.cyan)
            }
            Text(s.name, color = Fm.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(s.exchange, color = Fm.textDim, fontSize = 12.sp)
    }
}

@Composable
private fun PerpRow(t: Ticker, watched: Boolean, underlying: String?, onWatch: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconButton(onClick = onWatch) {
            Icon(if (watched) Icons.Default.Star else Icons.Default.StarBorder, tr("Watch", "İzle"), tint = if (watched) Fm.yellow else Fm.textFaint)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.base, color = Fm.text, fontWeight = FontWeight.SemiBold)
                if (underlying == "EQUITY") { Spacer(Modifier.width(6.dp)); Tag(tr("STOCK PERP", "HİSSE VADELİ"), Fm.orange) }
                else if (underlying != null) { Spacer(Modifier.width(6.dp)); Tag(underlying.replace('_', ' '), Fm.orange) }
            }
            Text(tr("${t.symbol} · Vol ${Fmt.usd(t.quoteVolume)}", "${t.symbol} · Hacim ${Fmt.usd(t.quoteVolume)}"), color = Fm.textDim, fontSize = 12.sp)
        }
        Text(Fmt.price(t.last), color = Fm.text, style = Fm.num)
        Spacer(Modifier.width(4.dp))
        ChangeChip(t.changePct, Modifier.width(78.dp))
    }
}

@Composable
private fun Tag(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 5.dp, vertical = 1.dp)) {
        Text(text, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
