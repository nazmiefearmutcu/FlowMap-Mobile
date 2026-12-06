package com.nazmiefearmutcu.flowmap.mobile.data

import android.content.Context
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertNotifier
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertStore
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertWorker
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.MarketApi
import com.nazmiefearmutcu.flowmap.mobile.data.pro.ProPrefs
import com.nazmiefearmutcu.flowmap.mobile.ui.pro.DrawingStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.Venues
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiquidationHub
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Process-wide singletons. Initialised once from [com.nazmiefearmutcu.flowmap.mobile.FlowMapApp]. */
object AppGraph {
    lateinit var settings: Settings
        private set
    lateinit var app: Context
        private set
    val liquidations = LiquidationHub()
    /** Every liquidation the phone has recorded or downloaded (real events only). */
    val archive: com.nazmiefearmutcu.flowmap.mobile.data.live.LiquidationArchive by lazy { com.nazmiefearmutcu.flowmap.mobile.data.live.LiquidationArchive(app) }
    /** Live 24 h tickers for Home and Markets. */
    val tickerHub = com.nazmiefearmutcu.flowmap.mobile.data.live.TickerHub()

    /** Technical-chart preferences, drawings and price alerts. */
    val pro: ProPrefs by lazy { ProPrefs(settings.prefs) }
    val drawings: DrawingStore by lazy { DrawingStore(settings.prefs) }
    val alerts: AlertStore by lazy { AlertStore(settings.prefs) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var alertJob: Job? = null

    private val _blocked = MutableStateFlow<Set<Venue>>(emptySet())
    /** Venues that refused this device's region; requests fall back to the other venue. */
    val blocked: StateFlow<Set<Venue>> = _blocked.asStateFlow()

    private val _foreground = MutableStateFlow(false)
    /** True while the app is visible; live streams pause in the background to save battery and data. */
    val foreground: StateFlow<Boolean> = _foreground.asStateFlow()

    fun init(context: Context) {
        if (!::app.isInitialized) app = context.applicationContext
        if (!::settings.isInitialized) settings = Settings(context.applicationContext)
        if (liquidations.archive == null) liquidations.archive = archive
    }

    /** Checks price alerts every 10 s while the app is visible (a background job covers the rest). */
    private fun runAlertMonitor(visible: Boolean) {
        alertJob?.cancel()
        if (!visible) {
            if (alerts.items.value.any { it.enabled }) AlertWorker.schedule(app) else AlertWorker.cancel(app)
            return
        }
        alertJob = scope.launch {
            while (isActive) {
                checkAlerts(maxAgeMs = 8_000)
                delay(10_000)
            }
        }
    }

    /** One evaluation pass over every enabled alert; notifies for those that fire. */
    suspend fun checkAlerts(maxAgeMs: Long) {
        val active = alerts.items.value.filter { it.enabled }
        if (active.isEmpty()) return
        val map = HashMap<Pair<Venue, String>, Ticker>()
        val (stocks, perps) = active.partition { com.nazmiefearmutcu.flowmap.mobile.data.stocks.isStock(it.symbol) }
        for (v in perps.map { it.venue }.distinct()) {
            try { tickers(v, maxAgeMs).forEach { map[v to it.symbol] = it } } catch (_: Exception) {}
        }
        // Stocks: one quote per ticker, presented as a ticker so the same rules apply.
        for (a in stocks.distinctBy { it.symbol }) {
            try {
                val t = com.nazmiefearmutcu.flowmap.mobile.data.stocks.stockTicker(a.symbol)
                val (q, _) = com.nazmiefearmutcu.flowmap.mobile.data.stocks.YahooStocks.chart(t, Interval.M5, null, null, range = "1d", prePost = true)
                // Price alerts follow pre-market and after-hours trades too.
                val tk = Ticker(a.venue, a.symbol, q.latest, q.changePct, q.volume * q.price, q.dayHigh, q.dayLow)
                stocks.filter { it.symbol == a.symbol }.forEach { map[it.venue to it.symbol] = tk }
            } catch (_: Exception) {}
        }
        for (a in alerts.evaluate(map)) AlertNotifier.notify(app, a, map[a.venue to a.symbol])
    }

    /** Suspends while the app is in the background; polling loops call it before each request. */
    suspend fun awaitForeground() {
        foreground.first { it }
    }

    fun setForeground(visible: Boolean) {
        _foreground.value = visible
        if (visible) liquidations.start() else liquidations.stop()
        runAlertMonitor(visible)
    }

    fun markBlocked(v: Venue) {
        _blocked.value = _blocked.value + v
    }

    /**
     * Runs [block] on [preferred]; if that venue blocks the region, retries on the other venue and
     * remembers the block. Returns the venue that actually answered.
     */
    suspend fun <T> withVenue(preferred: Venue, block: suspend (MarketApi) -> T): Pair<Venue, T> {
        val first = if (preferred in _blocked.value) preferred.other else preferred
        return try {
            first to block(Venues.api(first))
        } catch (e: HttpError) {
            if (!e.isRegionBlock) throw e
            _blocked.value = _blocked.value + first
            first.other to block(Venues.api(first.other))
        }
    }

    @Volatile private var underlyings: Pair<Long, Map<String, String>>? = null
    private val underlyingLock = Mutex()

    /**
     * Binance's underlying type of each non-coin perpetual ("EQUITY" for SNDKUSDT, TSLAUSDT …),
     * cached for a day; null when Binance cannot be reached.
     */
    suspend fun nonCoinPerps(): Map<String, String>? = underlyingLock.withLock {
        underlyings?.takeIf { System.currentTimeMillis() - it.first < 86_400_000L }?.let { return it.second }
        return try {
            val m = com.nazmiefearmutcu.flowmap.mobile.data.exchange.BinanceParse.nonCoinUnderlyings(Http.get("https://fapi.binance.com/fapi/v1/exchangeInfo"))
            underlyings = System.currentTimeMillis() to m
            m
        } catch (e: Exception) {
            underlyings?.second
        }
    }

    private val tickerMutexes = Venue.entries.associateWith { Mutex() }
    private val tickerCache = java.util.concurrent.ConcurrentHashMap<Venue, Pair<Long, List<Ticker>>>()

    /** 24 h tickers with a 15-second cache. One lock per venue, so the two venues load in parallel. */
    suspend fun tickers(venue: Venue, maxAgeMs: Long = 15_000): List<Ticker> = tickerMutexes.getValue(venue).withLock {
        val hit = tickerCache[venue]
        if (hit != null && System.currentTimeMillis() - hit.first < maxAgeMs) return hit.second
        val fresh = Venues.api(venue).tickers()
        tickerCache[venue] = System.currentTimeMillis() to fresh
        fresh
    }
}
