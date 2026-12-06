package com.nazmiefearmutcu.flowmap.mobile.data.live

import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Ticker
import com.nazmiefearmutcu.flowmap.mobile.data.Venue
import com.nazmiefearmutcu.flowmap.mobile.data.stream.webSocketFlow
import com.nazmiefearmutcu.flowmap.mobile.data.stream.StreamEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray

/** Every perpetual's 24 h ticker, kept current: [version] changes with each update. */
data class LiveTickers(val venue: Venue? = null, val bySymbol: Map<String, Ticker> = emptyMap(), val version: Long = 0L, val live: Boolean = false) {
    val list: List<Ticker> get() = bySymbol.values.toList()
}

/**
 * Live 24 h tickers for the Home and Markets screens. Binance pushes every changed ticker once a
 * second on its all-market stream; Bybit has no all-market stream, so its REST tickers are polled
 * every 3 seconds. Runs only while a screen asks for it and the app is in the foreground.
 */
class TickerHub {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(LiveTickers())
    val state: StateFlow<LiveTickers> = _state.asStateFlow()
    private var job: Job? = null
    private var users = 0
    private var venue: Venue? = null

    /** Starts (or switches) the feed; balance every call with [release]. */
    @Synchronized
    fun acquire(v: Venue) {
        users++
        if (venue != v || job?.isActive != true) restart(v)
    }

    @Synchronized
    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) { job?.cancel(); job = null }
    }

    private fun restart(v: Venue) {
        job?.cancel()
        venue = v
        job = scope.launch {
            AppGraph.foreground.collectLatestForeground {
                // Snapshot first (also carries funding and open interest), then live updates.
                val (used, list) = try {
                    AppGraph.withVenue(v) { AppGraph.tickers(it.venue, 5_000) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    v to emptyList()
                }
                val map = HashMap<String, Ticker>(list.size * 2)
                list.forEach { map[it.symbol] = it }
                var version = _state.value.version + 1
                _state.value = LiveTickers(used, HashMap(map), version, false)
                if (used == Venue.BINANCE) {
                    var dirty = false
                    val lock = Any()
                    launch {
                        while (isActive) {
                            delay(500)
                            val snap = synchronized(lock) { if (!dirty) null else { dirty = false; HashMap(map) } }
                            if (snap != null) _state.value = LiveTickers(used, snap, ++version, true)
                        }
                    }
                    webSocketFlow("wss://fstream.binance.com/market/ws/!ticker@arr", silenceMs = 60_000L, parse = ::parseBinance).collect { ev ->
                        val batch = (ev as? StreamEvent.Raw)?.payload as? List<*>
                        if (batch != null) synchronized(lock) {
                            for (u in batch.filterIsInstance<Update>()) {
                                val old = map[u.symbol] ?: continue
                                map[u.symbol] = old.copy(last = u.last, changePct = u.changePct, quoteVolume = u.quoteVolume, high = u.high, low = u.low, open24h = u.open)
                            }
                            dirty = true
                        }
                    }
                } else {
                    while (isActive) {
                        delay(3_000)
                        try {
                            val fresh = AppGraph.tickers(used, 2_500)
                            _state.value = LiveTickers(used, fresh.associateBy { it.symbol }, ++version, true)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    private class Update(val symbol: String, val last: Double, val changePct: Double, val quoteVolume: Double, val high: Double, val low: Double, val open: Double)

    private fun parseBinance(text: String): List<StreamEvent> {
        if (!text.startsWith("[")) return emptyList()
        val a = JSONArray(text)
        val out = ArrayList<Update>(a.length())
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val s = o.optString("s")
            if (s.contains('_')) continue
            out += Update(s, o.getString("c").toDouble(), o.getString("P").toDouble(), o.getString("q").toDouble(), o.getString("h").toDouble(), o.getString("l").toDouble(), o.getString("o").toDouble())
        }
        return listOf(StreamEvent.Raw(out))
    }
}

/** Runs [block] while the app is in the foreground, cancelling it in the background. */
private suspend fun StateFlow<Boolean>.collectLatestForeground(block: suspend CoroutineScope.() -> Unit) {
    collectLatest { fg -> if (fg) kotlinx.coroutines.coroutineScope { block() } }
}
