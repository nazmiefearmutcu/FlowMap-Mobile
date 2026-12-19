package com.nazmiefearmutcu.flowmap.mobile.data.pro

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Http
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.OiPoint
import com.nazmiefearmutcu.flowmap.mobile.data.Trade
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.data.stream.BinanceStreams
import com.nazmiefearmutcu.flowmap.mobile.data.stream.BybitStreams
import com.nazmiefearmutcu.flowmap.mobile.data.stream.StreamEvent
import com.nazmiefearmutcu.flowmap.mobile.data.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * One-second candles of a perpetual, built on the phone from the venue's own trades: no venue
 * serves 1 s klines for futures. History comes from the latest trades (Binance pages further back
 * by trade id as the user scrolls), then every trade from the live stream updates its second.
 * A second without trades repeats the previous close with zero volume, as exchanges draw it.
 */
class SecondFeed(val venue: Venue, override val symbol: String) : ChartFeed {
    override val interval: Interval = Interval.S1
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    /** Second (ms) → candle, unfilled; [build] fills quiet seconds. */
    private val seconds = java.util.TreeMap<Long, Candle>()
    private var oldestAggId = Long.MAX_VALUE
    private val _state = MutableStateFlow(ProData())
    override val state: StateFlow<ProData> = _state.asStateFlow()
    override val oi: StateFlow<List<OiPoint>> = MutableStateFlow(emptyList())
    private var job: Job? = null
    @Volatile private var dirty = false
    private var version = 0L
    @Volatile private var historyLoaded = false

    override fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            launch { if (!historyLoaded) loadInitial() }
            launch {
                val flow = if (venue == Venue.BINANCE) BinanceStreams.aggTrades(symbol) else BybitStreams.trades(symbol)
                flow.collect { ev ->
                    when (ev) {
                        is StreamEvent.Trades -> synchronized(lock) { ev.list.forEach { add(it) }; dirty = true }
                        is StreamEvent.Status -> _state.update { it.copy(live = ev.connected) }
                        else -> Unit
                    }
                }
            }
            launch {
                while (isActive) {
                    delay(200)
                    // Also tick once a second so a quiet market still moves the latest bar on.
                    if (dirty || System.currentTimeMillis() / 1000 != lastPublishedSecond) { dirty = false; publish() }
                }
            }
        }
    }

    @Volatile private var lastPublishedSecond = 0L

    override fun pause() {
        job?.cancel()
        job = null
        _state.update { it.copy(live = false) }
    }

    override fun stop() = scope.cancel()

    private fun add(t: Trade, older: Boolean = false) {
        val s = Math.floorDiv(t.t, 1000L) * 1000L
        val q = t.price * t.qty
        val c = seconds[s]
        seconds[s] = if (c == null) {
            Candle(s, t.price, t.price, t.price, t.price, t.qty, q, if (t.buyerIsTaker) q else 0.0)
        } else {
            c.copy(o = if (older) t.price else c.o, h = maxOf(c.h, t.price), l = minOf(c.l, t.price),
                c = if (older) c.c else t.price, volume = c.volume + t.qty, quoteVolume = c.quoteVolume + q,
                takerBuyQuote = c.takerBuyQuote + if (t.buyerIsTaker) q else 0.0)
        }
        // Only roll the live buffer when history cannot be paged. Evicting the oldest
        // Binance second would make the trade-id cursor skip the evicted range.
        if (venue == Venue.BYBIT && seconds.size > 21_600) seconds.pollFirstEntry()
    }

    private suspend fun loadInitial() {
        try {
            val trades = if (venue == Venue.BINANCE) binanceTrades(null) else bybitTrades()
            synchronized(lock) { trades.forEach { add(it) } }
            historyLoaded = true
            _state.update { it.copy(loading = false, error = null, reachedStart = venue != Venue.BINANCE) }
            dirty = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = e.userMessage()) }
        }
    }

    override fun loadOlder() {
        val before = synchronized(lock) {
            val st = _state.value
            if (venue != Venue.BINANCE || !historyLoaded || st.loadingOlder || st.reachedStart || oldestAggId == Long.MAX_VALUE) return
            _state.update { it.copy(loadingOlder = true, historyError = null) }
            oldestAggId
        }
        scope.launch {
            try {
                val from = (before - 1000).coerceAtLeast(0)
                val trades = binanceTrades(from, before)
                synchronized(lock) {
                    // Walk backward so a split second keeps its original close.
                    trades.asReversed().forEach { add(it, older = true) }
                    publish { it.copy(loadingOlder = false, reachedStart = trades.isEmpty() || from == 0L) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingOlder = false, historyError = e.userMessage()) }
            }
        }
    }

    /** Binance aggregated trades: the latest 1000, or 1000 from [fromId]. */
    private suspend fun binanceTrades(fromId: Long?, before: Long = Long.MAX_VALUE): List<Trade> {
        val url = "https://fapi.binance.com/fapi/v1/aggTrades?symbol=$symbol&limit=1000" + (fromId?.let { "&fromId=$it" } ?: "")
        val a = JSONArray(Http.get(url))
        val out = ArrayList<Trade>(a.length())
        var oldest = before
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val id = o.getLong("a")
            if (id >= before) continue
            oldest = minOf(oldest, id)
            out += Trade(o.getLong("T"), o.getString("p").toDouble(), o.getString("q").toDouble(), !o.getBoolean("m"))
        }
        synchronized(lock) { oldestAggId = minOf(oldestAggId, oldest) }
        return out
    }

    /** Bybit's latest 1000 public trades (Bybit serves no older trades without a key). */
    private suspend fun bybitTrades(): List<Trade> {
        val o = JSONObject(Http.get("https://api.bybit.com/v5/market/recent-trade?category=linear&symbol=$symbol&limit=1000"))
        val list = o.getJSONObject("result").getJSONArray("list")
        return List(list.length()) { i ->
            list.getJSONObject(i).let { Trade(it.getString("time").toLong(), it.getString("price").toDouble(), it.getString("size").toDouble(), it.getString("side") == "Buy") }
        }
    }

    /** Keep real trade seconds, and bound padding so sparse pages cannot allocate
     * hundreds of thousands of synthetic bars. Fill from the live edge backwards. Lock held. */
    private fun build(now: Long): List<Candle> {
        val out = ArrayList<Candle>(seconds.size)
        var next = Math.floorDiv(now, 1000L) * 1000L + 1000L
        var padding = (30_000 - seconds.size).coerceAtLeast(0)
        for ((t, c) in seconds.descendingMap()) {
            if (next - t in 2_000L..300_000L) {
                var q = next - 1000L
                while (q > t && padding > 0) {
                    out += Candle(q, c.c, c.c, c.c, c.c, 0.0, 0.0, 0.0)
                    q -= 1000L
                    padding--
                }
            }
            out += c
            next = t
        }
        out.reverse()
        return out
    }

    private fun publish(transform: (ProData) -> ProData = { it }) = synchronized(lock) {
        val now = System.currentTimeMillis()
        lastPublishedSecond = now / 1000
        val list = build(now)
        version++
        _state.update { transform(it).copy(candles = list, version = version, loading = !historyLoaded && list.isEmpty()) }
    }

    companion object {
        /** Label for the venue note under the chart. */
        val note: String get() = tr("1 s candles are built on this phone from the venue's trades.", "1 sn mumlar bu telefonda borsanın işlemlerinden oluşturulur.")
    }
}
