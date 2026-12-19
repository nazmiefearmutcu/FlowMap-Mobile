package com.nazmiefearmutcu.flowmap.mobile.data.stocks

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.OiPoint
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ChartFeed
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProData
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProFeed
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

/** Latest quote of each stock seen by any feed, so headers and alerts share one copy. */
object StockQuotes {
    private val flows = java.util.concurrent.ConcurrentHashMap<String, MutableStateFlow<StockQuote?>>()
    fun flow(ticker: String): MutableStateFlow<StockQuote?> = flows.getOrPut(ticker) { MutableStateFlow(null) }

    /** Stores [q], keeping a newer pre-market/after-hours price already known (feeds of coarser bars see it later). */
    fun put(ticker: String, q: StockQuote) {
        val f = flow(ticker)
        val old = f.value
        val keepOld = old != null && old.hasExt && old.extTime > q.marketTime && (!q.hasExt || old.extTime > q.extTime)
        f.value = if (keepOld) q.copy(extPrice = old!!.extPrice, extTime = old.extTime, extState = old.extState) else q
    }
}

/**
 * Candles of a US stock for the Pro and Simple charts: a first window of history, older windows as
 * the user scrolls back (as far as Yahoo keeps each interval), and the newest bars re-polled every
 * 5 s while the market is open (every minute when it is closed).
 */
class StockFeed(val ticker: String, requested: Interval, val extended: Boolean = false) : ChartFeed {
    override val symbol: String = STOCK_PREFIX + ticker
    override val interval: Interval = YahooStocks.nearest(requested)
    private val session = UsSessionTime(interval.ms, extended)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private var candles = ArrayList<Candle>()
    private val _state = MutableStateFlow(ProData())
    override val state: StateFlow<ProData> = _state.asStateFlow()
    override val oi: StateFlow<List<OiPoint>> = MutableStateFlow(emptyList())
    val quote: StateFlow<StockQuote?> = StockQuotes.flow(ticker)
    private var job: Job? = null
    private var olderJob: Job? = null
    @Volatile private var historyLoaded = false
    private var version = 0L
    private val intraday = interval.ms < Interval.D1.ms

    override fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            if (!historyLoaded) loadInitial()
            while (isActive) {
                val open = quote.value?.state?.let { it != MarketState.CLOSED } ?: false
                delay(if (open) 5_000 else 60_000)
                refresh()
            }
        }
    }

    override fun pause() { job?.cancel(); job = null; _state.update { it.copy(live = false) } }
    override fun stop() = scope.cancel()

    private fun initialFrom(now: Long): Long? = when (interval) {
        Interval.M1 -> now - 5 * 86_400_000L
        Interval.M5 -> now - 30 * 86_400_000L
        Interval.M15, Interval.M30 -> now - 59 * 86_400_000L
        Interval.H1 -> now - 400 * 86_400_000L
        else -> null // daily and longer: the whole history in one request
    }

    private suspend fun loadInitial() {
        try {
            val now = System.currentTimeMillis()
            val from = initialFrom(now)
            // Yahoo silently resamples range=max to monthly bars, even for daily requests.
            val (q, list) = YahooStocks.chart(ticker, interval, from ?: 0L, now, prePost = extended)
            quote(q)
            synchronized(lock) { candles = ProFeed.merge(candles, keep(list)) }
            historyLoaded = true
            _state.update { it.copy(loading = false, error = null, live = true, reachedStart = from == null) }
            publish()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = tr("$ticker chart unavailable: ${e.userMessage()}", "$ticker grafiği alınamadı: ${e.userMessage()}")) }
        }
    }

    /** Drops bars the session axis does not show (e.g. after-hours prints past 19:00). */
    private fun keep(list: List<Candle>) = if (intraday && com.nazmiefearmutcu.flowmap.mobile.data.Market.forTicker(ticker).us) list.filter { session.inSession(it.t) } else list

    private fun quote(q: StockQuote) = StockQuotes.put(ticker, q)

    private suspend fun refresh() {
        if (!historyLoaded) return loadInitial()
        try {
            val last = synchronized(lock) { candles.lastOrNull()?.t } ?: return loadInitial()
            val now = System.currentTimeMillis()
            val from = if (intraday) last - 2 * interval.ms else last - 40 * 86_400_000L
            val (q, list) = YahooStocks.chart(ticker, interval, from, now, prePost = extended)
            quote(q)
            synchronized(lock) { candles = ProFeed.merge(candles, keep(list)) }
            _state.update { it.copy(live = true, error = null) }
            publish()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(live = false) }
        }
    }

    override fun loadOlder() {
        val st = _state.value
        if (st.loading || st.loadingOlder || st.reachedStart || olderJob?.isActive == true) return
        val first = synchronized(lock) { candles.firstOrNull()?.t } ?: return
        val now = System.currentTimeMillis()
        val floor = now - YahooStocks.maxHistoryMs(interval)
        val from = maxOf(floor, first - YahooStocks.maxSpanPerRequestMs(interval))
        if (from >= first - interval.ms) { _state.update { it.copy(reachedStart = true) }; return }
        _state.update { it.copy(loadingOlder = true, historyError = null) }
        olderJob = scope.launch {
            try {
                val (_, list) = YahooStocks.chart(ticker, interval, from, first - 1, prePost = extended)
                val older = keep(list).filter { it.t < first }
                synchronized(lock) { candles = ProFeed.merge(candles, older) }
                _state.update { it.copy(loadingOlder = false, reachedStart = older.isEmpty() || from <= floor) }
                publish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingOlder = false, historyError = e.userMessage()) }
            }
        }
    }

    private fun publish() {
        synchronized(lock) {
            version++
            val v = version
            val snap = ArrayList(candles)
            _state.update { it.copy(candles = snap, version = v) }
        }
    }
}

/** Polls a stock's quote for headers and alerts: every 5 s while the market is open, every 30 s otherwise. */
class StockQuoteFeed(val ticker: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val quote: StateFlow<StockQuote?> = StockQuotes.flow(ticker)
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                try {
                    val (q, _) = YahooStocks.chart(ticker, Interval.M5, null, null, range = "1d", prePost = true)
                    StockQuotes.put(ticker, q)
                    _error.value = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _error.value = e.userMessage()
                }
                val open = quote.value?.state?.let { it != MarketState.CLOSED } ?: false
                delay(if (open) 5_000 else 30_000)
            }
        }
    }

    fun pause() { job?.cancel(); job = null }
    fun stop() = scope.cancel()
}
