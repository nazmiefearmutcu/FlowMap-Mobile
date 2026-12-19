package com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Settings
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.FmSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPrefInt
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nazmiefearmutcu.flowmap.mobile.core.Fmt
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.ChartStyle
import com.nazmiefearmutcu.flowmap.mobile.data.ChartView
import com.nazmiefearmutcu.flowmap.mobile.data.Provenance
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiveMarketSession
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiveState
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ChartFeed
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProData
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProFeed
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProSettings
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.MarketState
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockQuote
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.UsSessionTime
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.YahooStocks
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.isStock
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.stockTicker
import com.nazmiefearmutcu.flowmap.mobile.engine.DepthMode
import com.nazmiefearmutcu.flowmap.mobile.engine.HeatPalette
import com.nazmiefearmutcu.flowmap.mobile.ui.chart.ChartViewport
import com.nazmiefearmutcu.flowmap.mobile.ui.components.DragHandle
import com.nazmiefearmutcu.flowmap.mobile.ui.components.DropdownChip
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ErrorBanner
import com.nazmiefearmutcu.flowmap.mobile.ui.components.FilterChipRow
import com.nazmiefearmutcu.flowmap.mobile.ui.components.ProvenanceBadge
import com.nazmiefearmutcu.flowmap.mobile.ui.components.SymbolPickerSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberWatchToggle
import com.nazmiefearmutcu.flowmap.mobile.ui.components.rememberPanelHeight
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.ChartSettingsSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.ChartTypeSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.CompareSeries
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.DrawController
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.DrawPalette
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.IndColors
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.IndicatorEditSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.IndicatorSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.IntervalSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.PriceMarks
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.ProChart
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.ProCrosshair
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.ProToolbar
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.SelectedDrawingBar
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.TextNoteDialog
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.alerts.AlertsSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.alerts.NewAlertSheet
import com.nazmiefearmutcu.flowmap.mobile.ui.screens.liq.PaletteSwatch
import com.nazmiefearmutcu.flowmap.mobile.ui.theme.Fm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private val overlayNames get() = listOf(tr("Candles", "Mumlar"), "BBO", tr("Trades", "İşlemler"), "VWAP", "CVD")

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/**
 * The Chart tab: a header with the contract's live numbers, then one of four views — Simple (a calm
 * line), Pro (the technical chart), Heatmap (FlowMap's order-book heatmap) or Depth — above a
 * resizable panel with the order book, trades and contract details.
 */
@Composable
fun ChartScreen(fullscreen: Boolean, onFullscreen: (Boolean) -> Unit) {
    val liveVm: LiveChartViewModel = viewModel { LiveChartViewModel() }
    val proVm: ProChartViewModel = viewModel { ProChartViewModel() }
    val session by liveVm.session.collectAsState()
    val settings = AppGraph.settings
    val view by settings.chartView.collectAsState()
    val haptics by settings.haptics.collectAsState()
    val keepOn by settings.keepScreenOn.collectAsState()
    val watch by settings.watchlist.collectAsState()
    val market by proVm.market.collectAsState()
    val tickerFeed by proVm.ticker.collectAsState()
    val tickerFlow = remember(tickerFeed) { tickerFeed?.ticker ?: MutableStateFlow(null) }
    val ticker by tickerFlow.collectAsState()
    val stockQuoteFeed by proVm.stockQuote.collectAsState()
    val quoteFlow = remember(stockQuoteFeed) { stockQuoteFeed?.quote ?: MutableStateFlow(null) }
    val quote by quoteFlow.collectAsState()
    val quoteErrorFlow = remember(stockQuoteFeed) { stockQuoteFeed?.error ?: MutableStateFlow(null) }
    val quoteError by quoteErrorFlow.collectAsState()
    // A US stock shows only the views that have data for it: Simple and Pro.
    val stockMode = isStock(market.second)
    val shownView = if (stockMode && (view == ChartView.HEATMAP || view == ChartView.DEPTH)) ChartView.PRO else view
    var picker by remember { mutableStateOf(false) }
    val (onStar, chooser) = rememberWatchToggle()
    var showAlerts by remember { mutableStateOf(false) }
    var newAlert by remember { mutableStateOf<Double?>(null) }
    var newAlertOpen by remember { mutableStateOf(false) }

    val ctx = LocalContext.current
    val hostView = LocalView.current
    DisposableEffect(keepOn) {
        hostView.keepScreenOn = keepOn
        onDispose { hostView.keepScreenOn = false }
    }
    DisposableEffect(shownView) {
        proVm.setProVisible(shownView == ChartView.PRO)
        proVm.setSimpleVisible(shownView == ChartView.SIMPLE)
        onDispose { proVm.setProVisible(false); proVm.setSimpleVisible(false) }
    }
    // Landscape (by rotating the phone or with the full-screen button) shows the chart alone.
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val full = fullscreen || landscape
    val activity = ctx.findActivity()
    DisposableEffect(fullscreen) {
        if (fullscreen && shownView != ChartView.SIMPLE) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    DisposableEffect(full) {
        val w = activity?.window
        val c = w?.let { WindowCompat.getInsetsController(it, hostView) }
        if (full) {
            c?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { c?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    val sess = session ?: return
    val st by sess.state.collectAsState()

    Column(Modifier.fillMaxSize()) {
        if (!full) {
            if (stockMode) StockHeader(
                stockTicker(market.second), quote, quoteError, watched = market.second in watch,
                onSymbol = { picker = true },
                onWatch = { onStar(market.second) },
                onAlerts = { showAlerts = true },
            ) else ChartHeader(
                st, ticker, watched = st.symbol in watch,
                onSymbol = { picker = true },
                onWatch = { onStar(st.symbol) },
                onAlerts = { showAlerts = true },
            )
            ViewTabs(shownView, stockMode) { settings.setChartView(it) }
        }
        when (shownView) {
            ChartView.SIMPLE -> {
                val feed by proVm.simple.collectAsState()
                val period by proVm.simplePeriod.collectAsState()
                val data = key(feed) { feed?.state?.collectAsState()?.value ?: ProData() }
                SimpleChartView(
                    market.second, data, period, proVm::setSimplePeriod,
                    livePrice = if (stockMode) quote?.latest ?: Double.NaN else st.lastPrice, ticker = if (stockMode) null else ticker, haptics = haptics,
                    stockQuote = if (stockMode) quote else null,
                    onOpenPro = { settings.setChartView(ChartView.PRO) },
                    onAlert = { newAlert = null; newAlertOpen = true },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            ChartView.PRO -> ProView(
                proVm, sess, st, ticker, if (stockMode) quote else null, full, fullscreen, onFullscreen, haptics,
                onAlert = { p -> newAlert = p; newAlertOpen = true },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            ChartView.HEATMAP -> HeatmapView(sess, st, ticker, full, fullscreen, onFullscreen, haptics, Modifier.weight(1f).fillMaxWidth())
            ChartView.DEPTH -> ChartWithPanel("depth", !full, Modifier.weight(1f).fillMaxWidth(), chart = { DepthChart(sess, st, Modifier.fillMaxSize()) }) {
                BottomPanel(sess, st, ticker, Modifier.fillMaxSize())
            }
        }
    }
    if (picker) SymbolPickerSheet(onDismiss = { picker = false }, onPick = { settings.setSymbol(it); picker = false }, stocks = true)
    chooser()
    if (showAlerts) AlertsSheet(onNew = { showAlerts = false; newAlert = null; newAlertOpen = true }, onOpen = { settings.setSymbol(it) }, onDismiss = { showAlerts = false })
    if (newAlertOpen) {
        val last = if (stockMode) quote?.latest ?: Double.NaN else st.lastPrice.takeIf { !it.isNaN() } ?: ticker?.last ?: Double.NaN
        val chg = if (stockMode) quote?.changePct ?: Double.NaN else ticker?.changePct ?: Double.NaN
        NewAlertSheet(market.first, market.second, last, chg, newAlert) { newAlertOpen = false }
    }
}

@Composable
private fun ViewTabs(view: ChartView, stock: Boolean, onSelect: (ChartView) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ChartView.entries.filter { !stock || it == ChartView.SIMPLE || it == ChartView.PRO }.forEach { v ->
            val sel = v == view
            Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelect(v) }.padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(v.label, color = if (sel) Fm.text else Fm.textDim, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, fontSize = 15.sp)
                Box(Modifier.padding(top = 4.dp).width(18.dp).height(3.dp).clip(RoundedCornerShape(50)).background(if (sel) Fm.cyan else Color.Transparent))
            }
        }
    }
}

@Composable
private fun ChartHeader(st: LiveState, t: Ticker?, watched: Boolean, onSymbol: () -> Unit, onWatch: () -> Unit, onAlerts: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSymbol).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(st.symbol, color = Fm.text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Icon(Icons.Default.ArrowDropDown, tr("Change symbol", "Sembolü değiştir"), tint = Fm.text)
            }
            Text(tr("Perp · ${st.venue.short}", "Vadeli · ${st.venue.short}"), color = Fm.textDim, fontSize = 12.sp)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (st.connected && st.synced) Fm.green else if (st.connected) Fm.yellow else Fm.red))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onWatch, modifier = Modifier.size(40.dp)) { Icon(if (watched) Icons.Default.Star else Icons.Default.StarBorder, tr("Watchlist", "İzleme listesi"), tint = if (watched) Fm.yellow else Fm.textDim) }
            IconButton(onClick = onAlerts, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.NotificationsNone, tr("Price alerts", "Fiyat alarmları"), tint = Fm.textDim) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Fmt.price(st.lastPrice), color = priceFlash(st.lastPrice, if (t != null && t.changePct < 0) Fm.down else Fm.up), fontWeight = FontWeight.Bold, fontSize = 24.sp, style = Fm.num)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (t != null) {
                        val chg = if (!t.open24h.isNaN() && !st.lastPrice.isNaN()) (st.lastPrice / t.open24h - 1) * 100 else t.changePct
                        Text(Fmt.pct(chg), color = if (chg >= 0) Fm.up else Fm.down, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, style = Fm.num)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Mark ${Fmt.price(t.markPrice)}", "İşaret ${Fmt.price(t.markPrice)}"), color = Fm.textDim, fontSize = 12.sp, style = Fm.num)
                    }
                }
            }
            Column(Modifier.width(184.dp).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row {
                    MiniStat(tr("24h High", "24 sa yüksek"), t?.let { Fmt.price(it.high) } ?: "—", Modifier.weight(1f))
                    MiniStat(tr("24h Low", "24 sa düşük"), t?.let { Fmt.price(it.low) } ?: "—", Modifier.weight(1f))
                }
                Row {
                    MiniStat(tr("24h Vol", "24 sa hacim"), t?.let { Fmt.compact(it.quoteVolume) } ?: "—", Modifier.weight(1f))
                    MiniStat(tr("Funding", "Fonlama"), t?.let { Fmt.funding(it.fundingRate) } ?: "—", Modifier.weight(1f), t?.let { if (it.fundingRate >= 0) Fm.up else Fm.down } ?: Fm.text)
                }
            }
        }
    }
}

@Composable
private fun MiniStat(k: String, v: String, modifier: Modifier, c: Color = Fm.text) {
    Column(modifier) {
        Text(k, color = Fm.textDim, fontSize = 10.sp, lineHeight = 12.sp)
        Text(v, color = c, fontSize = 11.5.sp, lineHeight = 14.sp, style = Fm.num, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * A chart above a panel, with a grip between them: drag to give either more room, double-tap to
 * collapse or restore the panel. The split is remembered for each view ([key]).
 */
@Composable
fun ChartWithPanel(key: String, showPanel: Boolean, modifier: Modifier, chart: @Composable () -> Unit, panel: @Composable () -> Unit) {
    val ph = rememberPanelHeight("chart.panel.$key", 236.dp, 0.dp, 1200.dp)
    BoxWithConstraints(modifier) {
        val maxPanel = (maxHeight - 170.dp).coerceAtLeast(0.dp)
        val h = if (showPanel) ph.value.coerceAtMost(maxPanel) else 0.dp
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) { chart() }
            if (showPanel) {
                DragHandle(
                    onDrag = { d -> ph.drag(-d); if (ph.value > maxPanel) ph.drag(maxPanel - ph.value) },
                    onDragEnd = { if (ph.value < 72.dp) ph.set(0.dp) else ph.save() },
                    onDoubleTap = { if (ph.value < 72.dp) ph.set(ph.default) else ph.set(0.dp) },
                    height = 16.dp,
                )
                if (h > 0.dp) Box(Modifier.height(h).fillMaxWidth()) { panel() }
            }
        }
    }
}

/** Order book, trades and contract details under a chart. */
@Composable
fun BottomPanel(sess: LiveMarketSession, st: LiveState, t: Ticker?, modifier: Modifier) {
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            listOf(tr("Order book", "Emir defteri"), tr("Trades", "İşlemler"), tr("Info", "Bilgi")).forEachIndexed { i, label ->
                Text(
                    label, color = if (tab == i) Fm.text else Fm.textDim, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { tab = i }.padding(vertical = 4.dp),
                )
            }
        }
        when (tab) {
            0 -> OrderBookPanel(sess, st, Modifier.weight(1f).fillMaxWidth())
            1 -> TradesPanel(st, Modifier.weight(1f).fillMaxWidth())
            else -> InfoPanel(st, t, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** Observe the actual window, including time-axis drags and flings without a live tick.
 * A new left boundary rechecks demand even when the gesture has already ended. */
@Composable
private fun WatchHistory(feed: ChartFeed, data: ProData, vp: ChartViewport, timeMap: UsSessionTime? = null) {
    if (data.loading || data.loadingOlder || data.reachedStart || data.historyError != null || data.error != null) return
    val first = data.candles.firstOrNull()?.t ?: return
    LaunchedEffect(feed, vp, first) {
        val start = timeMap?.toAxis(first) ?: first
        val preload = feed is ProFeed && feed.interval.ms >= Interval.D1.ms
        snapshotFlow { preload || vp.needsHistory(start, feed.interval.ms) }
            .collect { needed -> if (needed) feed.loadOlder() }
    }
}

@Composable
private fun ProView(
    vm: ProChartViewModel,
    sess: LiveMarketSession,
    st: LiveState,
    ticker: Ticker?,
    quote: StockQuote?,
    full: Boolean,
    fullscreen: Boolean,
    onFullscreen: (Boolean) -> Unit,
    haptics: Boolean,
    onAlert: (Double?) -> Unit,
    modifier: Modifier,
) {
    val prefs = AppGraph.pro
    val s by prefs.settings.collectAsState()
    val zone by AppGraph.settings.zone.collectAsState()
    val feed by vm.feed.collectAsState()
    val market by vm.market.collectAsState()
    val data = key(feed) { feed?.state?.collectAsState()?.value ?: ProData() }
    val oiFlow = remember(feed) { feed?.oi ?: MutableStateFlow(emptyList()) }
    val oi by oiFlow.collectAsState()
    val compareFeeds by vm.compare.collectAsState()
    val alerts by AppGraph.alerts.items.collectAsState()
    val draw = remember { DrawController(AppGraph.drawings).also { it.magnet = AppGraph.pro.settings.value.magnet } }
    LaunchedEffect(market.second) { AppGraph.drawings.load(market.second); draw.selected = null }
    LaunchedEffect(draw.magnet) { prefs.update { it.copy(magnet = draw.magnet) } }
    val stockMode = isStock(market.second)
    // Stocks offer fewer intervals (no 4h, 3d …): the chart shows the nearest one.
    val interval = if (stockMode) YahooStocks.nearest(s.interval) else s.interval
    val usSession = stockMode && com.nazmiefearmutcu.flowmap.mobile.data.Market.forTicker(stockTicker(market.second)).us
    val ext = usSession && s.extendedHours
    val timeMap = remember(usSession, interval, ext) { if (usSession && interval.ms < Interval.W1.ms) UsSessionTime(interval.ms, ext && interval.ms < Interval.D1.ms) else null }
    val shownSettings = if (stockMode) s.copy(interval = interval, favorites = s.favorites.filter { YahooStocks.code(it) != null }.ifEmpty { listOf(Interval.M5, Interval.H1, Interval.D1) }) else s
    val vp = remember(feed, timeMap) { ChartViewport() }
    val cross = remember(vp) { ProCrosshair() }
    val foreground by AppGraph.foreground.collectAsState()
    if (foreground) feed?.let { WatchHistory(it, data, vp, timeMap) }
    val compare = compareFeeds.mapIndexed { i, f ->
        key(f) {
            val d by f.state.collectAsState()
            if (foreground && f.interval == feed?.interval) WatchHistory(f, d, vp)
            CompareSeries(f.symbol, d.candles, listOf(IndColors.c4, IndColors.c5, IndColors.c2)[i % 3])
        }
    }
    var drawMode by rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Pair<com.nazmiefearmutcu.flowmap.mobile.data.pro.IndicatorConfig, Boolean>?>(null) }
    var comparePicker by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val layer = rememberGraphicsLayer()

    val marks = if (stockMode) PriceMarks(
        last = quote?.latest ?: Double.NaN,
        alerts = alerts.filter { it.enabled && it.isPrice && it.symbol == market.second }.map { it.value },
    ) else PriceMarks(
        last = st.lastPrice.takeIf { st.symbol == market.second } ?: Double.NaN,
        bid = st.bestBid, ask = st.bestAsk, mark = ticker?.markPrice ?: Double.NaN,
        alerts = alerts.filter { it.enabled && it.isPrice && it.symbol == market.second }.map { it.value },
    )

    Column(modifier) {
        ProToolbar(
            shownSettings, onInterval = { iv -> prefs.update { it.copy(interval = iv) } }, onMore = { sheet = "interval" },
            onIndicators = { sheet = "ind" },
            drawOn = drawMode, onDraw = { drawMode = !drawMode; if (!drawMode) draw.pickTool(null) },
            onSettings = { sheet = "settings" }, onAlert = { onAlert(null) },
            onShare = {
                scope.launch {
                    val bmp = layer.toImageBitmap().asAndroidBitmap()
                    shareChart(ctx, bmp, "${stockTicker(market.second)} ${interval.label} · FlowMap")
                }
            },
            fullscreen = fullscreen, onFullscreen = { onFullscreen(!fullscreen) },
            onShowHistory = if (interval.ms >= Interval.D1.ms && data.reachedStart && data.candles.isNotEmpty()) ({
                val first = data.candles.first().t
                val last = data.candles.last().t
                cross.clear()
                vp.showHistory(timeMap?.toAxis(first) ?: first, (timeMap?.toAxis(last) ?: last) + interval.ms)
            }) else null,
        )
        data.error?.let { message ->
            ErrorBanner(message, onRetry = { feed?.let { it.pause(); it.start() } }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
        }
        data.historyError?.let { message ->
            ErrorBanner(message, onRetry = { feed?.loadOlder() }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
        }
        ChartWithPanel("pro", !full, Modifier.weight(1f).fillMaxWidth(), chart = {
            Box(Modifier.fillMaxSize()) {
                ProChart(
                    symbol = stockTicker(market.second), interval = feed?.interval ?: interval, data = data, settings = shownSettings, marks = marks, compare = compare, oi = oi,
                    timeMap = timeMap, quoteName = if (stockMode) quote?.currency.orEmpty() else "USDT",
                    liveSession = !stockMode || (if (ext) quote?.state != null && quote.state != MarketState.CLOSED else quote?.state == MarketState.OPEN),
                    countdownCap = (if (ext) quote?.sessionEnd else quote?.regularEnd)?.takeIf { stockMode && it > 0 } ?: Long.MAX_VALUE,
                    extendedAt = timeMap?.takeIf { ext }?.let { tm -> { t: Long -> tm.isExtended(t) } },
                    draw = draw, vp = vp, cross = cross, haptics = haptics,
                    onEditIndicator = { cfg, pane -> editing = cfg to pane },
                    onPriceLongPress = { p -> onAlert(p) },
                    modifier = Modifier.fillMaxSize().drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    },
                )
                if (drawMode) DrawPalette(draw, onClearAll = { confirmClear = true }, Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 4.dp, bottom = 24.dp))
                draw.selectedDrawing()?.let { d ->
                    SelectedDrawingBar(d, AppGraph.drawings, onEditText = { draw.editText = d }, onClose = { draw.selected = null }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp, start = if (drawMode) 52.dp else 8.dp, end = 70.dp))
                }
                draw.tool?.let { tool ->
                    Text(
                        if (draw.pending != null) tr("Tap or drag to place the second point", "İkinci noktayı koymak için dokun ya da sürükle") else tr("${tool.label}: drag on the chart, or tap the points", "${tool.label}: grafikte sürükle ya da noktalara dokun"),
                        color = Fm.text, fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).clip(RoundedCornerShape(50)).background(Fm.surfaceTop).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }) { if (stockMode) StockInfoPanel(quote, Modifier.fillMaxSize()) else BottomPanel(sess, st, ticker, Modifier.fillMaxSize()) }
    }

    when (sheet) {
        "interval" -> IntervalSheet(shownSettings, intervals = if (stockMode) YahooStocks.intervals else Interval.chartIntervals, onPick = { iv -> prefs.update { it.copy(interval = iv) } }, { favs -> prefs.update { it.copy(favorites = favs.distinct()) } }) { sheet = null }
        "type" -> ChartTypeSheet(s.chartType, { t -> prefs.update { it.copy(chartType = t) } }) { sheet = null }
        "ind" -> IndicatorSheet(
            s,
            onToggle = { d -> prefs.update { cur -> toggleIndicator(cur, d.id, d.pane) } },
            onEdit = { cfg, pane -> editing = cfg to pane },
        ) { sheet = null }
        "settings" -> ChartSettingsSheet(
            s, zone, AppGraph.settings::setZone, prefs::update,
            onCompare = { comparePicker = true }, onReset = { prefs.reset() }, onDismiss = { sheet = null }, stock = stockMode, usSession = usSession, onChartType = { sheet = "type" },
        )
    }
    editing?.let { (cfg, pane) ->
        IndicatorEditSheet(
            cfg, pane,
            onSave = { n -> prefs.update { cur -> if (pane) cur.copy(panes = cur.panes.map { if (it.id == n.id) n else it }) else cur.copy(overlays = cur.overlays.map { if (it.id == n.id) n else it }) } },
            onRemove = { prefs.update { cur -> toggleIndicator(cur, cfg.id, pane) } },
        ) { editing = null }
    }
    if (comparePicker) SymbolPickerSheet(onDismiss = { comparePicker = false }, onPick = { sym ->
        if (sym != market.second) prefs.update { it.copy(compare = (it.compare + sym).distinct().take(3)) }
        comparePicker = false
    })
    draw.editText?.let { d ->
        TextNoteDialog(d.text, onDone = { txt -> AppGraph.drawings.update(d.copy(text = txt)); draw.editText = null }, onDismiss = { draw.editText = null })
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false }, containerColor = Fm.surface,
        title = { Text(tr("Delete all drawings?", "Tüm çizimler silinsin mi?"), color = Fm.text) },
        text = { Text(tr("Every drawing on ${market.second.removePrefix("US:")} will be removed. This cannot be undone.", "${market.second.removePrefix("US:")} üzerindeki tüm çizimler silinecek. Geri alınamaz."), color = Fm.textDim) },
        confirmButton = { TextButton(onClick = { AppGraph.drawings.clear(); draw.selected = null; confirmClear = false }) { Text(tr("Delete", "Sil"), color = Fm.red, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(tr("Cancel", "Vazgeç"), color = Fm.textDim) } },
    )
}

private fun toggleIndicator(s: ProSettings, id: String, pane: Boolean): ProSettings {
    val def = com.nazmiefearmutcu.flowmap.mobile.ui.pro.IndicatorDefs.get(id) ?: return s
    return if (pane) {
        if (s.panes.any { it.id == id }) s.copy(panes = s.panes.filterNot { it.id == id }) else s.copy(panes = s.panes + def.defaults())
    } else {
        if (s.overlays.any { it.id == id }) s.copy(overlays = s.overlays.filterNot { it.id == id }) else s.copy(overlays = s.overlays + def.defaults())
    }
}

/** Saves a chart picture to the app cache and opens the share sheet. */
private suspend fun shareChart(ctx: Context, bmp: Bitmap, title: String) {
    val uri = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "flowmap-chart-${System.currentTimeMillis()}.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(send, tr("Share chart", "Grafiği paylaş")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** FlowMap's live order-book heatmap with its controls, a resizable CVD pane and the bottom panel. */
@Composable
private fun HeatmapView(
    sess: LiveMarketSession,
    st: LiveState,
    ticker: Ticker?,
    full: Boolean,
    fullscreen: Boolean,
    onFullscreen: (Boolean) -> Unit,
    haptics: Boolean,
    modifier: Modifier,
) {
    val vm: LiveChartViewModel = viewModel { LiveChartViewModel() }
    val settings = AppGraph.settings
    val palette by settings.palette.collectAsState()
    val style by settings.style.collectAsState()
    var overlays by rememberSaveable { mutableStateOf(setOf(1, 2)) }
    var mode by rememberSaveable { mutableStateOf(DepthMode.TOTAL) }
    var heatSettings by remember { mutableStateOf(false) }
    var thresholdPct by rememberPrefInt("heat.threshold", 60)
    val threshold = thresholdPct / 100f
    // One viewport per market, shared by the heatmap and the CVD panel so both show the same time.
    val vp = remember(sess) { ChartViewport() }
    Column(modifier) {
        if (!full) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val tf by vm.timeframe.collectAsState()
                DropdownChip(tf.label, LiveChartViewModel.TIMEFRAMES, { tr("${it.label} candles", "${it.label} mumlar") }, vm::setTimeframe)
                DropdownChip(mode.label, DepthMode.entries, { it.label }, { mode = it })
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { heatSettings = true }) { Icon(Icons.Default.Settings, tr("Heatmap settings", "Isı haritası ayarları"), tint = Fm.text) }
            }
            if (heatSettings) FmSheet({ heatSettings = false }, tr("Heatmap settings", "Isı haritası ayarları")) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    FilterChipRow(overlayNames, overlays, { i -> overlays = if (i in overlays) overlays - i else overlays + i })
                    DropdownChip(style.label, ChartStyle.entries, { it.label }, settings::setStyle)
                    DropdownChip(palette.label, HeatPalette.entries, { it.label }, settings::setPalette, leading = { PaletteSwatch(palette); Spacer(Modifier.width(8.dp)) })
                    Text(tr("Liquidity threshold · $thresholdPct%", "Likidite eşiği · %$thresholdPct"), color = Fm.text)
                    androidx.compose.material3.Slider(value = thresholdPct.toFloat(), onValueChange = { thresholdPct = it.roundToInt() }, valueRange = 5f..100f)
                }
            }
        }
        st.message?.takeIf { !st.synced && it != "Paused" }?.let { ErrorBanner(it, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) }
        st.notice?.let { ErrorBanner(it, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) }
        ChartWithPanel("heatmap", !full, Modifier.weight(1f).fillMaxWidth(), chart = {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LiveHeatmap(sess, vp, st, mode, overlays, palette, threshold, style, haptics)
                    IconButton(onClick = { onFullscreen(!fullscreen) }, modifier = Modifier.align(Alignment.TopEnd).padding(end = 58.dp)) {
                        Icon(if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, tr("Full screen", "Tam ekran"), tint = Color.White.copy(alpha = 0.8f))
                    }
                }
                if (4 in overlays) {
                    val cvd = rememberPanelHeight("heatmap.cvd", 64.dp, 36.dp, 320.dp)
                    DragHandle(onDrag = { cvd.drag(-it) }, onDragEnd = cvd::save, onDoubleTap = cvd::reset, height = 10.dp)
                    CvdPanel(sess, vp, Modifier.fillMaxWidth().height(cvd.value))
                }
            }
        }) { BottomPanel(sess, st, ticker, Modifier.fillMaxSize()) }
    }
}
