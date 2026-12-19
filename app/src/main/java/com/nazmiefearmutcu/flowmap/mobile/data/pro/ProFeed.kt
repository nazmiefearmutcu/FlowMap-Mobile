package com.nazmiefearmutcu.flowmap.mobile.data.pro

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.OiPoint
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.MarketApi
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.Venues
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

data class ProData(
    val candles: List<Candle> = emptyList(),
    val loading: Boolean = true,
    val loadingOlder: Boolean = false,
    /** True once a request before the first candle came back empty: the listing date is reached. */
    val reachedStart: Boolean = false,
    val error: String? = null,
    val historyError: String? = null,
    val live: Boolean = false,
    val version: Long = 0L,
)

/** Candles behind a chart: perpetual futures ([ProFeed]) or US stocks ([StockFeed]). */
interface ChartFeed {
    val symbol: String
    val interval: Interval
    val state: StateFlow<ProData>
    val oi: StateFlow<List<OiPoint>>
    fun start()
    fun pause()
    fun stop()
    fun loadOlder()
    fun ensureOi(force: Boolean = false) {}
}

/**
 * Candles of one market and interval for the technical chart: a first page of history, older pages
 * on demand as the user scrolls back, and the newest candle kept current from the venue's kline
 * stream. Intervals a venue does not serve (Bybit 8h and 3d) are folded from a shorter one.
 */
class ProFeed(val venue: Venue, override val symbol: String, override val interval: Interval) : ChartFeed {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private var candles = ArrayList<Candle>()
    private val api: MarketApi get() = Venues.api(venue)
    private val native = interval.native(venue)
    private val streamInterval = if (native) interval else interval.aggregateFrom
    /** Last streamed base candle, to fold only its change into an aggregated candle. */
    private var lastBase: Candle? = null

    private val _state = MutableStateFlow(ProData())
    override val state: StateFlow<ProData> = _state.asStateFlow()

    private val _oi = MutableStateFlow<List<OiPoint>>(emptyList())
    /** Open-interest history for the loaded range (requested by the OI pane). */
    override val oi: StateFlow<List<OiPoint>> = _oi.asStateFlow()
    private var oiJob: Job? = null

    private var job: Job? = null
    @Volatile private var dirty = false
    private var version = 0L
    private var streamWasDown = false
    /** True once the first page of history has loaded; streamed candles alone do not count. */
    @Volatile private var historyLoaded = false

    override fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            launch { if (!historyLoaded) loadInitial() else refreshRecent() }
            launch {
                val code = streamInterval.code(venue)
                val flow = if (venue == Venue.BINANCE) BinanceStreams.klines(symbol, code) else BybitStreams.klines(symbol, code)
                flow.collect { ev -> onEvent(ev) }
            }
            launch {
                while (isActive) {
                    delay(250)
                    if (dirty) { dirty = false; publish() }
                }
            }
        }
    }

    override fun pause() {
        job?.cancel()
        job = null
        _state.update { it.copy(live = false) }
    }

    override fun stop() = scope.cancel()

    private suspend fun fetch(start: Long, end: Long): List<Candle> {
        if (native) return api.candles(symbol, interval, start, end)
        val base = api.candles(symbol, interval.aggregateFrom, start, end)
        return aggregate(base, interval)
    }

    private suspend fun page(end: Long): List<Candle> {
        val rows = api.candlesEndingAt(symbol, streamInterval, end, PAGE)
        return historyPage(rows, end, interval, native)
    }

    private suspend fun loadInitial() {
        try {
            val list = page(System.currentTimeMillis())
            synchronized(lock) {
                candles = merge(candles, list)
                historyLoaded = true
                publish { it.copy(loading = false, error = null) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = tr("Candles unavailable: ${e.userMessage()}", "Mumlar alınamadı: ${e.userMessage()}")) }
        }
    }

    /** After a pause or a stream outage: re-fetch from the newest candle held so nothing is missed. */
    private suspend fun refreshRecent() {
        val from = synchronized(lock) { candles.lastOrNull()?.t }
        if (from == null || !historyLoaded) return loadInitial()
        try {
            val list = fetch(from, System.currentTimeMillis())
            synchronized(lock) { candles = merge(candles, list) }
            publish()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** Loads the page of candles before the first one held. Safe to call repeatedly. */
    override fun loadOlder() {
        val first = synchronized(lock) {
            val st = _state.value
            if (!historyLoaded || st.loadingOlder || st.reachedStart) return
            val t = candles.firstOrNull()?.t ?: return
            _state.update { it.copy(loadingOlder = true, historyError = null) }
            t
        }
        scope.launch {
            try {
                val older = page(first - 1)
                synchronized(lock) {
                    // A concurrent refresh may have filled part of the gap. Never replace live bars.
                    val boundary = candles.first().t
                    candles.addAll(0, older.takeWhile { it.t < boundary })
                    publish { it.copy(loadingOlder = false, reachedStart = older.isEmpty()) }
                }
                if (older.isNotEmpty() && _oi.value.isNotEmpty() && first > System.currentTimeMillis() - 2000 * api.statInterval(interval).ms) ensureOi(force = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingOlder = false, historyError = tr("Older candles unavailable: ${e.userMessage()}", "Eski mumlar alınamadı: ${e.userMessage()}")) }
            }
        }
    }

    /** Loads open-interest history covering the candles held (venues keep a limited window). */
    override fun ensureOi(force: Boolean) {
        if (!force && (_oi.value.isNotEmpty() || oiJob?.isActive == true)) return
        oiJob = scope.launch {
            try {
                val now = System.currentTimeMillis()
                val from = synchronized(lock) { candles.firstOrNull()?.t } ?: (now - PAGE * interval.ms)
                val stat = api.statInterval(interval)
                // Keep the request bounded: at most 2000 statistic periods back.
                val start = maxOf(from, now - 2000 * stat.ms)
                _oi.value = api.openInterest(symbol, interval, start, now)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun onEvent(ev: StreamEvent) {
        when (ev) {
            is StreamEvent.Kline -> synchronized(lock) {
                val k = ev.candle
                if (native) {
                    val last = candles.lastOrNull()
                    when {
                        last == null -> candles.add(k)
                        k.t == last.t -> candles[candles.size - 1] = k
                        k.t > last.t -> candles.add(k)
                        else -> { val i = candles.indexOfLast { it.t == k.t }; if (i >= 0) candles[i] = k }
                    }
                } else {
                    foldAggregated(k)
                }
                dirty = true
            }
            is StreamEvent.Status -> if (!ev.connected) {
                streamWasDown = true
                _state.update { it.copy(live = false) }
            } else {
                _state.update { it.copy(live = true) }
                if (streamWasDown) { streamWasDown = false; scope.launch { refreshRecent() } }
            }
            else -> Unit
        }
    }

    /** Lock held. Folds a streamed base candle into the aggregated series. */
    private fun foldAggregated(k: Candle) {
        val prev = lastBase
        lastBase = k
        if (candles.isEmpty()) return
        val same = prev != null && prev.t == k.t
        val dv = if (same) k.volume - prev!!.volume else k.volume
        val dq = if (same) k.quoteVolume - prev!!.quoteVolume else k.quoteVolume
        val bucket = interval.bucket(k.t)
        val last = candles.last()
        if (bucket == last.t) {
            candles[candles.size - 1] = last.copy(h = maxOf(last.h, k.h), l = minOf(last.l, k.l), c = k.c, volume = last.volume + dv, quoteVolume = last.quoteVolume + dq)
        } else if (bucket > last.t) {
            candles.add(Candle(bucket, k.o, k.h, k.l, k.c, k.volume, k.quoteVolume))
        }
    }

    private fun publish(transform: (ProData) -> ProData = { it }) {
        synchronized(lock) {
            version++
            val snapshot = ArrayList(candles)
            val v = version
            _state.update { transform(it).copy(candles = snapshot, version = v) }
        }
    }

    companion object {
        /** Candles per request; roughly one screen of history at default zoom, times ten. */
        const val PAGE = 1000

        /** The cursor is an inclusive end time, never a guessed duration or a calendar year. */
        internal fun historyPage(rows: List<Candle>, end: Long, target: Interval, native: Boolean): List<Candle> {
            val page = rows.filter { it.t <= end }.distinctBy { it.t }.sortedBy { it.t }
            if (native || page.isEmpty()) return page
            val folded = aggregate(page, target)
            // A page can start halfway through a Bybit 8h/3d bar. Request that whole bar
            // on the next page. Keep a lone partial bar at the actual listing.
            return if (folded.size > 1 && folded.first().t < page.first().t) folded.drop(1) else folded
        }

        /** Combines two candle lists by open time; [fresh] wins on conflicts. */
        fun merge(old: List<Candle>, fresh: List<Candle>): ArrayList<Candle> {
            if (old.isEmpty()) return ArrayList(fresh.sortedBy { it.t })
            val m = java.util.TreeMap<Long, Candle>()
            for (c in old) m[c.t] = c
            for (c in fresh) m[c.t] = c
            return ArrayList(m.values)
        }

        /** Folds shorter candles into [target] candles (open of the first, high/low over all, close of the last). */
        fun aggregate(base: List<Candle>, target: Interval): List<Candle> {
            val out = ArrayList<Candle>()
            for (c in base.sortedBy { it.t }) {
                val b = target.bucket(c.t)
                val last = out.lastOrNull()
                if (last != null && last.t == b) {
                    out[out.size - 1] = last.copy(
                        h = maxOf(last.h, c.h), l = minOf(last.l, c.l), c = c.c, volume = last.volume + c.volume,
                        quoteVolume = last.quoteVolume + c.quoteVolume,
                        takerBuyQuote = if (last.takerBuyQuote.isNaN() || c.takerBuyQuote.isNaN()) Double.NaN else last.takerBuyQuote + c.takerBuyQuote,
                    )
                } else {
                    out += c.copy(t = b)
                }
            }
            return out
        }
    }
}

/** Polls one symbol's 24 h statistics, mark price, funding and open interest every few seconds. */
class TickerFeed(val venue: Venue, val symbol: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _ticker = MutableStateFlow<Ticker?>(null)
    val ticker: StateFlow<Ticker?> = _ticker.asStateFlow()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                try { _ticker.value = Venues.api(venue).ticker(symbol) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                delay(3_000)
            }
        }
    }

    fun pause() { job?.cancel(); job = null }
    fun stop() = scope.cancel()
}
