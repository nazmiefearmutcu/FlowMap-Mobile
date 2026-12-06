package com.nazmiefearmutcu.flowmap.mobile.ui.screens.liq

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nazmiefearmutcu.flowmap.mobile.core.tr
import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.HlCoinPositions
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.Hyperliquid
import com.nazmiefearmutcu.flowmap.mobile.data.exchange.Okx
import com.nazmiefearmutcu.flowmap.mobile.data.live.LiqSource
import com.nazmiefearmutcu.flowmap.mobile.data.live.liqBase
import com.nazmiefearmutcu.flowmap.mobile.data.stream.BinanceStreams
import com.nazmiefearmutcu.flowmap.mobile.data.stream.BybitStreams
import com.nazmiefearmutcu.flowmap.mobile.data.stream.StreamEvent
import com.nazmiefearmutcu.flowmap.mobile.data.userMessage
import com.nazmiefearmutcu.flowmap.mobile.engine.ObservedLiqField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Window of the liquidation heatmap and its column size. */
enum class TimeRange(private val labelEn: String, private val labelTr: String, val ms: Long, val interval: Interval) {
    H6("6 h", "6 sa", 6 * 3_600_000L, Interval.M1),
    H12("12 h", "12 sa", 12 * 3_600_000L, Interval.M3),
    H24("24 h", "24 sa", 24 * 3_600_000L, Interval.M5),
    D3("3 d", "3 gün", 3 * 86_400_000L, Interval.M15),
    W1("1 w", "1 hf", 7 * 86_400_000L, Interval.H1),
    MO1("1 mo", "1 ay", 30 * 86_400_000L, Interval.H4),
    MO3("3 mo", "3 ay", 90 * 86_400_000L, Interval.H12);

    val label: String get() = tr(labelEn, labelTr)
}

/** "Pair" = one venue's liquidations; "Symbol" = every venue's liquidations of the coin combined. */
enum class Scope { PAIR, SYMBOL }

data class LiqMapUi(
    val symbol: String = "BTCUSDT",
    val venue: Venue = Venue.BINANCE,
    val scope: Scope = Scope.SYMBOL,
    /** The venue whose liquidations "Pair" shows. */
    val source: LiqSource = LiqSource.OKX,
    val range: TimeRange = TimeRange.H24,
    val loading: Boolean = true,
    val error: String? = null,
    val field: ObservedLiqField? = null,
    /** The request (symbol|scope|source|range) [field] answers; views key their state on it. */
    val fieldKey: String = "",
    /** Oldest recorded liquidation of this coin (and source) on the phone, 0 when none. */
    val recordedFrom: Long = 0L,
    val updatedAt: Long = 0L,
    val positions: HlCoinPositions? = null,
    val positionsLoading: Boolean = false,
    val positionsError: String? = null,
)

/**
 * Liq Map: (1) a heatmap of the liquidations venues actually reported, from the phone's archive
 * (Binance, Bybit and OKX live streams plus OKX's 24-hour history), drawn over the venue's candles;
 * (2) a liquidation map of real open positions on Hyperliquid at their exact liquidation prices.
 * Nothing is modelled or estimated.
 */
class LiqMapViewModel : ViewModel() {
    private val settings = AppGraph.settings
    private val _ui = MutableStateFlow(
        LiqMapUi(
            symbol = settings.symbol.value, venue = settings.venue.value,
            scope = Scope.entries.getOrElse(settings.uiInt("liq.scope", Scope.SYMBOL.ordinal)) { Scope.SYMBOL },
            source = LiqSource.entries.getOrElse(settings.uiInt("liq.source", LiqSource.OKX.ordinal)) { LiqSource.OKX },
            range = TimeRange.entries.getOrElse(settings.uiInt("liq.range", TimeRange.H24.ordinal)) { TimeRange.H24 },
        ),
    )
    val ui: StateFlow<LiqMapUi> = _ui.asStateFlow()

    private val _live = MutableStateFlow<Candle?>(null)
    /** The forming candle of the shown interval, streamed live. */
    val live: StateFlow<Candle?> = _live.asStateFlow()
    private var liveJob: Job? = null
    private var liveKey = ""
    private var loadJob: Job? = null
    private var posJob: Job? = null
    private var candles: List<Candle> = emptyList()
    private var candlesKey = ""
    private var candlesAt = 0L
    private val okxSyncedAt = HashMap<String, Long>()

    private fun key(st: LiqMapUi) = "${st.symbol}|${st.scope}|${if (st.scope == Scope.PAIR) st.source.name else "*"}|${st.range}"

    init {
        viewModelScope.launch {
            combine(settings.symbol, settings.venue) { s, v -> s to v }.distinctUntilChanged().collect { (s, v) ->
                _ui.value = _ui.value.copy(symbol = s, venue = v, positions = if (_ui.value.symbol == s) _ui.value.positions else null)
                AppGraph.liquidations.watchBybit(s)
                reload()
            }
        }
        // The archive gains new events every few seconds: redraw every 30 s while on screen.
        viewModelScope.launch {
            while (isActive) {
                delay(30_000)
                if (AppGraph.foreground.value && !_ui.value.loading) reload(silent = true)
            }
        }
    }

    fun setScope(s: Scope) { if (s != _ui.value.scope) { settings.setUiInt("liq.scope", s.ordinal); _ui.value = _ui.value.copy(scope = s); reload() } }
    fun setSource(s: LiqSource) { if (s != _ui.value.source) { settings.setUiInt("liq.source", s.ordinal); _ui.value = _ui.value.copy(source = s); reload() } }
    fun setRange(r: TimeRange) { if (r != _ui.value.range) { settings.setUiInt("liq.range", r.ordinal); _ui.value = _ui.value.copy(range = r); reload() } }

    private fun followLive(venue: Venue, symbol: String, interval: Interval) {
        val k = "$venue|$symbol|$interval"
        if (k == liveKey && liveJob?.isActive == true) return
        liveKey = k
        liveJob?.cancel()
        _live.value = null
        liveJob = viewModelScope.launch {
            val flow = if (venue == Venue.BINANCE) BinanceStreams.klines(symbol, interval.binance) else BybitStreams.klines(symbol, interval.bybit)
            AppGraph.foreground.collectLatest { fg -> if (fg) flow.collect { ev -> if (ev is StreamEvent.Kline) _live.value = ev.candle } }
        }
    }

    fun reload(silent: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val st = _ui.value
            val k = key(st)
            if (!silent) _ui.value = st.copy(loading = true, error = null, field = if (st.fieldKey == k) st.field else null, fieldKey = if (st.fieldKey == k) st.fieldKey else "")
            try {
                val now = System.currentTimeMillis()
                val start = now - st.range.ms
                val iv = st.range.interval
                val ck = "${st.symbol}|${st.venue}|${st.range}"
                if (ck != candlesKey || now - candlesAt > 120_000L) {
                    val (used, cs) = AppGraph.withVenue(st.venue) { it.candles(st.symbol, iv, start, now) }
                    candles = cs; candlesKey = ck; candlesAt = now
                    _ui.value = _ui.value.copy(venue = used)
                    followLive(used, st.symbol, iv)
                }
                val base = liqBase(st.symbol)
                // OKX serves the last 24 hours: fetch what is new at most every 2 minutes.
                val family = Okx.family(st.symbol)
                val needOkx = st.scope == Scope.SYMBOL || st.source == LiqSource.OKX
                if (needOkx && now - (okxSyncedAt[family] ?: 0L) > 120_000L) {
                    runCatching { withContext(Dispatchers.IO) { Okx.sync(AppGraph.archive, family) } }
                    okxSyncedAt[family] = now
                }
                // Gate.io publishes about a year of history: fetch what this window still lacks, a
                // day and a half per pass (newest first); the 30-second refresh fetches the rest.
                if (st.scope == Scope.SYMBOL || st.source == LiqSource.GATE) {
                    try {
                        withContext(Dispatchers.IO) { com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.ensure(AppGraph.archive, com.nazmiefearmutcu.flowmap.mobile.data.exchange.Gate.contract(st.symbol), start, now, maxWindows = 36) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
                val source = if (st.scope == Scope.PAIR) st.source else null
                val (events, recorded) = withContext(Dispatchers.IO) {
                    AppGraph.archive.flush()
                    AppGraph.archive.events(base, start, now, source) to AppGraph.archive.oldest(base, source)
                }
                val field = withContext(Dispatchers.Default) { ObservedLiqField.build(events, candles, start, now, iv.ms) }
                if (key(_ui.value) != k) return@launch
                _ui.value = _ui.value.copy(
                    loading = false, field = field, fieldKey = k, recordedFrom = recorded, updatedAt = now,
                    error = if (field == null) tr("No candles for ${st.symbol}.", "${st.symbol} için mum yok.") else null,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(loading = false, error = e.userMessage())
            }
        }
    }

    /** Scans Hyperliquid positions for the coin (one scan serves every coin for 3 minutes). */
    fun loadPositions(force: Boolean = false) {
        if (posJob?.isActive == true) return
        posJob = viewModelScope.launch {
            _ui.value = _ui.value.copy(positionsLoading = true, positionsError = null)
            try {
                val base = liqBase(_ui.value.symbol)
                var p = Hyperliquid.coin(base, force)
                // Hyperliquid lists some small-priced coins per 1000 (kPEPE, kSHIB, kBONK).
                if (p.markPx.isNaN() && Hyperliquid.listsCoin("k$base") == true) p = Hyperliquid.coin("k$base")
                _ui.value = _ui.value.copy(
                    positions = p, positionsLoading = false,
                    positionsError = if (p.markPx.isNaN()) tr("$base is not listed on Hyperliquid, so there are no on-chain positions to show.", "$base Hyperliquid'de listelenmiyor; gösterilecek zincir üstü pozisyon yok.") else null,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.value = _ui.value.copy(positionsLoading = false, positionsError = e.userMessage())
            }
        }
    }
}
