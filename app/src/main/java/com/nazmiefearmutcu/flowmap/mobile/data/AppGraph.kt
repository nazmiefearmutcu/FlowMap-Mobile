package com.nazmiefearmutcu.flowmap.mobile.data

import android.content.Context
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.AlertEngine
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.PriceWatchService
import com.nazmiefearmutcu.flowmap.mobile.data.alerts.ReminderStore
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
import kotlinx.coroutines.withContext
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.Venues
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiquidationHub
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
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
    val reminders: ReminderStore by lazy { ReminderStore(settings.prefs) }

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
        if (liquidations.archive == null) { liquidations.archive = archive; followAlerts() }
    }

    /** Checks price alerts at least every 10 s while the app is visible ([PriceWatchService] covers the rest). */
    private fun runAlertMonitor(visible: Boolean) {
        alertJob?.cancel()
        if (visible) alertJob = scope.launch { while (isActive) delay(AlertEngine.check().coerceAtMost(10_000L)) }
    }

    /** Keeps the background watch and its 15-minute safety job running exactly while an alert is on. */
    private fun followAlerts() {
        scope.launch {
            combine(alerts.items, settings.instantAlerts) { l, instant -> l.any { it.enabled } to instant }.distinctUntilChanged().collect { (any, _) ->
                if (any) AlertWorker.schedule(app) else AlertWorker.cancel(app)
                PriceWatchService.sync(app)
            }
        }
    }

    /** Suspends while the app is in the background; polling loops call it before each request. */
    suspend fun awaitForeground() {
        foreground.first { it }
    }

    fun setForeground(visible: Boolean) {
        _foreground.value = visible
        if (visible) liquidations.start() else liquidations.stop()
        runAlertMonitor(visible)
        if (visible) { PriceWatchService.sync(app); scope.launch { com.nazmiefearmutcu.flowmap.mobile.data.alerts.Reminders.restore(app) } }
    }

    fun markBlocked(v: Venue) {
        _blocked.value = _blocked.value + v
    }

    /**
     * Runs [block] on [preferred]; if that venue blocks the region, retries on the other venue and
     * remembers the block. Returns the venue that actually answered. Runs off the main thread, so
     * parsing a long answer never freezes the screen.
     */
    suspend fun <T> withVenue(preferred: Venue, block: suspend (MarketApi) -> T): Pair<Venue, T> = withContext(Dispatchers.Default) {
        val first = if (preferred in _blocked.value) preferred.other else preferred
        try {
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
