package com.nazmiefearmutcu.flowmap.mobile.data.alerts

import com.nazmiefearmutcu.flowmap.mobile.data.AppGraph
import com.nazmiefearmutcu.flowmap.mobile.data.Candle
import com.nazmiefearmutcu.flowmap.mobile.data.Interval
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.MarketState
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.YahooStocks
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.isStock
import com.nazmiefearmutcu.flowmap.mobile.data.stocks.stockTicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

/**
 * Checks every enabled alert: in the open app, in the background price watch and in the 15-minute
 * safety job. Price alerts are tested on one-minute highs and lows since the last look, so a spike
 * between two checks is never missed. Returns how long to wait before the next check: seconds when
 * a price is close to a level, a minute when it is far away.
 */
object AlertEngine {
    private val lock = Mutex()
    private val seen = HashMap<String, Long>()
    @Volatile var lastOk = 0L
        private set

    private class Quote(val candles: List<Candle>, val last: Double, val changePct: Double, val open: Boolean)

    private var ranAt = 0L
    private var nextWait = 10_000L

    suspend fun check(): Long = lock.withLock {
        // The open app and the background watch may both ask; one look every few seconds is enough.
        if (System.currentTimeMillis() - ranAt < 2_500L) nextWait else run().also { ranAt = System.currentTimeMillis(); nextWait = it }
    }

    private suspend fun run(): Long {
        val store = AppGraph.alerts
        val active = store.items.value.filter { it.enabled }
        var wait = 60_000L
        for ((key, group) in active.groupBy { it.venue to it.symbol }) {
            val now = System.currentTimeMillis()
            val id = "${key.first}|${key.second}"
            val since = maxOf(seen[id] ?: AppGraph.settings.prefs.getLong("alert_seen.$id", 0L), group.minOf { it.armedAt }).coerceIn(now - 86_400_000L, now)
            val q = try {
                quote(group.first(), since, group.any { !it.isPrice })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                wait = minOf(wait, 20_000L)
                continue
            }
            if (q.last.isNaN()) continue
            lastOk = now
            for (a in group) {
                val (next, at) = if (a.isPrice) AlertRules.replay(a, q.candles, q.last, now) else {
                    val t = com.nazmiefearmutcu.flowmap.mobile.data.Ticker(a.venue, a.symbol, q.last, q.changePct, 0.0, q.last, q.last)
                    if (q.changePct.isNaN()) a to null else AlertRules.step(a, t, now).let { (n, f) -> n to if (f) now else null }
                }
                if (store.commit(a, next, at != null) && at != null) AlertNotifier.notify(AppGraph.app, next, q.last, q.changePct, at, now)
                if (a.isPrice && at == null) wait = minOf(wait, pace(abs(q.last / a.value - 1), q.open))
            }
            seen[id] = now - 120_000L
            AppGraph.settings.prefs.edit().putLong("alert_seen.$id", now - 120_000L).apply()
        }
        return wait
    }

    /** Seconds near the level, a minute far from it; a closed market is looked at every 5 minutes. */
    fun pace(distance: Double, open: Boolean): Long = when {
        !open -> 300_000L
        distance < 0.004 -> 5_000L
        distance < 0.015 -> 12_000L
        distance < 0.04 -> 25_000L
        else -> 60_000L
    }

    private suspend fun quote(a: PriceAlert, since: Long, change: Boolean): Quote {
        val now = System.currentTimeMillis()
        if (isStock(a.symbol)) {
            val (q, cs) = YahooStocks.chart(stockTicker(a.symbol), Interval.M1, null, null, range = "1d", prePost = true)
            return Quote(cs.filter { it.t >= since - 60_000L }, q.latest, q.changePct, q.state != MarketState.CLOSED)
        }
        return AppGraph.withVenue(a.venue) { api ->
            val cs = api.candles(a.symbol, Interval.M1, since / 60_000L * 60_000L - 60_000L, now)
            val t = if (change) api.ticker(a.symbol) else null
            Quote(cs, t?.last ?: cs.lastOrNull()?.c ?: Double.NaN, t?.changePct ?: Double.NaN, true)
        }.second
    }
}
