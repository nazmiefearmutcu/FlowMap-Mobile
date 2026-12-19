package com.nazmiefearmutcu.flowmap.mobile.ui.screens.chart

import com.nazmiefearmutcu.flowmap.mobile.data.stocks.YahooStocks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ChartFeed
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProFeed
import com.nazmiefearmutcu.flowmap.mobile.data.pro.SecondFeed
import com.nazmiefearmutcu.flowmap.mobile.data.pro.TickerFeed
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.STOCK_PREFIX
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockFeed
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.StockQuoteFeed
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.isStock
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.stockTicker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Periods of the simple chart and the candle interval each one uses. */
enum class SimplePeriod(private val labelEn: String, val interval: Interval, val spanMs: Long?) {
    D1("1D", Interval.M5, 86_400_000L),
    W1("1W", Interval.H1, 7 * 86_400_000L),
    M1("1M", Interval.H4, 30 * 86_400_000L),
    M3("3M", Interval.D1, 91 * 86_400_000L),
    Y1("1Y", Interval.D1, 365 * 86_400_000L),
    ALL("All", Interval.W1, null);


    val label: String get() = com.nazmiefearmutcu.flowmap.mobile.core.tr(labelEn, when (this) { D1 -> "1G"; W1 -> "1H"; M1 -> "1A"; M3 -> "3A"; Y1 -> "1Y"; ALL -> "Tümü" })
}

/**
 * Feeds of the Chart tab's technical and simple views: candles of the chosen interval (kept for the
 * most recent markets/intervals), the 24 h ticker or stock quote, and compared symbols. The market is
 * either a perpetual ("BTCUSDT") or a US stock ("US:SNDK"). Everything pauses in the background.
 */
class ProChartViewModel : ViewModel() {
    private val _market = MutableStateFlow(currentMarket())
    /** (venue, symbol); a stock's symbol carries the "US:" prefix and the venue is ignored. */
    val market: StateFlow<Pair<Venue, String>> = _market.asStateFlow()

    private val _feed = MutableStateFlow<ChartFeed?>(null)
    val feed: StateFlow<ChartFeed?> = _feed.asStateFlow()

    private val _ticker = MutableStateFlow<TickerFeed?>(null)
    val ticker: StateFlow<TickerFeed?> = _ticker.asStateFlow()

    private val _stockQuote = MutableStateFlow<StockQuoteFeed?>(null)
    val stockQuote: StateFlow<StockQuoteFeed?> = _stockQuote.asStateFlow()

    private val _compare = MutableStateFlow<List<ChartFeed>>(emptyList())
    val compare: StateFlow<List<ChartFeed>> = _compare.asStateFlow()

    private val _simplePeriod = MutableStateFlow(SimplePeriod.D1)
    val simplePeriod: StateFlow<SimplePeriod> = _simplePeriod.asStateFlow()
    private val _simple = MutableStateFlow<ChartFeed?>(null)
    val simple: StateFlow<ChartFeed?> = _simple.asStateFlow()

    /** Which views are on screen; feeds of hidden views stay paused. */
    private val _proVisible = MutableStateFlow(false)
    private val _simpleVisible = MutableStateFlow(false)

    private val cache = LinkedHashMap<String, ChartFeed>()

    private fun currentMarket(): Pair<Venue, String> {
        val s = AppGraph.settings
        val v = s.venue.value.let { if (it in AppGraph.blocked.value) it.other else it }
        return v to (s.stock.value?.let { STOCK_PREFIX + it } ?: s.symbol.value)
    }

    init {
        val s = AppGraph.settings
        viewModelScope.launch {
            combine(s.symbol, s.venue, AppGraph.blocked, s.stock) { sym, v, blocked, stock ->
                (if (v in blocked) v.other else v) to (stock?.let { STOCK_PREFIX + it } ?: sym)
            }
                .distinctUntilChanged()
                .collect { m -> _market.value = m; switchTicker(m) }
        }
        viewModelScope.launch {
            combine(_market, AppGraph.pro.settings.map { it.interval to it.extendedHours }.distinctUntilChanged(), _proVisible) { m, ie, vis -> Triple(m, ie, vis) }
                .distinctUntilChanged()
                .collect { (m, ie, vis) -> switchFeed(m.first, m.second, ie.first, vis, ie.second) }
        }
        viewModelScope.launch {
            combine(_market, AppGraph.pro.settings.map { it.compare to it.interval }.distinctUntilChanged(), _proVisible) { m, ci, vis -> Triple(m, ci, vis) }
                .collect { (m, ci, vis) -> switchCompare(m.first, if (isStock(m.second)) emptyList() else ci.first, ci.second, vis) }
        }
        viewModelScope.launch {
            combine(_market, _simplePeriod, _simpleVisible, AppGraph.pro.settings.map { it.extendedHours }.distinctUntilChanged()) { m, p, vis, ext -> listOf(m, p, vis, ext) }
                .distinctUntilChanged()
                .collect { l ->
                    @Suppress("UNCHECKED_CAST") val m = l[0] as Pair<Venue, String>
                    switchSimple(m.first, m.second, l[1] as SimplePeriod, l[2] as Boolean, l[3] as Boolean)
                }
        }
        viewModelScope.launch {
            AppGraph.foreground.collect { fg ->
                val active = listOfNotNull(_feed.value?.takeIf { _proVisible.value }, _simple.value?.takeIf { _simpleVisible.value }) + (if (_proVisible.value) _compare.value else emptyList())
                active.forEach { if (fg) it.start() else it.pause() }
                _ticker.value?.let { if (fg) it.start() else it.pause() }
                _stockQuote.value?.let { if (fg) it.start() else it.pause() }
            }
        }
        // Open-interest history is fetched only while the OI pane is shown.
        viewModelScope.launch {
            combine(_feed, AppGraph.pro.settings.map { s -> s.panes.any { it.id == "OI" } }.distinctUntilChanged()) { f, want -> f to want }
                .collect { (f, want) -> if (want) f?.ensureOi() }
        }
    }

    fun setProVisible(v: Boolean) { _proVisible.value = v }
    fun setSimpleVisible(v: Boolean) { _simpleVisible.value = v }
    fun setSimplePeriod(p: SimplePeriod) { _simplePeriod.value = p }

    private fun key(v: Venue, sym: String, iv: Interval, ext: Boolean) = if (isStock(sym)) "$sym|$iv|$ext" else "$v|$sym|$iv"

    private fun obtain(v: Venue, sym: String, iv: Interval, ext: Boolean): ChartFeed {
        val k = key(v, sym, iv, ext)
        val f = cache.remove(k) ?: when {
            isStock(sym) -> StockFeed(stockTicker(sym), YahooStocks.nearest(iv), ext)
            iv == Interval.S1 -> SecondFeed(v, sym)
            else -> ProFeed(v, sym, iv)
        }
        cache[k] = f
        while (cache.size > KEEP) {
            val oldest = cache.keys.first()
            val dropped = cache.remove(oldest)
            if (dropped != null && dropped !== _feed.value && dropped !== _simple.value && dropped !in _compare.value) dropped.stop()
        }
        return f
    }

    private fun switchFeed(v: Venue, sym: String, iv: Interval, visible: Boolean, ext: Boolean) {
        val next = obtain(v, sym, iv, ext)
        val prev = _feed.value
        if (prev !== next && prev !== _simple.value) prev?.pause()
        _feed.value = next
        if (visible && AppGraph.foreground.value) next.start() else if (next !== _simple.value) next.pause()
    }

    private fun switchSimple(v: Venue, sym: String, p: SimplePeriod, visible: Boolean, ext: Boolean) {
        val next = obtain(v, sym, p.interval, ext)
        val prev = _simple.value
        if (prev !== next && prev !== _feed.value) prev?.pause()
        _simple.value = next
        if (visible && AppGraph.foreground.value) next.start() else if (next !== _feed.value) next.pause()
    }

    private fun switchCompare(v: Venue, symbols: List<String>, iv: Interval, visible: Boolean) {
        val old = _compare.value
        val next = symbols.take(3).map { s ->
            old.firstOrNull { it.symbol == s && it.interval == iv && when (it) {
                is ProFeed -> it.venue == v
                is SecondFeed -> it.venue == v
                else -> false
            } } ?: if (iv == Interval.S1) SecondFeed(v, s) else ProFeed(v, s, iv)
        }
        old.filter { it !in next }.forEach { it.stop() }
        _compare.value = next
        next.forEach { if (visible && AppGraph.foreground.value) it.start() else it.pause() }
    }

    private fun switchTicker(m: Pair<Venue, String>) {
        if (isStock(m.second)) {
            _ticker.value?.stop(); _ticker.value = null
            val t = stockTicker(m.second)
            if (_stockQuote.value?.ticker == t) return
            _stockQuote.value?.stop()
            val q = StockQuoteFeed(t)
            _stockQuote.value = q
            if (AppGraph.foreground.value) q.start()
            return
        }
        _stockQuote.value?.stop(); _stockQuote.value = null
        val cur = _ticker.value
        if (cur != null && cur.venue == m.first && cur.symbol == m.second) return
        cur?.stop()
        val t = TickerFeed(m.first, m.second)
        _ticker.value = t
        if (AppGraph.foreground.value) t.start()
    }

    override fun onCleared() {
        cache.values.forEach { it.stop() }
        _compare.value.forEach { it.stop() }
        _ticker.value?.stop()
        _stockQuote.value?.stop()
    }

    companion object { const val KEEP = 4 }
}
